package com.redpandaium.doflow.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.redpandaium.doflow.DoFlowApplication
import com.redpandaium.doflow.MainActivity
import com.redpandaium.doflow.R
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.calendar.CalendarAgendaBuilder
import com.redpandaium.doflow.domain.calendar.CalendarAgendaEntry
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.platform.SoundEffects
import com.redpandaium.doflow.platform.queryAndroidDeviceEvents
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.cal_all_day
import com.redpandaium.doflow.resources.cal_empty_day
import com.redpandaium.doflow.resources.cal_title
import com.redpandaium.doflow.resources.due_today
import com.redpandaium.doflow.resources.due_tomorrow
import com.redpandaium.doflow.resources.widget_locked_message
import com.redpandaium.doflow.resources.widget_quick_add
import com.redpandaium.doflow.resources.widget_refresh
import com.redpandaium.doflow.util.DateHelpers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.jetbrains.compose.resources.getString
import org.koin.core.context.GlobalContext
import java.time.LocalDate

internal sealed interface ScheduleWidgetRow {
    val stableId: Long

    data class DateHeader(
        val dateIso: String,
        val formattedDateLabel: String,
        val isToday: Boolean,
        val isOverdue: Boolean,
        val count: Int,
        override val stableId: Long = stableHash("hdr_$dateIso")
    ) : ScheduleWidgetRow

    data class TaskRow(
        val dayIso: String,
        val task: TaskItem,
        val detailsText: String,
        override val stableId: Long = stableHash("tsk_${dayIso}_${task.id}")
    ) : ScheduleWidgetRow

    data class EventRow(
        val dayIso: String,
        val event: CalendarEventItem,
        val detailsText: String,
        override val stableId: Long = stableHash("evt_${dayIso}_${event.id}")
    ) : ScheduleWidgetRow
}

private fun stableHash(key: String): Long {
    var h = -3750763034362895579L
    for (ch in key) {
        h = h xor ch.code.toLong()
        h *= 1099511628211L
    }
    return h
}

internal object ScheduleWidgetFeedBuilder {

    fun buildFeedRows(
        today: LocalDate,
        tomorrow: LocalDate,
        todayLabel: String,
        tomorrowLabel: String,
        allDayLabel: String,
        tasks: List<TaskItem>,
        events: List<CalendarEventItem>,
        maxRows: Int = 80
    ): List<ScheduleWidgetRow> {
        val openTasks = tasks.filter { !it.isCompleted }
        val todayIso = today.toString()
        val tomorrowIso = tomorrow.toString()
        val timelineDays = CalendarAgendaBuilder.buildTimelineDays(openTasks, events)
            .filter { day ->
                day.dateIso >= todayIso || day.entries.any { it is CalendarAgendaEntry.TaskEntry }
            }

        val rows = ArrayList<ScheduleWidgetRow>(minOf(maxRows, timelineDays.size * 3))
        for (day in timelineDays) {
            if (rows.size >= maxRows) break
            val dayIso = day.dateIso
            val dayEntries = if (dayIso < todayIso) {
                day.entries.filterIsInstance<CalendarAgendaEntry.TaskEntry>()
            } else {
                day.entries
            }
            if (dayEntries.isEmpty()) continue

            val formattedBase = DateHelpers.formatShortIsoDate(dayIso)
            val dateLabel = when (dayIso) {
                todayIso -> "$formattedBase ($todayLabel)"
                tomorrowIso -> "$formattedBase ($tomorrowLabel)"
                else -> formattedBase
            }

            rows += ScheduleWidgetRow.DateHeader(
                dateIso = dayIso,
                formattedDateLabel = dateLabel,
                isToday = dayIso == todayIso,
                isOverdue = dayIso < todayIso,
                count = dayEntries.size
            )

            for (entry in dayEntries) {
                if (rows.size >= maxRows) break
                when (entry) {
                    is CalendarAgendaEntry.TaskEntry -> {
                        val t = entry.task
                        val parts = ArrayList<String>(3)
                        t.dueTime?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                        t.projectName?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                        if (t.totalSteps > 0) parts.add("${t.completedSteps}/${t.totalSteps}")
                        rows += ScheduleWidgetRow.TaskRow(
                            dayIso = dayIso,
                            task = t,
                            detailsText = parts.joinToString(" • ")
                        )
                    }
                    is CalendarAgendaEntry.EventEntry -> {
                        val ev = entry.event
                        val timeText = if (ev.allDay) {
                            allDayLabel
                        } else {
                            listOfNotNull(ev.startTime, ev.endTime).joinToString(" – ")
                        }
                        val calName = ev.calendarDisplayName?.takeIf { it.isNotBlank() }
                        val details = listOfNotNull(
                            timeText.takeIf { it.isNotBlank() },
                            calName
                        ).joinToString(" • ")
                        rows += ScheduleWidgetRow.EventRow(
                            dayIso = dayIso,
                            event = ev,
                            detailsText = details
                        )
                    }
                }
            }
        }
        return rows
    }
}

class DoFlowScheduleWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        DoFlowApplication.ensureKoinStarted(context)
        val koin = GlobalContext.get()
        val taskRepository = koin.get<TaskRepository>()
        val settingsRepository = koin.get<SettingsRepository>()

        val strings = coroutineScope {
            val titleDeferred = async { getString(Res.string.cal_title) }
            val emptyDeferred = async { getString(Res.string.cal_empty_day) }
            val lockedDeferred = async { getString(Res.string.widget_locked_message) }
            val todayDeferred = async { getString(Res.string.due_today) }
            val tomorrowDeferred = async { getString(Res.string.due_tomorrow) }
            val allDayDeferred = async { getString(Res.string.cal_all_day) }
            val refreshDeferred = async { getString(Res.string.widget_refresh) }
            val quickAddDeferred = async { getString(Res.string.widget_quick_add) }
            val hideLocked = settingsRepository.getSettings().let { it.appLockEnabled && it.appLockHideWidgets }
            ScheduleWidgetStrings(
                title = titleDeferred.await(),
                emptyText = if (hideLocked) lockedDeferred.await() else emptyDeferred.await(),
                todayLabel = todayDeferred.await(),
                tomorrowLabel = tomorrowDeferred.await(),
                allDayLabel = allDayDeferred.await(),
                refreshDesc = refreshDeferred.await(),
                quickAddDesc = quickAddDeferred.await()
            )
        }

        val initialState = loadScheduleState(context, strings, taskRepository, settingsRepository)

        provideContent {
            val changeVersion by WidgetConfigStore.changeVersion.collectAsState()
            var state by remember { mutableStateOf(initialState) }
            var lastSeenVersion by remember { mutableStateOf(changeVersion) }

            LaunchedEffect(changeVersion) {
                if (changeVersion == lastSeenVersion) return@LaunchedEffect
                lastSeenVersion = changeVersion
                state = loadScheduleState(context, strings, taskRepository, settingsRepository)
            }

            GlanceTheme {
                ScheduleWidgetBody(
                    state = state,
                    strings = strings,
                    context = context
                )
            }
        }
    }

    private suspend fun loadScheduleState(
        context: Context,
        strings: ScheduleWidgetStrings,
        taskRepository: TaskRepository,
        settingsRepository: SettingsRepository
    ): ScheduleWidgetUiState {
        val settings = settingsRepository.getSettings()
        val isDark = WidgetThemeAndHelpers.resolveIsDark(context, settings.themeMode)
        if (settings.appLockEnabled && settings.appLockHideWidgets) {
            return ScheduleWidgetUiState(
                isDark = isDark,
                defaultListId = settings.defaultListId,
                todayIso = LocalDate.now().toString(),
                rows = emptyList()
            )
        }
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)

        val tasks = if (settings.showCalendarTasks) {
            taskRepository.getScheduledTasksSnapshot()
        } else {
            emptyList()
        }
        val events = if (settings.showDeviceCalendars) {
            val startMs = DateHelpers.isoDayStartMillis(today.toString())
            val endMs = DateHelpers.isoDayStartMillis(today.plusDays(365).toString())
            queryAndroidDeviceEvents(context, startMs, endMs, settings.enabledDeviceCalendarIds)
        } else {
            emptyList()
        }

        val rows = ScheduleWidgetFeedBuilder.buildFeedRows(
            today = today,
            tomorrow = tomorrow,
            todayLabel = strings.todayLabel,
            tomorrowLabel = strings.tomorrowLabel,
            allDayLabel = strings.allDayLabel,
            tasks = tasks,
            events = events
        )
        return ScheduleWidgetUiState(
            isDark = isDark,
            defaultListId = settings.defaultListId,
            todayIso = today.toString(),
            rows = rows
        )
    }
}

private data class ScheduleWidgetStrings(
    val title: String,
    val emptyText: String,
    val todayLabel: String,
    val tomorrowLabel: String,
    val allDayLabel: String,
    val refreshDesc: String,
    val quickAddDesc: String
)

private data class ScheduleWidgetUiState(
    val isDark: Boolean,
    val defaultListId: String,
    val todayIso: String,
    val rows: List<ScheduleWidgetRow>
)

