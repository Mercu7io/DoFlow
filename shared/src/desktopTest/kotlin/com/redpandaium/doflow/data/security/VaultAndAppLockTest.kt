package com.redpandaium.doflow.data.security

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SubtaskRepository
import com.redpandaium.doflow.data.repository.SyncQueueRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.validation.ValidationResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemorySecurityBlobStore : SecurityBlobStore {
    private val map = linkedMapOf<String, String>()
    override suspend fun saveBlob(key: String, value: String) {
        map[key] = value
    }
    override suspend fun loadBlob(key: String): String? = map[key]
    override suspend fun removeBlob(key: String) {
        map.remove(key)
    }
}

class VaultAndAppLockTest {

    @Test
    fun vaultCrypto_roundTrips_rejectsWrongPasswordAndTamperedAad_andLayersWithOpenTodoE2ee() {
        val created = VaultCrypto.createVault("proj-1", "my-secret-pass", iterations = VaultCrypto.MIN_ITERATIONS)
        assertTrue(VaultCrypto.isVaultMetadata(created.metadataString))

        val unlockedKey = VaultCrypto.unlockVault("proj-1", created.metadataString, "my-secret-pass")
        assertNotNull(unlockedKey)
        assertNull(VaultCrypto.unlockVault("proj-1", created.metadataString, "wrong-password"))
        assertNull(VaultCrypto.unlockVault("other-proj", created.metadataString, "my-secret-pass"))

        val sealed = VaultCrypto.sealField(created.key, "task", "t1", "title", "Secret Tax Return")
        assertTrue(VaultCrypto.isVaultCiphertext(sealed))
        assertFalse(sealed.contains("Secret Tax Return"))
        // Idempotent re-seal
        assertEquals(sealed, VaultCrypto.sealField(created.key, "task", "t1", "title", sealed))

        // Valid open & AAD tamper rejection
        assertEquals("Secret Tax Return", VaultCrypto.openField(unlockedKey, "task", "t1", "title", sealed))
        assertNull(VaultCrypto.openField(unlockedKey, "task", "t2", "title", sealed))
        assertNull(VaultCrypto.openField(unlockedKey, "task", "t1", "description", sealed))

        // Double encryption layer: OpenTodo E2EE enc:v1 wrapping dfvault:v1
        val accountKey = ByteArray(32) { (it + 7).toByte() }
        val outer = OpenTodoE2eeCrypto.sealV1(accountKey, "task", "t1", "title", sealed)
        assertTrue(OpenTodoE2eeCrypto.isCiphertext(outer))
        val inner = OpenTodoE2eeCrypto.open(accountKey, "task", "t1", "title", outer)
        assertEquals(sealed, inner)
        assertEquals("Secret Tax Return", VaultCrypto.openField(unlockedKey, "task", "t1", "title", inner!!))
    }

