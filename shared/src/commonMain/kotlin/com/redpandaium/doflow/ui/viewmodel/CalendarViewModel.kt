package com.redpandaium.doflow.ui.viewmodel

import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.AppSettings
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.DeviceCalendarInfo
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.util.DateHelpers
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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

class CalendarViewModel(
    private val taskRepository: TaskRepository,
    private val syncEngine: DeltaSyncEngine,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefsMutex = Mutex()

    private val initialToday = DateHelpers.today()
    private val _selectedDate = MutableStateFlow(initialToday)
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _displayedYearMonth = MutableStateFlow(initialToday.year to initialToday.month.number)
    val displayedYearMonth: StateFlow<Pair<Int, Int>> = _displayedYearMonth.asStateFlow()

    private val _remoteEvents = MutableStateFlow<List<CalendarEventItem>>(emptyList())
    val remoteEvents: StateFlow<List<CalendarEventItem>> = _remoteEvents.asStateFlow()

    private val _deviceCalendars = MutableStateFlow<List<DeviceCalendarInfo>>(emptyList())
    val deviceCalendars: StateFlow<List<DeviceCalendarInfo>> = _deviceCalendars.asStateFlow()

    private val _deviceEvents = MutableStateFlow<List<CalendarEventItem>>(emptyList())
    val deviceEvents: StateFlow<List<CalendarEventItem>> = _deviceEvents.asStateFlow()

    val scheduledTasks: StateFlow<List<TaskItem>> = taskRepository.observeScheduledTasks()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val settings: StateFlow<AppSettings> = settingsRepository.observeSettings()
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    fun selectDate(date: LocalDate) {
        if (_selectedDate.value != date) {
            _selectedDate.value = date
        }
        val ym = date.year to date.month.number
        if (_displayedYearMonth.value != ym) {
            _displayedYearMonth.value = ym
        }
    }

    fun selectDateIso(dateIso: String): Boolean {
        val parsed = DateHelpers.parseIsoDateOrNull(dateIso) ?: return false
        selectDate(parsed)
        return true
    }

    fun stepMonth(delta: Int) {
        val (year, month) = _displayedYearMonth.value
        val zeroBased = year * 12 + (month - 1) + delta
        val nextYear = zeroBased.floorDiv(12)
        val nextMonth = zeroBased.mod(12) + 1
        _displayedYearMonth.value = nextYear to nextMonth
    }

    fun jumpToToday() {
        val t = DateHelpers.today()
        _selectedDate.value = t
        _displayedYearMonth.value = t.year to t.month.number
    }

    fun refreshRemoteEvents() {
        scope.launch {
            _remoteEvents.value = syncEngine.fetchCalendarEvents()
        }
    }

    fun updateDeviceCalendarData(
        calendars: List<DeviceCalendarInfo>,
        events: List<CalendarEventItem>
    ) {
        _deviceCalendars.value = calendars
        _deviceEvents.value = events
    }

    fun setShowCalendarTasks(show: Boolean) {
        updatePreferences { cur ->
            settingsRepository.updateCalendarPreferences(
                showTasks = show,
                showDeviceCalendars = cur.showDeviceCalendars,
                showOpenTodoCalendars = cur.showOpenTodoCalendars,
                enabledDeviceCalendarIds = cur.enabledDeviceCalendarIds
            )
        }
    }

    fun setShowOpenTodoCalendars(show: Boolean) {
        updatePreferences { cur ->
            settingsRepository.updateCalendarPreferences(
                showTasks = cur.showCalendarTasks,
                showDeviceCalendars = cur.showDeviceCalendars,
                showOpenTodoCalendars = show,
                enabledDeviceCalendarIds = cur.enabledDeviceCalendarIds
            )
        }
    }

    fun setShowDeviceCalendars(show: Boolean) {
        updatePreferences { cur ->
            settingsRepository.updateCalendarPreferences(
                showTasks = cur.showCalendarTasks,
                showDeviceCalendars = show,
                showOpenTodoCalendars = cur.showOpenTodoCalendars,
                enabledDeviceCalendarIds = cur.enabledDeviceCalendarIds
            )
        }
    }

    fun toggleDeviceCalendarEnabled(calendarId: String) {
        val allIds = _deviceCalendars.value.map { it.id }.toSet()
        updatePreferences { cur ->
            val currentEnabled = cur.enabledDeviceCalendarIds ?: allIds
            val nextEnabled = if (calendarId in currentEnabled) {
                currentEnabled - calendarId
            } else {
                currentEnabled + calendarId
            }
            settingsRepository.updateCalendarPreferences(
                showTasks = cur.showCalendarTasks,
                showDeviceCalendars = cur.showDeviceCalendars,
                showOpenTodoCalendars = cur.showOpenTodoCalendars,
                enabledDeviceCalendarIds = nextEnabled
            )
        }
    }

    private inline fun updatePreferences(crossinline block: suspend (AppSettings) -> Unit) {
        scope.launch {
            prefsMutex.withLock {
                block(settingsRepository.getSettings())
            }
        }
    }

    fun createTaskOnDate(title: String, dateIso: String, onDone: () -> Unit = {}) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            val defaultProject = settings.value.defaultListId.let { defId ->
                if (com.redpandaium.doflow.domain.model.SmartListType.fromStableId(defId) == null &&
                    !defId.startsWith("view:")
                ) defId else null
            }
            taskRepository.createTask(
                title = trimmed,
                projectId = defaultProject,
                dueDate = dateIso
            )
            onDone()
        }
    }

    fun clear() {
        scope.cancel()
    }

    internal suspend fun clearAndJoin() = scope.cancelAndAwaitChildren()
}
