package com.redpandaium.doflow.di

import com.redpandaium.doflow.data.local.DatabaseDriverFactory
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.RuntimeLoggingConfig
import com.redpandaium.doflow.data.repository.AttachmentRepository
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
import com.redpandaium.doflow.data.security.AppLockManager
import com.redpandaium.doflow.data.security.VaultKeyManager
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import com.redpandaium.doflow.ui.viewmodel.CalendarViewModel
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.ui.viewmodel.PomodoroViewModel
import com.redpandaium.doflow.ui.viewmodel.SettingsViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskDetailViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskListViewModel
import app.cash.sqldelight.db.SqlDriver
import io.ktor.client.HttpClient
import org.koin.core.KoinApplication
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

expect val platformModule: Module

internal class KoinCleanupRegistry {
    private val viewModelClearers = mutableListOf<() -> Unit>()
    var httpClient: HttpClient? = null
    var sqlDriver: SqlDriver? = null

    fun registerViewModel(clearBlock: () -> Unit) {
        viewModelClearers.add(clearBlock)
    }

    fun closeAll() {
        val snapshot = viewModelClearers.toList()
        viewModelClearers.clear()
        snapshot.forEach { runCatching { it() } }
        runCatching { httpClient?.close() }
        httpClient = null
        runCatching { sqlDriver?.close() }
        sqlDriver = null
    }
}

val sharedModule = module {
    single { KoinCleanupRegistry() }
    single { get<DatabaseDriverFactory>().createDriver().also { get<KoinCleanupRegistry>().sqlDriver = it } }
    single { DoFlowDatabaseFactory.createDatabase(get()) }

    single { HttpClientFactory.create(enableLogging = get<RuntimeLoggingConfig>().enableHttpLogging).also { get<KoinCleanupRegistry>().httpClient = it } }
    single { OpenTodoApiClient(get()) }

    // Repository layer (only layer accessing DoFlowDatabase)
    single { DebugLogRepository(get()) }
    single { SettingsRepository(get()) }
    single { SyncQueueRepository(get()) }
    single { AppLockManager(get()) }
    single { VaultKeyManager(get()) }
    single { ProjectRepository(get(), get(), get()) }
    single { TaskRepository(get(), get(), get()) }
    single { SubtaskRepository(get(), get(), get()) }
    single { LabelRepository(get(), get()) }
    single { SectionRepository(get(), get()) }
    single { SavedViewRepository(get(), get()) }
    single { CustomFieldRepository(get(), get()) }
    single { PomodoroRepository(get(), get()) }
    single { CacheMaintenanceRepository(get(), get()) }
    single { AuthRepository(get(), get(), get(), get()) }
    single { ProjectMemberRepository(get(), get(), get()) }
    single { E2eeRepository(get(), get(), get()) }
    single { CommentRepository(get(), get(), get(), get(), get()) }
    single { AttachmentRepository(get(), get(), get(), get(), get(), get()) }

    single {
        DeltaSyncEngine(
            apiClient = get(),
            authRepository = get(),
            projectRepository = get(),
            taskRepository = get(),
            subtaskRepository = get(),
            labelRepository = get(),
            pomodoroRepository = get(),
            syncQueueRepository = get(),
            settingsRepository = get(),
            debugLogRepository = get(),
            sectionRepository = get(),
            savedViewRepository = get(),
            e2eeRepository = get(),
            customFieldRepository = get(),
            commentRepository = get(),
            attachmentRepository = get()
        )
    }

    // ViewModels
    single { MainShellViewModel(get(), get(), get(), get(), get(), get(), get(), get()).also { vm -> get<KoinCleanupRegistry>().registerViewModel(vm::clear) } }
    single { TaskListViewModel(get(), get(), get(), get(), get(), get()).also { vm -> get<KoinCleanupRegistry>().registerViewModel(vm::clear) } }
    single { TaskDetailViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()).also { vm -> get<KoinCleanupRegistry>().registerViewModel(vm::clear) } }
    single { PomodoroViewModel(get(), get(), get()).also { vm -> get<KoinCleanupRegistry>().registerViewModel(vm::clear) } }
    single { SettingsViewModel(get(), get(), get(), get(), get()).also { vm -> get<KoinCleanupRegistry>().registerViewModel(vm::clear) } }
    single { AuthViewModel(get(), get(), get(), get()).also { vm -> get<KoinCleanupRegistry>().registerViewModel(vm::clear) } }
    single { CalendarViewModel(get(), get(), get()).also { vm -> get<KoinCleanupRegistry>().registerViewModel(vm::clear) } }
}

fun initDoFlowKoin(appDeclaration: KoinAppDeclaration = {}): KoinApplication {
    return startKoin {
        appDeclaration()
        modules(platformModule, sharedModule)
    }
}

fun shutdownDoFlowKoin() {
    val koin = GlobalContext.getOrNull() ?: return
    runCatching { koin.get<KoinCleanupRegistry>().closeAll() }
    runCatching { stopKoin() }
}
