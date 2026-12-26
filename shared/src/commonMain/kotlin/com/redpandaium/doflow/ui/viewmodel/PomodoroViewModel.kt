package com.redpandaium.doflow.ui.viewmodel

import com.redpandaium.doflow.data.repository.PomodoroRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.domain.model.PomodoroConfig
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.domain.model.PomodoroSessionItem
import com.redpandaium.doflow.domain.model.PomodoroTimerState
import com.redpandaium.doflow.platform.SoundEffects
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PomodoroViewModel(
    private val pomodoroRepository: PomodoroRepository,
    private val settingsRepository: SettingsRepository,
    private val soundEffects: SoundEffects
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var config = PomodoroConfig()
    private var tickJob: Job? = null
    private var targetEndEpochMs: Long? = null
    private var activeProjectId: String? = null
    private var activeTaskEstimateMinutes: Int? = null
    private var pendingChimeWrites = 0
    private val chimeWriteMutex = Mutex()

    private val _state = MutableStateFlow(PomodoroTimerState())
    val state: StateFlow<PomodoroTimerState> = _state.asStateFlow()

    val recentSessions: StateFlow<List<PomodoroSessionItem>> = pomodoroRepository.observeRecentSessions()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch {
            settingsRepository.observeSettings().collectLatest { settings ->
                val effectiveChime = if (pendingChimeWrites > 0) {
                    _state.value.finishChimeEnabled
                } else {
                    settings.pomodoroConfig.finishChimeEnabled
                }
                config = settings.pomodoroConfig.copy(finishChimeEnabled = effectiveChime)
                val shouldUpdateClockFromSettings = !_state.value.isRunning &&
                    _state.value.sessionStartedAt == null &&
                    (_state.value.mode != PomodoroMode.FOCUS || activeTaskEstimateMinutes == null)
                if (shouldUpdateClockFromSettings) {
                    val sec = durationSecondsFor(_state.value.mode)
                    _state.value = _state.value.copy(
                        remainingSeconds = sec,
                        totalSeconds = sec,
                        finishChimeEnabled = effectiveChime
                    )
                } else {
                    _state.value = _state.value.copy(finishChimeEnabled = effectiveChime)
                }
            }
        }
        scope.launch {
            pomodoroRepository.observeTodayFocusMinutes().collectLatest { mins ->
                _state.value = _state.value.copy(todayFocusMinutes = mins)
            }
        }
    }

    fun bindTask(
        taskId: String?,
        taskTitle: String?,
        projectId: String?,
        estimateMinutes: Int? = null
    ) {
        val sanitizedEstimate = estimateMinutes?.takeIf { it in 1..180 }
        val taskChanged = _state.value.activeTaskId != taskId
        val estimateChanged = activeTaskEstimateMinutes != sanitizedEstimate
        activeProjectId = projectId
        activeTaskEstimateMinutes = sanitizedEstimate

        val cur = _state.value
        val shouldRefreshFocusClock = !cur.isRunning &&
            cur.sessionStartedAt == null &&
            cur.mode == PomodoroMode.FOCUS &&
            (taskChanged || estimateChanged)

        if (shouldRefreshFocusClock) {
            val sec = durationSecondsFor(PomodoroMode.FOCUS)
            _state.value = cur.copy(
                activeTaskId = taskId,
                activeTaskTitle = taskTitle,
                activeTaskEstimateMinutes = sanitizedEstimate,
                remainingSeconds = sec,
                totalSeconds = sec
            )
        } else {
            _state.value = cur.copy(
                activeTaskId = taskId,
                activeTaskTitle = taskTitle,
                activeTaskEstimateMinutes = sanitizedEstimate
            )
        }
    }

    /**
     * Updates the active task's focus timer duration only (synced to OpenTodo estimate_minutes).
     * Global defaults remain controlled exclusively from Settings.
     */
    fun setTaskFocusDurationMinutes(
        minutes: Int?,
        onPersistEstimate: ((taskId: String, estimateMinutes: Int?) -> Unit)? = null
    ): Boolean {
        if (minutes != null && minutes !in 1..180) return false
        tickJob?.cancel()
        targetEndEpochMs = null
        activeTaskEstimateMinutes = minutes
        val sec = durationSecondsFor(PomodoroMode.FOCUS)
        val cur = _state.value
        _state.value = cur.copy(
            mode = PomodoroMode.FOCUS,
            isRunning = false,
            remainingSeconds = sec,
            totalSeconds = sec,
            activeTaskEstimateMinutes = minutes,
            sessionStartedAt = null
        )
        val tid = cur.activeTaskId
        if (tid != null) {
            onPersistEstimate?.invoke(tid, minutes)
        }
        return true
    }

    fun switchMode(mode: PomodoroMode) {
        tickJob?.cancel()
        targetEndEpochMs = null
        val sec = durationSecondsFor(mode)
        _state.value = _state.value.copy(
            mode = mode,
            isRunning = false,
            remainingSeconds = sec,
            totalSeconds = sec,
            sessionStartedAt = null
        )
    }

    fun startOrResume() {
        val current = _state.value
        if (current.isRunning) return
        val startedAt = current.sessionStartedAt ?: currentEpochMillis()
        targetEndEpochMs = currentEpochMillis() + current.remainingSeconds * 1000L
        _state.value = current.copy(isRunning = true, sessionStartedAt = startedAt)
        startTicker()
    }

    fun pause() {
        tickJob?.cancel()
        val endMs = targetEndEpochMs
        targetEndEpochMs = null
        val remaining = if (endMs != null) {
            computeRemainingSeconds(endMs, currentEpochMillis())
        } else {
            _state.value.remainingSeconds
        }
        _state.value = _state.value.copy(isRunning = false, remainingSeconds = remaining)
    }

    fun reset() {
        tickJob?.cancel()
        targetEndEpochMs = null
        val sec = durationSecondsFor(_state.value.mode)
        _state.value = _state.value.copy(
            isRunning = false,
            remainingSeconds = sec,
            totalSeconds = sec,
            sessionStartedAt = null
        )
    }

    fun toggleFinishChime() {
        val next = !_state.value.finishChimeEnabled
        pendingChimeWrites += 1
        config = config.copy(finishChimeEnabled = next)
        _state.value = _state.value.copy(finishChimeEnabled = next)
        scope.launch {
            try {
                chimeWriteMutex.withLock {
                    settingsRepository.updatePomodoroChime(next)
                }
            } finally {
                pendingChimeWrites = (pendingChimeWrites - 1).coerceAtLeast(0)
            }
        }
    }

    fun finishAndLogCurrentSession() {
        val current = _state.value
        val elapsed = (current.totalSeconds - current.remainingSeconds).coerceAtLeast(0)
        val startedAt = current.sessionStartedAt ?: currentEpochMillis()
        tickJob?.cancel()
        targetEndEpochMs = null
        scope.launch {
            pomodoroRepository.recordSession(
                taskId = current.activeTaskId,
                projectId = activeProjectId,
                mode = current.mode,
                plannedMinutes = current.totalSeconds / 60,
                actualSeconds = elapsed,
                startedAt = startedAt,
                endedAt = currentEpochMillis(),
                completed = elapsed >= current.totalSeconds
            )
        }
        advanceAfterCompletion(completedNaturally = false)
    }

    private fun startTicker() {
        tickJob?.cancel()
        val endMs = targetEndEpochMs ?: (currentEpochMillis() + _state.value.remainingSeconds * 1000L).also {
            targetEndEpochMs = it
        }
        tickJob = scope.launch {
            while (_state.value.isRunning) {
                delay(250L)
                val current = _state.value
                if (!current.isRunning) break
                val next = computeRemainingSeconds(endMs, currentEpochMillis())
                if (next != current.remainingSeconds) {
                    _state.value = current.copy(remainingSeconds = next)
                }
                if (next == 0) {
                    targetEndEpochMs = null
                    onTimerFinished()
                    break
                }
            }
        }
    }

    private suspend fun onTimerFinished() {
        val current = _state.value
        val startedAt = current.sessionStartedAt ?: currentEpochMillis()
        pomodoroRepository.recordSession(
            taskId = current.activeTaskId,
            projectId = activeProjectId,
            mode = current.mode,
            plannedMinutes = current.totalSeconds / 60,
            actualSeconds = current.totalSeconds,
            startedAt = startedAt,
            endedAt = currentEpochMillis(),
            completed = true
        )
        if (config.finishChimeEnabled) {
            soundEffects.playCompletionChime()
        }
        advanceAfterCompletion(completedNaturally = true)
    }

    private fun advanceAfterCompletion(completedNaturally: Boolean) {
        val current = _state.value
        val nextFocusCount = if (current.mode == PomodoroMode.FOCUS && completedNaturally) {
            current.completedFocusSessions + 1
        } else {
            current.completedFocusSessions
        }
        val nextMode = when (current.mode) {
            PomodoroMode.FOCUS -> {
                if (nextFocusCount > 0 && nextFocusCount % config.longBreakInterval == 0) {
                    PomodoroMode.LONG_BREAK
                } else {
                    PomodoroMode.SHORT_BREAK
                }
            }
            PomodoroMode.SHORT_BREAK, PomodoroMode.LONG_BREAK -> PomodoroMode.FOCUS
        }
        val sec = durationSecondsFor(nextMode)
        _state.value = current.copy(
            mode = nextMode,
            isRunning = false,
            remainingSeconds = sec,
            totalSeconds = sec,
            completedFocusSessions = nextFocusCount,
            sessionStartedAt = null
        )
    }

    private fun durationSecondsFor(mode: PomodoroMode): Int = when (mode) {
        PomodoroMode.FOCUS -> (activeTaskEstimateMinutes ?: config.workMinutes).coerceIn(1, 180) * 60
        PomodoroMode.SHORT_BREAK -> config.shortBreakMinutes * 60
        PomodoroMode.LONG_BREAK -> config.longBreakMinutes * 60
    }

    internal companion object {
        fun computeRemainingSeconds(targetEndEpochMs: Long, nowEpochMs: Long): Int {
            val remainingMs = (targetEndEpochMs - nowEpochMs).coerceAtLeast(0L)
            return ((remainingMs + 999L) / 1000L).toInt()
        }
    }

    fun clear() {
        tickJob?.cancel()
        scope.cancel()
    }

    internal suspend fun clearAndJoin() {
        tickJob?.cancel()
        scope.cancelAndAwaitChildren()
    }
}
