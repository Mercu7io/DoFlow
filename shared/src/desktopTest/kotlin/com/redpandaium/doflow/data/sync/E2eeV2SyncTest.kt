package com.redpandaium.doflow.data.sync

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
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
import com.redpandaium.doflow.data.security.OpenTodoE2eeCrypto
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.StoredCredentialsPayload
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.AuthMode
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class InMemoryE2eeCredentialStore(
    var payload: StoredCredentialsPayload? = null
) : SecureCredentialStore {
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }

    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload

    override suspend fun clearCredentials() {
        payload = null
    }
}

@OptIn(ExperimentalEncodingApi::class)
class E2eeV2SyncTest {

    @Test
    fun outboundSync_sealsWithEncV2MatchingOpTimestamp_andRetriesOutdatedAndStampMismatch() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)

        val dek = ByteArray(32) { (it + 13).toByte() }
        val dekB64 = OpenTodoE2eeCrypto.encodeKeyBase64(dek)
        val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val pushedOps = mutableListOf<SyncOpDto>()
        var rejectMode: String? = null
        var rejectEntityId: String? = null

        val mockEngine = MockEngine { req ->
            val path = req.url.encodedPath
            val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
            when (path) {
                "/api/v1/health" -> respond("""{"status":"ok","version":"1.34.1"}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/encryption/keys" -> respond(
                    """{"keys":{"version":1,"kdf":1,"iterations":600000,"salt":"${b64.encode(ByteArray(16))}","wrappedByPassphrase":"$dekB64","wrappedByRecovery":"$dekB64"}}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                "/api/v1/projects" -> respond("""{"projects":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/labels" -> respond("""{"labels":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/sections" -> respond("""{"sections":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/views" -> respond("""{"views":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/tasks" -> respond("""{"tasks":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/reminders" -> respond("""{"reminders":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/workspaces" -> respond("""{"workspaces":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/sync" -> {
                    val bodyText = (req.body as TextContent).text
                    val parsed = HttpClientFactory.json.decodeFromString(SyncRequestDto.serializer(), bodyText)
                    pushedOps += parsed.ops
                    val rejected = buildJsonArray {
                        val targetOp = if (rejectMode != null) {
                            parsed.ops.firstOrNull { it.entityId == rejectEntityId }
                        } else {
                            null
                        }
                        if (targetOp != null) {
                            add(
                                buildJsonObject {
                                    put("id", targetOp.id)
                                    if (rejectMode == "ciphertext_outdated") {
                                        put("reason", "ciphertext_outdated")
                                    } else {
                                        put("reason", "invalid_op")
                                        put("detail", "stamp_mismatch")
                                    }
                                }
                            )
                        }
                    }
                    respond(
                        """{"cursor":1,"ops":[],"purged":[],"rejected":$rejected,"has_more":false,"generation":1}""",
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
        val credStore = InMemoryE2eeCredentialStore(
            StoredCredentialsPayload(
                serverUrl = "https://todo.example.com",
                authMode = AuthMode.PERSONAL_ACCESS_TOKEN,
                bearerToken = "ot_test_token",
                e2eeAccountKeyB64 = dekB64
            )
        )
        val authRepo = AuthRepository(
            apiClient = apiClient,
            credentialStore = credStore,
            settingsRepository = settingsRepo,
            debugLogRepository = debugRepo
        )
        authRepo.initialize()
        val e2eeRepo = E2eeRepository(apiClient, authRepo, debugRepo)
        e2eeRepo.initializeFromStore()
        e2eeRepo.refreshServerKeyRecord("https://todo.example.com", "ot_test_token")
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)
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

        // Main case: out-of-range timestamp (0) is clamped identically for both op.ts and enc:v2 stamp
        queueRepo.enqueue(
            entityType = "task",
            entityId = "task-v2-main",
            fieldName = "title",
            payloadJson = "\"Pay electric bill\"",
            operationKind = "CRDT_OP",
            timestampMillis = 0L
        )
        assertTrue(syncEngine.syncNow(forceFullResync = false))
        val mainOp = pushedOps.single { it.entityId == "task-v2-main" && it.field == "title" }
        val mainCipher = mainOp.value.jsonPrimitive.content
        assertTrue(mainCipher.startsWith(OpenTodoE2eeCrypto.PREFIX_V2), "Expected enc:v2: ciphertext, got $mainCipher")
        assertEquals(1L, mainOp.ts)
        assertEquals(mainOp.ts, OpenTodoE2eeCrypto.extractV2Stamp(mainCipher))
        assertEquals(
            "Pay electric bill",
            OpenTodoE2eeCrypto.openAt(dek, "task", "task-v2-main", "title", mainCipher, mainOp.ts)
        )
        assertTrue(queueRepo.getAllQueued().isEmpty())

        // Edge case 1: rejected with reason = "ciphertext_outdated" keeps item queued for retry & logs warning
        rejectMode = "ciphertext_outdated"
        rejectEntityId = "task-v2-outdated"
        queueRepo.enqueue(
            entityType = "task",
            entityId = "task-v2-outdated",
            fieldName = "title",
            payloadJson = "\"Renew passport\"",
            operationKind = "CRDT_OP",
            timestampMillis = 1764000000111L
        )
        assertTrue(syncEngine.syncNow(forceFullResync = false))
        val outdatedRow = queueRepo.getAllQueued().single { it.entity_id == "task-v2-outdated" }
        assertEquals("FAILED", outdatedRow.status)
        assertEquals(1, outdatedRow.retry_count)
        assertEquals("ciphertext_outdated", outdatedRow.last_error)

        // Edge case 2: rejected with invalid_op + stamp_mismatch keeps item queued for retry
        rejectMode = "stamp_mismatch"
        rejectEntityId = "task-v2-mismatch"
        queueRepo.enqueue(
            entityType = "task",
            entityId = "task-v2-mismatch",
            fieldName = "title",
            payloadJson = "\"Book dentist\"",
            operationKind = "CRDT_OP",
            timestampMillis = 1764000000222L
        )
        assertTrue(syncEngine.syncNow(forceFullResync = true))
        val mismatchRow = queueRepo.getAllQueued().single { it.entity_id == "task-v2-mismatch" }
        assertEquals("FAILED", mismatchRow.status)
        assertEquals("invalid_op:stamp_mismatch", mismatchRow.last_error)
        assertTrue(debugRepo.exportLogsText().contains("ciphertext_outdated"))
        assertTrue(debugRepo.exportLogsText().contains("invalid_op:stamp_mismatch"))

        // Subsequent clean sync re-seals cleanly with enc:v2 and drains both
        rejectMode = null
        rejectEntityId = null
        assertTrue(syncEngine.syncNow(forceFullResync = true))
        assertTrue(queueRepo.getAllQueued().isEmpty())
        val resentOutdated = pushedOps.last { it.entityId == "task-v2-outdated" }
        assertTrue(resentOutdated.value.jsonPrimitive.content.startsWith(OpenTodoE2eeCrypto.PREFIX_V2))
        assertEquals(resentOutdated.ts, OpenTodoE2eeCrypto.extractV2Stamp(resentOutdated.value.jsonPrimitive.content))
    }
}
