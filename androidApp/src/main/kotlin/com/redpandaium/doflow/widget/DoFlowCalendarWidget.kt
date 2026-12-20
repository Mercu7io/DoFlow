package com.redpandaium.doflow.widget

import android.content.Context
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
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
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
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.redpandaium.doflow.DoFlowApplication
import com.redpandaium.doflow.R
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.platform.PlatformDateFormatter
import com.redpandaium.doflow.platform.queryAndroidDeviceEvents
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.cal_today_btn
import com.redpandaium.doflow.resources.widget_refresh
import com.redpandaium.doflow.util.DateHelpers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.jetbrains.compose.resources.getString
import org.koin.core.context.GlobalContext
import java.time.LocalDate
import java.time.YearMonth

internal enum class CalendarCellMarker {
    NONE,
    OVERDUE,
    OPEN_TASK,
    EVENT,
    COMPLETED
}

internal data class CalendarDayCell(
    val date: LocalDate,
    val dateIso: String,
    val dayOfMonth: Int,
    val inCurrentMonth: Boolean,
    val isToday: Boolean,
    val marker: CalendarCellMarker
)

internal data class CalendarMonthModel(
    val year: Int,
    val month: Int,
    val monthYearLabel: String,
    val weekdayLabels: List<String>,
    val weeks: List<List<CalendarDayCell>>,
    val todayIso: String,
    val monthOffset: Int
)

internal object CalendarWidgetGridBuilder {

    fun monthRangeForOffset(today: LocalDate, monthOffset: Int): Pair<LocalDate, LocalDate> {
        val (year, month) = resolveYearMonth(today, monthOffset)
        val firstDay = LocalDate.of(year, month, 1)
        val leadingDays = firstDay.dayOfWeek.ordinal
        val daysInMonth = YearMonth.of(year, month).lengthOfMonth()
        val totalWeeks = ((leadingDays + daysInMonth + 6) / 7).coerceIn(4, 6)
        val gridStart = firstDay.minusDays(leadingDays.toLong())
        val gridEnd = gridStart.plusDays((totalWeeks * 7 - 1).toLong())
        return gridStart to gridEnd
    }

    fun buildMonthModel(
        today: LocalDate,
        monthOffset: Int,
        tasks: List<TaskItem>,
        events: List<CalendarEventItem>
    ): CalendarMonthModel {
        val (targetYear, targetMonth) = resolveYearMonth(today, monthOffset)
        val firstDay = LocalDate.of(targetYear, targetMonth, 1)
        val leadingDays = firstDay.dayOfWeek.ordinal
        val daysInMonth = YearMonth.of(targetYear, targetMonth).lengthOfMonth()
        val totalWeeks = ((leadingDays + daysInMonth + 6) / 7).coerceIn(4, 6)
        val totalCells = totalWeeks * 7
        val gridStart = firstDay.minusDays(leadingDays.toLong())

        val overdueDates = HashSet<String>()
        val openTaskDates = HashSet<String>()
        val completedOnlyDates = HashSet<String>()
        tasks.forEach { task ->
            val dateIso = task.dueDate ?: task.startDate ?: return@forEach
            val parsed = parseJavaLocalDateOrNull(dateIso) ?: return@forEach
            when {
                !task.isCompleted && parsed < today -> overdueDates.add(dateIso)
                !task.isCompleted -> openTaskDates.add(dateIso)
                else -> completedOnlyDates.add(dateIso)
            }
        }

        val eventDates = HashSet<String>()
        events.forEach { ev ->
            val start = parseJavaLocalDateOrNull(ev.startDate) ?: return@forEach
            val end = parseJavaLocalDateOrNull(ev.endDate) ?: start
            var cursor = start
            var guard = 0
            while (!cursor.isAfter(end) && guard < 31) {
                eventDates.add(cursor.toString())
                cursor = cursor.plusDays(1)
                guard++
            }
        }

        val cells = (0 until totalCells).map { offset ->
            val day = gridStart.plusDays(offset.toLong())
            val iso = day.toString()
            val marker = when {
                iso in overdueDates -> CalendarCellMarker.OVERDUE
                iso in openTaskDates -> CalendarCellMarker.OPEN_TASK
                iso in eventDates -> CalendarCellMarker.EVENT
                iso in completedOnlyDates -> CalendarCellMarker.COMPLETED
                else -> CalendarCellMarker.NONE
            }
            CalendarDayCell(
                date = day,
                dateIso = iso,
                dayOfMonth = day.dayOfMonth,
                inCurrentMonth = day.year == targetYear && day.monthValue == targetMonth,
                isToday = day == today,
                marker = marker
            )
        }

        return CalendarMonthModel(
            year = targetYear,
            month = targetMonth,
            monthYearLabel = PlatformDateFormatter.formatMonthYear(targetYear, targetMonth),
            weekdayLabels = PlatformDateFormatter.weekdayShortLabels(),
            weeks = cells.chunked(7),
            todayIso = today.toString(),
            monthOffset = monthOffset
        )
    }

