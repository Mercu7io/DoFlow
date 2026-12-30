package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.AppLanguage
import com.redpandaium.doflow.domain.model.AppSettings
import com.redpandaium.doflow.domain.model.AppThemeMode
import com.redpandaium.doflow.domain.model.BackgroundSyncLevel
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.DesktopCloseBehavior
import com.redpandaium.doflow.domain.model.ModuleFlags
import com.redpandaium.doflow.domain.model.PomodoroConfig
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.SmartListVisibility
import com.redpandaium.doflow.domain.model.SyncStrategy
import com.redpandaium.doflow.domain.model.TaskSortOption
import com.redpandaium.doflow.domain.model.UserProfile
import com.redpandaium.doflow.domain.validation.InputValidators
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SettingsRepository(
    private val database: DoFlowDatabase
) {
    private val queries = database.appMetaQueries

    fun observeSettings(): Flow<AppSettings> {
        return queries.selectAllSyncState()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows ->
                val map = rows.associate { it.key to it.value_text }
                mapToSettings(map)
            }
    }

    suspend fun getSettings(): AppSettings = withContext(Dispatchers.IO) {
        val map = queries.selectAllSyncState().executeAsList().associate { it.key to it.value_text }
        mapToSettings(map)
    }

    suspend fun updateLanguage(language: AppLanguage) = put(KEY_LANGUAGE, language.tag)

    suspend fun updateThemeMode(themeMode: AppThemeMode) = put(KEY_THEME_MODE, themeMode.name)

    suspend fun updateDefaultListId(listId: String) = put(KEY_DEFAULT_LIST_ID, listId)

    suspend fun updateCompletionSound(enabled: Boolean) = put(KEY_COMPLETION_SOUND, enabled.toString())

    suspend fun updateHapticsEnabled(enabled: Boolean) = put(KEY_HAPTICS_ENABLED, enabled.toString())

    suspend fun updateShowCompleted(show: Boolean) = put(KEY_SHOW_COMPLETED, show.toString())

    suspend fun updateDefaultSortOption(sort: TaskSortOption) = put(KEY_SORT_OPTION, sort.name)

    suspend fun updateOverlayListId(listId: String) = put(KEY_OVERLAY_LIST_ID, listId)

    suspend fun updateSmartListVisibility(visibility: SmartListVisibility) = withContext(Dispatchers.IO) {
        database.transaction {
            val now = currentEpochMillis()
            queries.upsertSyncValue(KEY_SHOW_MY_DAY, visibility.showMyDay.toString(), now)
            queries.upsertSyncValue(KEY_SHOW_IMPORTANT, visibility.showImportant.toString(), now)
            queries.upsertSyncValue(KEY_SHOW_PLANNED, visibility.showPlanned.toString(), now)
            queries.upsertSyncValue(KEY_SHOW_ASSIGNED, visibility.showAssignedToMe.toString(), now)
            queries.upsertSyncValue(KEY_SHOW_TASKS, visibility.showTasks.toString(), now)
        }
    }

    suspend fun updateSyncStrategy(strategy: SyncStrategy) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            queries.upsertSyncValue(KEY_SYNC_STRATEGY, strategy.name, now)
            queries.upsertSyncValue(KEY_BG_SYNC_LEVEL, BackgroundSyncLevel.fromLegacy(strategy).name, now)
        }
    }

    suspend fun updateBackgroundSyncLevel(level: BackgroundSyncLevel) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            queries.upsertSyncValue(KEY_BG_SYNC_LEVEL, level.name, now)
            queries.upsertSyncValue(KEY_SYNC_STRATEGY, level.toLegacySyncStrategy().name, now)
        }
    }

    suspend fun updateSyncWifiOnly(wifiOnly: Boolean) = put(KEY_SYNC_WIFI_ONLY, wifiOnly.toString())

    suspend fun updateDesktopCloseBehavior(behavior: DesktopCloseBehavior) =
        put(KEY_DESKTOP_CLOSE_BEHAVIOR, behavior.name)

    suspend fun updateDesktopPaneWidths(sidebarWidthDp: Int, detailWidthDp: Int) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            queries.upsertSyncValue(KEY_DESKTOP_SIDEBAR_WIDTH_DP, sidebarWidthDp.coerceIn(200, 440).toString(), now)
            queries.upsertSyncValue(KEY_DESKTOP_DETAIL_WIDTH_DP, detailWidthDp.coerceIn(280, 580).toString(), now)
        }
    }

    suspend fun updateAppLockSettings(
        enabled: Boolean,
        biometricsEnabled: Boolean,
        timeoutMinutes: Int,
        flagSecure: Boolean,
        hideWidgets: Boolean
    ) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            queries.upsertSyncValue(KEY_APP_LOCK_ENABLED, enabled.toString(), now)
            queries.upsertSyncValue(KEY_APP_LOCK_BIOMETRICS, biometricsEnabled.toString(), now)
            queries.upsertSyncValue(KEY_APP_LOCK_TIMEOUT_MIN, timeoutMinutes.coerceIn(0, 60).toString(), now)
            queries.upsertSyncValue(KEY_APP_LOCK_FLAG_SECURE, flagSecure.toString(), now)
            queries.upsertSyncValue(KEY_APP_LOCK_HIDE_WIDGETS, hideWidgets.toString(), now)
        }
    }

    suspend fun updateCollapsedProjectIds(ids: Set<String>) = withContext(Dispatchers.IO) {
        val cleaned = ids.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val encoded = if (cleaned.isEmpty()) EMPTY_SET_SENTINEL else cleaned.sorted().joinToString(",")
        queries.upsertSyncValue(KEY_COLLAPSED_PROJECT_IDS, encoded, currentEpochMillis())
    }

    suspend fun toggleProjectCollapsed(projectId: String) = withContext(Dispatchers.IO) {
        val id = projectId.trim()
        if (id.isEmpty()) return@withContext
        database.transaction {
            val raw = queries.selectSyncValue(KEY_COLLAPSED_PROJECT_IDS).executeAsOneOrNull()
            val current = decodeIdSet(raw).toMutableSet()
            if (!current.add(id)) {
                current.remove(id)
            }
            val encoded = if (current.isEmpty()) EMPTY_SET_SENTINEL else current.sorted().joinToString(",")
            queries.upsertSyncValue(KEY_COLLAPSED_PROJECT_IDS, encoded, currentEpochMillis())
        }
    }

    suspend fun updatePeriodicIntervalMinutes(minutes: Int): ValidationResult<Int> {
        val result = InputValidators.validateSyncIntervalMinutes(minutes)
        if (result is ValidationResult.Valid) {
            put(KEY_SYNC_INTERVAL_MIN, result.value.toString())
        }
        return result
    }

    suspend fun updateConflictPolicy(policy: ConflictResolutionPolicy) = put(KEY_CONFLICT_POLICY, policy.name)

    suspend fun updatePomodoroConfig(config: PomodoroConfig): ValidationResult<PomodoroConfig> {
        val result = InputValidators.validatePomodoroConfig(config)
        if (result is ValidationResult.Valid) {
            withContext(Dispatchers.IO) {
                database.transaction {
                    val now = currentEpochMillis()
                    queries.upsertSyncValue(KEY_POMODORO_WORK, config.workMinutes.toString(), now)
                    queries.upsertSyncValue(KEY_POMODORO_SHORT, config.shortBreakMinutes.toString(), now)
                    queries.upsertSyncValue(KEY_POMODORO_LONG, config.longBreakMinutes.toString(), now)
                    queries.upsertSyncValue(KEY_POMODORO_INTERVAL, config.longBreakInterval.toString(), now)
                    queries.upsertSyncValue(KEY_POMODORO_CHIME, config.finishChimeEnabled.toString(), now)
                    queries.upsertSyncValue(KEY_POMODORO_FULLSCREEN, config.defaultFullScreen.toString(), now)
                }
            }
        }
        return result
    }

    suspend fun updatePomodoroChime(enabled: Boolean) = put(KEY_POMODORO_CHIME, enabled.toString())

    suspend fun updatePomodoroDefaultFullScreen(enabled: Boolean) = put(KEY_POMODORO_FULLSCREEN, enabled.toString())

    suspend fun updateWearStartOnLists(startOnLists: Boolean) = put(KEY_WEAR_START_ON_LISTS, startOnLists.toString())

    suspend fun updateCalendarPreferences(
        showTasks: Boolean,
        showDeviceCalendars: Boolean,
        showOpenTodoCalendars: Boolean,
        enabledDeviceCalendarIds: Set<String>?
    ) = withContext(Dispatchers.IO) {
        database.transaction {
            val now = currentEpochMillis()
            queries.upsertSyncValue(KEY_CAL_SHOW_TASKS, showTasks.toString(), now)
            queries.upsertSyncValue(KEY_CAL_SHOW_DEVICE, showDeviceCalendars.toString(), now)
            queries.upsertSyncValue(KEY_CAL_SHOW_REMOTE, showOpenTodoCalendars.toString(), now)
            if (enabledDeviceCalendarIds == null) {
                queries.deleteSyncValue(KEY_CAL_ENABLED_IDS)
            } else {
                val encoded = if (enabledDeviceCalendarIds.isEmpty()) EMPTY_SET_SENTINEL
                else enabledDeviceCalendarIds.joinToString(",")
                queries.upsertSyncValue(KEY_CAL_ENABLED_IDS, encoded, now)
            }
        }
    }

    suspend fun updateModuleFlags(flags: ModuleFlags) = withContext(Dispatchers.IO) {
        database.transaction {
            val now = currentEpochMillis()
            queries.upsertSyncValue(KEY_MODULE_POMODORO, flags.pomodoroEnabled.toString(), now)
            queries.upsertSyncValue(KEY_MODULE_CALENDAR, flags.calendarLinkingEnabled.toString(), now)
            queries.upsertSyncValue(KEY_MODULE_RECURRENCE, flags.recurrenceEnabled.toString(), now)
            queries.upsertSyncValue(KEY_MODULE_WHAT_NOW, flags.whatToDoNowEnabled.toString(), now)
        }
    }

    suspend fun getOrCreateDeviceId(): String = withContext(Dispatchers.IO) {
        val existing = queries.selectSyncValue(KEY_DEVICE_ID).executeAsOneOrNull()
        if (!existing.isNullOrBlank()) {
            existing
        } else {
            val created = "doflow-${UuidGenerator.nextUuid().take(12)}"
            queries.upsertSyncValue(KEY_DEVICE_ID, created, currentEpochMillis())
            created
        }
    }

    suspend fun getSyncCursor(): Long = withContext(Dispatchers.IO) {
        queries.selectSyncValue(KEY_SYNC_CURSOR).executeAsOneOrNull()?.toLongOrNull() ?: 0L
    }

    suspend fun saveSyncCursor(cursor: Long, generation: String?, serverVersion: String?, syncedAt: Long) =
        withContext(Dispatchers.IO) {
            database.transaction {
                val now = currentEpochMillis()
                queries.upsertSyncValue(KEY_SYNC_CURSOR, cursor.toString(), now)
                queries.upsertSyncValue(KEY_LAST_SYNCED_AT, syncedAt.toString(), now)
                if (generation != null) {
                    queries.upsertSyncValue(KEY_SYNC_GENERATION, generation, now)
                }
                if (serverVersion != null) {
                    queries.upsertSyncValue(KEY_SERVER_VERSION, serverVersion, now)
                }
            }
        }

    suspend fun getLastSyncedAt(): Long? = withContext(Dispatchers.IO) {
        queries.selectSyncValue(KEY_LAST_SYNCED_AT).executeAsOneOrNull()?.toLongOrNull()
    }

    suspend fun getServerVersion(): String? = withContext(Dispatchers.IO) {
        queries.selectSyncValue(KEY_SERVER_VERSION).executeAsOneOrNull()
    }

    suspend fun getSyncGeneration(): String? = withContext(Dispatchers.IO) {
        queries.selectSyncValue(KEY_SYNC_GENERATION).executeAsOneOrNull()
    }

    suspend fun saveUserProfile(profile: UserProfile?) = withContext(Dispatchers.IO) {
        database.transaction {
            val now = currentEpochMillis()
            if (profile == null) {
                queries.deleteSyncValue(KEY_USER_ID)
                queries.deleteSyncValue(KEY_USER_NAME)
                queries.deleteSyncValue(KEY_USER_EMAIL)
                queries.deleteSyncValue(KEY_USER_ROLE)
            } else {
                queries.upsertSyncValue(KEY_USER_ID, profile.id, now)
                queries.upsertSyncValue(KEY_USER_NAME, profile.name, now)
                queries.upsertSyncValue(KEY_USER_EMAIL, profile.email, now)
                queries.upsertSyncValue(KEY_USER_ROLE, profile.role, now)
            }
        }
    }

    suspend fun getCachedUserProfile(): UserProfile? = withContext(Dispatchers.IO) {
        val id = queries.selectSyncValue(KEY_USER_ID).executeAsOneOrNull() ?: return@withContext null
        val name = queries.selectSyncValue(KEY_USER_NAME).executeAsOneOrNull().orEmpty()
        val email = queries.selectSyncValue(KEY_USER_EMAIL).executeAsOneOrNull().orEmpty()
        val role = queries.selectSyncValue(KEY_USER_ROLE).executeAsOneOrNull() ?: "member"
        UserProfile(id = id, name = name, email = email, role = role)
    }

    suspend fun resetSyncState() = withContext(Dispatchers.IO) {
        database.transaction {
            queries.deleteSyncValue(KEY_SYNC_CURSOR)
            queries.deleteSyncValue(KEY_SYNC_GENERATION)
            queries.deleteSyncValue(KEY_LAST_SYNCED_AT)
            queries.deleteSyncValue(KEY_SERVER_VERSION)
            queries.deleteSyncValue(KEY_SYNC_REPAIR_V3)
        }
    }

    suspend fun isSyncRepairV3Done(): Boolean = withContext(Dispatchers.IO) {
        queries.selectSyncValue(KEY_SYNC_REPAIR_V3).executeAsOneOrNull() == "true"
    }

    suspend fun markSyncRepairV3Done() = put(KEY_SYNC_REPAIR_V3, "true")

    private suspend fun put(key: String, value: String) = withContext(Dispatchers.IO) {
        queries.upsertSyncValue(key, value, currentEpochMillis())
    }

    private fun mapToSettings(map: Map<String, String>): AppSettings {
        val legacyStrategy = enumOrDefault(map[KEY_SYNC_STRATEGY], SyncStrategy.REALTIME)
        val bgLevel = map[KEY_BG_SYNC_LEVEL]?.let { enumOrDefault(it, BackgroundSyncLevel.BALANCED) }
            ?: BackgroundSyncLevel.fromLegacy(legacyStrategy)
        return AppSettings(
            defaultListId = map[KEY_DEFAULT_LIST_ID] ?: SmartListType.TASKS.stableId,
            themeMode = enumOrDefault(map[KEY_THEME_MODE], AppThemeMode.SYSTEM),
            language = AppLanguage.fromTag(map[KEY_LANGUAGE]),
            smartListVisibility = SmartListVisibility(
                showMyDay = map[KEY_SHOW_MY_DAY]?.toBooleanStrictOrNull() ?: true,
                showImportant = map[KEY_SHOW_IMPORTANT]?.toBooleanStrictOrNull() ?: true,
                showPlanned = map[KEY_SHOW_PLANNED]?.toBooleanStrictOrNull() ?: true,
                showAssignedToMe = map[KEY_SHOW_ASSIGNED]?.toBooleanStrictOrNull() ?: true,
                showTasks = map[KEY_SHOW_TASKS]?.toBooleanStrictOrNull() ?: true
            ),
            completionSoundEnabled = map[KEY_COMPLETION_SOUND]?.toBooleanStrictOrNull() ?: true,
            hapticsEnabled = map[KEY_HAPTICS_ENABLED]?.toBooleanStrictOrNull() ?: true,
            syncStrategy = bgLevel.toLegacySyncStrategy(),
            backgroundSyncLevel = bgLevel,
            syncWifiOnly = map[KEY_SYNC_WIFI_ONLY]?.toBooleanStrictOrNull() ?: false,
            periodicSyncIntervalMinutes = map[KEY_SYNC_INTERVAL_MIN]?.toIntOrNull()?.coerceIn(1, 1440) ?: 60,
            conflictPolicy = enumOrDefault(map[KEY_CONFLICT_POLICY], ConflictResolutionPolicy.LAST_WRITE_WINS),
            pomodoroConfig = PomodoroConfig(
                workMinutes = map[KEY_POMODORO_WORK]?.toIntOrNull()?.coerceIn(1, 180) ?: 25,
                shortBreakMinutes = map[KEY_POMODORO_SHORT]?.toIntOrNull()?.coerceIn(1, 60) ?: 5,
                longBreakMinutes = map[KEY_POMODORO_LONG]?.toIntOrNull()?.coerceIn(1, 90) ?: 15,
                longBreakInterval = map[KEY_POMODORO_INTERVAL]?.toIntOrNull()?.coerceIn(1, 12) ?: 4,
                finishChimeEnabled = map[KEY_POMODORO_CHIME]?.toBooleanStrictOrNull() ?: true,
                defaultFullScreen = map[KEY_POMODORO_FULLSCREEN]?.toBooleanStrictOrNull() ?: false
            ),
            modules = ModuleFlags(
                pomodoroEnabled = map[KEY_MODULE_POMODORO]?.toBooleanStrictOrNull() ?: true,
                calendarLinkingEnabled = map[KEY_MODULE_CALENDAR]?.toBooleanStrictOrNull() ?: true,
                recurrenceEnabled = map[KEY_MODULE_RECURRENCE]?.toBooleanStrictOrNull() ?: true,
                whatToDoNowEnabled = map[KEY_MODULE_WHAT_NOW]?.toBooleanStrictOrNull() ?: true
            ),
            showCompletedTasks = map[KEY_SHOW_COMPLETED]?.toBooleanStrictOrNull() ?: true,
            defaultSortOption = enumOrDefault(map[KEY_SORT_OPTION], TaskSortOption.MANUAL),
            overlayListId = map[KEY_OVERLAY_LIST_ID]?.takeIf { it.isNotBlank() } ?: SmartListType.MY_DAY.stableId,
            showCalendarTasks = map[KEY_CAL_SHOW_TASKS]?.toBooleanStrictOrNull() ?: true,
            showDeviceCalendars = map[KEY_CAL_SHOW_DEVICE]?.toBooleanStrictOrNull() ?: true,
            showOpenTodoCalendars = map[KEY_CAL_SHOW_REMOTE]?.toBooleanStrictOrNull() ?: true,
            enabledDeviceCalendarIds = map[KEY_CAL_ENABLED_IDS]?.let(::decodeIdSet),
            wearStartOnLists = map[KEY_WEAR_START_ON_LISTS]?.toBooleanStrictOrNull() ?: false,
            collapsedProjectIds = decodeIdSet(map[KEY_COLLAPSED_PROJECT_IDS]),
            desktopCloseBehavior = enumOrDefault(map[KEY_DESKTOP_CLOSE_BEHAVIOR], DesktopCloseBehavior.ASK),
            desktopSidebarWidthDp = map[KEY_DESKTOP_SIDEBAR_WIDTH_DP]?.toIntOrNull()?.coerceIn(200, 440) ?: 260,
            desktopDetailWidthDp = map[KEY_DESKTOP_DETAIL_WIDTH_DP]?.toIntOrNull()?.coerceIn(280, 580) ?: 340,
            appLockEnabled = map[KEY_APP_LOCK_ENABLED]?.toBooleanStrictOrNull() ?: false,
            appLockBiometricsEnabled = map[KEY_APP_LOCK_BIOMETRICS]?.toBooleanStrictOrNull() ?: true,
            appLockTimeoutMinutes = map[KEY_APP_LOCK_TIMEOUT_MIN]?.toIntOrNull()?.coerceIn(0, 60) ?: 5,
            appLockFlagSecure = map[KEY_APP_LOCK_FLAG_SECURE]?.toBooleanStrictOrNull() ?: true,
            appLockHideWidgets = map[KEY_APP_LOCK_HIDE_WIDGETS]?.toBooleanStrictOrNull() ?: false
        )
    }

    private fun decodeIdSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank() || raw == EMPTY_SET_SENTINEL) return emptySet()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(raw: String?, default: E): E {
        return enumValues<E>().firstOrNull { it.name == raw } ?: default
    }

    companion object {
        private const val KEY_DEFAULT_LIST_ID = "pref_default_list_id"
        private const val KEY_THEME_MODE = "pref_theme_mode"
        private const val KEY_LANGUAGE = "pref_language"
        private const val KEY_SHOW_MY_DAY = "pref_show_my_day"
        private const val KEY_SHOW_IMPORTANT = "pref_show_important"
        private const val KEY_SHOW_PLANNED = "pref_show_planned"
        private const val KEY_SHOW_ASSIGNED = "pref_show_assigned"
        private const val KEY_SHOW_TASKS = "pref_show_tasks"
        private const val KEY_COMPLETION_SOUND = "pref_completion_sound"
        private const val KEY_HAPTICS_ENABLED = "pref_haptics_enabled"
        private const val KEY_SHOW_COMPLETED = "pref_show_completed"
        private const val KEY_SORT_OPTION = "pref_sort_option"
        private const val KEY_OVERLAY_LIST_ID = "pref_overlay_list_id"
        private const val KEY_SYNC_STRATEGY = "pref_sync_strategy"
        private const val KEY_BG_SYNC_LEVEL = "pref_bg_sync_level"
        private const val KEY_SYNC_WIFI_ONLY = "pref_sync_wifi_only"
        private const val KEY_SYNC_INTERVAL_MIN = "pref_sync_interval_min"
        private const val KEY_DESKTOP_CLOSE_BEHAVIOR = "pref_desktop_close_behavior"
        private const val KEY_DESKTOP_SIDEBAR_WIDTH_DP = "pref_desktop_sidebar_width_dp"
        private const val KEY_DESKTOP_DETAIL_WIDTH_DP = "pref_desktop_detail_width_dp"
        private const val KEY_APP_LOCK_ENABLED = "pref_app_lock_enabled"
        private const val KEY_APP_LOCK_BIOMETRICS = "pref_app_lock_biometrics"
        private const val KEY_APP_LOCK_TIMEOUT_MIN = "pref_app_lock_timeout_min"
        private const val KEY_APP_LOCK_FLAG_SECURE = "pref_app_lock_flag_secure"
        private const val KEY_APP_LOCK_HIDE_WIDGETS = "pref_app_lock_hide_widgets"
        private const val KEY_COLLAPSED_PROJECT_IDS = "pref_collapsed_project_ids"
        private const val KEY_CONFLICT_POLICY = "pref_conflict_policy"
        private const val KEY_POMODORO_WORK = "pref_pomodoro_work"
        private const val KEY_POMODORO_SHORT = "pref_pomodoro_short"
        private const val KEY_POMODORO_LONG = "pref_pomodoro_long"
        private const val KEY_POMODORO_INTERVAL = "pref_pomodoro_interval"
        private const val KEY_POMODORO_CHIME = "pref_pomodoro_chime"
        private const val KEY_POMODORO_FULLSCREEN = "pref_pomodoro_default_fullscreen"
        private const val KEY_CAL_SHOW_TASKS = "pref_cal_show_tasks"
        private const val KEY_CAL_SHOW_DEVICE = "pref_cal_show_device"
        private const val KEY_CAL_SHOW_REMOTE = "pref_cal_show_remote"
        private const val KEY_CAL_ENABLED_IDS = "pref_cal_enabled_ids"
        private const val KEY_WEAR_START_ON_LISTS = "pref_wear_start_on_lists"
        private const val EMPTY_SET_SENTINEL = "__NONE__"
        private const val KEY_MODULE_POMODORO = "pref_module_pomodoro"
        private const val KEY_MODULE_CALENDAR = "pref_module_calendar"
        private const val KEY_MODULE_RECURRENCE = "pref_module_recurrence"
        private const val KEY_MODULE_WHAT_NOW = "pref_module_what_to_do_now"
        private const val KEY_DEVICE_ID = "sync_device_id"
        private const val KEY_SYNC_CURSOR = "sync_cursor"
        private const val KEY_SYNC_GENERATION = "sync_generation"
        private const val KEY_LAST_SYNCED_AT = "sync_last_synced_at"
        private const val KEY_SERVER_VERSION = "sync_server_version"
        private const val KEY_SYNC_REPAIR_V3 = "sync_repair_v3_done"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_ROLE = "user_role"
    }
}
