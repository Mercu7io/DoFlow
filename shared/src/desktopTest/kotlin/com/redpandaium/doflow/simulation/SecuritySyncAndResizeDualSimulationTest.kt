package com.redpandaium.doflow.simulation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.DebugLogRepository
import com.redpandaium.doflow.data.repository.LabelRepository
import com.redpandaium.doflow.data.repository.PomodoroRepository
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.SubtaskRepository
import com.redpandaium.doflow.data.repository.SyncQueueRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.security.AppLockManager
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.SecurityBlobStore
import com.redpandaium.doflow.data.security.StoredCredentialsPayload
import com.redpandaium.doflow.data.security.VaultCrypto
import com.redpandaium.doflow.data.security.VaultKeyManager
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.BackgroundSyncLevel
import com.redpandaium.doflow.domain.model.DesktopCloseBehavior
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.ui.components.DesktopPaneBounds
import com.redpandaium.doflow.ui.components.ProjectTreeBuilder
import com.redpandaium.doflow.util.TaskClipboardFormatter
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class SimBlobStore : SecurityBlobStore {
    private val data = linkedMapOf<String, String>()
    override suspend fun saveBlob(key: String, value: String) {
        data[key] = value
    }
    override suspend fun loadBlob(key: String): String? = data[key]
    override suspend fun removeBlob(key: String) {
        data.remove(key)
    }
}

private class SimCredStore : SecureCredentialStore {
    private var payload: StoredCredentialsPayload? = null
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }
    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload
    override suspend fun clearCredentials() {
        payload = null
    }
}

class SecuritySyncAndResizeDualSimulationTest {

