package com.redpandaium.doflow.simulation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.repository.AttachmentRepository
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CacheMaintenanceRepository
import com.redpandaium.doflow.data.repository.CommentRepository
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
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.StoredCredentialsPayload
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.calendar.CalendarAgendaBuilder
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import com.redpandaium.doflow.ui.viewmodel.CalendarViewModel
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.util.currentEpochMillis
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class SimInMemoryCredentialStore : SecureCredentialStore {
    private var payload: StoredCredentialsPayload? = null
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }
    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload
    override suspend fun clearCredentials() {
        payload = null
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarWidgetsNotificationsAndUrlSimulationTest {

    private fun createDb(): DoFlowDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        return DoFlowDatabaseFactory.createDatabase(driver)
    }

    @Test
    fun simulation_autoHttpsNormalization_reminderLifecycle_andUnlimitedCalendarWidgetFlow() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        var authVm: AuthViewModel? = null
        var calendarVm: CalendarViewModel? = null
        var shellVm: MainShellViewModel? = null
        val requestedUrls = CopyOnWriteArrayList<String>()
        try {
            val db = createDb()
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
            val credStore = SimInMemoryCredentialStore()

            val mockEngine = MockEngine { request ->
                requestedUrls += request.url.toString()
                when (request.url.encodedPath) {
                    "/api/v1/health" -> respond(
                        content = """{"status":"ok","version":"1.2.3"}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    "/api/v1/auth/login" -> respond(
                        content = """{"token":"jwt_sim_url","user":{"id":"u_sim","name":"Sim User","email":"sim@redpandaium.com"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    else -> respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }

            val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
            val authRepo = AuthRepository(apiClient, credStore, settingsRepo, debugRepo)
            val e2eeRepo = E2eeRepository(apiClient, authRepo, debugRepo)
            val commentRepo = CommentRepository(db, apiClient, authRepo, e2eeRepo, queueRepo)
            val attachmentRepo = AttachmentRepository(db, apiClient, authRepo, e2eeRepo, queueRepo, debugRepo)
            val syncEngine = DeltaSyncEngine(
                apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo,
                sectionRepository = sectionRepo,
                savedViewRepository = viewRepo,
                e2eeRepository = e2eeRepo,
                customFieldRepository = fieldRepo,
                commentRepository = commentRepo,
                attachmentRepository = attachmentRepo
            )

            // 1. Server URL auto-prepends https:// on Test Connection & Sign In while preserving explicit http://
            authVm = AuthViewModel(authRepo, syncEngine, cacheRepo, e2eeRepo)
            authVm.setAuthMode(AuthMode.CREDENTIALS)
            authVm.updateServerUrl("  todo.redpandaium.com/api/v1/  ")
            authVm.testConnection()
            withTimeout(10_000L) { authVm.uiState.first { !it.isLoading && it.healthResult != null } }
            assertEquals("https://todo.redpandaium.com", authVm.uiState.value.serverUrl)
            assertTrue(requestedUrls.any { it == "https://todo.redpandaium.com/api/v1/health" })

            authVm.updateServerUrl("my-todo.example.org")
            authVm.updateEmail("sim@redpandaium.com")
            authVm.updatePassword("ValidPassword123!")
            val signedIn = CompletableDeferred<Unit>()
            authVm.signIn { signedIn.complete(Unit) }
            withTimeout(10_000L) { signedIn.await() }
            assertEquals("https://my-todo.example.org", authVm.uiState.value.serverUrl)
            assertTrue(requestedUrls.any { it == "https://my-todo.example.org/api/v1/auth/login" })

            // Explicit http:// stays http://
            authVm.updateServerUrl("http://192.168.1.40:8080/")
            authVm.testConnection()
            withTimeout(10_000L) {
                authVm.uiState.first { !it.isLoading && it.serverUrl == "http://192.168.1.40:8080" && it.healthResult != null }
            }
            assertEquals("http://192.168.1.40:8080", authVm.uiState.value.serverUrl)
            assertTrue(requestedUrls.any { it == "http://192.168.1.40:8080/api/v1/health" })

            // 2. Reminder lifecycle: create -> pending list -> snooze -> complete removes from pending
            val now = currentEpochMillis()
            val reminderAt = now + 120_000L
            val project = (projectRepo.createProject("Work", "#2564CF", "briefcase") as ValidationResult.Valid).value
            val remindedTask = (taskRepo.createTask(
                title = "Send weekly update",
                projectId = project.id,
                dueDate = LocalDate(2026, 12, 20).toString(),
                dueTime = "10:00",
                reminderAt = reminderAt
            ) as ValidationResult.Valid).value

            val pendingInitial = taskRepo.getTasksWithPendingReminders()
            assertEquals(1, pendingInitial.size)
            assertEquals(remindedTask.id, pendingInitial.first().id)
            assertEquals(reminderAt, pendingInitial.first().reminderAt)

            val snoozedAt = now + 900_000L
            taskRepo.snoozeTaskReminder(remindedTask.id, snoozedAt)
            val pendingSnoozed = taskRepo.getTasksWithPendingReminders()
            assertEquals(1, pendingSnoozed.size)
            assertEquals(snoozedAt, pendingSnoozed.first().reminderAt)
            assertNotNull(pendingSnoozed.first().reminderId)

            taskRepo.toggleTaskCompletionWithNextDue(remindedTask.id, "u_sim")
            assertTrue(taskRepo.getTasksWithPendingReminders().isEmpty())

            // 3. Unlimited scheduled timeline (skip empty dates, no 15-day cap) + project metadata snapshot
            val baseDate = LocalDate(2026, 12, 20)
            val dayPlus25 = baseDate.plus(25, DateTimeUnit.DAY)
            val dayPlus450 = baseDate.plus(450, DateTimeUnit.DAY)
            taskRepo.createTask(title = "Near future", projectId = project.id, dueDate = dayPlus25.toString())
            taskRepo.createTask(title = "Far future", projectId = project.id, dueDate = dayPlus450.toString())

            val scheduledSnapshot = taskRepo.getScheduledTasksSnapshot()
            assertEquals(3, scheduledSnapshot.size)
            assertTrue(scheduledSnapshot.all { it.projectName == "Work" && it.projectColorHex == "#2564CF" })

            val openTasks = scheduledSnapshot.filter { !it.isCompleted }
            val sampleEvent = CalendarEventItem(
                id = "ev_future",
                uid = "uid-future",
                subscriptionId = "sub1",
                summary = "Annual Check",
                startDate = dayPlus25.toString(),
                startTime = "09:00",
                allDay = false
            )
            val agendaDays = CalendarAgendaBuilder.buildTimelineDays(openTasks, listOf(sampleEvent))
            assertEquals(listOf(dayPlus25, dayPlus450), agendaDays.map { it.date })
            // Selecting an empty date immediately jumps to the next active day
            assertEquals(dayPlus25, CalendarAgendaBuilder.resolveTargetDayForSelection(baseDate, agendaDays))
            assertEquals(dayPlus450, CalendarAgendaBuilder.resolveTargetDayForSelection(dayPlus25.plus(1, DateTimeUnit.DAY), agendaDays))

            // 4. Calendar widget click routing opens Calendar tab on the tapped date
            calendarVm = CalendarViewModel(taskRepo, syncEngine, settingsRepo)
            shellVm = MainShellViewModel(projectRepo, taskRepo, authRepo, settingsRepo, syncEngine, sectionRepo, viewRepo, e2eeRepo)
            calendarVm.selectDate(dayPlus450)
            shellVm.setShowCalendar(true)
            assertEquals(dayPlus450, calendarVm.selectedDate.value)
            assertTrue(shellVm.showCalendar.value)
        } finally {
            withContext(NonCancellable) {
                shellVm?.clearAndJoin()
                calendarVm?.clearAndJoin()
                authVm?.clearAndJoin()
            }
            Dispatchers.resetMain()
        }
    }
}
