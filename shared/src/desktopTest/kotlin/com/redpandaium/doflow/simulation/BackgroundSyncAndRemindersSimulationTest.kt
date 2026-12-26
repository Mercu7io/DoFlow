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
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.StoredCredentialsPayload
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.data.sync.ReminderTimeResolver
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.BackgroundSyncLevel
import com.redpandaium.doflow.domain.model.DesktopCloseBehavior
import com.redpandaium.doflow.domain.model.SyncStrategy
import com.redpandaium.doflow.util.localDateTimeToEpochMillis
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemoryCredStore : SecureCredentialStore {
    private var payload: StoredCredentialsPayload? = null
    override suspend fun saveCredentials(payload: StoredCredentialsPayload) {
        this.payload = payload
    }
    override suspend fun loadCredentials(): StoredCredentialsPayload? = payload
    override suspend fun clearCredentials() {
        payload = null
    }
}

class BackgroundSyncAndRemindersSimulationTest {

    private fun createDb(): DoFlowDatabase {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        return DoFlowDatabaseFactory.createDatabase(driver)
    }

    @Test
    fun syncEngine_pullsAbsoluteRelativeDeadlineReminders_skipsLocation_sendsTzOffset_andClearsDeleted() = runBlocking {
        val db = createDb()
        val settingsRepo = SettingsRepository(db)
        val queueRepo = SyncQueueRepository(db)
        val taskRepo = TaskRepository(db, queueRepo)
        val projectRepo = ProjectRepository(db, queueRepo)
        val subtaskRepo = SubtaskRepository(db, queueRepo)
        val labelRepo = LabelRepository(db, queueRepo)
        val pomodoroRepo = PomodoroRepository(db, queueRepo)
        val debugRepo = DebugLogRepository(db)
        val credStore = InMemoryCredStore()
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

        var capturedTzOffset: Int? = null
        var syncPhase = 1
        var remindersStatus = HttpStatusCode.OK
        val absFireAt = 1_800_000_000_000L

        val mockEngine = MockEngine { request ->
            when {
                request.url.encodedPath.endsWith("/api/v1/health") ->
                    respond("""{"ok":true,"version":"1.5.0"}""", HttpStatusCode.OK, jsonHeaders)
                request.url.encodedPath.endsWith("/api/v1/me") ->
                    respond("""{"user":{"id":"u1","name":"Tester","email":"t@example.com","role":"owner"}}""", HttpStatusCode.OK, jsonHeaders)
                request.url.encodedPath.endsWith("/api/v1/projects") ->
                    respond("""{"projects":[]}""", HttpStatusCode.OK, jsonHeaders)
                request.url.encodedPath.endsWith("/api/v1/labels") ->
                    respond("""{"labels":[]}""", HttpStatusCode.OK, jsonHeaders)
                request.url.encodedPath.endsWith("/api/v1/workspaces") ->
                    respond("""{"workspaces":[]}""", HttpStatusCode.OK, jsonHeaders)
                request.url.encodedPath.endsWith("/api/v1/tasks") -> respond(
                    """
                    {
                      "tasks": [
                        {"id":"t-abs","title":"Absolute","created_at":1000,"position":1000},
                        {"id":"t-rel","title":"Relative","due":{"date":"2026-12-30","time":"10:30"},"created_at":1000,"position":2000},
                        {"id":"t-ddl","title":"Deadline","deadline":"2026-12-31","created_at":1000,"position":3000},
                        {"id":"t-loc","title":"Location","created_at":1000,"position":4000}
                      ]
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders
                )
                request.url.encodedPath.endsWith("/api/v1/reminders") -> {
                    if (remindersStatus != HttpStatusCode.OK) {
                        respond("""{"error":"not_found"}""", remindersStatus, jsonHeaders)
                    } else {
                        respond(
                            """
                            {
                              "reminders": [
                                {"id":"r-abs","task_id":"t-abs","kind":"absolute","fire_at":$absFireAt,"created_at":1000},
                                {"id":"r-rel","task_id":"t-rel","kind":"relative","offset_minutes":-30,"created_at":1000},
                                {"id":"r-ddl","task_id":"t-ddl","kind":"deadline","offset_minutes":0,"created_at":1000},
                                {"id":"r-loc","task_id":"t-loc","kind":"arrive","radius_m":200,"created_at":1000}
                              ]
                            }
                            """.trimIndent(),
                            HttpStatusCode.OK,
                            jsonHeaders
                        )
                    }
                }
                request.url.encodedPath.endsWith("/api/v1/sync") -> {
                    val bodyText = (request.body as? TextContent)?.text.orEmpty()
                    val obj = HttpClientFactory.json.parseToJsonElement(bodyText).jsonObject
                    capturedTzOffset = obj["tzOffset"]?.jsonPrimitive?.intOrNull
                    val responseBody = if (syncPhase == 1) {
                        """{"cursor":10,"hasMore":false,"ops":[],"rejected":[]}"""
                    } else {
                        """
                        {
                          "cursor": 20,
                          "hasMore": false,
                          "rejected": [],
                          "ops": [
                            {"id":"op-del-1","entity":"reminder","entityId":"r-abs","field":"deleted_at","value":1800000050000,"ts":1800000050000,"device":"other"}
                          ]
                        }
                        """.trimIndent()
                    }
                    respond(responseBody, HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond("""{}""", HttpStatusCode.OK, jsonHeaders)
            }
        }

        val apiClient = OpenTodoApiClient(HttpClientFactory.create(mockEngine))
        val authRepo = AuthRepository(apiClient, credStore, settingsRepo, debugRepo)
        authRepo.loginWithPat("https://todo.example.com", "pat-token")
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
            debugLogRepository = debugRepo
        )

        // Phase 1: bootstrap snapshot pulls all reminder kinds & sends tzOffset
        assertTrue(engine.syncNow(forceFullResync = true))
        assertNotNull(capturedTzOffset)
        assertTrue(capturedTzOffset!! in -840..840)

        assertEquals(absFireAt, taskRepo.getTaskByIdIncludeDeleted("t-abs")?.reminderAt)
        assertEquals("r-abs", taskRepo.getTaskByIdIncludeDeleted("t-abs")?.reminderId)

        val expectedRel = localDateTimeToEpochMillis(LocalDate(2026, 12, 30), 10, 30) - 30L * 60_000L
        assertEquals(expectedRel, taskRepo.getTaskByIdIncludeDeleted("t-rel")?.reminderAt)

        val expectedDdl = localDateTimeToEpochMillis(LocalDate(2026, 12, 31), 9, 0)
        assertEquals(expectedDdl, taskRepo.getTaskByIdIncludeDeleted("t-ddl")?.reminderAt)

        assertNull(taskRepo.getTaskByIdIncludeDeleted("t-loc")?.reminderAt)

        // Phase 2: remote deleted_at CRDT op clears local reminder
        syncPhase = 2
        assertTrue(engine.syncNow(forceFullResync = false))
        assertNull(taskRepo.getTaskByIdIncludeDeleted("t-abs")?.reminderAt)
        assertNull(taskRepo.getTaskByIdIncludeDeleted("t-abs")?.reminderId)

        // Clearing a reminder locally enqueues outbound deleted_at for the old reminderId
        taskRepo.updateTaskReminder("t-rel", null)
        val pending = queueRepo.getAllQueued()
        assertTrue(pending.any { it.entity_type == "reminder" && it.entity_id == "r-rel" && it.field_name == "deleted_at" })

        // Server without /reminders (404) stays non-fatal on full resync
        remindersStatus = HttpStatusCode.NotFound
        assertTrue(engine.syncNow(forceFullResync = true))
    }

    @Test
    fun settingsRepository_persistsBatteryProfiles_wifiOnly_desktopClose_andCollapsedProjects() = runBlocking {
        val db = createDb()
        val settingsRepo = SettingsRepository(db)

        // Defaults
        val initial = settingsRepo.getSettings()
        assertEquals(BackgroundSyncLevel.BALANCED, initial.backgroundSyncLevel)
        assertFalse(initial.syncWifiOnly)
        assertEquals(DesktopCloseBehavior.ASK, initial.desktopCloseBehavior)
        assertTrue(initial.collapsedProjectIds.isEmpty())

        // Legacy SyncStrategy maps cleanly to BackgroundSyncLevel
        settingsRepo.updateSyncStrategy(SyncStrategy.MANUAL)
        assertEquals(BackgroundSyncLevel.OFF, settingsRepo.getSettings().backgroundSyncLevel)
        settingsRepo.updateSyncStrategy(SyncStrategy.PERIODIC)
        assertEquals(BackgroundSyncLevel.BATTERY_SAVER, settingsRepo.getSettings().backgroundSyncLevel)

        // Direct battery profile + wifi-only + desktop close updates
        settingsRepo.updateBackgroundSyncLevel(BackgroundSyncLevel.RESPONSIVE)
        settingsRepo.updateSyncWifiOnly(true)
        settingsRepo.updateDesktopCloseBehavior(DesktopCloseBehavior.MINIMIZE_TO_TRAY)
        val updated = settingsRepo.getSettings()
        assertEquals(BackgroundSyncLevel.RESPONSIVE, updated.backgroundSyncLevel)
        assertEquals(SyncStrategy.REALTIME, updated.syncStrategy)
        assertTrue(updated.syncWifiOnly)
        assertEquals(DesktopCloseBehavior.MINIMIZE_TO_TRAY, updated.desktopCloseBehavior)

        // Toggle collapsed sublists idempotently
        settingsRepo.toggleProjectCollapsed("spiritual")
        assertEquals(setOf("spiritual"), settingsRepo.getSettings().collapsedProjectIds)
        settingsRepo.toggleProjectCollapsed("study")
        assertEquals(setOf("spiritual", "study"), settingsRepo.getSettings().collapsedProjectIds)
        settingsRepo.toggleProjectCollapsed("spiritual")
        assertEquals(setOf("study"), settingsRepo.getSettings().collapsedProjectIds)
    }

    @Test
    fun reminderTimeResolver_ignoresDismissedAndLocationKinds() {
        assertNull(
            ReminderTimeResolver.resolveFireAtMillis(
                kind = "absolute",
                fireAt = 1_800_000_000_000L,
                offsetMinutes = null,
                dueDate = null,
                dueTime = null,
                deadline = null,
                dismissedAt = 1_799_000_000_000L
            )
        )
        assertNull(
            ReminderTimeResolver.resolveFireAtMillis(
                kind = "leave",
                fireAt = 1_800_000_000_000L,
                offsetMinutes = null,
                dueDate = null,
                dueTime = null,
                deadline = null
            )
        )
    }
}
