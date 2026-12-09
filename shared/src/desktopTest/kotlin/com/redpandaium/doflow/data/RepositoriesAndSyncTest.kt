package com.redpandaium.doflow.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.repository.AuthActionResult
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CacheMaintenanceRepository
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
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.ConnectionStatus
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.validation.ValidationResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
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
        assertTrue(queued.all { it.retry_count >= 1 })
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
}
