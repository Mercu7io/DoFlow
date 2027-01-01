package com.redpandaium.doflow.ui.viewmodel

import com.redpandaium.doflow.data.repository.CacheMaintenanceRepository
import com.redpandaium.doflow.data.repository.DebugLogRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.db.SyncQueue
import com.redpandaium.doflow.domain.model.AppLanguage
import com.redpandaium.doflow.domain.model.AppSettings
import com.redpandaium.doflow.domain.model.AppThemeMode
import com.redpandaium.doflow.domain.model.BackgroundSyncLevel
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.DesktopCloseBehavior
import com.redpandaium.doflow.domain.model.ModuleFlags
import com.redpandaium.doflow.domain.model.PomodoroConfig
import com.redpandaium.doflow.domain.model.SmartListVisibility
import com.redpandaium.doflow.domain.model.SyncStrategy
import com.redpandaium.doflow.domain.model.TaskSortOption
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.platform.ExternalBrowserLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val cacheMaintenanceRepository: CacheMaintenanceRepository,
    private val debugLogRepository: DebugLogRepository,
    private val syncEngine: DeltaSyncEngine,
    private val browserLauncher: ExternalBrowserLauncher
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pomodoroMutex = Mutex()

    val settings: StateFlow<AppSettings> = settingsRepository.observeSettings()
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    val stuckSyncItems: StateFlow<List<SyncQueue>> = syncEngine.observeStuckSyncItems()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _exportedLogText = MutableStateFlow<String?>(null)
    val exportedLogText: StateFlow<String?> = _exportedLogText.asStateFlow()

    private val _settingsError = MutableStateFlow<ValidationError?>(null)
    val settingsError: StateFlow<ValidationError?> = _settingsError.asStateFlow()

    private val _cacheClearedFlag = MutableStateFlow(false)
    val cacheClearedFlag: StateFlow<Boolean> = _cacheClearedFlag.asStateFlow()

    private val _browserErrorFlag = MutableStateFlow(false)
    val browserErrorFlag: StateFlow<Boolean> = _browserErrorFlag.asStateFlow()

    fun setDefaultListId(listId: String) {
        scope.launch { settingsRepository.updateDefaultListId(listId) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        scope.launch { settingsRepository.updateThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        scope.launch { settingsRepository.updateLanguage(language) }
    }

    fun setSmartListVisibility(visibility: SmartListVisibility) {
        scope.launch { settingsRepository.updateSmartListVisibility(visibility) }
    }

    fun setCompletionSound(enabled: Boolean) {
        scope.launch { settingsRepository.updateCompletionSound(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        scope.launch { settingsRepository.updateHapticsEnabled(enabled) }
    }

    fun setShowCompletedTasks(show: Boolean) {
        scope.launch { settingsRepository.updateShowCompleted(show) }
    }

    fun setDefaultSortOption(sort: TaskSortOption) {
        scope.launch { settingsRepository.updateDefaultSortOption(sort) }
    }

    fun setOverlayListId(listId: String) {
        scope.launch { settingsRepository.updateOverlayListId(listId) }
    }

    fun setPomodoroChime(enabled: Boolean) {
        scope.launch {
            pomodoroMutex.withLock {
                settingsRepository.updatePomodoroChime(enabled)
            }
        }
    }

    fun setSyncStrategy(strategy: SyncStrategy) {
        scope.launch { settingsRepository.updateSyncStrategy(strategy) }
    }

    fun setBackgroundSyncLevel(level: BackgroundSyncLevel) {
        scope.launch { settingsRepository.updateBackgroundSyncLevel(level) }
    }

    fun setSyncWifiOnly(wifiOnly: Boolean) {
        scope.launch { settingsRepository.updateSyncWifiOnly(wifiOnly) }
    }

    fun setDesktopCloseBehavior(behavior: DesktopCloseBehavior) {
        scope.launch { settingsRepository.updateDesktopCloseBehavior(behavior) }
    }

    fun setDesktopPaneWidths(sidebarWidthDp: Int, detailWidthDp: Int) {
        scope.launch { settingsRepository.updateDesktopPaneWidths(sidebarWidthDp, detailWidthDp) }
    }

    fun setAppLockPrefs(
        enabled: Boolean? = null,
        biometricsEnabled: Boolean? = null,
        timeoutMinutes: Int? = null,
        flagSecure: Boolean? = null,
        hideWidgets: Boolean? = null
    ) {
        scope.launch {
            val cur = settingsRepository.getSettings()
            settingsRepository.updateAppLockSettings(
                enabled = enabled ?: cur.appLockEnabled,
                biometricsEnabled = biometricsEnabled ?: cur.appLockBiometricsEnabled,
                timeoutMinutes = timeoutMinutes ?: cur.appLockTimeoutMinutes,
                flagSecure = flagSecure ?: cur.appLockFlagSecure,
                hideWidgets = hideWidgets ?: cur.appLockHideWidgets
            )
        }
    }

    fun setPeriodicIntervalMinutes(minutes: Int) {
        scope.launch {
            when (val res = settingsRepository.updatePeriodicIntervalMinutes(minutes)) {
                is ValidationResult.Valid -> _settingsError.value = null
                is ValidationResult.Invalid -> _settingsError.value = res.errors.firstOrNull()
            }
        }
    }

    fun setConflictPolicy(policy: ConflictResolutionPolicy) {
        scope.launch { settingsRepository.updateConflictPolicy(policy) }
    }

    fun setPomodoroConfig(config: PomodoroConfig) {
        scope.launch {
            pomodoroMutex.withLock {
                val cur = settingsRepository.getSettings().pomodoroConfig
                val merged = config.copy(
                    finishChimeEnabled = cur.finishChimeEnabled,
                    defaultFullScreen = cur.defaultFullScreen
                )
                when (val res = settingsRepository.updatePomodoroConfig(merged)) {
                    is ValidationResult.Valid -> _settingsError.value = null
                    is ValidationResult.Invalid -> _settingsError.value = res.errors.firstOrNull()
                }
            }
        }
    }

    fun setPomodoroDefaultFullScreen(enabled: Boolean) {
        scope.launch {
            pomodoroMutex.withLock {
                settingsRepository.updatePomodoroDefaultFullScreen(enabled)
            }
        }
    }

    fun setWearStartOnLists(startOnLists: Boolean) {
        scope.launch { settingsRepository.updateWearStartOnLists(startOnLists) }
    }

    fun setModuleFlags(flags: ModuleFlags) {
        scope.launch { settingsRepository.updateModuleFlags(flags) }
    }

    fun forceFullResync() {
        scope.launch { syncEngine.syncNow(forceFullResync = true) }
    }

    fun retryStuckSyncItems() {
        scope.launch { syncEngine.retryStuckSyncItems() }
    }

    fun discardStuckSyncItems() {
        scope.launch { syncEngine.discardStuckSyncItems() }
    }

    fun clearLocalCache() {
        scope.launch {
            cacheMaintenanceRepository.clearLocalCache()
            _cacheClearedFlag.value = true
        }
    }

    fun dismissCacheClearedNotice() {
        _cacheClearedFlag.value = false
    }

    fun exportDebugLogs() {
        scope.launch {
            _exportedLogText.value = debugLogRepository.exportLogsText()
        }
    }

    fun dismissExportedLogs() {
        _exportedLogText.value = null
    }

    fun openDonateUrl() {
        if (!browserLauncher.openUrl(DONATE_URL)) {
            _browserErrorFlag.value = true
        }
    }

    fun openFeedbackForm() {
        if (!browserLauncher.openFeedbackForm(FEEDBACK_URL)) {
            _browserErrorFlag.value = true
        }
    }

    fun dismissBrowserError() {
        _browserErrorFlag.value = false
    }

    fun clear() {
        scope.cancel()
    }

    companion object {
        const val DONATE_URL = "https://www.redpandaium.com/donate.html"
        const val FEEDBACK_URL =
            "https://docs.google.com/forms/d/e/1FAIpQLSdqpInkmeMXnFKRMyW0HvjIcnkYhH-q0AZn4xilXBaipajBcw/viewform?usp=pp_url&entry.113185345=App.Details"
    }
}
