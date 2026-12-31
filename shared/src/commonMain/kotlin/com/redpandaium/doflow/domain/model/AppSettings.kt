package com.redpandaium.doflow.domain.model

enum class AppThemeMode {
    LIGHT,
    DARK,
    SYSTEM
}

enum class AppLanguage(
    val tag: String,
    val nativeName: String,
    val isRtl: Boolean = false
) {
    ENGLISH("en", "English"),
    SPANISH("es", "Español"),
    CHINESE_SIMPLIFIED("zh", "简体中文"),
    FRENCH("fr", "Français"),
    GERMAN("de", "Deutsch"),
    PORTUGUESE("pt", "Português"),
    JAPANESE("ja", "日本語"),
    ARABIC("ar", "العربية", isRtl = true),
    HINDI("hi", "हिन्दी"),
    ITALIAN("it", "Italiano");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: ENGLISH
    }
}

enum class TaskSortOption {
    MANUAL,
    DUE_DATE,
    PRIORITY,
    ALPHABETICAL,
    CREATED_DATE
}

data class SmartListVisibility(
    val showMyDay: Boolean = true,
    val showImportant: Boolean = true,
    val showPlanned: Boolean = true,
    val showAssignedToMe: Boolean = true,
    val showTasks: Boolean = true
)

data class ModuleFlags(
    val pomodoroEnabled: Boolean = true,
    val calendarLinkingEnabled: Boolean = true,
    val recurrenceEnabled: Boolean = true,
    val whatToDoNowEnabled: Boolean = true
)

data class AppSettings(
    val defaultListId: String = SmartListType.TASKS.stableId,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val smartListVisibility: SmartListVisibility = SmartListVisibility(),
    val completionSoundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val syncStrategy: SyncStrategy = SyncStrategy.REALTIME,
    val backgroundSyncLevel: BackgroundSyncLevel = BackgroundSyncLevel.BALANCED,
    val syncWifiOnly: Boolean = false,
    val periodicSyncIntervalMinutes: Int = 60,
    val conflictPolicy: ConflictResolutionPolicy = ConflictResolutionPolicy.LAST_WRITE_WINS,
    val pomodoroConfig: PomodoroConfig = PomodoroConfig(),
    val modules: ModuleFlags = ModuleFlags(),
    val showCompletedTasks: Boolean = true,
    val defaultSortOption: TaskSortOption = TaskSortOption.MANUAL,
    val overlayListId: String = SmartListType.MY_DAY.stableId,
    val showCalendarTasks: Boolean = true,
    val showDeviceCalendars: Boolean = true,
    val showOpenTodoCalendars: Boolean = true,
    val enabledDeviceCalendarIds: Set<String>? = null,
    val wearStartOnLists: Boolean = false,
    val collapsedProjectIds: Set<String> = emptySet(),
    val desktopCloseBehavior: DesktopCloseBehavior = DesktopCloseBehavior.ASK,
    val desktopSidebarWidthDp: Int = 260,
    val desktopDetailWidthDp: Int = 340,
    val appLockEnabled: Boolean = false,
    val appLockBiometricsEnabled: Boolean = true,
    val appLockTimeoutMinutes: Int = 5,
    val appLockFlagSecure: Boolean = true,
    val appLockHideWidgets: Boolean = false
)

data class WorkspaceInfo(
    val id: String,
    val name: String,
    val colorHex: String = "#3B82F6",
    val isDefault: Boolean = false
)

data class DebugLogItem(
    val id: Long,
    val level: String,
    val tag: String,
    val message: String,
    val createdAt: Long
)
