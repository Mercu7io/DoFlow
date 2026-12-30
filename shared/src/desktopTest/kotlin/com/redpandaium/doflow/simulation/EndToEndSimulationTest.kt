package com.redpandaium.doflow.simulation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.dto.SyncOpDto
import com.redpandaium.doflow.data.remote.dto.SyncRequestDto
import com.redpandaium.doflow.data.repository.AttachmentRepository
import com.redpandaium.doflow.data.repository.AuthActionResult
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CacheMaintenanceRepository
import com.redpandaium.doflow.data.repository.CommentRepository
import com.redpandaium.doflow.data.repository.CustomFieldRepository
import com.redpandaium.doflow.data.repository.DebugLogRepository
import com.redpandaium.doflow.data.repository.E2eeRepository
import com.redpandaium.doflow.data.repository.LabelRepository
import com.redpandaium.doflow.data.repository.PomodoroRepository
import com.redpandaium.doflow.data.repository.ProjectMemberRepository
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
import com.redpandaium.doflow.domain.model.ConnectionStatus
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.platform.SoundEffects
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskDetailViewModel
import com.redpandaium.doflow.util.DateHelpers
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class SimMemoryCredentialStore : SecureCredentialStore {
    var payload: StoredCredentialsPayload? = null
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }
    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload
    override suspend fun clearCredentials() {
        payload = null
    }
}

class EndToEndSimulationTest {

