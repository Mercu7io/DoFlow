package com.redpandaium.doflow.simulation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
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
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.model.DeviceCalendarInfo
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.recurrence.RecurrenceEngine
import com.redpandaium.doflow.platform.SoundEffects
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import com.redpandaium.doflow.ui.viewmodel.CalendarViewModel
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.ui.viewmodel.PomodoroViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskListViewModel
import com.redpandaium.doflow.util.DateHelpers
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class PlatformSimCredentialStore : SecureCredentialStore {
    var payload: StoredCredentialsPayload? = null
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }
    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload
    override suspend fun clearCredentials() {
        payload = null
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlatformWorkflowSimulationTest {

    private fun createDb(): DoFlowDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        return DoFlowDatabaseFactory.createDatabase(driver)
    }

    @Test
    fun androidSimulation_attachmentsEnvelopeAndPreview_undoDelete_authPrefill_calendar_andWidgetRouting() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        var shellVm: MainShellViewModel? = null
        var listVm: TaskListViewModel? = null
        var authVm: AuthViewModel? = null
        var calendarVm: CalendarViewModel? = null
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
            val credStore = PlatformSimCredentialStore()

            val uploadedBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
            var uploadCount = 0

            val mockEngine = MockEngine { request ->
                val path = request.url.encodedPath
                when {
                    path == "/api/v1/auth/login" -> respond(
                        content = """{"token":"jwt_android_test","user":{"id":"u_and","name":"Android User","email":"android@redpandaium.com"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path == "/api/v1/me" -> respond(
                        content = """{"user":{"id":"u_and","name":"Android User","email":"android@redpandaium.com"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path.endsWith("/attachments") && request.method == HttpMethod.Post -> {
                        uploadCount += 1
                        if (uploadCount == 1) {
                            // Envelope JSON with null fields that previously broke strict serializer
                            respond(
                                content = """{"attachment":{"id":"att_env_1","name":"receipt.png","kind":"file","mime":null,"url":null,"size":6,"sha256":null,"created_at":1700000000}}""",
                                status = HttpStatusCode.Created,
                                headers = headersOf(HttpHeaders.ContentType, "application/json")
                            )
                        } else {
                            // Minimal 201 Created empty response triggering refresh fallback
                            respond(
                                content = "{}",
                                status = HttpStatusCode.Created,
                                headers = headersOf(HttpHeaders.ContentType, "application/json")
                            )
                        }
                    }
                    path.endsWith("/attachments") && request.method == HttpMethod.Get -> respond(
                        content = """{"attachments":[
                            {"id":"att_env_1","name":"receipt.png","kind":"file","mime":"image/png","url":"/api/v1/attachments/att_env_1/content","size":6,"created_at":1700000000},
                            {"id":"att_env_2","name":"notes.txt","kind":"file","mime":"text/plain","url":null,"size":12,"created_at":1700000010}
                        ]}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    path == "/api/v1/attachments/att_env_1/content" -> respond(
                        content = uploadedBytes,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "image/png")
                    )
                    path == "/api/v1/calendar-feeds/events" -> respond(
                        content = """{"events":[{"id":"srv_ev_1","uid":"srv-1","subscriptionId":"sub1","summary":"OpenTodo Sprint","start":{"date":"2026-12-15","time":"10:00"}}]}""",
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

            // 1. Auth login + AuthViewModel pre-fill simulation
            assertIs<AuthActionResult.Success>(
                authRepo.loginWithCredentials("https://todo.redpandaium.com", "android@redpandaium.com", "StrongPass!")
            )
            authVm = AuthViewModel(authRepo, syncEngine, cacheRepo, e2eeRepo)
            authVm.syncFromCurrentSession()
            withTimeout(10_000L) {
                authVm.uiState.first { it.serverUrl == "https://todo.redpandaium.com" && it.emailOrUsername == "android@redpandaium.com" }
            }
            assertEquals(AuthMode.CREDENTIALS, authVm.uiState.value.authMode)

            // 2. Attachment upload (envelope + empty 201 fallback) + authenticated download for preview
            val task = (taskRepo.createTask(title = "Android Bug Check", dueDate = "2026-12-15", dueTime = "14:30") as com.redpandaium.doflow.domain.validation.ValidationResult.Valid).value
            val step = (subtaskRepo.addSubtask(task.id, "Verify attachment preview") as com.redpandaium.doflow.domain.validation.ValidationResult.Valid).value

            val att1 = attachmentRepo.uploadFileAttachment(task.id, "receipt.png", "image/png", uploadedBytes)
            assertNotNull(att1)
            assertEquals("att_env_1", att1.id)
            assertEquals("https://todo.redpandaium.com/api/v1/attachments/att_env_1/content", att1.url)

            val att2 = attachmentRepo.uploadFileAttachment(task.id, "notes.txt", "text/plain", "hello world!".encodeToByteArray())
            assertNotNull(att2)
            assertEquals("att_env_2", att2.id)
            assertEquals("https://todo.redpandaium.com/api/v1/attachments/att_env_2/content", att2.url)

            val localAttachments = attachmentRepo.observeAttachmentsForTask(task.id).first()
            assertEquals(2, localAttachments.size)
            val downloaded = attachmentRepo.downloadAttachmentBytes("att_env_1")
            assertNotNull(downloaded)
            assertContentEquals(uploadedBytes, downloaded)

            // 3. Swipe Delete -> 3s Undo -> TaskRepository.restoreTask (task + cascade-deleted step restored & SyncQueue cleaned)
            listVm = TaskListViewModel(taskRepo, settingsRepo, authRepo, SoundEffects(), sectionRepo, labelRepo)
            val undoDeferred = CompletableDeferred<Pair<String, String>>()
            val undoCollector = launch(start = CoroutineStart.UNDISPATCHED) {
                listVm.taskDeletedUndoEvent.first().let { undoDeferred.complete(it) }
            }
            listVm.deleteTaskWithUndo(task.id)
            val (deletedId, deletedTitle) = withTimeout(10_000L) { undoDeferred.await() }
            undoCollector.cancel()
            assertEquals(task.id, deletedId)
            assertEquals("Android Bug Check", deletedTitle)
            withTimeout(10_000L) {
                taskRepo.observeTaskById(task.id).first { it == null }
            }

            listVm.restoreTask(task.id)
            val restored = withTimeout(10_000L) {
                taskRepo.observeTaskById(task.id).first { it != null && it.subtasks.size == 1 }
            }!!
            assertEquals("Android Bug Check", restored.title)
            assertEquals(1, restored.subtasks.size)
            assertEquals(step.id, restored.subtasks.first().id)

            // Edge case: restoring a task whose deletion op was already pushed enqueues deleted_at = null
            taskRepo.deleteTask(task.id)
            queueRepo.clearAll()
            taskRepo.restoreTask(task.id)
            assertTrue(queueRepo.getPendingMutations().any { it.entity_id == task.id && it.field_name == "deleted_at" && it.payload_json == "null" })

            // 4. CalendarViewModel + Android Google Calendar preferences (including disabling all calendars -> emptySet persistence)
            calendarVm = CalendarViewModel(taskRepo, syncEngine, settingsRepo)
            calendarVm.refreshRemoteEvents()
            withTimeout(10_000L) { calendarVm.remoteEvents.first { it.isNotEmpty() } }
            assertEquals("OpenTodo Sprint", calendarVm.remoteEvents.value.first().summary)

            val mockGoogleCalendars = listOf(
                DeviceCalendarInfo("g1", "Personal", "me@gmail.com", 0xFF4285F4.toInt(), true),
                DeviceCalendarInfo("g2", "Work", "work@redpandaium.com", 0xFF0F9D58.toInt(), false)
            )
            calendarVm.updateDeviceCalendarData(mockGoogleCalendars, emptyList())
            calendarVm.toggleDeviceCalendarEnabled("g2")
            withTimeout(10_000L) {
                settingsRepo.observeSettings().first { it.enabledDeviceCalendarIds == setOf("g1") }
                calendarVm.settings.first { it.enabledDeviceCalendarIds == setOf("g1") }
            }
            calendarVm.toggleDeviceCalendarEnabled("g1")
            withTimeout(10_000L) {
                settingsRepo.observeSettings().first { it.enabledDeviceCalendarIds == emptySet<String>() }
                calendarVm.settings.first { it.enabledDeviceCalendarIds == emptySet<String>() }
            }

            // 5. Widget click on blank area vs quick-add '+' routing
            shellVm = MainShellViewModel(projectRepo, taskRepo, authRepo, settingsRepo, syncEngine, sectionRepo, viewRepo, e2eeRepo)
            val proj = (projectRepo.createProject("Shopping", "#10B981", "cart") as com.redpandaium.doflow.domain.validation.ValidationResult.Valid).value
            val beforeNonce = shellVm.focusQuickAddNonce.value
            shellVm.openListFromWidget(proj.id)
            assertEquals(TaskListSelection.CustomProject(proj.id), shellVm.selection.value)
            assertNull(shellVm.selectedTaskId.value)
            assertFalse(shellVm.showCalendar.value)
            assertFalse(shellVm.showSettings.value)
            assertEquals(beforeNonce, shellVm.focusQuickAddNonce.value)

            shellVm.openQuickAddForList(proj.id)
            assertEquals(beforeNonce + 1, shellVm.focusQuickAddNonce.value)
        } finally {
            withContext(NonCancellable) {
                shellVm?.clearAndJoin()
                listVm?.clearAndJoin()
                authVm?.clearAndJoin()
                calendarVm?.clearAndJoin()
            }
            Dispatchers.resetMain()
        }
    }

    @Test
    fun windowsSimulation_pomodoroFocusChime_customRecurrenceBuilder_calendarNavigation_andOverlayPersistence() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        var pomoVm: PomodoroViewModel? = null
        var shellVm: MainShellViewModel? = null
        var calendarVm: CalendarViewModel? = null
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
            val apiClient = OpenTodoApiClient(HttpClientFactory.create(MockEngine { respond("{}", HttpStatusCode.OK) }))
            val authRepo = AuthRepository(apiClient, PlatformSimCredentialStore(), settingsRepo, debugRepo)
            val e2eeRepo = E2eeRepository(apiClient, authRepo, debugRepo)
            val syncEngine = DeltaSyncEngine(
                apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo
            )

            // 1. Windows Mini-Widget overlay list persistence
            settingsRepo.updateOverlayListId(SmartListType.PLANNED.stableId)
            assertEquals(SmartListType.PLANNED.stableId, settingsRepo.getSettings().overlayListId)

            // 2. Pomodoro Focus Mode: bind task name, toggle chime, verify persistence + completion logging
            pomoVm = PomodoroViewModel(pomodoroRepo, settingsRepo, SoundEffects())
            withTimeout(10_000L) {
                pomoVm.state.first { it.finishChimeEnabled }
            }
            pomoVm.bindTask("t_win_1", "Ship Windows v1.0.2 MSIX", "p_rel")
            assertEquals("Ship Windows v1.0.2 MSIX", pomoVm.state.value.activeTaskTitle)
            assertTrue(pomoVm.state.value.finishChimeEnabled)
            pomoVm.toggleFinishChime()
            assertFalse(pomoVm.state.value.finishChimeEnabled)
            withTimeout(10_000L) {
                settingsRepo.observeSettings().first { !it.pomodoroConfig.finishChimeEnabled }
            }
            pomoVm.toggleFinishChime()
            assertTrue(pomoVm.state.value.finishChimeEnabled)
            withTimeout(10_000L) {
                settingsRepo.observeSettings().first { it.pomodoroConfig.finishChimeEnabled }
            }

            // Default Full Screen setting persists cleanly
            assertFalse(settingsRepo.getSettings().pomodoroConfig.defaultFullScreen)
            settingsRepo.updatePomodoroDefaultFullScreen(true)
            withTimeout(10_000L) {
                settingsRepo.observeSettings().first { it.pomodoroConfig.defaultFullScreen }
            }

            // 3. Visual Custom Recurrence rules round-trip
            val customRule1 = "every 3 days after completion"
            assertTrue(RecurrenceEngine.isValidRule(customRule1))
            assertEquals("2026-12-13", RecurrenceEngine.nextOccurrence(customRule1, "2026-12-01", LocalDate(2026, 12, 10)))

            val customRule2 = "every 2 weeks on monday, friday until 2027-01-31"
            assertTrue(RecurrenceEngine.isValidRule(customRule2))
            assertNotNull(RecurrenceEngine.nextOccurrence(customRule2, "2026-12-10", LocalDate(2026, 12, 10)))

            // 4. Calendar navigation mutual exclusion with Settings + Task creation on selected date
            shellVm = MainShellViewModel(projectRepo, taskRepo, authRepo, settingsRepo, syncEngine, sectionRepo, viewRepo, e2eeRepo)
            calendarVm = CalendarViewModel(taskRepo, syncEngine, settingsRepo)
            shellVm.setShowCalendar(true)
            assertTrue(shellVm.showCalendar.value)
            assertFalse(shellVm.showSettings.value)

            val selectedDay = DateHelpers.todayIso()
            calendarVm.createTaskOnDate("Prepare Windows Release Notes", selectedDay)
            val scheduled = withTimeout(10_000L) { calendarVm.scheduledTasks.first { it.isNotEmpty() } }
            assertTrue(scheduled.any { it.title == "Prepare Windows Release Notes" && it.dueDate == selectedDay })

            shellVm.setShowSettings(true)
            assertTrue(shellVm.showSettings.value)
            assertFalse(shellVm.showCalendar.value)
        } finally {
            withContext(NonCancellable) {
                pomoVm?.clearAndJoin()
                shellVm?.clearAndJoin()
                calendarVm?.clearAndJoin()
            }
            Dispatchers.resetMain()
        }
    }
}
