package com.redpandaium.doflow.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.repository.AuthRepository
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
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.CustomFieldType
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.validation.ValidationErrorCode
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.util.DateHelpers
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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemoryCredStore(
    initial: StoredCredentialsPayload? = null
) : SecureCredentialStore {
    private var payload: StoredCredentialsPayload? = initial
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }
    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload
    override suspend fun clearCredentials() {
        payload = null
    }
}

class SublistCustomFieldsAndBulkTest {

    @Test
    fun sublists_createNestingAndRejectCircularParentCycles() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)

        val parentRes = projectRepo.createProject("Work", "#2564CF", "briefcase", parentId = null)
        assertIs<ValidationResult.Valid<*>>(parentRes)
        val parent = (parentRes as ValidationResult.Valid).value

        val childRes = projectRepo.createProject("Engineering", "#107C10", "code", parentId = parent.id)
        assertIs<ValidationResult.Valid<*>>(childRes)
        val child = (childRes as ValidationResult.Valid).value
        assertEquals(parent.id, projectRepo.getProjectById(child.id)?.parentId)

        // Direct self-parent cycle must fail
        val selfCycle = projectRepo.updateProject(child.id, "Engineering", "#107C10", "code", parentId = child.id)
        assertIs<ValidationResult.Invalid>(selfCycle)
        assertEquals(ValidationErrorCode.INVALID_PARENT_PROJECT, selfCycle.errors.first().code)

        // Ancestor -> descendant cycle must fail
        val ancestorCycle = projectRepo.updateProject(parent.id, "Work", "#2564CF", "briefcase", parentId = child.id)
        assertIs<ValidationResult.Invalid>(ancestorCycle)
        assertEquals(ValidationErrorCode.INVALID_PARENT_PROJECT, ancestorCycle.errors.first().code)
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun customFieldsAndProjectMembers_syncDecryptAndPersistLocally() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)

        val dek = ByteArray(32) { (it + 11).toByte() }
        val dekB64 = OpenTodoE2eeCrypto.encodeKeyBase64(dek)
        val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val encFieldVal = OpenTodoE2eeCrypto.sealV1(dek, "task", "t1", "fields.cf1", "Q4 Launch")

        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
        val mockEngine = MockEngine { req ->
            val path = req.url.encodedPath
            when {
                path == "/api/v1/health" -> respond("""{"status":"ok","version":"1.9.0"}""", HttpStatusCode.OK, jsonHeaders)
                path == "/api/v1/encryption/keys" -> respond(
                    """{"keys":{"version":1,"kdf":1,"iterations":600000,"salt":"${b64.encode(ByteArray(16))}","wrappedByPassphrase":"$dekB64","wrappedByRecovery":"$dekB64"}}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/projects" -> respond(
                    """{"projects":[{"id":"p1","name":"Product","color":"#2564CF","icon":"briefcase","position":1.0,"created_at":100}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/labels" -> respond("""{"labels":[]}""", HttpStatusCode.OK, jsonHeaders)
                path == "/api/v1/sections" -> respond("""{"sections":[]}""", HttpStatusCode.OK, jsonHeaders)
                path == "/api/v1/views" -> respond("""{"views":[]}""", HttpStatusCode.OK, jsonHeaders)
                path == "/api/v1/fields" -> respond(
                    """{"fields":[{"id":"cf1","project_id":"p1","name":"Milestone","type":"text","options":"","position":1.0,"created_at":100}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/tasks" -> respond(
                    """{"tasks":[{"id":"t1","project_id":"p1","title":"Ship build","priority":1,"position":1.0,"created_at":100}]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/sync" -> respond(
                    """{"cursor":7,"hasMore":false,"ops":[
                        {"id":"op7","entity":"task","entityId":"t1","field":"fields.cf1","value":"$encFieldVal","ts":7,"device":"srv"}
                    ],"rejected":[]}""",
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                path == "/api/v1/projects/p1/members" -> respond(
                    """{"projectId":"p1","members":[
                        {"userId":"u1","name":"Alice","email":"u1@example.com","role":"owner"},
                        {"userId":"u2","name":"Bob","email":"u2@example.com","role":"member"}
                    ]}""",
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
            credentialStore = InMemoryCredStore(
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
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomoRepo = PomodoroRepository(db, queueRepo)
        val sectionRepo = SectionRepository(db, queueRepo)
        val viewRepo = SavedViewRepository(db, queueRepo)
        val customFieldRepo = CustomFieldRepository(db, queueRepo)
        val memberRepo = ProjectMemberRepository(db, apiClient, authRepo)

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
            e2eeRepository = e2eeRepo,
            customFieldRepository = customFieldRepo
        )

        assertTrue(syncEngine.syncNow(forceFullResync = false))

        val fields = customFieldRepo.observeFieldsForProject("p1").first()
        assertEquals(listOf("Milestone"), fields.map { it.name })
        val taskValues = customFieldRepo.observeValuesForTask("t1").first()
        assertEquals("Q4 Launch", taskValues["cf1"])

        // Create local custom field & update value
        val createdField = customFieldRepo.createField("p1", "Reviewed", CustomFieldType.CHECKBOX)
        assertNotNull(createdField)
        customFieldRepo.setTaskFieldValue("t1", createdField, "true")
        assertEquals("true", customFieldRepo.observeValuesForTask("t1").first()[createdField.id])

        // Members & Assignee
        memberRepo.refreshMembers("p1")
        val members = memberRepo.observeMembersForProject("p1").first()
        assertEquals(listOf("Alice", "Bob"), members.map { it.name })
        taskRepo.setTaskAssignee("t1", "u2")
        assertEquals("u2", taskRepo.getTaskByIdIncludeDeleted("t1")?.assigneeId)
    }

    @Test
    fun recurringNextDueBulkOperationsAndReminderSnooze_workProperly() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)
        val taskRepo = TaskRepository(db, queueRepo)

        val proj = (projectRepo.createProject("Chores", "#2564CF", "home") as ValidationResult.Valid).value
        val recTask = (taskRepo.createTask(
            title = "Water plants",
            dueDate = "2026-12-10",
            recurrence = "every day"
        ) as ValidationResult.Valid).value

        val (completedNow, nextDue) = taskRepo.toggleTaskCompletionWithNextDue(recTask.id)
        assertTrue(completedNow)
        assertEquals("2026-12-11", nextDue)
        val spawnedNext = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS))
            .firstOrNull { !it.isCompleted && it.title == "Water plants" }
        assertNotNull(spawnedNext)
        assertEquals("2026-12-11", spawnedNext.dueDate)

        val tA = (taskRepo.createTask(title = "Task A", dueDate = "2026-01-01") as ValidationResult.Valid).value
        val tB = (taskRepo.createTask(title = "Task B", dueDate = "2099-01-01") as ValidationResult.Valid).value

        assertTrue(DateHelpers.isOverdue(tA.dueDate, false))
        assertFalse(DateHelpers.isOverdue(tB.dueDate, false))

        taskRepo.bulkSetPriority(listOf(tA.id, tB.id), 1)
        assertEquals(1, taskRepo.getTaskByIdIncludeDeleted(tA.id)?.priority)
        assertEquals(1, taskRepo.getTaskByIdIncludeDeleted(tB.id)?.priority)

        taskRepo.bulkMoveTasksToProject(listOf(tA.id, tB.id), proj.id)
        assertEquals(proj.id, taskRepo.getTaskByIdIncludeDeleted(tA.id)?.projectId)

        val snoozedAt = 1_900_000_000_000L
        taskRepo.snoozeTaskReminder(tA.id, snoozedAt)
        assertEquals(snoozedAt, taskRepo.getTaskByIdIncludeDeleted(tA.id)?.reminderAt)

        taskRepo.bulkCompleteTasks(listOf(tA.id))
        assertNotNull(taskRepo.getTaskByIdIncludeDeleted(tA.id)?.completedAt)

        taskRepo.bulkDeleteTasks(listOf(tB.id))
        assertNull(db.tasksQueries.selectById(tB.id).executeAsOneOrNull())
    }

    @Test
    fun pendingLocalProjectReorder_isProtectedFromClockSkewedRemoteOverwrite() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)
        val queueRepo = SyncQueueRepository(db)
        val projectRepo = ProjectRepository(db, queueRepo)

        val p1 = (projectRepo.createProject("First", "#2564CF", "dot") as ValidationResult.Valid).value
        val p2 = (projectRepo.createProject("Second", "#107C10", "dot") as ValidationResult.Valid).value
        val p3 = (projectRepo.createProject("Third", "#C50F1F", "dot") as ValidationResult.Valid).value

        // Clear initial create ops so only reorder ops remain to inspect
        queueRepo.clearAll()

        // Reorder so Third -> First -> Second
        projectRepo.reorderProjects(listOf(p3.id, p1.id, p2.id))
        val queuedAfterReorder = queueRepo.getAllQueued()
        assertEquals(3, queuedAfterReorder.size)

        // Repeating the same order skips redundant writes & sync ops
        queueRepo.clearAll()
        projectRepo.reorderProjects(listOf(p3.id, p1.id, p2.id))
        assertEquals(0, queueRepo.getAllQueued().size)

        // Swap p3 and p1 -> only 2 rows actually changed position
        projectRepo.reorderProjects(listOf(p1.id, p3.id, p2.id))
        assertEquals(2, queueRepo.getAllQueued().size)

        // Incoming remote project with future clock-skewed timestamp must NOT revert pending reorder under LAST_WRITE_WINS
        val skewedRemote = ProjectItem(
            id = p1.id,
            name = "First Remote",
            position = 99999.0,
            createdAt = 1L,
            updatedAt = Long.MAX_VALUE / 2
        )
        projectRepo.applyRemoteProject(skewedRemote, ConflictResolutionPolicy.LAST_WRITE_WINS, authoritativeSnapshot = true)
        assertEquals(1000.0, projectRepo.getProjectById(p1.id)?.position)
    }
}