    private fun parseJavaLocalDateOrNull(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(raw.trim()) }.getOrNull()
    }

    private fun resolveYearMonth(today: LocalDate, monthOffset: Int): Pair<Int, Int> {
        val baseZeroMonth = today.year * 12 + (today.monthValue - 1) + monthOffset
        val year = Math.floorDiv(baseZeroMonth, 12)
        val month = Math.floorMod(baseZeroMonth, 12) + 1
        return year to month
    }
}

class DoFlowCalendarWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        DoFlowApplication.ensureKoinStarted(context)
        val koin = GlobalContext.get()
        val taskRepository = koin.get<TaskRepository>()
        val settingsRepository = koin.get<SettingsRepository>()

        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(-1)

        val strings = coroutineScope {
            val todayDeferred = async { getString(Res.string.cal_today_btn) }
            val refreshDeferred = async { getString(Res.string.widget_refresh) }
            CalendarWidgetStrings(
                todayBtn = todayDeferred.await(),
                refreshDesc = refreshDeferred.await()
            )
        }

        val initialSnapshot = loadCalendarState(context, appWidgetId, taskRepository, settingsRepository)

        provideContent {
            val taskChangeVersion by WidgetConfigStore.changeVersion.collectAsState()
            val calNavVersion by WidgetConfigStore.calendarChangeVersion.collectAsState()
            val combinedVersion = Pair(taskChangeVersion, calNavVersion)

            var state by remember { mutableStateOf(initialSnapshot) }
            var lastVersion by remember { mutableStateOf(combinedVersion) }

            LaunchedEffect(combinedVersion) {
                if (combinedVersion == lastVersion) return@LaunchedEffect
                lastVersion = combinedVersion
                state = loadCalendarState(context, appWidgetId, taskRepository, settingsRepository)
            }

            GlanceTheme {
                CalendarWidgetBody(
                    appWidgetId = appWidgetId,
                    state = state,
                    strings = strings,
                    context = context
                )
            }
        }
    }

    private suspend fun loadCalendarState(
        context: Context,
        appWidgetId: Int,
        taskRepository: TaskRepository,
        settingsRepository: SettingsRepository
    ): CalendarWidgetUiState {
        val settings = settingsRepository.getSettings()
        val isDark = WidgetThemeAndHelpers.resolveIsDark(context, settings.themeMode)
        val today = LocalDate.now()
        val offset = if (appWidgetId >= 0) WidgetConfigStore.getCalendarMonthOffset(context, appWidgetId) else 0
        val (gridStart, gridEnd) = CalendarWidgetGridBuilder.monthRangeForOffset(today, offset)

        val tasks = if (settings.showCalendarTasks) {
            taskRepository.getScheduledTasksSnapshot()
        } else {
            emptyList()
        }
        val events = if (settings.showDeviceCalendars) {
            val startMs = DateHelpers.isoDayStartMillis(gridStart.minusDays(1).toString())
            val endMs = DateHelpers.isoDayStartMillis(gridEnd.plusDays(2).toString())
            queryAndroidDeviceEvents(context, startMs, endMs, settings.enabledDeviceCalendarIds)
        } else {
            emptyList()
        }

        val monthModel = CalendarWidgetGridBuilder.buildMonthModel(today, offset, tasks, events)
        return CalendarWidgetUiState(isDark = isDark, model = monthModel)
    }
}

private data class CalendarWidgetStrings(
    val todayBtn: String,
    val refreshDesc: String
)

private data class CalendarWidgetUiState(
    val isDark: Boolean,
    val model: CalendarMonthModel
)

