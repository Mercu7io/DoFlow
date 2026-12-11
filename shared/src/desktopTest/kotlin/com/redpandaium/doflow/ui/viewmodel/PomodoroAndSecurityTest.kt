package com.redpandaium.doflow.ui.viewmodel

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DatabaseDriverFactory
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.di.initDoFlowKoin
import com.redpandaium.doflow.di.shutdownDoFlowKoin
import org.koin.core.context.GlobalContext
import org.koin.dsl.module
import kotlin.test.assertSame
import com.redpandaium.doflow.data.repository.PomodoroRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.SyncQueueRepository
import com.redpandaium.doflow.data.security.PlatformSecureCredentialStore
import com.redpandaium.doflow.data.security.StoredCredentialsPayload
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.model.PomodoroConfig
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.platform.SoundEffects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class PomodoroAndSecurityTest {

    @Test
    fun pomodoroViewModel_switchesModesAndResetsCorrectly() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        var vm: PomodoroViewModel? = null
        try {
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
            DoFlowDatabase.Schema.create(driver)
            val db = DoFlowDatabaseFactory.createDatabase(driver)

            val settingsRepo = SettingsRepository(db)
            settingsRepo.updatePomodoroConfig(
                PomodoroConfig(workMinutes = 30, shortBreakMinutes = 7, longBreakMinutes = 20, longBreakInterval = 3)
            )
            val pomoRepo = PomodoroRepository(db, SyncQueueRepository(db))
            vm = PomodoroViewModel(pomoRepo, settingsRepo, SoundEffects())
            withTimeout(5_000L) {
                vm.state.first { it.totalSeconds == 30 * 60 }
            }

            vm.switchMode(PomodoroMode.FOCUS)
            assertEquals(30 * 60, vm.state.value.totalSeconds)

            vm.switchMode(PomodoroMode.SHORT_BREAK)
            assertEquals(7 * 60, vm.state.value.remainingSeconds)

            vm.bindTask("t1", "Focus Task", "p1")
            assertEquals("Focus Task", vm.state.value.activeTaskTitle)

            // Verify dedicated Pomodoro chime preference toggles cleanly and persists
            assertEquals(true, vm.state.value.finishChimeEnabled)
            vm.toggleFinishChime()
            assertEquals(false, vm.state.value.finishChimeEnabled)
            withTimeout(10_000L) {
                settingsRepo.observeSettings().first { !it.pomodoroConfig.finishChimeEnabled }
            }

            vm.finishAndLogCurrentSession()
            withTimeout(5_000L) {
                vm.state.first { it.mode == PomodoroMode.FOCUS }
            }
            assertEquals(PomodoroMode.FOCUS, vm.state.value.mode)
        } finally {
            withContext(NonCancellable) { vm?.clearAndJoin() }
            Dispatchers.resetMain()
        }
    }

    @Test
    fun secureCredentialStore_roundTripsAndClearsOnWindows() = runBlocking {
        val tempDir = Files.createTempDirectory("doflow_cred_test").toFile()
        try {
            val store = PlatformSecureCredentialStore(
                customDir = tempDir,
                targetName = "DoFlow/OpenTodo/TestCredentials"
            )
            val payload = StoredCredentialsPayload(
                serverUrl = "https://todo.example.com",
                authMode = AuthMode.PERSONAL_ACCESS_TOKEN,
                bearerToken = "ot_test_secret_value",
                usernameOrEmail = "ada@example.com",
                authenticatedAt = 123456L
            )
            store.saveCredentials(payload)
            val loaded = store.loadCredentials()
            assertEquals(payload, loaded)

            store.clearCredentials()
            assertNull(store.loadCredentials())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun koinLifecycle_sharesSingletonsAndShutsDownCleanlyTwice() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val tempDir = Files.createTempDirectory("doflow_koin_test").toFile()
        try {
            repeat(2) {
                shutdownDoFlowKoin()
                initDoFlowKoin {
                    modules(
                        module {
                            single { DatabaseDriverFactory(tempDir.resolve("test.db").absolutePath) }
                        }
                    )
                }
                val koin = GlobalContext.get()
                val auth1 = koin.get<AuthViewModel>()
                val auth2 = koin.get<AuthViewModel>()
                assertSame(auth1, auth2)
                shutdownDoFlowKoin()
                assertNull(GlobalContext.getOrNull())
            }
        } finally {
            shutdownDoFlowKoin()
            Dispatchers.resetMain()
            tempDir.deleteRecursively()
        }
    }
}