    private fun createDb(): DoFlowDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        return DoFlowDatabaseFactory.createDatabase(driver)
    }

    @Test
    fun androidSimulation_appLockColdLaunch_vaultZeroLeakSync_stepSwipeUndo_andBatteryProfiles() = runBlocking {
        val db = createDb()
        val settingsRepo = SettingsRepository(db)
        val queueRepo = SyncQueueRepository(db)
        val blobStore = SimBlobStore()
        val appLock = AppLockManager(blobStore)
        val vaultMgr = VaultKeyManager(blobStore)
        val projectRepo = ProjectRepository(db, queueRepo, vaultMgr)
        val taskRepo = TaskRepository(db, queueRepo, vaultMgr)
        val subtaskRepo = SubtaskRepository(db, queueRepo, vaultMgr)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)
        val debugRepo = DebugLogRepository(db)
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

        // 1. Configure App Lock (widgets stay visible by default, toggleable)
        assertTrue(appLock.setPassword("4826"))
        settingsRepo.updateAppLockSettings(
            enabled = true,
            biometricsEnabled = true,
            timeoutMinutes = 5,
            flagSecure = true,
            hideWidgets = false
        )
        assertFalse(settingsRepo.getSettings().appLockHideWidgets)

        // Simulate cold launch initializing directly from persisted SQLite settings (Bug #1 regression guard)
        val coldLaunchLock = AppLockManager(blobStore)
        coldLaunchLock.initialize(settingsRepo.getSettings().appLockEnabled)
        assertTrue(coldLaunchLock.isLocked.value)

        // Biometric unlock + background timeout re-lock
        coldLaunchLock.unlockWithBiometrics()
        assertFalse(coldLaunchLock.isLocked.value)
        coldLaunchLock.onAppBackgrounded(nowMs = 1_000L)
        coldLaunchLock.onAppForegrounded(true, timeoutMinutes = 5, nowMs = 1_000L + 6L * 60_000L)
        assertTrue(coldLaunchLock.isLocked.value)

        // 2. Hidden encrypted list + task + step -> verify outbound /api/v1/sync contains ZERO plaintext
        val vaultProj = (projectRepo.createHiddenVaultProject("Secret Taxes", "super-secret-99", keepUnlocked = true) as ValidationResult.Valid).value
        val vTask = (taskRepo.createTask("Passport Renewal", "Confidential ID", projectId = vaultProj.id, reminderAt = 1_900_000_000_000L) as ValidationResult.Valid).value
        val vStep = (subtaskRepo.addSubtask(vTask.id, "Bring photos") as ValidationResult.Valid).value

        // Editing vault project name keeps it encrypted in SQLite & never leaks plaintext
        projectRepo.updateProject(vaultProj.id, "Taxes 2027", "#7C3AED", "lock", parentId = "fake-parent")
        val rawProj = db.projectsQueries.selectById(vaultProj.id).executeAsOne()
        assertTrue(VaultCrypto.isVaultCiphertext(rawProj.name))
        assertEquals(null, rawProj.parent_id)

        // Verify swipe-delete step + 3-second Undo restores cleanly without deleting
        subtaskRepo.deleteSubtask(vStep.id)
        assertTrue(db.subtasksQueries.selectByTaskId(vTask.id).executeAsList().isEmpty())
        subtaskRepo.restoreSubtask(vStep.id)
        assertEquals(1, db.subtasksQueries.selectByTaskId(vTask.id).executeAsList().size)

        // Edit task + step and verify TaskClipboardFormatter produces updated content
        taskRepo.updateTaskTitleAndNotes(vTask.id, "Passport Renewal 2027", "Updated note")
        subtaskRepo.updateSubtaskTitle(vStep.id, "Bring 2 photos")
        val updated = taskRepo.observeTasksForSelection(TaskListSelection.CustomProject(vaultProj.id), null).first().single()
        val copied = TaskClipboardFormatter.format(updated, includeSteps = true)
        assertEquals("Passport Renewal 2027\n- [ ] Bring 2 photos", copied)

        // Push through Mock OpenTodo Server and inspect wire JSON for zero plaintext leaks
        var capturedSyncPayload = ""
        val mockEngine = MockEngine { req ->
            when {
                req.url.encodedPath.endsWith("/api/v1/health") -> respond("""{"ok":true,"version":"1.34.0"}""", HttpStatusCode.OK, jsonHeaders)
                req.url.encodedPath.endsWith("/api/v1/me") -> respond("""{"user":{"id":"u1","name":"A","email":"a@b.com","role":"owner"}}""", HttpStatusCode.OK, jsonHeaders)
                req.url.encodedPath.endsWith("/api/v1/projects") -> respond("""{"projects":[]}""", HttpStatusCode.OK, jsonHeaders)
                req.url.encodedPath.endsWith("/api/v1/labels") -> respond("""{"labels":[]}""", HttpStatusCode.OK, jsonHeaders)
                req.url.encodedPath.endsWith("/api/v1/workspaces") -> respond("""{"workspaces":[]}""", HttpStatusCode.OK, jsonHeaders)
                req.url.encodedPath.endsWith("/api/v1/tasks") -> respond("""{"tasks":[]}""", HttpStatusCode.OK, jsonHeaders)
                req.url.encodedPath.endsWith("/api/v1/reminders") -> respond("""{"reminders":[]}""", HttpStatusCode.OK, jsonHeaders)
                req.url.encodedPath.endsWith("/api/v1/sync") -> {
                    capturedSyncPayload += (req.body as? TextContent)?.text.orEmpty()
                    respond("""{"cursor":5,"hasMore":false,"ops":[],"rejected":[]}""", HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond("""{}""", HttpStatusCode.OK, jsonHeaders)
            }
        }
        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val authRepo = AuthRepository(apiClient, SimCredStore(), settingsRepo, debugRepo)
        authRepo.loginWithPat("https://todo.example.com", "pat")
        val engine = DeltaSyncEngine(apiClient, authRepo, projectRepo, taskRepo, subtaskRepo, labelRepo, pomodoroRepo, queueRepo, settingsRepo, debugRepo)
        assertTrue(engine.syncNow(forceFullResync = false))
        assertTrue(capturedSyncPayload.contains("dfvault:v1:"))
        assertTrue(capturedSyncPayload.contains("tzOffset"))
        assertFalse(capturedSyncPayload.contains("Passport Renewal"))
        assertFalse(capturedSyncPayload.contains("Taxes 2027"))
        assertFalse(capturedSyncPayload.contains("Bring 2 photos"))
        assertFalse(capturedSyncPayload.contains("Confidential ID"))

        // Battery sync profile switching + Wi-Fi only
        settingsRepo.updateBackgroundSyncLevel(BackgroundSyncLevel.OFF)
        settingsRepo.updateSyncWifiOnly(true)
        assertEquals(BackgroundSyncLevel.OFF, settingsRepo.getSettings().backgroundSyncLevel)
        assertTrue(settingsRepo.getSettings().syncWifiOnly)
        settingsRepo.updateBackgroundSyncLevel(BackgroundSyncLevel.BATTERY_SAVER)
        assertEquals(BackgroundSyncLevel.BATTERY_SAVER, settingsRepo.getSettings().backgroundSyncLevel)
        settingsRepo.updateBackgroundSyncLevel(BackgroundSyncLevel.RESPONSIVE)
        assertEquals(BackgroundSyncLevel.RESPONSIVE, settingsRepo.getSettings().backgroundSyncLevel)

        // Wipe vault keys cleanly on sign-out clear
        vaultMgr.clearAllPersistedKeys()
        assertFalse(vaultMgr.isUnlocked(vaultProj.id))
        assertTrue(taskRepo.observeTasksForSelection(TaskListSelection.CustomProject(vaultProj.id), null).first().isEmpty())
    }

    @Test
    fun windowsSimulation_resizablePanes_closeBehavior_multiLevelFold_andCrossDeviceVaultUnlock() = runBlocking {
        val db = createDb()
        val settingsRepo = SettingsRepository(db)
        val queueRepo = SyncQueueRepository(db)
        val winBlobStore = SimBlobStore()
        val vaultMgr = VaultKeyManager(winBlobStore)
        val projectRepo = ProjectRepository(db, queueRepo, vaultMgr)
        val taskRepo = TaskRepository(db, queueRepo, vaultMgr)

        // 1. Desktop pane resizing & clamping + persistence + reset
        val wideSidebar = DesktopPaneBounds.clampSidebarWidthDp(380f, 1440f, 340f, isDetailVisible = true)
        val narrowSidebar = DesktopPaneBounds.clampSidebarWidthDp(420f, 960f, 340f, isDetailVisible = true)
        assertEquals(380f, wideSidebar)
        assertEquals(300f, narrowSidebar) // 960 - 320 center - 340 detail = 300 max
        settingsRepo.updateDesktopPaneWidths(380, 420)
        assertEquals(380, settingsRepo.getSettings().desktopSidebarWidthDp)
        assertEquals(420, settingsRepo.getSettings().desktopDetailWidthDp)

        // 2. Desktop close behavior persistence
        assertEquals(DesktopCloseBehavior.ASK, settingsRepo.getSettings().desktopCloseBehavior)
        settingsRepo.updateDesktopCloseBehavior(DesktopCloseBehavior.MINIMIZE_TO_TRAY)
        assertEquals(DesktopCloseBehavior.MINIMIZE_TO_TRAY, settingsRepo.getSettings().desktopCloseBehavior)

        // 3. Multi-level foldable normal lists + hidden vault exclusion
        val root = (projectRepo.createProject("Spiritual") as ValidationResult.Valid).value
        val child = (projectRepo.createProject("Study", parentId = root.id) as ValidationResult.Valid).value
        val grand = (projectRepo.createProject("Deep", parentId = child.id) as ValidationResult.Valid).value
        taskRepo.createTask("Read", projectId = root.id)
        taskRepo.createTask("Notes", projectId = child.id)
        taskRepo.createTask("Draft", projectId = grand.id)
        val vault = (projectRepo.createHiddenVaultProject("Private", "pw-windows-123", keepUnlocked = false) as ValidationResult.Valid).value
        taskRepo.createTask("Hidden Task", projectId = vault.id, reminderAt = 1_900_000_000_000L)

        val allProjects = projectRepo.observeActiveProjects().first()
        val normalProjects = allProjects.filter { !it.isVault }
        val collapsedRows = ProjectTreeBuilder.buildVisibleRows(normalProjects, collapsedIds = setOf(root.id))
        assertEquals(listOf("Spiritual"), collapsedRows.map { it.project.name })
        assertEquals(3, collapsedRows.single().displayCount)

        // Vault task reminder masked on Windows tray
        assertEquals(VaultCrypto.PLACEHOLDER, taskRepo.getTasksWithPendingReminders().single().title)
        assertTrue(taskRepo.observeTasksForSelection(TaskListSelection.Smart(SmartListType.MY_DAY), null).first().none { it.projectId == vault.id })

        // Cross-device unlock persisted only when keepUnlocked = true
        val secondWinVault = VaultKeyManager(winBlobStore)
        secondWinVault.initializeFromStore()
        assertFalse(secondWinVault.isUnlocked(vault.id)) // originally keepUnlocked=false
        val matched = secondWinVault.unlockMatchingProjects(projectRepo.getAllActiveRawProjectsSnapshot(), "pw-windows-123", keepUnlocked = true)
        assertEquals(listOf(vault.id), matched)
        val restartWinVault = VaultKeyManager(winBlobStore)
        restartWinVault.initializeFromStore()
        assertTrue(restartWinVault.isUnlocked(vault.id))
    }
}
