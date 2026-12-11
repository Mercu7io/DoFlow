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
    private var activeProjectId: String? = null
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
                if (!_state.value.isRunning && _state.value.sessionStartedAt == null) {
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

    fun bindTask(taskId: String?, taskTitle: String?, projectId: String?) {
        activeProjectId = projectId
        _state.value = _state.value.copy(
            activeTaskId = taskId,
            activeTaskTitle = taskTitle
        )
    }

    fun switchMode(mode: PomodoroMode) {
        tickJob?.cancel()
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
        _state.value = current.copy(isRunning = true, sessionStartedAt = startedAt)
        startTicker()
    }

    fun pause() {
        tickJob?.cancel()
        _state.value = _state.value.copy(isRunning = false)
    }

    fun reset() {
        tickJob?.cancel()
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
        tickJob = scope.launch {
            while (_state.value.isRunning && _state.value.remainingSeconds > 0) {
                delay(1000L)
                val current = _state.value
                if (!current.isRunning) break
                val next = (current.remainingSeconds - 1).coerceAtLeast(0)
                _state.value = current.copy(remainingSeconds = next)
                if (next == 0) {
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
        PomodoroMode.FOCUS -> config.workMinutes * 60
        PomodoroMode.SHORT_BREAK -> config.shortBreakMinutes * 60
        PomodoroMode.LONG_BREAK -> config.longBreakMinutes * 60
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