@Composable
private fun ScheduleWidgetBody(
    state: ScheduleWidgetUiState,
    strings: ScheduleWidgetStrings,
    context: Context
) {
    val palette = WidgetThemeAndHelpers.buildPalette(state.isDark, opacityPercent = 88)
    val openCalendarIntent = WidgetThemeAndHelpers.openCalendarIntent(context, state.todayIso)
    val quickAddIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_WIDGET_LIST_ID, state.defaultListId)
        data = Uri.parse("doflow://widget/quickadd/${state.defaultListId}")
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(18.dp)
            .background(ColorProvider(palette.cardBg))
            .clickable(actionStartActivity(openCalendarIntent))
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ColorProvider(palette.headerBg))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(openCalendarIntent)),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_app_logo),
                    contentDescription = null,
                    modifier = GlanceModifier.size(22.dp)
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Text(
                    text = strings.title,
                    style = TextStyle(
                        color = ColorProvider(palette.primaryText),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

            Box(
                modifier = GlanceModifier
                    .size(32.dp)
                    .cornerRadius(16.dp)
                    .clickable(actionRunCallback<RefreshScheduleWidgetAction>()),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                    contentDescription = strings.refreshDesc,
                    colorFilter = ColorFilter.tint(ColorProvider(palette.primaryText)),
                    modifier = GlanceModifier.size(18.dp)
                )
            }

            Box(
                modifier = GlanceModifier
                    .size(32.dp)
                    .cornerRadius(16.dp)
                    .clickable(actionStartActivity(quickAddIntent)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_add),
                    contentDescription = strings.quickAddDesc,
                    colorFilter = ColorFilter.tint(ColorProvider(palette.primaryText)),
                    modifier = GlanceModifier.size(20.dp)
                )
            }
        }

        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ColorProvider(palette.dividerColor))
        ) {}

        if (state.rows.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionStartActivity(openCalendarIntent))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.emptyText,
                    style = TextStyle(
                        color = ColorProvider(palette.secondaryText),
                        fontSize = 14.sp
                    )
                )
            }
        } else {
            LazyColumn(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp)
            ) {
                items(state.rows, itemId = { it.stableId }) { row ->
                    when (row) {
                        is ScheduleWidgetRow.DateHeader -> {
                            val headerIntent = WidgetThemeAndHelpers.openCalendarIntent(context, row.dateIso)
                            val labelColor = when {
                                row.isOverdue -> palette.urgentColor
                                row.isToday -> palette.accentColor
                                else -> palette.primaryText
                            }
                            Row(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .clickable(actionStartActivity(headerIntent))
                                    .padding(horizontal = 4.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Text(
                                    text = row.formattedDateLabel,
                                    style = TextStyle(
                                        color = ColorProvider(labelColor),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    modifier = GlanceModifier.defaultWeight()
                                )
                                Text(
                                    text = row.count.toString(),
                                    style = TextStyle(
                                        color = ColorProvider(palette.secondaryText),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            }
                        }

                        is ScheduleWidgetRow.TaskRow -> {
                            val task = row.task
                            val isImportant = task.isImportant || task.priority <= 2
                            val listId = task.projectId ?: SmartListType.TASKS.stableId
                            val openTaskIntent = Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(MainActivity.EXTRA_WIDGET_LIST_ID, listId)
                                putExtra(MainActivity.EXTRA_WIDGET_TASK_ID, task.id)
                                data = Uri.parse("doflow://widget/schedule_task/$listId/${task.id}")
                            }
                            val circleTint = when {
                                task.priority == 1 -> palette.urgentColor
                                task.priority == 2 -> palette.highColor
                                else -> palette.secondaryText
                            }
                            Row(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Box(
                                    modifier = GlanceModifier
                                        .size(26.dp)
                                        .cornerRadius(13.dp)
                                        .clickable(
                                            actionRunCallback<ToggleScheduleTaskAction>(
                                                actionParametersOf(ScheduleTaskIdKey to task.id)
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        provider = ImageProvider(
                                            if (task.isCompleted) {
                                                R.drawable.ic_widget_check_checked
                                            } else {
                                                R.drawable.ic_widget_check_unchecked
                                            }
                                        ),
                                        contentDescription = null,
                                        colorFilter = if (task.isCompleted) null else ColorFilter.tint(ColorProvider(circleTint)),
                                        modifier = GlanceModifier.size(18.dp)
                                    )
                                }

                                Spacer(modifier = GlanceModifier.width(8.dp))

                                Column(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .clickable(actionStartActivity(openTaskIntent))
                                ) {
                                    Text(
                                        text = task.title,
                                        style = TextStyle(
                                            color = ColorProvider(
                                                if (task.isCompleted) palette.secondaryText else palette.primaryText
                                            ),
                                            fontSize = 13.sp,
                                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null
                                        ),
                                        maxLines = 1
                                    )
                                    if (row.detailsText.isNotEmpty()) {
                                        Text(
                                            text = row.detailsText,
                                            style = TextStyle(
                                                color = ColorProvider(
                                                    if (DateHelpers.isOverdue(task.dueDate, task.isCompleted)) {
                                                        palette.urgentColor
                                                    } else {
                                                        palette.secondaryText
                                                    }
                                                ),
                                                fontSize = 11.sp
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }

                                if (task.reminderAt != null) {
                                    Spacer(modifier = GlanceModifier.width(3.dp))
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_stat_reminder),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(ColorProvider(palette.accentColor)),
                                        modifier = GlanceModifier.size(12.dp)
                                    )
                                    Spacer(modifier = GlanceModifier.width(2.dp))
                                }

                                Box(
                                    modifier = GlanceModifier
                                        .size(26.dp)
                                        .cornerRadius(13.dp)
                                        .clickable(
                                            actionRunCallback<ToggleScheduleImportantAction>(
                                                actionParametersOf(ScheduleTaskIdKey to task.id)
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        provider = ImageProvider(
                                            if (isImportant) {
                                                R.drawable.ic_widget_star_filled
                                            } else {
                                                R.drawable.ic_widget_star_outline
                                            }
                                        ),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(
                                            ColorProvider(
                                                if (isImportant) {
                                                    palette.starActiveColor
                                                } else {
                                                    palette.secondaryText.copy(alpha = 0.7f)
                                                }
                                            )
                                        ),
                                        modifier = GlanceModifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        is ScheduleWidgetRow.EventRow -> {
                            val eventIntent = WidgetThemeAndHelpers.openCalendarIntent(context, row.dayIso)
                            val stripeColor = row.event.colorInt?.let { Color(it) } ?: palette.eventColor
                            Row(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .clickable(actionStartActivity(eventIntent))
                                    .padding(horizontal = 4.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.Vertical.CenterVertically
                            ) {
                                Box(
                                    modifier = GlanceModifier
                                        .width(4.dp)
                                        .height(24.dp)
                                        .cornerRadius(2.dp)
                                        .background(ColorProvider(stripeColor))
                                ) {}
                                Spacer(modifier = GlanceModifier.width(10.dp))
                                Column(modifier = GlanceModifier.defaultWeight()) {
                                    Text(
                                        text = row.event.summary,
                                        style = TextStyle(
                                            color = ColorProvider(palette.primaryText),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                    if (row.detailsText.isNotEmpty()) {
                                        Text(
                                            text = row.detailsText,
                                            style = TextStyle(
                                                color = ColorProvider(palette.secondaryText),
                                                fontSize = 11.sp
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Spacer(modifier = GlanceModifier.height(10.dp))
                }
            }
        }
    }
}

val ScheduleTaskIdKey = ActionParameters.Key<String>("schedule_task_id")

class ToggleScheduleTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        DoFlowApplication.ensureKoinStarted(context)
        val taskId = parameters[ScheduleTaskIdKey] ?: return
        val koin = GlobalContext.get()
        val taskRepo = koin.get<TaskRepository>()
        val authRepo = koin.get<AuthRepository>()
        val settingsRepo = koin.get<SettingsRepository>()
        val sound = koin.get<SoundEffects>()

        val (completedNow, _) = taskRepo.toggleTaskCompletionWithNextDue(taskId, authRepo.session.value?.user?.id)
        if (completedNow && settingsRepo.getSettings().completionSoundEnabled) {
            sound.playCompletionChime()
        }
        WidgetConfigStore.notifyChanged()
        DoFlowApplication.markDirectWidgetRefresh()
        DoFlowScheduleWidget().update(context.applicationContext, glanceId)
        DoFlowApplication.refreshCalendarAndScheduleWidgetsAsync(context, excludeScheduleGlanceId = glanceId)
    }
}

class ToggleScheduleImportantAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        DoFlowApplication.ensureKoinStarted(context)
        val taskId = parameters[ScheduleTaskIdKey] ?: return
        val taskRepo = GlobalContext.get().get<TaskRepository>()
        taskRepo.toggleImportant(taskId)
        WidgetConfigStore.notifyChanged()
        DoFlowApplication.markDirectWidgetRefresh()
        DoFlowScheduleWidget().update(context.applicationContext, glanceId)
        DoFlowApplication.refreshCalendarAndScheduleWidgetsAsync(context, excludeScheduleGlanceId = glanceId)
    }
}

class RefreshScheduleWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        DoFlowApplication.ensureKoinStarted(context)
        val syncEngine = GlobalContext.get().get<DeltaSyncEngine>()
        runCatching { syncEngine.syncNow(forceFullResync = false, reconcileSnapshot = true) }
        DoFlowApplication.refreshWidgetsSuspend(context)
    }
}