    private fun createSimDb(): DoFlowDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        return DoFlowDatabaseFactory.createDatabase(driver)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun endToEnd_multiDeviceSimulation_offlineEdits_concurrency_e2ee_purge_andAccountSwitch() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        var detailVm: TaskDetailViewModel? = null
        var authVm: AuthViewModel? = null
        try {
            val db = createSimDb()
            val queueRepo = SyncQueueRepository(db)
            val settingsRepo = SettingsRepository(db)
            val debugRepo = DebugLogRepository(db)
            val projectRepo = ProjectRepository(db, queueRepo)
            val taskRepo = TaskRepository(db, queueRepo)
            val subtaskRepo = SubtaskRepository(db, queueRepo)
            val labelRepo = LabelRepository(db, queueRepo)
            val sectionRepo = SectionRepository(db, queueRepo)
            val viewRepo = SavedViewRepository(db, queueRepo)
            val fieldRepo = CustomFieldRepository(db, queueRepo)
            val pomodoroRepo = PomodoroRepository(db, queueRepo)
            val cacheRepo = CacheMaintenanceRepository(db, settingsRepo)

            // Stateful OpenTodo Server Simulation state
            var serverOnline = true
            var webDeviceInjectedUpdate = false
            val pushedOps = mutableListOf<SyncOpDto>()
            val pushedComments = mutableListOf<String>()
            val pushedLinks = mutableListOf<String>()

            // Official OpenTodo E2EE test record (recovery key: QCAY-FA4E-QWDI-PCEJ-RKFY-ZDMO-R6IJ-DEUT-SSKZ-NF4Y-TGNJ-XHE5-T2PQ-QLMG)
            val recoveryKeyText = "QCAY-FA4E-QWDI-PCEJ-RKFY-ZDMO-R6IJ-DEUT-SSKZ-NF4Y-TGNJ-XHE5-T2PQ-QLMG"
            val recoveryDek = ByteArray(32) { i -> (0x40 + i).toByte() }
            val encryptedRemoteInboxTitle = OpenTodoE2eeCrypto.sealV1(
                recoveryDek,
                "task",
                "t_e2ee_inbox",
                "title",
                "Encrypted Account1 Inbox"
            )
            val encryptedWebTaskTitle = OpenTodoE2eeCrypto.sealV1(
                recoveryDek,
                "task",
                "t_web_inbox",
                "title",
                "Inbox Created On Web"
            )

            val mockEngine = MockEngine { request ->
                val token = request.headers[HttpHeaders.Authorization].orEmpty()
                val isAccount2 = token.contains("pat_user2")
                val path = request.url.encodedPath

                if (!serverOnline && path != "/api/v1/auth/login") {
                    throw java.io.IOException("Simulated network offline")
                }

                when {
                    path == "/api/v1/me" -> respond(
                        content = if (isAccount2) {
                            """{"user":{"id":"u2","name":"Account Two","email":"two@example.com"}}"""
                        } else {
                            """{"user":{"id":"u1","name":"Account One","email":"one@example.com"}}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path == "/api/v1/health" -> respond(
                        content = """{"status":"ok","version":"1.12.0"}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path == "/api/v1/workspaces" -> respond(
                        content = if (isAccount2) {
                            """{"workspaces":[{"id":"ws2","name":"User2 Space","color":"#10B981","default":true}]}"""
                        } else {
                            """{"workspaces":[
                                {"id":"ws1","name":"Personal","color":"#2564CF","default":true},
                                {"id":"ws_team","name":"RedPandaium","color":"#EC4899","default":false}
                            ]}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path == "/api/v1/encryption/keys" -> respond(
                        content = if (isAccount2) {
                            """{"keys":null}"""
                        } else {
                            """{"keys":{"version":1,"kdf":1,"iterations":600000,"salt":"EBESExQVFhcYGRobHB0eHw","wrappedByPassphrase":"IhPkjEwMwQjIq6ZCtz4_Qy82U3YOqmvFEdWDSV6W3c8-ToyYBwgXbA","wrappedByRecovery":"LCFihcp0aqAZBq7Cl9C3ZQbzk03iDPjbEPS6-nUmlKdywd1DzgriFw"}}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path == "/api/v1/projects" -> respond(
                        content = if (isAccount2) {
                            """{"projects":[{"id":"p2","name":"Account2 List","color":"#10B981","icon":"rocket","position":1.0,"created_at":200}]}"""
                        } else {
                            """{"projects":[
                                {"id":"p1","name":"Work","color":"#2564CF","icon":"briefcase","position":1.0,"workspace_id":"ws1","created_at":100},
                                {"id":"p_stale_remote","name":"ToBePurged","color":"#64748B","icon":"dot","position":2.0,"created_at":100}
                            ]}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path == "/api/v1/labels" -> respond(
                        content = """{"labels":[]}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path == "/api/v1/sections" || path == "/api/v1/views" || path == "/api/v1/fields" -> {
                        val key = path.substringAfterLast('/')
                        respond(
                            content = """{"$key":[]}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                    path == "/api/v1/tasks" -> respond(
                        content = if (isAccount2) {
                            """{"tasks":[{"id":"t2_inbox","title":"Fresh Account2 Inbox","priority":4,"project_id":null,"labels":[],"position":1.0,"created_at":200}]}"""
                        } else if (!webDeviceInjectedUpdate) {
                            """{"tasks":[
                                {"id":"t_e2ee_inbox","title":"$encryptedRemoteInboxTitle","priority":4,"project_id":null,"labels":[],"position":1.0,"created_at":100},
                                {"id":"t_to_purge","title":"Old Task","priority":4,"project_id":"p_stale_remote","labels":[],"position":2.0,"created_at":100}
                            ]}"""
                        } else {
                            """{"tasks":[
                                {"id":"t_e2ee_inbox","title":"$encryptedRemoteInboxTitle","priority":4,"project_id":null,"labels":[],"position":1.0,"created_at":100},
                                {"id":"t_web_inbox","title":"$encryptedWebTaskTitle","priority":4,"project_id":null,"labels":[],"position":3.0,"created_at":500}
                            ]}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path.endsWith("/comments") && request.method.value == "POST" -> {
                        val bodyText = (request.body as? TextContent)?.text.orEmpty()
                        pushedComments += bodyText
                        respond(
                            content = """{"id":"c_srv_1","task_id":"${path.split('/')[4]}","author_id":"u1","body":"Offline note synced","created_at":1000}""",
                            status = HttpStatusCode.Created,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                    path.endsWith("/comments") && request.method.value == "GET" -> respond(
                        content = """{"comments":[]}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path.endsWith("/attachments") && request.method.value == "POST" -> {
                        val raw = (request.body as? TextContent)?.text.orEmpty()
                        pushedLinks += raw
                        respond(
                            content = """{"id":"att_srv_1","task_id":"${path.split('/')[4]}","name":"OpenTodo Docs","kind":"link","url":"https://open-todo.app","created_at":1000}""",
                            status = HttpStatusCode.Created,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                    path.endsWith("/attachments") && request.method.value == "GET" -> respond(
                        content = """{"attachments":[]}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path == "/api/v1/sync" -> {
                        val reqText = (request.body as? TextContent)?.text.orEmpty()
                        val reqDto = HttpClientFactory.json.decodeFromString<SyncRequestDto>(reqText)
                        assertTrue("invalid_ops" in reqDto.features)
                        assertTrue("backfill_ack" in reqDto.features)
                        pushedOps += reqDto.ops

                        val payload = when {
                            isAccount2 -> """{"applied":0,"cursor":10,"duplicates":0,"generation":"gen2","hasMore":false,"ops":[],"purged":[],"rejected":[],"serverTime":3000}"""
                            webDeviceInjectedUpdate -> """{"applied":${reqDto.ops.size},"cursor":120,"duplicates":0,"generation":"gen1","hasMore":false,"ops":[
                                {"id":"web_op_1","entity":"task","entityId":"t_web_inbox","field":"title","value":"$encryptedWebTaskTitle","ts":1500,"device":"web"}
                            ],"purged":[{"entity":"task","entityId":"t_to_purge"},{"entity":"project","entityId":"p_stale_remote"}],"rejected":[],"serverTime":2500}"""
                            else -> """{"applied":${reqDto.ops.size},"cursor":80,"duplicates":0,"generation":"gen1","hasMore":false,"ops":[],"purged":[],"rejected":[],"serverTime":2000}"""
                        }
                        respond(
                            content = payload,
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                    else -> respond("{}", HttpStatusCode.NotFound)
                }
            }

            val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
            val authRepo = AuthRepository(apiClient, SimMemoryCredentialStore(), settingsRepo, debugRepo)
            val e2eeRepo = E2eeRepository(apiClient, authRepo, debugRepo)
            val commentRepo = CommentRepository(db, apiClient, authRepo, e2eeRepo, queueRepo)
            val attachmentRepo = AttachmentRepository(db, apiClient, authRepo, e2eeRepo, queueRepo)
            val memberRepo = ProjectMemberRepository(db, apiClient, authRepo)
            val syncEngine = DeltaSyncEngine(
                apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo,
                sectionRepository = sectionRepo,
                savedViewRepository = viewRepo,
                e2eeRepository = e2eeRepo,
                customFieldRepository = fieldRepo,
                commentRepository = commentRepo,
                attachmentRepository = attachmentRepo
            )
            authVm = AuthViewModel(authRepo, syncEngine, cacheRepo, e2eeRepo)
            detailVm = TaskDetailViewModel(
                taskRepo, subtaskRepo, labelRepo, syncEngine, settingsRepo, authRepo, SoundEffects(),
                commentRepo, attachmentRepo, sectionRepo, fieldRepo, memberRepo
            )

            // Phase A: Login as Account 1, unlock E2EE recovery key, verify workspaces & E2EE decryption
            assertIs<AuthActionResult.Success>(authRepo.loginWithPat("https://todo.example.com", "pat_user1"))
            assertTrue(syncEngine.syncNow(forceFullResync = true))
            assertEquals(2, syncEngine.workspaces.value.size)
            assertTrue(e2eeRepo.unlockWithRecoveryKey(recoveryKeyText))
            assertTrue(syncEngine.syncNow(forceFullResync = true))

            val decryptedInbox = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS))
            assertTrue(decryptedInbox.any { it.title == "Encrypted Account1 Inbox" })
            assertNotNull(projectRepo.getProjectById("p_stale_remote"))

            // Phase B: Device goes offline -> create recurring task + steps + offline comment + offline link + concurrent edits
            serverOnline = false
            val today = DateHelpers.todayIso()
            val standup = assertIs<ValidationResult.Valid<TaskItem>>(
                taskRepo.createTask(
                    title = "Daily Standup",
                    projectId = "p1",
                    dueDate = today,
                    recurrence = "every day"
                )
            ).value
            detailVm.bindTaskId(standup.id)
            detailVm.addStep("Check PRs")
            detailVm.addComment("Offline note synced")
            detailVm.addLinkAttachment("OpenTodo Docs", "https://open-todo.app")
            withTimeout(5_000) {
                taskRepo.observeTaskById(standup.id).first { it?.subtasks?.size == 1 }
                detailVm.comments.first { it.isNotEmpty() }
                detailVm.attachments.first { it.isNotEmpty() }
            }

            // Simulate concurrent updates from UI actions racing with each other before StateFlow settles
            val concurrentResults = listOf(
                async(Dispatchers.IO) { taskRepo.toggleImportant(standup.id) },
                async(Dispatchers.IO) { taskRepo.updateTaskTitleAndNotes(standup.id, "Standup Updated", "Discuss rollout") },
                async(Dispatchers.IO) { taskRepo.updateTaskDue(standup.id, today, "09:30", null) }
            )
            concurrentResults.awaitAll()

            val updatedStandup = taskRepo.observeTaskById(standup.id).first()!!
            assertEquals("Standup Updated", updatedStandup.title)
            assertEquals("Discuss rollout", updatedStandup.description)
            assertEquals("09:30", updatedStandup.dueTime)
            assertTrue(updatedStandup.isImportant)
            assertEquals(1, updatedStandup.priority)
            assertEquals(1, updatedStandup.subtasks.size)
            assertFalse(syncEngine.syncNow())
            assertEquals(ConnectionStatus.OFFLINE, syncEngine.syncStatus.value.connectionStatus)

            // Complete recurring task offline -> verifies next occurrence is spawned cleanly (like widget/overlay action!)
            val (completedNow, nextDue) = taskRepo.toggleTaskCompletionWithNextDue(standup.id, "u1")
            assertTrue(completedNow)
            assertNotNull(nextDue)

            // Phase C: Server comes back online + Web device creates E2EE Inbox task & purges old project/task
            serverOnline = true
            webDeviceInjectedUpdate = true
            assertTrue(syncEngine.syncNow(forceFullResync = false, reconcileSnapshot = true))

            assertTrue(pushedComments.isNotEmpty())
            assertTrue(pushedLinks.isNotEmpty())
            val pushedStandupTitleOp = pushedOps.lastOrNull { it.entity == "task" && it.entityId == standup.id && it.field == "title" }
            assertNotNull(pushedStandupTitleOp)
            val sealedStandupTitle = pushedStandupTitleOp.value.jsonPrimitive.content
            assertTrue(sealedStandupTitle.startsWith(OpenTodoE2eeCrypto.PREFIX_V2))
            assertEquals(pushedStandupTitleOp.ts, OpenTodoE2eeCrypto.extractV2Stamp(sealedStandupTitle))
            assertEquals(
                "Standup Updated",
                OpenTodoE2eeCrypto.openAt(
                    recoveryDek,
                    "task",
                    standup.id,
                    "title",
                    sealedStandupTitle,
                    pushedStandupTitleOp.ts
                )
            )
            assertEquals(0, queueRepo.getPendingMutations().size)
            assertNull(projectRepo.getProjectById("p_stale_remote"))
            val inboxAfterWeb = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS))
            assertTrue(inboxAfterWeb.any { it.title == "Inbox Created On Web" })

            // Phase D: Verify DebugLog sanitization redacts secrets before storage & export
            debugRepo.log("ERROR", "Auth", "Failed with Authorization: Bearer secret_jwt_xyz token=ot_1234567890abcdef password=hunter2")
            val exported = debugRepo.exportLogsText()
            assertFalse(exported.contains("secret_jwt_xyz"))
            assertFalse(exported.contains("ot_1234567890abcdef"))
            assertFalse(exported.contains("hunter2"))
            assertTrue(exported.contains("[REDACTED]"))

            // Phase E: Sign out with local data removal, then sign into Account 2 cleanly
            val signOutDone = CompletableDeferred<Unit>()
            authVm.signOut(clearLocalData = true) { signOutDone.complete(Unit) }
            withTimeout(5_000) { signOutDone.await() }

            assertNull(projectRepo.getProjectById("p1"))
            assertTrue(syncEngine.workspaces.value.isEmpty())
            assertEquals(0L, settingsRepo.getSyncCursor())
            assertFalse(e2eeRepo.isUnlocked())

            assertIs<AuthActionResult.Success>(authRepo.loginWithPat("https://todo.example.com", "pat_user2"))
            assertTrue(syncEngine.syncNow(forceFullResync = true))

            val acc2Inbox = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS))
            assertEquals(listOf("Fresh Account2 Inbox"), acc2Inbox.map { it.title })
            assertNull(projectRepo.getProjectById("p1"))
            assertEquals("Account2 List", projectRepo.getProjectById("p2")?.name)
        } finally {
            withContext(NonCancellable) {
                detailVm?.clearAndJoin()
                authVm?.clearAndJoin()
            }
            Dispatchers.resetMain()
        }
    }
}
