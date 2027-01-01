package com.redpandaium.doflow.simulation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.dto.SyncOpDto
import com.redpandaium.doflow.data.remote.dto.SyncRequestDto
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CustomFieldRepository
import com.redpandaium.doflow.data.repository.DebugLogRepository
import com.redpandaium.doflow.data.repository.E2eeRepository
import com.redpandaium.doflow.data.repository.LabelRepository
import com.redpandaium.doflow.data.repository.PomodoroRepository
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SavedViewRepository
import com.redpandaium.doflow.data.repository.SectionRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.SubtaskRepository
import com.redpandaium.doflow.data.repository.SyncQueueRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.security.OpenTodoE2eeCrypto
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.StoredCredentialsPayload
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.model.ConnectionStatus
import com.redpandaium.doflow.domain.model.CustomFieldType
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.ui.viewmodel.SettingsViewModel
import com.redpandaium.doflow.util.DeviceDiagnostics
import com.redpandaium.doflow.util.FeedbackFormUrlBuilder
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class DualSimCredStore(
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

@OptIn(ExperimentalEncodingApi::class)
class DowntimeE2eeAndFeedbackDualSimulationTest {

    private fun createDb(): DoFlowDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        return DoFlowDatabaseFactory.createDatabase(driver)
    }

    @Test
    fun androidSimulation_e2eeV2OutageRecovery_staleReplica_rejectedPreservation_andFeedbackPrefill() = runBlocking {
        val db = createDb()
        val dek = ByteArray(32) { (it + 21).toByte() }
        val dekB64 = OpenTodoE2eeCrypto.encodeKeyBase64(dek)
        val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

        var outageStatus: HttpStatusCode? = null
        var rejectEntityId: String? = null
        val pushedOps = mutableListOf<SyncOpDto>()
        val requestOrder = mutableListOf<String>()

        val mockEngine = MockEngine { req ->
            val path = req.url.encodedPath
            outageStatus?.let { code ->
                return@MockEngine respond("""{"error":"unavailable"}""", code, jsonHeaders)
            }
            when (path) {
                "/api/v1/health" -> respond("""{"status":"ok","version":"1.34.1"}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/encryption/keys" -> respond(
                    """{"keys":{"version":1,"kdf":1,"iterations":600000,"salt":"${b64.encode(ByteArray(16))}","wrappedByPassphrase":"$dekB64","wrappedByRecovery":"$dekB64"}}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                "/api/v1/projects" -> {
                    requestOrder += "GET /projects"
                    val encName = OpenTodoE2eeCrypto.sealV2(dek, 100L, "project", "p1", "name", "Personal")
                    respond("""{"projects":[{"id":"p1","name":"$encName","color":"#2564CF","icon":"list","position":1.0,"created_at":100}]}""", HttpStatusCode.OK, jsonHeaders)
                }
                "/api/v1/labels" -> respond("""{"labels":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/sections" -> respond("""{"sections":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/views" -> respond("""{"views":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/fields" -> respond("""{"fields":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/tasks" -> {
                    requestOrder += "GET /tasks"
                    val oldTitle = OpenTodoE2eeCrypto.sealV2(dek, 100L, "task", "t1", "title", "Original")
                    respond("""{"tasks":[{"id":"t1","project_id":"p1","title":"$oldTitle","priority":4,"position":1.0,"created_at":100}]}""", HttpStatusCode.OK, jsonHeaders)
                }
                "/api/v1/reminders" -> respond("""{"reminders":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/workspaces" -> respond("""{"workspaces":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/sync" -> {
                    requestOrder += "POST /sync"
                    val bodyText = (req.body as TextContent).text
                    val parsed = HttpClientFactory.json.decodeFromString(SyncRequestDto.serializer(), bodyText)
                    pushedOps += parsed.ops
                    val rejected = buildJsonArray {
                        if (rejectEntityId != null) {
                            parsed.ops.filter { it.entityId == rejectEntityId }.forEach { op ->
                                add(buildJsonObject {
                                    put("id", op.id)
                                    put("reason", "forbidden")
                                })
                            }
                        }
                    }
                    respond("""{"cursor":5,"ops":[],"purged":[],"rejected":$rejected,"has_more":false,"generation":1}""", HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond("{}", HttpStatusCode.OK, jsonHeaders)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val authRepo = AuthRepository(
            apiClient,
            DualSimCredStore(StoredCredentialsPayload("https://todo.example.com", AuthMode.PERSONAL_ACCESS_TOKEN, "ot_tok", e2eeAccountKeyB64 = dekB64)),
            settingsRepo,
            debugRepo
        )
        authRepo.initialize()
        val e2eeRepo = E2eeRepository(apiClient, authRepo, debugRepo)
        e2eeRepo.initializeFromStore()
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)
        val sectionRepo = SectionRepository(db, queueRepo)
        val viewRepo = SavedViewRepository(db, queueRepo)
        val fieldRepo = CustomFieldRepository(db, queueRepo)
        val engine = DeltaSyncEngine(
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
            sectionRepository = sectionRepo,
            savedViewRepository = viewRepo,
            e2eeRepository = e2eeRepo,
            customFieldRepository = fieldRepo
        )

        assertTrue(engine.syncNow(forceFullResync = true))
        assertEquals("Original", taskRepo.getTaskByIdIncludeDeleted("t1")?.title)

        // Create offline encrypted task + edit t1 + hit 7 outage cycles (500/521/503/429/408)
        val offlineTask = (taskRepo.createTask("Android Offline E2EE", projectId = "p1") as ValidationResult.Valid).value
        assertTrue(taskRepo.updateTaskTitleAndNotes("t1", "Updated During Outage", "") is ValidationResult.Valid)
        listOf(
            HttpStatusCode.InternalServerError,
            HttpStatusCode(521, "Origin Down"),
            HttpStatusCode.ServiceUnavailable,
            HttpStatusCode.TooManyRequests,
            HttpStatusCode.RequestTimeout,
            HttpStatusCode(522, "Timeout"),
            HttpStatusCode.BadGateway
        ).forEach { code ->
            outageStatus = code
            assertFalse(engine.syncNow(forceFullResync = false))
        }
        assertTrue(queueRepo.getAllQueued().all { it.retry_count == 0 && it.status == "PENDING" })

        // Come back online with stale replica + reject offlineTask permanently
        outageStatus = null
        rejectEntityId = offlineTask.id
        requestOrder.clear()
        pushedOps.clear()
        assertTrue(engine.syncNow(forceFullResync = true))

        // Verify Push-before-Snapshot ordering
        assertTrue(requestOrder.indexOf("POST /sync") in 0 until requestOrder.indexOf("GET /tasks"))

        // Verify outbound E2EE ops used enc:v2 with exact op.ts stamp binding
        val t1TitleOp = pushedOps.last { it.entityId == "t1" && it.field == "title" }
        val sealedT1 = t1TitleOp.value.jsonPrimitive.content
        assertTrue(sealedT1.startsWith(OpenTodoE2eeCrypto.PREFIX_V2))
        assertEquals(t1TitleOp.ts, OpenTodoE2eeCrypto.extractV2Stamp(sealedT1))
        assertEquals("Updated During Outage", OpenTodoE2eeCrypto.openAt(dek, "task", "t1", "title", sealedT1, t1TitleOp.ts))

        // Stale snapshot did NOT overwrite just-pushed t1 nor purge rejected offlineTask
        assertEquals("Updated During Outage", taskRepo.getTaskByIdIncludeDeleted("t1")?.title)
        val preserved = taskRepo.getTaskByIdIncludeDeleted(offlineTask.id)
        assertNotNull(preserved)
        assertEquals("Android Offline E2EE", preserved.title)
        assertTrue(queueRepo.getAllQueued().any { it.entity_id == offlineTask.id && it.status == "REJECTED" })

        // Verify Feedback Google Form URL builder with Android diagnostics
        val url = FeedbackFormUrlBuilder.buildPrefilledFormUrl(
            baseUrl = SettingsViewModel.FEEDBACK_URL,
            diagnostics = DeviceDiagnostics("1.0.10", 22L, "Android 15 (API 35)", "Samsung SM-S928B", "fr"),
            urlEncoder = { URLEncoder.encode(it, StandardCharsets.UTF_8.name()).replace("+", "%20") }
        )
        assertTrue(url.contains("usp=pp_url"))
        assertTrue(!url.contains("App.Details"))
        assertTrue(url.contains("entry.113185345=DoFlow%20v1.0.10%20"))
    }

    @Test
    fun windowsSimulation_protectedMetadataEntities_stepPromotion_andBackoffRecovery() = runBlocking {
        val db = createDb()
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
        var serverDown = false
        val pushedOps = mutableListOf<SyncOpDto>()

        val mockEngine = MockEngine { req ->
            val path = req.url.encodedPath
            if (serverDown) return@MockEngine respond("""{"error":"down"}""", HttpStatusCode.BadGateway, jsonHeaders)
            when (path) {
                "/api/v1/health" -> respond("""{"status":"ok","version":"1.34.1"}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/projects" -> respond("""{"projects":[{"id":"p1","name":"Windows List","color":"#2564CF","icon":"list","position":1.0,"created_at":100}]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/labels" -> respond("""{"labels":[{"id":"l1","name":"ServerLabel","color":"#64748B","position":1.0,"created_at":100}]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/sections" -> respond("""{"sections":[{"id":"sec1","project_id":"p1","name":"ServerSection","position":1.0,"created_at":100}]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/views" -> respond("""{"views":[{"id":"v1","name":"ServerView","query":"priority:1","color":"#2564CF","pinned":false,"position":1.0,"created_at":100}]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/fields" -> respond("""{"fields":[{"id":"f1","project_id":"p1","name":"ServerField","type":"text","options":"","position":1.0,"created_at":100}]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/tasks" -> respond(
                    """{"tasks":[
                        {"id":"t1","project_id":"p1","title":"Root","priority":4,"position":1.0,"labels":["l1"],"created_at":100},
                        {"id":"s1","project_id":"p1","parent_id":"t1","title":"Promote Me","position":1.0,"created_at":100}
                    ]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                "/api/v1/reminders" -> respond("""{"reminders":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/workspaces" -> respond("""{"workspaces":[]}""", HttpStatusCode.OK, jsonHeaders)
                "/api/v1/sync" -> {
                    val bodyText = (req.body as TextContent).text
                    val parsed = HttpClientFactory.json.decodeFromString(SyncRequestDto.serializer(), bodyText)
                    pushedOps += parsed.ops
                    respond("""{"cursor":2,"ops":[],"purged":[],"rejected":[],"has_more":false,"generation":1}""", HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond("{}", HttpStatusCode.OK, jsonHeaders)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val authRepo = AuthRepository(
            apiClient,
            DualSimCredStore(StoredCredentialsPayload("https://todo.example.com", AuthMode.PERSONAL_ACCESS_TOKEN, "ot_tok")),
            settingsRepo,
            debugRepo
        )
        authRepo.initialize()
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val sectionRepo = SectionRepository(db, queueRepo)
        val viewRepo = SavedViewRepository(db, queueRepo)
        val fieldRepo = CustomFieldRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)
        val engine = DeltaSyncEngine(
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
            sectionRepository = sectionRepo,
            savedViewRepository = viewRepo,
            customFieldRepository = fieldRepo
        )

        assertTrue(engine.syncNow(forceFullResync = true))

        // Offline: promote subtask s1 -> root task, rename section, edit custom field value, detach label
        val promotedId = subtaskRepo.promoteSubtaskToTask("s1")
        assertEquals("s1", promotedId)
        assertTrue(sectionRepo.renameSection("sec1", "Local Renamed Section") is ValidationResult.Valid)
        labelRepo.setTaskLabelAttached("t1", "l1", attached = false)
        val f1 = fieldRepo.observeFieldsForProject("p1").first().single { it.id == "f1" }
        fieldRepo.setTaskFieldValue("t1", f1, "Local Value")

        // Server outage marks OFFLINE without burning retries
        serverDown = true
        assertFalse(engine.syncNow(forceFullResync = false))
        assertEquals(ConnectionStatus.OFFLINE, engine.syncStatus.value.connectionStatus)

        // While queued locally, stale remote apply calls MUST NOT clobber section, label link, field value, or promoted task
        taskRepo.runInWriteTransaction {
            sectionRepo.applyRemoteSectionInTx(
                com.redpandaium.doflow.domain.model.SectionItem(
                    id = "sec1", projectId = "p1", name = "Stale Section", position = 1.0, createdAt = 100L, updatedAt = 200L
                )
            )
            labelRepo.replaceTaskLabelsFromRemoteInTx("t1", listOf("l1"))
            fieldRepo.applyRemoteTaskFieldValueInTx(
                com.redpandaium.doflow.domain.model.TaskCustomFieldValueItem("t1", "f1", "Stale Value", 200L)
            )
        }
        assertEquals("Local Renamed Section", sectionRepo.observeSectionsByProject("p1").first().single { it.id == "sec1" }.name)
        assertTrue(taskRepo.observeTaskById("t1").first()?.labels.orEmpty().isEmpty())
        assertEquals("Local Value", fieldRepo.observeValuesForTask("t1").first()["f1"])
        assertNotNull(taskRepo.getTaskByIdIncludeDeleted("s1"))

        // Come back online -> backoff is flushed automatically and promoted s1 (parent_id=null) is pushed before snapshot!
        serverDown = false
        assertTrue(engine.syncNow(forceFullResync = false))
        assertTrue(pushedOps.any { it.entityId == "s1" && it.field == "parent_id" })
        assertTrue(pushedOps.any { it.entityId == "sec1" && it.field == "name" })
        assertTrue(pushedOps.any { it.entityId == "t1" && it.field == "fields.f1" })
        assertTrue(queueRepo.getAllQueued().isEmpty())
        assertEquals(CustomFieldType.TEXT, f1.type)
    }
}