@Composable
private fun CalendarWidgetBody(
    appWidgetId: Int,
    state: CalendarWidgetUiState,
    strings: CalendarWidgetStrings,
    context: Context
) {
    val palette = WidgetThemeAndHelpers.buildPalette(state.isDark, opacityPercent = 90)
    val model = state.model
    val openTodayCalendar = WidgetThemeAndHelpers.openCalendarIntent(context, model.todayIso)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(18.dp)
            .background(ColorProvider(palette.cardBg))
            .clickable(actionStartActivity(openTodayCalendar))
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ColorProvider(palette.headerBg))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_app_logo),
                contentDescription = null,
                modifier = GlanceModifier
                    .size(20.dp)
                    .clickable(actionStartActivity(openTodayCalendar))
            )

            Spacer(modifier = GlanceModifier.width(6.dp))

            Box(
                modifier = GlanceModifier
                    .size(28.dp)
                    .cornerRadius(14.dp)
                    .clickable(
                        actionRunCallback<PrevCalendarMonthAction>(
                            actionParametersOf(CalendarAppWidgetIdKey to appWidgetId)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "<",
                    style = TextStyle(
                        color = ColorProvider(palette.primaryText),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Text(
                text = model.monthYearLabel,
                style = TextStyle(
                    color = ColorProvider(palette.primaryText),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                maxLines = 1,
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(openTodayCalendar))
            )

            Box(
                modifier = GlanceModifier
                    .size(28.dp)
                    .cornerRadius(14.dp)
                    .clickable(
                        actionRunCallback<NextCalendarMonthAction>(
                            actionParametersOf(CalendarAppWidgetIdKey to appWidgetId)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = ">",
                    style = TextStyle(
                        color = ColorProvider(palette.primaryText),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            if (model.monthOffset != 0) {
                Spacer(modifier = GlanceModifier.width(4.dp))
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(ColorProvider(palette.accentColor.copy(alpha = 0.16f)))
                        .clickable(
                            actionRunCallback<ResetCalendarMonthAction>(
                                actionParametersOf(CalendarAppWidgetIdKey to appWidgetId)
                            )
                        )
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.todayBtn,
                        style = TextStyle(
                            color = ColorProvider(palette.accentColor),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = GlanceModifier.width(2.dp))

            Box(
                modifier = GlanceModifier
                    .size(28.dp)
                    .cornerRadius(14.dp)
                    .clickable(actionRunCallback<RefreshCalendarWidgetAction>()),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                    contentDescription = strings.refreshDesc,
                    colorFilter = ColorFilter.tint(ColorProvider(palette.primaryText)),
                    modifier = GlanceModifier.size(16.dp)
                )
            }
        }

        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ColorProvider(palette.dividerColor))
        ) {}

        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            model.weekdayLabels.forEach { label ->
                Text(
                    text = label,
                    style = TextStyle(
                        color = ColorProvider(palette.secondaryText),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            model.weeks.forEach { week ->
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    week.forEach { cell ->
                        val openDayIntent = WidgetThemeAndHelpers.openCalendarIntent(context, cell.dateIso)
                        val textColor = when {
                            cell.isToday -> Color.White
                            cell.inCurrentMonth -> palette.primaryText
                            else -> palette.secondaryText.copy(alpha = 0.42f)
                        }
                        val dotColor = when {
                            cell.isToday && cell.marker != CalendarCellMarker.NONE -> Color.White
                            cell.marker == CalendarCellMarker.OVERDUE -> palette.urgentColor
                            cell.marker == CalendarCellMarker.OPEN_TASK -> palette.accentColor
                            cell.marker == CalendarCellMarker.EVENT -> palette.eventColor
                            cell.marker == CalendarCellMarker.COMPLETED -> palette.secondaryText
                            else -> Color.Transparent
                        }

                        val cellModifier = GlanceModifier
                            .defaultWeight()
                            .cornerRadius(10.dp)
                            .clickable(actionStartActivity(openDayIntent))
                            .padding(vertical = 2.dp)
                            .let { base ->
                                if (cell.isToday) base.background(ColorProvider(palette.accentColor)) else base
                            }

                        Column(
                            modifier = cellModifier,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalAlignment = Alignment.Vertical.CenterVertically
                        ) {
                            Text(
                                text = cell.dayOfMonth.toString(),
                                style = TextStyle(
                                    color = ColorProvider(textColor),
                                    fontSize = 12.sp,
                                    fontWeight = if (cell.isToday || cell.marker == CalendarCellMarker.OPEN_TASK || cell.marker == CalendarCellMarker.OVERDUE) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    textAlign = TextAlign.Center
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = "•",
                                style = TextStyle(
                                    color = ColorProvider(dotColor),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

val CalendarAppWidgetIdKey = ActionParameters.Key<Int>("cal_app_widget_id")

class PrevCalendarMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val appWidgetId = parameters[CalendarAppWidgetIdKey]?.takeIf { it >= 0 }
            ?: runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }.getOrDefault(-1)
        if (appWidgetId >= 0) {
            WidgetConfigStore.stepCalendarMonthOffset(context.applicationContext, appWidgetId, -1)
        }
        DoFlowCalendarWidget().update(context.applicationContext, glanceId)
    }
}

class NextCalendarMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val appWidgetId = parameters[CalendarAppWidgetIdKey]?.takeIf { it >= 0 }
            ?: runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }.getOrDefault(-1)
        if (appWidgetId >= 0) {
            WidgetConfigStore.stepCalendarMonthOffset(context.applicationContext, appWidgetId, 1)
        }
        DoFlowCalendarWidget().update(context.applicationContext, glanceId)
    }
}

class ResetCalendarMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val appWidgetId = parameters[CalendarAppWidgetIdKey]?.takeIf { it >= 0 }
            ?: runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }.getOrDefault(-1)
        if (appWidgetId >= 0) {
            WidgetConfigStore.resetCalendarMonthOffset(context.applicationContext, appWidgetId)
        }
        DoFlowCalendarWidget().update(context.applicationContext, glanceId)
    }
}

class RefreshCalendarWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        DoFlowApplication.ensureKoinStarted(context)
        val syncEngine = GlobalContext.get().get<DeltaSyncEngine>()
        runCatching { syncEngine.syncNow(forceFullResync = false, reconcileSnapshot = true) }
        DoFlowApplication.refreshWidgetsSuspend(context)
    }
}
