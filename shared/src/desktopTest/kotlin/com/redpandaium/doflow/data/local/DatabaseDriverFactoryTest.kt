package com.redpandaium.doflow.data.local

import com.redpandaium.doflow.data.repository.SyncQueueRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskListSelection
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DatabaseDriverFactoryTest {

    @Test
    fun desktopDatabase_reopensWithoutMigrationCrashAndRepairsUserVersionZero() = runTest {
        val tempDir = Files.createTempDirectory("doflow_db_reopen_test").toFile()
        val dbFile = tempDir.resolve("doflow.db")
        try {
            // First open creates DB and stamps PRAGMA user_version
            val driver1 = DatabaseDriverFactory(dbFile.absolutePath).createDriver()
            val db1 = DoFlowDatabaseFactory.createDatabase(driver1)
            val taskRepo1 = TaskRepository(db1, SyncQueueRepository(db1))
            taskRepo1.createTask("Persist Across Reopen")
            driver1.close()

            // Simulate legacy v0 user_version + phantom subtask duplicate row
            val driverLegacy = DatabaseDriverFactory(dbFile.absolutePath).createDriver()
            driverLegacy.execute(null, "PRAGMA user_version = 0;", 0)
            driverLegacy.execute(
                null,
                "INSERT INTO Subtasks(id, task_id, title, is_completed, position, created_at, updated_at) VALUES ('sub_dup', 'parent_1', 'Real Step', 0, 1.0, 100, 100);",
                0
            )
            driverLegacy.execute(
                null,
                "INSERT INTO Tasks(id, title, created_at, updated_at) VALUES ('sub_dup', 'Task', 100, 100);",
                0
            )
            driverLegacy.close()

            // Second open must repair user_version, clean phantom duplicate, and not throw duplicate column error
            val driver2 = DatabaseDriverFactory(dbFile.absolutePath).createDriver()
            val db2 = DoFlowDatabaseFactory.createDatabase(driver2)
            val taskRepo2 = TaskRepository(db2, SyncQueueRepository(db2))
            val inbox = taskRepo2.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS))
            assertTrue(inbox.any { it.title == "Persist Across Reopen" })
            assertEquals(false, inbox.any { it.id == "sub_dup" })
            assertEquals(1, db2.subtasksQueries.selectAllActive().executeAsList().count { it.id == "sub_dup" })
            driver2.close()
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
