package com.redpandaium.doflow.domain.model

enum class PomodoroMode {
    FOCUS,
    SHORT_BREAK,
    LONG_BREAK
}

data class PomodoroConfig(
    val workMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val longBreakInterval: Int = 4,
    val finishChimeEnabled: Boolean = true,
    val defaultFullScreen: Boolean = false
)

data class PomodoroSessionItem(
    val id: String,
    val taskId: String? = null,
    val projectId: String? = null,
    val mode: PomodoroMode,
    val plannedMinutes: Int,
    val actualSeconds: Int = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val completed: Boolean = false,
    val remoteTimeEntryId: String? = null,
    val note: String = "",
    val synced: Boolean = false
)

data class PomodoroTimerState(
    val activeTaskId: String? = null,
    val activeTaskTitle: String? = null,
    val activeTaskEstimateMinutes: Int? = null,
    val mode: PomodoroMode = PomodoroMode.FOCUS,
    val isRunning: Boolean = false,
    val remainingSeconds: Int = 25 * 60,
    val totalSeconds: Int = 25 * 60,
    val completedFocusSessions: Int = 0,
    val activeSessionId: String? = null,
    val sessionStartedAt: Long? = null,
    val todayFocusMinutes: Int = 0,
    val finishChimeEnabled: Boolean = true
)
