package com.redpandaium.doflow.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.repository.AttachmentRepository
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CommentRepository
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
import com.redpandaium.doflow.data.security.PlatformE2eeCrypto
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.StoredCredentialsPayload
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.validation.ValidationResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private class FakeCredentialStore(
    initial: StoredCredentialsPayload? = null
) : SecureCredentialStore {
    var payload: StoredCredentialsPayload? = initial
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }
    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload
    override suspend fun clearCredentials() {
        payload = null
    }
}

class ExtendedFeaturesSyncTest {

    @Test
    fun sseEventStream_parsesCursorWakeupsAndIgnoresHeartbeats() = runTest {
        val ssePayload = """
            : connected

            : ping

            event: ops
            data: {"cursor":158}

            event: ops
            data: {"cursor":164}

        """.trimIndent()
        val mockEngine = MockEngine { req ->
            assertEquals("dev-1", req.url.parameters["device"])
            respond(
                content = ssePayload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "text/event-stream")
            )
        }
        val client = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val cursors = mutableListOf<Long>()
        client.streamSyncEvents("https://todo.example.com", "tok", "dev-1") { c ->
            cursors += c
        }
        assertEquals(listOf(158L, 164L), cursors)
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun sectionsViewsCommentsAttachmentsAndE2eeSync_workEndToEnd() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)

        val dek = ByteArray(32) { (it + 7).toByte() }
        val dekB64 = OpenTodoE2eeCrypto.encodeKeyBase64(dek)
        val encryptedProjectName = OpenTodoE2eeCrypto.sealV1(dek, "project", "p1", "name", "Encrypted Project")
        val encryptedTaskTitle = OpenTodoE2eeCrypto.sealV1(dek, "task", "t1", "title", "Secret Passport")
        val encryptedSectionName = OpenTodoE2eeCrypto.sealV1(dek, "section", "sec1", "name", "In Progress")
        val encryptedViewName = OpenTodoE2eeCrypto.sealV1(dek, "view", "v1", "name", "Urgent View")
        val encryptedViewQuery = OpenTodoE2eeCrypto.sealV1(dek, "view", "v1", "query", "priority:1")
        val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

        val mockEngine = MockEngine { req ->
            val path = req.url.encodedPath
            val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
            when {
                path == "/api/v1/health" -> respond("""{"status":"ok","version":"1.9.0"}""", HttpStatusCode.OK, jsonHeaders)
                path == "/api/v1/encryption/keys" -> respond(
                    """{"keys":{"version":1,"kdf":1,"iterations":600000,"salt":"${b64.encode(ByteArray(16))}","wrappedByPassphrase":"$dekB64","wrappedByRecovery":"$dekB64"}}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/projects" -> respond(
                    """{"projects":[{"id":"p1","name":"$encryptedProjectName","color":"#2564CF","icon":"briefcase","position":1.0,"created_at":100}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/labels" -> respond("""{"labels":[]}""", HttpStatusCode.OK, jsonHeaders)
                path == "/api/v1/sections" -> respond(
                    """{"sections":[{"id":"sec1","project_id":"p1","name":"$encryptedSectionName","position":1.0,"created_at":100}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/views" -> respond(
                    """{"views":[{"id":"v1","name":"$encryptedViewName","query":"$encryptedViewQuery","color":"#C50F1F","pinned":true,"position":1.0,"created_at":100}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/tasks" -> respond(
                    """{"tasks":[{"id":"t1","project_id":"p1","section_id":"sec1","title":"$encryptedTaskTitle","priority":1,"position":1.0,"created_at":100}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/tasks/t1/comments" && req.method.value == "GET" -> respond(
                    """{"comments":[{"id":"c1","task_id":"t1","author_id":"u1","body":"First comment","created_at":200}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/tasks/t1/attachments" && req.method.value == "GET" -> respond(
                    """{"attachments":[{"id":"a1","task_id":"t1","name":"Spec Doc","kind":"link","url":"https://open-todo.app","created_at":200}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/sync" -> respond(
                    """{"cursor":50,"hasMore":false,"ops":[],"rejected":[]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                else -> respond("""{}""", HttpStatusCode.OK, jsonHeaders)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val settingsRepo = SettingsRepository(db)
        val queueRepo = SyncQueueRepository(db)
        val debugRepo = DebugLogRepository(db)
        val authRepo = AuthRepository(
            apiClient = apiClient,
            credentialStore = FakeCredentialStore(
                StoredCredentialsPayload(
                    serverUrl = "https://todo.example.com",
                    authMode = AuthMode.PERSONAL_ACCESS_TOKEN,
                    bearerToken = "tok",
                    e2eeAccountKeyB64 = dekB64
                )
            ),
            settingsRepository = settingsRepo,
            debugLogRepository = debugRepo
        )
        authRepo.initialize()

        val e2eeRepo = E2eeRepository(apiClient, authRepo, debugRepo)
        e2eeRepo.initializeFromStore()
        assertTrue(e2eeRepo.isUnlocked())

        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomoRepo = PomodoroRepository(db, queueRepo)
        val sectionRepo = SectionRepository(db, queueRepo)
        val viewRepo = SavedViewRepository(db, queueRepo)
        val commentRepo = CommentRepository(db, apiClient, authRepo, e2eeRepo)
        val attachmentRepo = AttachmentRepository(db, apiClient, authRepo, e2eeRepo)

        val syncEngine = DeltaSyncEngine(
            apiClient = apiClient,
            authRepository = authRepo,
            projectRepository = projectRepo,
            taskRepository = taskRepo,
            subtaskRepository = subtaskRepo,
            labelRepository = labelRepo,
            pomodoroRepository = pomoRepo,
            syncQueueRepository = queueRepo,
            settingsRepository = settingsRepo,
            debugLogRepository = debugRepo,
            sectionRepository = sectionRepo,
            savedViewRepository = viewRepo,
            e2eeRepository = e2eeRepo
        )

        assertTrue(syncEngine.syncNow(forceFullResync = false))

        // Verify decrypted E2EE entities landed cleanly in SQLDelight
        assertEquals("Encrypted Project", projectRepo.getProjectById("p1")?.name)
        val sections = sectionRepo.observeSectionsByProject("p1").first()
        assertEquals(listOf("In Progress"), sections.map { it.name })
        val views = viewRepo.observeActiveViews().first()
        assertEquals(listOf("Urgent View"), views.map { it.name })

        // Verify SavedView selection queries work against decrypted tasks
        val viewTasks = taskRepo.getTasksSnapshotForSelection(TaskListSelection.SavedView("v1"))
        assertEquals(listOf("Secret Passport"), viewTasks.map { it.title })
        assertEquals("sec1", viewTasks.first().sectionId)

        // Verify section assignment & validation edge cases
        taskRepo.moveTaskToSection("t1", null)
        assertEquals(null, taskRepo.getTaskByIdIncludeDeleted("t1")?.sectionId)
        assertIs<ValidationResult.Invalid>(sectionRepo.createSection("p1", "   "))
        assertIs<ValidationResult.Invalid>(attachmentRepo.addLinkAttachment("t1", "Bad", "ftp://invalid"))

        // Verify Comments & Attachments refresh
        commentRepo.refreshComments("t1")
        attachmentRepo.refreshAttachments("t1")
        assertEquals(listOf("First comment"), commentRepo.observeCommentsForTask("t1").first().map { it.body })
        assertEquals(listOf("Spec Doc"), attachmentRepo.observeAttachmentsForTask("t1").first().map { it.name })
    }
}
