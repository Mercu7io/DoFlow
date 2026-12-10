package com.redpandaium.doflow.data.local

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.db.DoFlowDatabase
import java.io.File

actual class DatabaseDriverFactory(private val dbPath: String? = null) {
    actual fun createDriver(): SqlDriver {
        val targetFile = if (dbPath != null) {
            File(dbPath)
        } else {
            val baseDir = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "DoFlow")
            baseDir.mkdirs()
            File(baseDir, "doflow.db")
        }
        targetFile.parentFile?.mkdirs()

        val dbExisted = targetFile.exists() && targetFile.length() > 0L
        val driver: SqlDriver = JdbcSqliteDriver("jdbc:sqlite:${targetFile.absolutePath}")
        configurePragmas(driver)

        val targetVersion = DoFlowDatabase.Schema.version
        if (!dbExisted) {
            DoFlowDatabase.Schema.create(driver)
            driver.execute(null, "PRAGMA user_version = $targetVersion;", 0)
        } else {
            migrateIfNeeded(driver, targetVersion)
        }
        return driver
    }

    private fun configurePragmas(driver: SqlDriver) {
        runCatching {
            driver.execute(null, "PRAGMA journal_mode = WAL;", 0)
            driver.execute(null, "PRAGMA synchronous = NORMAL;", 0)
            driver.execute(null, "PRAGMA busy_timeout = 5000;", 0)
        }
    }

    private fun migrateIfNeeded(driver: SqlDriver, targetVersion: Long) {
        val currentVersion = runCatching {
            driver.executeQuery(
                identifier = null,
                sql = "PRAGMA user_version;",
                mapper = { cursor ->
                    val next = cursor.next()
                    QueryResult.Value(if (next.value) cursor.getLong(0) ?: 0L else 0L)
                },
                parameters = 0
            ).value
        }.getOrDefault(0L)

        if (currentVersion >= targetVersion) return

        // Repair databases created by builds that didn't stamp PRAGMA user_version after Schema.create()
        val hasV2Column = hasColumn(driver, "Tasks", "my_day_date")
        val hasV3Tables = hasTable(driver, "Sections") && hasTable(driver, "SavedViews")
        val hasV4Tables = hasTable(driver, "CustomFieldDefinitions") && hasTable(driver, "ProjectMembers")
        val effectiveStart = if (currentVersion == 0L && hasV2Column) {
            driver.execute(
                null,
                "CREATE INDEX IF NOT EXISTS idx_tasks_my_day ON Tasks(is_my_day, my_day_date, deleted_at);",
                0
            )
            // Clean up any phantom root Task rows created for existing subtasks before subtask delta merge fix
            driver.execute(
                null,
                "DELETE FROM Tasks WHERE id IN (SELECT id FROM Subtasks WHERE deleted_at IS NULL);",
                0
            )
            when {
                hasV4Tables -> targetVersion
                hasV3Tables -> 3L
                else -> 2L
            }
        } else if (currentVersion == 0L) {
            1L
        } else {
            currentVersion
        }

        if (effectiveStart < targetVersion) {
            DoFlowDatabase.Schema.migrate(driver, effectiveStart, targetVersion)
        }
        driver.execute(null, "PRAGMA user_version = $targetVersion;", 0)
    }

    private fun hasTable(driver: SqlDriver, table: String): Boolean {
        return runCatching {
            driver.executeQuery(
                identifier = null,
                sql = "SELECT 1 FROM sqlite_master WHERE type='table' AND name='$table';",
                mapper = { cursor -> QueryResult.Value(cursor.next().value) },
                parameters = 0
            ).value
        }.getOrDefault(false)
    }

    private fun hasColumn(driver: SqlDriver, table: String, column: String): Boolean {
        return runCatching {
            driver.executeQuery(
                identifier = null,
                sql = "PRAGMA table_info($table);",
                mapper = { cursor ->
                    var found = false
                    while (cursor.next().value) {
                        if (cursor.getString(1).equals(column, ignoreCase = true)) {
                            found = true
                        }
                    }
                    QueryResult.Value(found)
                },
                parameters = 0
            ).value
        }.getOrDefault(false)
    }
}
