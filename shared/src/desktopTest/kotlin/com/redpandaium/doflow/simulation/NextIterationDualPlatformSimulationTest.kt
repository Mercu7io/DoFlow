package com.redpandaium.doflow.simulation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.repository.AttachmentRepository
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
import com.redpandaium.doflow.domain.focus.FreeWindowSource
import com.redpandaium.doflow.domain.focus.WhatToDoNowEngine
import com.redpandaium.doflow.domain.model.AppThemeMode
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.PomodoroConfig
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.model.TaskSortOption
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.platform.ExternalBrowserLauncher
import com.redpandaium.doflow.platform.SoundEffects
import com.redpandaium.doflow.ui.components.TaskDragReorderState
import com.redpandaium.doflow.ui.viewmodel.CalendarViewModel
import com.redpandaium.doflow.ui.viewmodel.PomodoroViewModel
import com.redpandaium.doflow.ui.viewmodel.SettingsViewModel
import com.redpandaium.doflow.util.TaskClipboardFormatter
import com.redpandaium.doflow.util.currentEpochMillis
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class DualSimCredentialStore : SecureCredentialStore {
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
class NextIterationDualPlatformSimulationTest {

    private fun createDb(): DoFlowDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        return DoFlowDatabaseFactory.createDatabase(driver)
    }

    @Test
    fun androidSimulation_taskEstimatePomodoro_sectionReorder_copy_haptics_andWhatToDoNow() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        var pomoVm: PomodoroViewModel? = null
        try {
            val db = createDb()
            val queueRepo = SyncQueueRepository(db)
            val settingsRepo = SettingsRepository(db)
            val projectRepo = ProjectRepository(db, queueRepo)
            val taskRepo = TaskRepository(db, queueRepo)
            val subtaskRepo = SubtaskRepository(db, queueRepo)
            val sectionRepo = SectionRepository(db, queueRepo)
            val pomodoroRepo = PomodoroRepository(db, queueRepo)

            // 1. Settings persistence (haptics toggle + whatToDoNowEnabled)
            settingsRepo.updateHapticsEnabled(false)
            settingsRepo.updateModuleFlags(settingsRepo.getSettings().modules.copy(whatToDoNowEnabled = true))
            val savedSettings = settingsRepo.getSettings()
            assertFalse(savedSettings.hapticsEnabled)
            assertTrue(savedSettings.modules.whatToDoNowEnabled)

            // 2. Task-only Pomodoro duration persisted to OpenTodo estimate_minutes (global default untouched)
            pomoVm = PomodoroViewModel(pomodoroRepo, settingsRepo, SoundEffects())
            val proj = (projectRepo.createProject("App", "#2564CF", "code") as ValidationResult.Valid).value
            val secBackend = (sectionRepo.createSection(proj.id, "Backend") as ValidationResult.Valid).value
            val secUi = (sectionRepo.createSection(proj.id, "UI") as ValidationResult.Valid).value

            val b1 = (taskRepo.createTask("API schema", projectId = proj.id) as ValidationResult.Valid).value
            val u1 = (taskRepo.createTask("Drag gesture", projectId = proj.id, estimateMinutes = 20) as ValidationResult.Valid).value
            val u2 = (taskRepo.createTask("Settings UI", projectId = proj.id) as ValidationResult.Valid).value
            val u3 = (taskRepo.createTask("Dark contrast", projectId = proj.id) as ValidationResult.Valid).value
            taskRepo.moveTaskToSection(b1.id, secBackend.id)
            taskRepo.moveTaskToSection(u1.id, secUi.id)
            taskRepo.moveTaskToSection(u2.id, secUi.id)
            taskRepo.moveTaskToSection(u3.id, secUi.id)
            subtaskRepo.addSubtask(u1.id, "Test on Pixel")

            pomoVm.bindTask(u1.id, u1.title, proj.id, u1.estimateMinutes)
            assertEquals(20 * 60, pomoVm.state.value.remainingSeconds)

            var persistedEstimate: Int? = -1
            assertFalse(pomoVm.setTaskFocusDurationMinutes(0))
            assertFalse(pomoVm.setTaskFocusDurationMinutes(181))
            assertTrue(pomoVm.setTaskFocusDurationMinutes(45) { tid, est ->
                persistedEstimate = est
                runBlocking { taskRepo.updateTaskEstimateMinutes(tid, est) }
            })
            assertEquals(45, persistedEstimate)
            assertEquals(45 * 60, pomoVm.state.value.remainingSeconds)
            // Global Pomodoro default stays 25m
            assertEquals(25, settingsRepo.getSettings().pomodoroConfig.workMinutes)

            // Unrelated setting change MUST NOT overwrite task's 45m estimate
            settingsRepo.updateThemeMode(AppThemeMode.DARK)
            withTimeout(5_000L) { settingsRepo.observeSettings().first { it.themeMode == AppThemeMode.DARK } }
            assertEquals(45 * 60, pomoVm.state.value.remainingSeconds)

            // Clearing estimate reverts to Settings default (25m)
            assertTrue(pomoVm.setTaskFocusDurationMinutes(null) { tid, est ->
                runBlocking { taskRepo.updateTaskEstimateMinutes(tid, est) }
            })
            assertEquals(25 * 60, pomoVm.state.value.remainingSeconds)
            assertNull(taskRepo.getTaskByIdIncludeDeleted(u1.id)?.estimateMinutes)

            // Verify CRDT estimate_minutes sync queue op was enqueued
            val queuedFields = queueRepo.getAllQueued().map { it.field_name }
            assertTrue("estimate_minutes" in queuedFields)

            // Wall-clock remaining calculation math check (ceil rounding, zero clamp)
            assertEquals(10, PomodoroViewModel.computeRemainingSeconds(20_000L, 10_500L))
            assertEquals(0, PomodoroViewModel.computeRemainingSeconds(10_000L, 15_000L))

            // 3. Intra-section drag reorder committed once via TaskDragReorderState.mergeSectionOrder
            val allOpen = taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject(proj.id))
            val merged = TaskDragReorderState.mergeSectionOrder(
                allOpenIds = allOpen.map { it.id },
                reorderedSectionIds = listOf(u3.id, u1.id, u2.id)
            )
            taskRepo.reorderTasks(merged)
            val afterOrder = taskRepo.getTasksSnapshotForSelection(TaskListSelection.CustomProject(proj.id))
                .sortedBy { it.position }
            val uiIdsAfter = afterOrder.filter { it.sectionId == secUi.id }.map { it.id }
            val backendIdsAfter = afterOrder.filter { it.sectionId == secBackend.id }.map { it.id }
            assertEquals(listOf(u3.id, u1.id, u2.id), uiIdsAfter)
            assertEquals(listOf(b1.id), backendIdsAfter)

            // 4. Copy task + steps formatting (used by TaskDetailPanel top-right Copy button)
            val reloadedU1 = taskRepo.observeTaskById(u1.id).first()!!
            assertEquals("Drag gesture\n- [ ] Test on Pixel", TaskClipboardFormatter.format(reloadedU1, includeSteps = true))

            // 5. What to Do Now free-window detection + ranked suggestions
            val todayIso = "2026-12-22"
            val events = listOf(
                CalendarEventItem("ev1", "u1", "s1", "Design review", todayIso, "15:00", todayIso, "16:00", allDay = false)
            )
            val window = WhatToDoNowEngine.detectFreeWindow(14 * 60 + 15, todayIso, afterOrder, events)
            assertEquals(FreeWindowSource.BEFORE_EVENT, window.source)
            assertEquals(40, window.availableMinutes)
            val recs = WhatToDoNowEngine.recommendTasks(
                availableMinutes = window.availableMinutes,
                todayIso = todayIso,
                nowEpochMillis = currentEpochMillis(),
                openTasks = afterOrder,
                limit = 5
            )
            assertTrue(recs.isNotEmpty() && recs.size <= 5)
        } finally {
            withContext(NonCancellable) {
                pomoVm?.clearAndJoin()
            }
            Dispatchers.resetMain()
        }
    }

    @Test
    fun windowsSimulation_foldableSettingsPersistence_overlayDefault_negativeMonthWrap_andFocusLaunch() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        var settingsVm: SettingsViewModel? = null
        var calendarVm: CalendarViewModel? = null
        var pomoVm: PomodoroViewModel? = null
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
            val mockEngine = MockEngine { respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }
            val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
            val authRepo = com.redpandaium.doflow.data.repository.AuthRepository(apiClient, DualSimCredentialStore(), settingsRepo, debugRepo)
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

            settingsVm = SettingsViewModel(settingsRepo, cacheRepo, debugRepo, syncEngine, ExternalBrowserLauncher())
            calendarVm = CalendarViewModel(taskRepo, syncEngine, settingsRepo)
            pomoVm = PomodoroViewModel(pomodoroRepo, settingsRepo, SoundEffects())

            // 1. Foldable Settings persistence across desktop options & global Pomodoro default
            val workProj = (projectRepo.createProject("Desktop Work", "#0EA5E9", "laptop") as ValidationResult.Valid).value
            settingsVm.setOverlayListId(workProj.id)
            settingsVm.setDefaultSortOption(TaskSortOption.PRIORITY)
            settingsVm.setShowCompletedTasks(false)
            settingsVm.setHapticsEnabled(true)
            settingsVm.setPomodoroConfig(PomodoroConfig(workMinutes = 30, shortBreakMinutes = 10, longBreakMinutes = 20, longBreakInterval = 3))
            settingsVm.setPomodoroChime(false)

            withTimeout(5_000L) {
                settingsRepo.observeSettings().first {
                    it.overlayListId == workProj.id &&
                        it.defaultSortOption == TaskSortOption.PRIORITY &&
                        !it.showCompletedTasks &&
                        it.pomodoroConfig.workMinutes == 30 &&
                        !it.pomodoroConfig.finishChimeEnabled
                }
            }

            // 2. Calendar negative year-wrap regression fix (Jan 2027 -> Dec 2026)
            calendarVm.selectDate(LocalDate(2027, 1, 10))
            calendarVm.stepMonth(-1)
            assertEquals(2026 to 12, calendarVm.displayedYearMonth.value)

            // 3. Rapid task switching in desktop 3-pane layout: custom estimate vs global 30m default
            val tCustom = (taskRepo.createTask("Long draft", projectId = workProj.id, estimateMinutes = 50) as ValidationResult.Valid).value
            val tDefault = (taskRepo.createTask("Quick reply", projectId = workProj.id) as ValidationResult.Valid).value

            pomoVm.bindTask(tCustom.id, tCustom.title, workProj.id, tCustom.estimateMinutes)
            assertEquals(50 * 60, pomoVm.state.value.remainingSeconds)

            pomoVm.bindTask(tDefault.id, tDefault.title, workProj.id, tDefault.estimateMinutes)
            withTimeout(5_000L) { pomoVm.state.first { it.activeTaskId == tDefault.id && it.remainingSeconds == 30 * 60 } }
            assertEquals(PomodoroMode.FOCUS, pomoVm.state.value.mode)

            // 4. Desktop right-click copy title formatting & Focus launch from What to Do Now
            assertEquals("Long draft", TaskClipboardFormatter.format(tCustom, includeSteps = false))
            pomoVm.bindTask(tCustom.id, tCustom.title, workProj.id, 35)
            pomoVm.startOrResume()
            assertTrue(pomoVm.state.value.isRunning)
            assertEquals(35 * 60, pomoVm.state.value.totalSeconds)
            pomoVm.pause()
            assertFalse(pomoVm.state.value.isRunning)
        } finally {
            withContext(NonCancellable) {
                pomoVm?.clearAndJoin()
                calendarVm?.clearAndJoin()
                settingsVm?.clear()
            }
            Dispatchers.resetMain()
        }
    }
}
