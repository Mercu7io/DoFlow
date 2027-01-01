package com.redpandaium.doflow.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.repository.AuthActionResult
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CacheMaintenanceRepository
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
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.ConnectionStatus
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemoryCredentialStore : SecureCredentialStore {
    var payload: StoredCredentialsPayload? = null
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }
    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload
    override suspend fun clearCredentials() {
        payload = null
    }
}

class RepositoriesAndSyncTest {

    private fun createTestDatabase(): DoFlowDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        return DoFlowDatabaseFactory.createDatabase(driver)
    }

    @Test
    fun optimisticTaskAndSubtaskMutations_enqueueSyncAndPromoteStep() = runTest {
        val db = createTestDatabase()
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)

        val projectRes = assertIs<ValidationResult.Valid<*>>(projectRepo.createProject("Work", "#2564CF", "work"))
        val projectId = (projectRes.value as com.redpandaium.doflow.domain.model.ProjectItem).id

        val taskRes = assertIs<ValidationResult.Valid<TaskItem>>(
            taskRepo.createTask(
                title = "Prepare release",
                projectId = projectId,
                dueDate = "2026-12-10",
                recurrence = "every day"
            )
        )
        val taskId = taskRes.value.id

        val step1 = assertIs<ValidationResult.Valid<*>>(subtaskRepo.addSubtask(taskId, "Run tests"))
        val step2 = assertIs<ValidationResult.Valid<*>>(subtaskRepo.addSubtask(taskId, "Build MSIX"))
        val step2Id = (step2.value as com.redpandaium.doflow.domain.model.SubtaskItem).id
        subtaskRepo.toggleSubtask((step1.value as com.redpandaium.doflow.domain.model.SubtaskItem).id)

        // Completing a recurring task automatically creates the next occurrence in the same list
        val completed = taskRepo.toggleTaskCompletion(taskId)
        assertTrue(completed)
        val tasksInProject = taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject(projectId))
        assertEquals(2, tasksInProject.size)
        assertTrue(tasksInProject.any { !it.isCompleted && it.dueDate == "2026-12-11" })

        // Promoting step2 turns it into an independent task in the same project
        val promotedId = subtaskRepo.promoteSubtaskToTask(step2Id)
        assertNotNull(promotedId)
        val updatedTasks = taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject(projectId))
        assertEquals(3, updatedTasks.size)

        // Verify mutations were queued atomically
        assertTrue(queueRepo.getPendingMutations().isNotEmpty())
    }

    @Test
    fun deltaSync_pushesQueuedOpsAndPomodoroAndPullsRemoteTasks() = runTest {
        val db = createTestDatabase()
        val queueRepo = SyncQueueRepository(db)
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)
        val cacheRepo = CacheMaintenanceRepository(db, settingsRepo)

        var syncCalls = 0
        var timeEntryCalls = 0
        val mockEngine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/health" -> respond(
                    content = """{"status":"ok","version":"1.9.0","app_sign_in":false,"app_sso":false}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/me" -> respond(
                    content = """{"user":{"id":"u1","name":"Ada","email":"ada@example.com","role":"owner"}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/projects" -> respond(
                    content = """{"projects":[{"id":"p_remote","name":"Remote Project","color":"#038387","position":1.0,"created_at":1000}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/labels" -> respond(
                    content = """{"labels":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/tasks" -> respond(
                    content = """{"tasks":[{"id":"t_remote","title":"Server Task","priority":2,"project_id":"p_remote","labels":[],"position":1.0,"created_at":1000}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/time-entries" -> {
                    timeEntryCalls++
                    respond(
                        content = """{"id":"te_1","minutes":25}""",
                        status = HttpStatusCode.Created,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                "/api/v1/sync" -> {
                    syncCalls++
                    respond(
                        content = """{"applied":1,"cursor":42,"duplicates":0,"generation":"gen1","hasMore":false,"ops":[],"purged":[],"rejected":[],"serverTime":2000}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val credStore = InMemoryCredentialStore()
        val authRepo = AuthRepository(apiClient, credStore, settingsRepo, debugRepo)
        val syncEngine = DeltaSyncEngine(
            apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo
        )

        val patLogin = authRepo.loginWithPat("https://todo.example.com", "ot_pat_token")
        assertIs<AuthActionResult.Success>(patLogin)

        taskRepo.createTask(title = "Local Optimistic Task")
        pomodoroRepo.recordSession(null, null, PomodoroMode.FOCUS, 25, 1500, 1000L, 1501000L, true)

        val ok = syncEngine.syncNow(forceFullResync = false)
        assertTrue(ok)
        assertEquals(1, syncCalls)
        assertEquals(1, timeEntryCalls)
        assertEquals(0, queueRepo.getPendingMutations().size)
        assertEquals(ConnectionStatus.CONNECTED, syncEngine.syncStatus.value.connectionStatus)
        assertEquals(42L, settingsRepo.getSyncCursor())

        val remoteTasks = taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject("p_remote"))
        assertEquals(1, remoteTasks.size)
        assertEquals("Server Task", remoteTasks.first().title)

        // Conflict resolution check: CLIENT_WINS preserves dirty local task
        val localTask = assertIs<ValidationResult.Valid<TaskItem>>(taskRepo.createTask("Local Dirty")).value
        taskRepo.applyRemoteTask(
            localTask.copy(title = "Overwritten By Server", updatedAt = localTask.updatedAt + 5000),
            ConflictResolutionPolicy.CLIENT_WINS
        )
        val inbox = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS))
        assertTrue(inbox.any { it.id == localTask.id && it.title == "Local Dirty" })

        // SERVER_WINS overwrites dirty local task
        taskRepo.applyRemoteTask(
            localTask.copy(title = "Overwritten By Server", updatedAt = localTask.updatedAt + 5000),
            ConflictResolutionPolicy.SERVER_WINS
        )
        val afterServerWins = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS))
        assertTrue(afterServerWins.any { it.id == localTask.id && it.title == "Overwritten By Server" })

        // Clear local cache wipes local tables and cursor
        cacheRepo.clearLocalCache()
        assertEquals(0L, settingsRepo.getSyncCursor())
        assertTrue(projectRepo.getActiveProjectsSnapshot().isEmpty())
    }

    @Test
    fun deltaSync_failureIncrementsRetryAndRetainsQueue() = runTest {
        val db = createTestDatabase()
        val queueRepo = SyncQueueRepository(db)
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)

        val failingEngine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/me" -> respond(
                    content = """{"user":{"id":"u1","name":"Ada","email":"ada@example.com"}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                else -> respond(
                    content = """{"error":{"code":"internal","message":"Server down"}}""",
                    status = HttpStatusCode.InternalServerError,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(failingEngine))
        val authRepo = AuthRepository(apiClient, InMemoryCredentialStore(), settingsRepo, debugRepo)
        val syncEngine = DeltaSyncEngine(
            apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo
        )
        authRepo.loginWithPat("https://todo.example.com", "ot_pat")
        taskRepo.createTask("Queued Offline Task")

        val ok = syncEngine.syncNow(forceFullResync = false)
        assertEquals(false, ok)
        assertEquals(ConnectionStatus.ERROR, syncEngine.syncStatus.value.connectionStatus)
        val queued = queueRepo.getAllQueued()
        assertTrue(queued.isNotEmpty())
        // HTTP 500 outage must NOT burn retry budget on queued ops so data survives prolonged downtime
        assertTrue(queued.all { it.retry_count == 0 && it.status == "PENDING" })
    }

    @Test
    fun subtaskPartialDeltaOps_cascades_andSyncQueueCoalescingWorkCleanly() = runTest {
        val db = createTestDatabase()
        val queueRepo = SyncQueueRepository(db)
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)

        val mockEngine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/me" -> respond(
                    content = """{"user":{"id":"u1","name":"Ada","email":"ada@example.com"}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/projects" -> respond(
                    content = """{"projects":[{"id":"p1","name":"List A","color":"#2564CF","position":1.0,"created_at":1000}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/labels" -> respond(
                    content = """{"labels":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/tasks" -> respond(
                    content = """{"tasks":[
                        {"id":"t_parent","title":"Parent Task","priority":4,"project_id":"p1","labels":[],"position":1.0,"created_at":1000},
                        {"id":"s_1","title":"Child Step","parent_id":"t_parent","project_id":"p1","labels":[],"position":2.0,"created_at":1001},
                        {"id":"s_nested","title":"Nested Grandchild","parent_id":"s_1","project_id":"p1","labels":[],"position":3.0,"created_at":1002}
                    ]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/sync" -> respond(
                    content = """{"applied":0,"cursor":10,"duplicates":0,"generation":"g1","hasMore":false,"ops":[
                        {"id":"op1","entity":"task","entityId":"s_1","field":"completed_at","value":5000,"ts":5000,"device":"srv"},
                        {"id":"op2","entity":"task","entityId":"s_1","field":"title","value":"Child Step Renamed","ts":5001,"device":"srv"},
                        {"id":"op3","entity":"task","entityId":"t_parent","field":"priority","value":1,"ts":5002,"device":"srv"}
                    ],"purged":[],"rejected":[],"serverTime":6000}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                else -> respond("{}", HttpStatusCode.NotFound)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val authRepo = AuthRepository(apiClient, InMemoryCredentialStore(), settingsRepo, debugRepo)
        val syncEngine = DeltaSyncEngine(
            apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo
        )
        authRepo.loginWithPat("https://todo.example.com", "ot_pat")

        assertTrue(syncEngine.syncNow(forceFullResync = false))

        // Verify partial delta op updated s_1 in Subtasks WITHOUT creating a phantom root task, and nested s_nested attached to t_parent
        val projectTasks = taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject("p1"))
        assertEquals(1, projectTasks.size)
        val parent = projectTasks.first()
        assertEquals("Parent Task", parent.title)
        assertEquals(1, parent.priority)
        assertEquals(2, parent.subtasks.size)
        val child = parent.subtasks.first { it.id == "s_1" }
        assertTrue(child.isCompleted)
        assertEquals("Child Step Renamed", child.title)

        // Verify SyncQueue coalescing on repeated step renames & reorder
        subtaskRepo.updateSubtaskTitle("s_nested", "Edit 1")
        subtaskRepo.updateSubtaskTitle("s_nested", "Edit 2")
        val titleOps = queueRepo.getAllQueued().filter { it.entity_id == "s_nested" && it.field_name == "title" }
        assertEquals(1, titleOps.size)
        subtaskRepo.reorderSubtasks(listOf("s_nested", "s_1"))

        // Verify completing parent cascades completion to open subtasks
        taskRepo.toggleTaskCompletion("t_parent")
        val afterComplete = taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject("p1")).first()
        assertTrue(afterComplete.subtasks.all { it.isCompleted })

        // Verify deleting parent cascades soft-delete to subtasks
        taskRepo.deleteTask("t_parent")
        assertEquals(0, db.subtasksQueries.selectByTaskId("t_parent").executeAsList().size)
    }

    @Test
    fun syncRepairV3_restoresCorruptedTaskTitlesUrgentPriorityAndProjectIconColor() = runTest {
        val db = createTestDatabase()
        val queueRepo = SyncQueueRepository(db)
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)

        // Seed pre-fix corrupted DB state (cursor=9489, stale "Task" title, priority=4, wrong project icon)
        settingsRepo.saveSyncCursor(9489L, "gen", "1.9", 5000L)
        db.projectsQueries.upsertProject("p_exp", "Expenses", "", "#2564CF", "list", 1.0, false, "active", null, null, 100L, 9000L, null)
        db.tasksQueries.upsertTask(
            "t_hotel", "p_exp", null, "Task", "", 4, false, false, null, null, null, null, null, null, null, null, null, null, 1.0, null, null, 100L, 9000L, null, false, null, null, null, null
        )
        db.tasksQueries.upsertTask(
            "t_1140", "p_exp", null, "1140", "", 4, false, false, null, null, null, null, null, null, null, null, null, null, 2.0, null, null, 100L, 9000L, null, false, null, null, null, null
        )

        val mockEngine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/me" -> respond(
                    content = """{"user":{"id":"u1","name":"Jeremy","email":"j@example.com"}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/projects" -> respond(
                    content = """{"projects":[
                        {"id":"p_exp","name":"Expenses","color":"#ec4899","icon":"coins","position":1.0,"created_at":100},
                        {"id":"p_dot","name":"DPA","color":"#f97316","icon":null,"position":2.0,"created_at":100}
                    ]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/labels" -> respond(
                    content = """{"labels":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/tasks" -> respond(
                    content = """{"tasks":[
                        {"id":"t_hotel","title":"Hotel 1300","priority":4,"project_id":"p_exp","labels":[],"position":1.0,"created_at":100},
                        {"id":"t_1140","title":"1140","priority":1,"project_id":"p_exp","labels":[],"position":2.0,"created_at":100}
                    ]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/sync" -> respond(
                    content = """{"applied":0,"cursor":9489,"duplicates":0,"generation":"gen","hasMore":false,"ops":[],"purged":[],"rejected":[],"serverTime":6000}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                else -> respond("{}", HttpStatusCode.NotFound)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val authRepo = AuthRepository(apiClient, InMemoryCredentialStore(), settingsRepo, debugRepo)
        val syncEngine = DeltaSyncEngine(
            apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo
        )
        authRepo.loginWithPat("https://todo.example.com", "ot_pat")

        assertTrue(syncEngine.syncNow(forceFullResync = false))

        val expProject = projectRepo.getProjectById("p_exp")!!
        assertEquals("#ec4899", expProject.colorHex)
        assertEquals("coins", expProject.iconName)
        assertEquals("dot", projectRepo.getProjectById("p_dot")!!.iconName)

        val expTasks = taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject("p_exp"))
        assertEquals("Hotel 1300", expTasks.first { it.id == "t_hotel" }.title)
        val urgentTask = expTasks.first { it.id == "t_1140" }
        assertEquals(1, urgentTask.priority)
        assertTrue(urgentTask.isImportant)

        val importantList = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.IMPORTANT))
        assertTrue(importantList.any { it.id == "t_1140" })

        // Verify updating project icon enqueues "icon" CRDT op
        projectRepo.updateProject("p_exp", "Expenses", "#EC4899", "wallet")
        assertTrue(queueRepo.getAllQueued().any { it.entity_id == "p_exp" && it.field_name == "icon" })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun signOut_withClearLocalData_wipesCacheResetsSyncAndSyncsNewAccount() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        var authVm: AuthViewModel? = null
        try {
            val db = createTestDatabase()
            val queueRepo = SyncQueueRepository(db)
            val settingsRepo = SettingsRepository(db)
            val debugRepo = DebugLogRepository(db)
            val projectRepo = ProjectRepository(db, queueRepo)
            val taskRepo = TaskRepository(db, queueRepo)
            val subtaskRepo = SubtaskRepository(db, queueRepo)
            val labelRepo = LabelRepository(db, queueRepo)
            val pomodoroRepo = PomodoroRepository(db, queueRepo)
            val cacheRepo = CacheMaintenanceRepository(db, settingsRepo)

            val mockEngine = MockEngine { request ->
                val token = request.headers[HttpHeaders.Authorization].orEmpty()
                val isAccountB = token.contains("pat_b")
                when (request.url.encodedPath) {
                    "/api/v1/me" -> respond(
                        content = if (isAccountB) {
                            """{"user":{"id":"u_b","name":"Bob","email":"bob@example.com"}}"""
                        } else {
                            """{"user":{"id":"u_a","name":"Alice","email":"alice@example.com"}}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    "/api/v1/projects" -> respond(
                        content = if (isAccountB) {
                            """{"projects":[{"id":"p_b","name":"Bob Work","color":"#2564CF","icon":"briefcase","position":1.0,"created_at":200}]}"""
                        } else {
                            """{"projects":[{"id":"p_a","name":"Alice Personal","color":"#EC4899","icon":"list","position":1.0,"created_at":100}]}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    "/api/v1/labels" -> respond(
                        content = """{"labels":[]}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    "/api/v1/tasks" -> respond(
                        content = if (isAccountB) {
                            """{"tasks":[{"id":"t_b","title":"Bob Task","priority":4,"project_id":"p_b","labels":[],"position":1.0,"created_at":200}]}"""
                        } else {
                            """{"tasks":[{"id":"t_a","title":"Alice Task","priority":4,"project_id":"p_a","labels":[],"position":1.0,"created_at":100}]}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    "/api/v1/sync" -> respond(
                        content = if (isAccountB) {
                            """{"applied":0,"cursor":42,"duplicates":0,"generation":"genB","hasMore":false,"ops":[],"purged":[],"rejected":[],"serverTime":6000}"""
                        } else {
                            """{"applied":0,"cursor":500,"duplicates":0,"generation":"genA","hasMore":false,"ops":[],"purged":[],"rejected":[],"serverTime":5000}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    "/api/v1/health" -> respond(
                        content = """{"status":"ok","version":"1.9"}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    else -> respond("{}", HttpStatusCode.NotFound)
                }
            }

            val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
            val authRepo = AuthRepository(apiClient, InMemoryCredentialStore(), settingsRepo, debugRepo)
            val e2eeRepo = E2eeRepository(apiClient, authRepo, debugRepo)
            val syncEngine = DeltaSyncEngine(
                apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo,
                e2eeRepository = e2eeRepo
            )
            authVm = AuthViewModel(authRepo, syncEngine, cacheRepo, e2eeRepo)

            // 1. Account A logs in, syncs, and stores E2EE key
            assertIs<AuthActionResult.Success>(authRepo.loginWithPat("https://todo.example.com", "pat_a"))
            authRepo.saveStoredE2eeKeyB64(OpenTodoE2eeCrypto.encodeKeyBase64(ByteArray(32) { 1 }))
            e2eeRepo.initializeFromStore()
            assertTrue(e2eeRepo.isUnlocked())
            assertTrue(syncEngine.syncNow(forceFullResync = true))
            assertEquals(500L, settingsRepo.getSyncCursor())
            assertNotNull(projectRepo.getProjectById("p_a"))

            // 2. Sign out with clearLocalData = true
            val signOutDone = CompletableDeferred<Unit>()
            authVm.signOut(clearLocalData = true) { signOutDone.complete(Unit) }
            withTimeout(5_000) { signOutDone.await() }

            assertNull(authRepo.session.value)
            assertNull(authRepo.getStoredE2eeKeyB64())
            assertFalse(e2eeRepo.isUnlocked())
            assertEquals(0L, settingsRepo.getSyncCursor())
            assertEquals(ConnectionStatus.DISCONNECTED, syncEngine.syncStatus.value.connectionStatus)
            assertNull(projectRepo.getProjectById("p_a"))
            assertTrue(taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS)).isEmpty())

            // 3. Sign in with Account B and verify clean sync
            val loginResult = authRepo.loginWithPat("https://todo.example.com", "pat_b")
            assertIs<AuthActionResult.Success>(loginResult)
            assertTrue(syncEngine.syncNow(forceFullResync = true))

            assertNull(projectRepo.getProjectById("p_a"))
            assertEquals("Bob Work", projectRepo.getProjectById("p_b")?.name)
            assertEquals(42L, settingsRepo.getSyncCursor())
            val bobTasks = taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject("p_b"))
            assertEquals(listOf("Bob Task"), bobTasks.map { it.title })
        } finally {
            withContext(NonCancellable) { authVm?.clearAndJoin() }
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun signOut_keepLocalData_andAccountOverwrite_resetCursorAndE2eeKey() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        var authVm: AuthViewModel? = null
        try {
            val db = createTestDatabase()
            val queueRepo = SyncQueueRepository(db)
            val settingsRepo = SettingsRepository(db)
            val debugRepo = DebugLogRepository(db)
            val projectRepo = ProjectRepository(db, queueRepo)
            val taskRepo = TaskRepository(db, queueRepo)
            val subtaskRepo = SubtaskRepository(db, queueRepo)
            val labelRepo = LabelRepository(db, queueRepo)
            val pomodoroRepo = PomodoroRepository(db, queueRepo)
            val cacheRepo = CacheMaintenanceRepository(db, settingsRepo)

            val mockEngine = MockEngine { request ->
                val token = request.headers[HttpHeaders.Authorization].orEmpty()
                val isAccountB = token.contains("pat_b")
                when (request.url.encodedPath) {
                    "/api/v1/me" -> respond(
                        content = if (isAccountB) {
                            """{"user":{"id":"u_b","name":"Bob","email":"bob@example.com"}}"""
                        } else {
                            """{"user":{"id":"u_a","name":"Alice","email":"alice@example.com"}}"""
                        },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    "/api/v1/projects" -> respond(
                        content = """{"projects":[{"id":"p_a","name":"Alice Local","color":"#EC4899","icon":"list","position":1.0,"created_at":100}]}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    "/api/v1/labels" -> respond(content = """{"labels":[]}""", status = HttpStatusCode.OK, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                    "/api/v1/tasks" -> respond(content = """{"tasks":[]}""", status = HttpStatusCode.OK, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                    "/api/v1/sync" -> respond(
                        content = """{"applied":0,"cursor":750,"duplicates":0,"generation":"genA","hasMore":false,"ops":[],"purged":[],"rejected":[],"serverTime":5000}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    else -> respond("{}", HttpStatusCode.NotFound)
                }
            }

            val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
            val authRepo = AuthRepository(apiClient, InMemoryCredentialStore(), settingsRepo, debugRepo)
            val e2eeRepo = E2eeRepository(apiClient, authRepo, debugRepo)
            val syncEngine = DeltaSyncEngine(
                apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo,
                e2eeRepository = e2eeRepo
            )
            authVm = AuthViewModel(authRepo, syncEngine, cacheRepo, e2eeRepo)

            // Edge case A: Sign out with clearLocalData = false preserves local data offline while clearing credentials/cursor/E2EE
            assertIs<AuthActionResult.Success>(authRepo.loginWithPat("https://todo.example.com", "pat_a"))
            authRepo.saveStoredE2eeKeyB64(OpenTodoE2eeCrypto.encodeKeyBase64(ByteArray(32) { 1 }))
            e2eeRepo.initializeFromStore()
            assertTrue(syncEngine.syncNow(forceFullResync = true))
            assertEquals(750L, settingsRepo.getSyncCursor())

            val done = CompletableDeferred<Unit>()
            authVm.signOut(clearLocalData = false) { done.complete(Unit) }
            withTimeout(5_000) { done.await() }

            assertNull(authRepo.session.value)
            assertFalse(e2eeRepo.isUnlocked())
            assertEquals(0L, settingsRepo.getSyncCursor())
            assertNotNull(projectRepo.getProjectById("p_a"))

            // Edge case B: Overwriting active Account A session directly with Account B clears Account A E2EE key & cursor
            assertIs<AuthActionResult.Success>(authRepo.loginWithPat("https://todo.example.com", "pat_a"))
            authRepo.saveStoredE2eeKeyB64(OpenTodoE2eeCrypto.encodeKeyBase64(ByteArray(32) { 1 }))
            settingsRepo.saveSyncCursor(900L, "genA", "1.9", 5000L)

            val switchResult = authRepo.loginWithPat("https://todo.example.com", "pat_b")
            assertIs<AuthActionResult.Success>(switchResult)
            assertTrue(switchResult.switchedAccount)
            assertNull(authRepo.getStoredE2eeKeyB64())
            assertEquals(0L, settingsRepo.getSyncCursor())
        } finally {
            withContext(NonCancellable) { authVm?.clearAndJoin() }
            Dispatchers.resetMain()
        }
    }

    @Test
    fun purged_objectRefs_andSnapshotReconciliation_deleteStaleItemsWithoutTouchingPendingLocal() = runTest {
        val db = createTestDatabase()
        val queueRepo = SyncQueueRepository(db)
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)

        // Seed stale items that should be purged + one clean project on server + one local unsynced Inbox task
        db.projectsQueries.upsertProject("p_stale", "OldList", "", "#2564CF", "list", 1.0, false, "active", null, null, 100L, 100L, null)
        db.projectsQueries.upsertProject("p_purged", "PurgedList", "", "#2564CF", "list", 2.0, false, "active", null, null, 100L, 100L, null)
        db.tasksQueries.upsertTask(
            "t_purged", null, null, "Purged Task", "", 4, false, false, null, null, null, null, null, null, null, null, null, null, 1.0, null, null, 100L, 100L, null, false, null, null, null, null
        )
        db.tasksQueries.upsertTask(
            "t_stale", null, null, "Stale Task", "", 4, false, false, null, null, null, null, null, null, null, null, null, null, 2.0, null, null, 100L, 100L, null, false, null, null, null, null
        )
        val pendingLocal = assertIs<ValidationResult.Valid<TaskItem>>(taskRepo.createTask("Pending Offline Task")).value

        var syncStep = 0
        var includeDeletedSeen = false
        val mockEngine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/me" -> respond(
                    content = """{"user":{"id":"u1","name":"Test","email":"t@example.com"}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/projects" -> respond(
                    content = """{"projects":[{"id":"p_server","name":"ONE","color":"#eab308","icon":"dot","position":1.0,"created_at":100}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/labels" -> respond(
                    content = """{"labels":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/tasks" -> {
                    includeDeletedSeen = request.url.parameters["include_deleted"] == "true"
                    respond(
                        content = """{"tasks":[{"id":"t_inbox_server","title":"Inbox Server Task","priority":4,"project_id":null,"labels":[],"position":1.0,"created_at":100}]}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                "/api/v1/sync" -> {
                    syncStep++
                    val payload = if (syncStep == 1) {
                        """{"applied":1,"cursor":70,"duplicates":0,"generation":"g1","hasMore":false,"backfillSeq":9,"ops":[],"purged":[{"entity":"task","entityId":"t_purged"},{"entity":"project","entityId":"p_purged"}],"rejected":[{"id":"other","reason":"invalid"}],"serverTime":2000}"""
                    } else {
                        """{"applied":0,"cursor":75,"duplicates":0,"generation":"g1","hasMore":false,"ops":[],"purged":[],"rejected":[],"serverTime":2100}"""
                    }
                    respond(content = payload, status = HttpStatusCode.OK, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                }
                else -> respond("{}", HttpStatusCode.NotFound)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val authRepo = AuthRepository(apiClient, InMemoryCredentialStore(), settingsRepo, debugRepo)
        val syncEngine = DeltaSyncEngine(
            apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo
        )
        assertIs<AuthActionResult.Success>(authRepo.loginWithPat("https://todo.example.com", "ot_pat"))
        settingsRepo.saveSyncCursor(50L, "g1", "1.9", 1000L)
        settingsRepo.markSyncRepairV3Done()

        assertTrue(syncEngine.syncNow(forceFullResync = false, reconcileSnapshot = true))
        assertTrue(includeDeletedSeen)
        assertEquals(2, syncStep) // looped for backfillSeq ack!
        assertEquals(75L, settingsRepo.getSyncCursor())

        // Purged and stale non-dirty entities must be gone; server & pending local Inbox tasks remain
        assertNull(projectRepo.getProjectById("p_stale"))
        assertNull(projectRepo.getProjectById("p_purged"))
        assertNotNull(projectRepo.getProjectById("p_server"))
        val inboxTitles = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS)).map { it.title }.toSet()
        assertEquals(setOf("Inbox Server Task", pendingLocal.title), inboxTitles)
    }

    @Test
    fun partialDeltaOp_missingTitle_triggersSnapshotHydration_andAppliesDespiteAheadLocalClock() = runTest {
        val db = createTestDatabase()
        val queueRepo = SyncQueueRepository(db)
        val settingsRepo = SettingsRepository(db)
        val debugRepo = DebugLogRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)

        // Existing clean task with local updated_at far ahead of server clock
        db.tasksQueries.upsertTask(
            "t_clock", null, null, "Old Title", "", 4, false, false, null, null, null, null, null, null, null, null, null, null, 1.0, null, null, 100L, 9_999_999_999_999L, null, false, null, null, null, null
        )

        var tasksCalls = 0
        val mockEngine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/me" -> respond(
                    content = """{"user":{"id":"u1","name":"Test","email":"t@example.com"}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/projects" -> respond(
                    content = """{"projects":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/labels" -> respond(
                    content = """{"labels":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/tasks" -> {
                    tasksCalls++
                    respond(
                        content = """{"tasks":[
                            {"id":"t_clock","title":"Updated By Server Earlier Clock","priority":4,"project_id":null,"labels":[],"position":1.0,"created_at":500},
                            {"id":"t_partial","title":"Recovered Inbox Task","priority":4,"project_id":null,"labels":[],"position":2.0,"created_at":600}
                        ]}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                "/api/v1/sync" -> respond(
                    content = """{"applied":0,"cursor":88,"duplicates":0,"generation":"g1","hasMore":false,"ops":[
                        {"id":"op1","entity":"task","entityId":"t_partial","field":"position","value":2.0,"ts":1000,"device":"web"},
                        {"id":"op2","entity":"task","entityId":"t_clock","field":"title","value":"Updated By Server Earlier Clock","ts":1000,"device":"web"}
                    ],"purged":[],"rejected":[],"serverTime":2000}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                else -> respond("{}", HttpStatusCode.NotFound)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val authRepo = AuthRepository(apiClient, InMemoryCredentialStore(), settingsRepo, debugRepo)
        val syncEngine = DeltaSyncEngine(
            apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo
        )
        assertIs<AuthActionResult.Success>(authRepo.loginWithPat("https://todo.example.com", "ot_pat"))
        settingsRepo.saveSyncCursor(80L, "g1", "1.9", 1000L)
        settingsRepo.markSyncRepairV3Done()

        assertTrue(syncEngine.syncNow(forceFullResync = false))
        assertEquals(1, tasksCalls) // partial delta op without title automatically triggered snapshot hydration
        val inbox = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS))
        assertEquals("Recovered Inbox Task", inbox.first { it.id == "t_partial" }.title)
        assertEquals("Updated By Server Earlier Clock", inbox.first { it.id == "t_clock" }.title)
    }
}