    @Test
    fun vaultRepositories_encryptAtRest_isolateFromNormalViews_supportMoveInOut_andSessionOnlyToggle() = runBlocking {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        com.redpandaium.doflow.db.DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)
        val blobStore = InMemorySecurityBlobStore()
        val vaultMgr = VaultKeyManager(blobStore)
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo, vaultMgr)
        val taskRepo = TaskRepository(db, queueRepo, vaultMgr)
        val subtaskRepo = SubtaskRepository(db, queueRepo, vaultMgr)

        // Create hidden vault list with keepUnlocked = true
        val createdProj = (projectRepo.createHiddenVaultProject("Private Vault", "vault-pass-123", keepUnlocked = true) as ValidationResult.Valid).value
        val rawProjRow = db.projectsQueries.selectById(createdProj.id).executeAsOne()
        assertTrue(VaultCrypto.isVaultCiphertext(rawProjRow.name))
        assertTrue(VaultCrypto.isVaultMetadata(rawProjRow.description))
        assertFalse(rawProjRow.name.contains("Private Vault"))

        // Create task + subtask inside vault list
        val task = (taskRepo.createTask(
            title = "Bank PIN",
            description = "Safe note",
            projectId = createdProj.id,
            dueDate = "2026-12-31",
            reminderAt = 1_900_000_000_000L,
            isImportant = true,
            isMyDay = true
        ) as ValidationResult.Valid).value
        val step = (subtaskRepo.addSubtask(task.id, "Check safe") as ValidationResult.Valid).value

        // SQLite contains ciphertext only
        val rawTaskRow = db.tasksQueries.selectById(task.id).executeAsOne()
        val rawStepRow = db.subtasksQueries.selectById(step.id).executeAsOne()
        assertTrue(VaultCrypto.isVaultCiphertext(rawTaskRow.title))
        assertTrue(VaultCrypto.isVaultCiphertext(rawTaskRow.description))
        assertTrue(VaultCrypto.isVaultCiphertext(rawStepRow.title))

        // Decrypted inside CustomProject while unlocked, hidden from Smart Lists / Search / Calendar / Widgets / Reminders
        val inVault = taskRepo.observeTasksForSelection(TaskListSelection.CustomProject(createdProj.id), null).first()
        assertEquals(1, inVault.size)
        assertEquals("Bank PIN", inVault[0].title)
        assertEquals("Safe note", inVault[0].description)
        assertEquals("Check safe", inVault[0].subtasks.single().title)

        assertTrue(taskRepo.observeTasksForSelection(TaskListSelection.Smart(SmartListType.MY_DAY), null).first().isEmpty())
        assertTrue(taskRepo.observeTasksForSelection(TaskListSelection.Smart(SmartListType.IMPORTANT), null).first().isEmpty())
        assertTrue(taskRepo.observeTasksForSelection(TaskListSelection.Search("Bank"), null).first().isEmpty())
        assertTrue(taskRepo.observeScheduledTasks().first().isEmpty())
        assertTrue(taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject(createdProj.id)).isEmpty())
        assertEquals(0, taskRepo.observeSmartListCounts(null).first().myDay)
        assertEquals(VaultCrypto.PLACEHOLDER, taskRepo.getTasksWithPendingReminders().single().title)

        // Simulate second device with fresh VaultKeyManager verifying offline password against synced metadata
        val deviceBStore = InMemorySecurityBlobStore()
        val deviceBVault = VaultKeyManager(deviceBStore)
        val rawProjects = projectRepo.getAllActiveRawProjectsSnapshot()
        assertTrue(deviceBVault.unlockMatchingProjects(rawProjects, "wrong-pw", keepUnlocked = false).isEmpty())
        val unlockedOnB = deviceBVault.unlockMatchingProjects(rawProjects, "vault-pass-123", keepUnlocked = false)
        assertEquals(listOf(createdProj.id), unlockedOnB)
        // Because keepUnlocked=false, re-initializing from store starts locked
        val deviceBRestart = VaultKeyManager(deviceBStore)
        deviceBRestart.initializeFromStore()
        assertFalse(deviceBRestart.isUnlocked(createdProj.id))

        // Moving task OUT of vault decrypts task & subtask back to plaintext
        taskRepo.moveTaskToProject(task.id, null)
        assertEquals("Bank PIN", db.tasksQueries.selectById(task.id).executeAsOne().title)
        assertEquals("Check safe", db.subtasksQueries.selectById(step.id).executeAsOne().title)

        // Moving task back INTO vault re-encrypts task & subtask
        taskRepo.moveTaskToProject(task.id, createdProj.id)
        assertTrue(VaultCrypto.isVaultCiphertext(db.tasksQueries.selectById(task.id).executeAsOne().title))
        assertTrue(VaultCrypto.isVaultCiphertext(db.subtasksQueries.selectById(step.id).executeAsOne().title))

        // Locking hides decrypted contents
        vaultMgr.lockAll(forgetPersistedKeys = false)
        assertTrue(taskRepo.observeTasksForSelection(TaskListSelection.CustomProject(createdProj.id), null).first().isEmpty())
        assertNotEquals("Private Vault", projectRepo.observeActiveProjects().first().single().name)
    }

    @Test
    fun appLockManager_verifiesPassword_appliesCooldown_andRespectsAutoLockTimeout() = runBlocking {
        val store = InMemorySecurityBlobStore()
        val mgr = AppLockManager(store)
        assertFalse(mgr.setPassword("12")) // too short
        assertTrue(mgr.setPassword("1234"))
        mgr.initialize(appLockEnabled = true)
        assertTrue(mgr.isLocked.value)

        // 5 consecutive wrong passwords trigger 5s cooldown
        val t0 = 1_000_000L
        repeat(5) {
            assertFalse(mgr.unlockWithPassword("9999", nowMs = t0))
        }
        assertTrue(mgr.cooldownUntilMs.value > t0)
        // Correct password blocked during cooldown
        assertFalse(mgr.unlockWithPassword("1234", nowMs = t0 + 1_000L))
        // Allowed once cooldown expires
        assertTrue(mgr.unlockWithPassword("1234", nowMs = t0 + 6_000L))
        assertFalse(mgr.isLocked.value)

        // Grace timeout check
        mgr.onAppBackgrounded(nowMs = 10_000L)
        mgr.onAppForegrounded(appLockEnabled = true, timeoutMinutes = 5, nowMs = 10_000L + 4L * 60_000L)
        assertFalse(mgr.isLocked.value)

        mgr.onAppBackgrounded(nowMs = 10_000L)
        mgr.onAppForegrounded(appLockEnabled = true, timeoutMinutes = 5, nowMs = 10_000L + 5L * 60_000L)
        assertTrue(mgr.isLocked.value)

        // Restore subtask undo sanity check
        assertEquals(0L, AppLockManager.cooldownSecondsFor(4))
        assertEquals(5L, AppLockManager.cooldownSecondsFor(5))
        assertEquals(60L, AppLockManager.cooldownSecondsFor(12))
    }
}
