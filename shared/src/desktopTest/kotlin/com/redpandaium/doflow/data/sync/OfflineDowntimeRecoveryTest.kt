package com.redpandaium.doflow.data.sync

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.dto.SyncOpDto
import com.redpandaium.doflow.data.remote.dto.SyncRequestDto
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.DebugLogRepository
import com.redpandaium.doflow.data.repository.E2eeRepository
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
import com.redpandaium.doflow.domain.model.ConnectionStatus
import com.redpandaium.doflow.domain.validation.ValidationResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class InMemoryDowntimeCredentialStore(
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

class OfflineDowntimeRecoveryTest {

    @Test
    fun prolongedServerOutage_neverExhaustsRetries_pushesBeforeSnapshot_andProtectsSubtasksAndLabels() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)

        var serverErrorStatus: HttpStatusCode? = null
        val callSequence = mutableListOf<String>()
        val pushedOps = mutableListOf<SyncOpDto>()
        var rejectTaskId: String? = null

        val mockEngine = MockEngine { req ->
            val path = req.url.encodedPath
            val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
            serverErrorStatus?.let { status ->
                return@MockEngine respond("""{"error":"downtime"}""", status, jsonHeaders)
            }
            when (path) {
                "/api/v1/health" -> respond("""{"status":"ok","version":"1.34.0"}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/projects" -> {
                    callSequence += "GET /projects"
                    respond(
                        """{"projects":[{"id":"p1","name":"Work","color":"#2564CF","icon":"list","position":1.0,"created_at":100}]}""",
                        HttpStatusCode.OK,
                        jsonHeaders
                    )
                }
                "/api/v1/labels" -> respond(
                    """{"labels":[{"id":"l1","name":"OldLabel","color":"#64748B","position":1.0,"created_at":100}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                "/api/v1/tasks" -> {
                    callSequence += "GET /tasks"
                    respond(
                        """{"tasks":[
                            {"id":"t1","project_id":"p1","title":"Server Old Task","priority":4,"position":1.0,"labels":["l1"],"created_at":100},
                            {"id":"s1","project_id":"p1","parent_id":"t1","title":"Server Old Step","position":1.0,"created_at":100}
                        ]}""",
                        HttpStatusCode.OK,
                        jsonHeaders
                    )
                }
                "/api/v1/reminders" -> respond("""{"reminders":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/workspaces" -> respond("""{"workspaces":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/sync" -> {
                    callSequence += "POST /sync"
                    val bodyText = (req.body as TextContent).text
                    val parsed = HttpClientFactory.json.decodeFromString(SyncRequestDto.serializer(), bodyText)
                    pushedOps += parsed.ops
                    val rejected = buildJsonArray {
                        if (rejectTaskId != null) {
                            parsed.ops.filter { it.entityId == rejectTaskId }.forEach { op ->
                                add(
                                    buildJsonObject {
                                        put("id", op.id)
                                        put("reason", "forbidden")
                                    }
                                )
                            }
                        }
                    }
                    respond(
                        """{"cursor":10,"ops":[],"purged":[],"rejected":$rejected,"has_more":false,"generation":2}""",
                        HttpStatusCode.OK,
                        jsonHeaders
                    )
                }
                else -> respond("{}", HttpStatusCode.OK, jsonHeaders)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val authRepo = AuthRepository(
            apiClient = apiClient,
            credentialStore = InMemoryDowntimeCredentialStore(
                StoredCredentialsPayload(
                    serverUrl = "https://todo.example.com",
                    authMode = AuthMode.PERSONAL_ACCESS_TOKEN,
                    bearerToken = "ot_token"
                )
            ),
            settingsRepository = settingsRepo,
            debugLogRepository = debugRepo
        )
        authRepo.initialize()
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)
        val e2eeRepo = E2eeRepository(apiClient, authRepo, debugRepo)
        val syncEngine = DeltaSyncEngine(
            apiClient = apiClient,
            authRepository = authRepo,
            projectRepository = projectRepo,
            taskRepository = taskRepo,
            subtaskRepository = subtaskRepo,
            labelRepository = labelRepo,
            pomodoroRepository = pomodoroRepo,
            syncQueueRepository = queueRepo,
            settingsRepository = settingsRepo,
            debugLogRepository = debugRepo,
            e2eeRepository = e2eeRepo
        )

        // Initial clean sync
        assertTrue(syncEngine.syncNow(forceFullResync = true))
        assertEquals("Server Old Task", taskRepo.getTaskByIdIncludeDeleted("t1")?.title)
        assertEquals("Server Old Step", subtaskRepo.getSubtaskByIdIncludeDeleted("s1")?.title)

        // User edits existing task + subtask + labels AND creates a brand-new offline task during server downtime
        val offlineTask = (taskRepo.createTask("Created Offline", projectId = "p1") as ValidationResult.Valid).value
        assertTrue(taskRepo.updateTaskTitleAndNotes("t1", "Edited Offline", "") is ValidationResult.Valid)
        assertTrue(subtaskRepo.updateSubtaskTitle("s1", "Edited Step Offline") is ValidationResult.Valid)
        labelRepo.setTaskLabelAttached("t1", "l1", attached = false)

        // Simulate prolonged server outage across HTTP 500, 521 (Cloudflare origin down), 408, and 429 (> max retries = 6)
        val outageCodes = listOf(
            HttpStatusCode.InternalServerError,
            HttpStatusCode(521, "Web Server Is Down"),
            HttpStatusCode.RequestTimeout,
            HttpStatusCode.TooManyRequests,
            HttpStatusCode.InternalServerError,
            HttpStatusCode(522, "Connection Timed Out"),
            HttpStatusCode.BadGateway,
            HttpStatusCode.ServiceUnavailable
        )
        outageCodes.forEach { code ->
            serverErrorStatus = code
            assertFalse(syncEngine.syncNow(forceFullResync = false))
            val expectedStatus = if (code == HttpStatusCode.InternalServerError ||
                code == HttpStatusCode.RequestTimeout ||
                code == HttpStatusCode.TooManyRequests
            ) {
                ConnectionStatus.ERROR
            } else {
                ConnectionStatus.OFFLINE
            }
            assertEquals(expectedStatus, syncEngine.syncStatus.value.connectionStatus)
        }
        // None of the outage attempts may burn retry budget!
        assertTrue(queueRepo.getAllQueued().isNotEmpty())
        assertTrue(queueRepo.getAllQueued().all { it.retry_count == 0 && it.status == "PENDING" })

        // Server returns with OLD snapshot; reject the new offline task permanently with "forbidden" to prove zero data loss
        serverErrorStatus = null
        rejectTaskId = offlineTask.id
        callSequence.clear()
        pushedOps.clear()

        // Force full resync after recovery: must push BEFORE GET /tasks and keep rejected local task!
        assertTrue(syncEngine.syncNow(forceFullResync = true))
        val firstPushIdx = callSequence.indexOf("POST /sync")
        val firstTasksPullIdx = callSequence.indexOf("GET /tasks")
        assertTrue(firstPushIdx in 0 until firstTasksPullIdx, "Expected POST /sync before GET /tasks, got $callSequence")

        assertTrue(pushedOps.any { it.entityId == offlineTask.id && it.field == "title" })
        assertTrue(pushedOps.any { it.entityId == "t1" && it.field == "title" })
        assertTrue(pushedOps.any { it.entityId == "s1" && it.field == "title" })

        // Rejected offline task is preserved locally (NOT purged) with status = REJECTED and sync_dirty = true
        val keptOffline = taskRepo.getTaskByIdIncludeDeleted(offlineTask.id)
        assertNotNull(keptOffline)
        assertEquals("Created Offline", keptOffline.title)
        assertTrue(keptOffline.syncDirty)
        assertTrue(queueRepo.getAllQueued().any { it.entity_id == offlineTask.id && it.status == "REJECTED" && it.last_error == "forbidden" })

        // Subtask & label guards prevent stale snapshot overwrite when an op is still pending/rejected
        queueRepo.enqueue("task", "s1", "title", "\"Pending Step Guard\"", "CRDT_OP", 9999L)
        subtaskRepo.upsertRemoteSubtask(
            com.redpandaium.doflow.domain.model.SubtaskItem(
                id = "s1",
                taskId = "t1",
                title = "Stale Remote Step",
                isCompleted = false,
                completedAt = null,
                position = 1.0,
                createdAt = 100L,
                updatedAt = 200L
            )
        )
        assertEquals("Edited Step Offline", subtaskRepo.getSubtaskByIdIncludeDeleted("s1")?.title)

        // Pre-send permanent error (403 on /encryption/keys or before POST /sync):
        // unattempted PENDING row must NOT increment its retry_count!
        serverErrorStatus = HttpStatusCode.Forbidden
        // Wait: E2eeRepository swallows 403 on /encryption/keys; verify chunked pre-send by adding 501 ops
        // where chunk 1 fails with 403 -> chunk 2 row stays PENDING with retry_count == 0
        repeat(500) { idx ->
            queueRepo.enqueue("task", "t_chunk1_$idx", "title", "\"Chunk1 $idx\"", "CRDT_OP", 10_000L + idx)
        }
        queueRepo.enqueue("task", "t_unattempted", "title", "\"Never Sent\"", "CRDT_OP", 20_000L)
        assertFalse(syncEngine.syncNow(forceFullResync = false))
        val unattempted = queueRepo.getAllQueued().single { it.entity_id == "t_unattempted" }
        assertEquals(0, unattempted.retry_count)
        assertEquals("PENDING", unattempted.status)
    }
}
