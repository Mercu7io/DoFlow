package com.redpandaium.doflow.data.sync

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.dto.SyncRequestDto
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.DebugLogRepository
import com.redpandaium.doflow.data.repository.LabelRepository
import com.redpandaium.doflow.data.repository.PomodoroRepository
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.SubtaskRepository
import com.redpandaium.doflow.data.repository.SyncQueueRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.StoredCredentialsPayload
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.platform.PlatformDateFormatter
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class HygieneCredStore(
    var payload: StoredCredentialsPayload?
) : SecureCredentialStore {
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }

    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload

    override suspend fun clearCredentials() {
        payload = null
    }
}

class SyncRecoveryAndHygieneTest {

    @Test
    fun retryAndDiscardStuckOrRejectedOps_andPendingReminderExistsQuery() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)

        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
        val pushedIds = mutableListOf<String>()
        var serverTasksJson = """[]"""

        val mockEngine = MockEngine { req ->
            when (req.url.encodedPath) {
                "/api/v1/health" -> respond("""{"status":"ok","version":"1.34.1"}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/projects" -> respond("""{"projects":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/labels" -> respond("""{"labels":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/tasks" -> respond("""{"tasks":$serverTasksJson}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/reminders" -> respond("""{"reminders":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/workspaces" -> respond("""{"workspaces":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/sync" -> {
                    val parsed = HttpClientFactory.json.decodeFromString(
                        SyncRequestDto.serializer(),
                        (req.body as TextContent).text
                    )
                    pushedIds += parsed.ops.map { it.entityId }
                    respond("""{"cursor":4,"ops":[],"purged":[],"rejected":[],"has_more":false,"generation":1}""", HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond("{}", HttpStatusCode.OK, jsonHeaders)
            }
        }

        // HttpClientFactory default disables logging cleanly; explicit enableLogging=false & true both work
        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine, enableLogging = false))
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val authRepo = AuthRepository(
            apiClient,
            HygieneCredStore(StoredCredentialsPayload("https://todo.example.com", AuthMode.PERSONAL_ACCESS_TOKEN, "tok")),
            settingsRepo,
            debugRepo
        )
        authRepo.initialize()
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)
        val engine = DeltaSyncEngine(
            apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo
        )

        // Verify hasPendingByEntityType (SQL LIMIT 1) edge cases
        assertFalse(queueRepo.hasPendingByEntityType("reminder"))
        queueRepo.enqueue("reminder", "rem-1", "fire_at", "1764000000000", "CRDT_OP", 100L)
        assertTrue(queueRepo.hasPendingByEntityType("reminder"))
        val remRow = queueRepo.getAllQueued().single { it.entity_type == "reminder" }
        queueRepo.markRejected(remRow.id, "invalid_op")
        assertFalse(queueRepo.hasPendingByEntityType("reminder"))

        // Create two tasks whose queue rows are stuck (one REJECTED, one legacy exhausted FAILED)
        val rejectedTask = (taskRepo.createTask("Retry Me") as ValidationResult.Valid).value
        val exhaustedTask = (taskRepo.createTask("Exhausted Retry Me") as ValidationResult.Valid).value
        queueRepo.getAllQueued().filter { it.entity_id == rejectedTask.id }.forEach {
            queueRepo.markRejected(it.id, "forbidden")
        }
        queueRepo.getAllQueued().filter { it.entity_id == exhaustedTask.id }.forEach { row ->
            repeat(SyncQueueRepository.DEFAULT_MAX_RETRIES) {
                queueRepo.incrementRetry(row.id, it, "legacy_500")
            }
        }

        val stuckInitial = engine.observeStuckSyncItems().first()
        assertTrue(stuckInitial.any { it.entity_id == rejectedTask.id && it.status == "REJECTED" })
        assertTrue(stuckInitial.any { it.entity_id == exhaustedTask.id && it.status == "FAILED" })

        // Main case: retryStuckSyncItems() pushes all stuck ops and empties stuck list
        assertTrue(engine.retryStuckSyncItems())
        assertTrue(pushedIds.contains(rejectedTask.id))
        assertTrue(pushedIds.contains(exhaustedTask.id))
        assertTrue(engine.observeStuckSyncItems().first().isEmpty())
        assertFalse(taskRepo.getTaskByIdIncludeDeleted(rejectedTask.id)!!.syncDirty)

        // Edge case: discardStuckSyncItems() clears stuck task & its sync_dirty flag and pulls clean server state
        val toDiscard = (taskRepo.createTask("Discard Me") as ValidationResult.Valid).value
        queueRepo.getAllQueued().filter { it.entity_id == toDiscard.id }.forEach {
            queueRepo.markRejected(it.id, "invalid_op")
        }
        assertTrue(engine.observeStuckSyncItems().first().any { it.entity_id == toDiscard.id })

        serverTasksJson = """[{"id":"server-clean","title":"From Server","priority":4,"position":1.0,"created_at":200}]"""
        assertTrue(engine.discardStuckSyncItems())
        assertTrue(engine.observeStuckSyncItems().first().isEmpty())
        assertNull(taskRepo.getTaskByIdIncludeDeleted(toDiscard.id))
        assertEquals("From Server", taskRepo.getTaskByIdIncludeDeleted("server-clean")?.title)

        // Verify PlatformDateFormatter with kotlinx.datetime 0.7 number/day
        val formattedDate = PlatformDateFormatter.formatShortDate(LocalDate(2026, 12, 5))
        assertTrue(formattedDate.contains("2026"))
        assertTrue(formattedDate.contains("05") || formattedDate.contains("5"))
    }
}
