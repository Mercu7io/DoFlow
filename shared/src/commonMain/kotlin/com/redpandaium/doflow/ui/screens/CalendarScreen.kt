package com.redpandaium.doflow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.platform.rememberPlatformCalendarActions
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.add_task_button
import com.redpandaium.doflow.resources.add_task_placeholder
import com.redpandaium.doflow.resources.cal_all_day
import com.redpandaium.doflow.resources.cal_connect_google_btn
import com.redpandaium.doflow.resources.cal_connect_google_desc
import com.redpandaium.doflow.resources.cal_empty_day
import com.redpandaium.doflow.resources.cal_manage_sources
import com.redpandaium.doflow.resources.cal_show_device
import com.redpandaium.doflow.resources.cal_show_remote
import com.redpandaium.doflow.resources.cal_show_tasks
import com.redpandaium.doflow.resources.cal_title
import com.redpandaium.doflow.resources.cal_today_btn
import com.redpandaium.doflow.resources.dialog_done
import com.redpandaium.doflow.resources.nav_menu
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.util.DateHelpers
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource

@Composable
fun CalendarScreen(
    viewModel: com.redpandaium.doflow.ui.viewmodel.CalendarViewModel,
    showDrawerButton: Boolean,
    isWideLayout: Boolean,
    onOpenDrawer: () -> Unit,
    onSelectTask: (String) -> Unit,
    onToggleTaskComplete: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedDate by viewModel.selectedDate.collectAsState()
    val yearMonth by viewModel.displayedYearMonth.collectAsState()
    val scheduledTasks by viewModel.scheduledTasks.collectAsState()
    val remoteEvents by viewModel.remoteEvents.collectAsState()
    val deviceCalendars by viewModel.deviceCalendars.collectAsState()
    val deviceEvents by viewModel.deviceEvents.collectAsState()
    val settings by viewModel.settings.collectAsState()

    val scope = rememberCoroutineScope()
    var showSourcesDialog by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableStateOf(0) }
    var quickAddTitle by remember(selectedDate) { mutableStateOf("") }

    val calendarActions = rememberPlatformCalendarActions { granted ->
        if (granted) reloadNonce += 1
    }

    LaunchedEffect(
        yearMonth,
        reloadNonce,
        calendarActions.hasCalendarPermission,
        settings.showDeviceCalendars,
        settings.enabledDeviceCalendarIds
    ) {
        viewModel.refreshRemoteEvents()
        if (calendarActions.supportsDeviceCalendars &&
            calendarActions.hasCalendarPermission &&
            settings.showDeviceCalendars
        ) {
            val (y, m) = yearMonth
            val firstDay = LocalDate(y, m, 1)
            val startMillis = DateHelpers.dayStartMillis(firstDay.plus(DatePeriod(days = -7)))
            val endMillis = DateHelpers.dayStartMillis(firstDay.plus(DatePeriod(days = 42)))
            val cals = calendarActions.loadDeviceCalendars()
            val evs = calendarActions.loadDeviceEvents(
                startMillis = startMillis,
                endMillis = endMillis,
                calendarIds = settings.enabledDeviceCalendarIds
            )
            viewModel.updateDeviceCalendarData(cals, evs)
        } else if (!settings.showDeviceCalendars || !calendarActions.hasCalendarPermission) {
            val cals = if (calendarActions.supportsDeviceCalendars && calendarActions.hasCalendarPermission) {
                calendarActions.loadDeviceCalendars()
            } else emptyList()
            viewModel.updateDeviceCalendarData(cals, emptyList())
        }
    }

    val visibleTasks = remember(scheduledTasks, settings.showCalendarTasks) {
        if (settings.showCalendarTasks) scheduledTasks else emptyList()
    }
    val visibleEvents = remember(
        remoteEvents,
        deviceEvents,
        settings.showOpenTodoCalendars,
        settings.showDeviceCalendars
    ) {
        val out = mutableListOf<CalendarEventItem>()
        if (settings.showOpenTodoCalendars) out += remoteEvents
        if (settings.showDeviceCalendars) out += deviceEvents
        out
    }

    val selectedIso = selectedDate.toString()
    val tasksForSelectedDate = remember(visibleTasks, selectedIso) {
        visibleTasks.filter { it.dueDate == selectedIso || (it.dueDate == null && it.startDate == selectedIso) }
            .sortedBy { it.isCompleted }
    }
    val eventsForSelectedDate = remember(visibleEvents, selectedIso) {
        visibleEvents.filter { ev ->
            val end = ev.endDate ?: ev.startDate
            selectedIso >= ev.startDate && selectedIso <= end
        }.sortedWith(compareBy<CalendarEventItem> { !it.allDay }.thenBy { it.startTime ?: "" })
    }

    val taskDatesSet = remember(visibleTasks) {
        visibleTasks.mapNotNull { it.dueDate ?: it.startDate }.toSet()
    }
    val eventDatesSet = remember(visibleEvents) {
        visibleEvents.map { it.startDate }.toSet()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showDrawerButton) {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Rounded.Menu, contentDescription = stringResource(Res.string.nav_menu))
                    }
                } else {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = DoFlowColors.Teal,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.cal_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = { viewModel.jumpToToday() }) {
                    Icon(Icons.Rounded.Today, contentDescription = stringResource(Res.string.cal_today_btn))
                }
                IconButton(onClick = { reloadNonce += 1 }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                }
                OutlinedButton(onClick = { showSourcesDialog = true }) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.cal_manage_sources),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }

        val gridContent: @Composable (Modifier) -> Unit = { mod ->
            MonthCalendarGrid(
                year = yearMonth.first,
                month = yearMonth.second,
                selectedDate = selectedDate,
                taskDates = taskDatesSet,
                eventDates = eventDatesSet,
                onPrevMonth = { viewModel.stepMonth(-1) },
                onNextMonth = { viewModel.stepMonth(1) },
                onSelectDate = viewModel::selectDate,
                modifier = mod
            )
        }

        val agendaContent: @Composable (Modifier) -> Unit = { mod ->
            Column(modifier = mod) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = selectedIso,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${tasksForSelectedDate.size + eventsForSelectedDate.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (tasksForSelectedDate.isEmpty() && eventsForSelectedDate.isEmpty()) {
                        item(key = "cal_empty") {
                            Text(
                                text = stringResource(Res.string.cal_empty_day),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    items(eventsForSelectedDate, key = { "ev_${it.id}" }) { ev ->
                        CalendarAgendaEventRow(event = ev)
                    }

                    items(tasksForSelectedDate, key = { "task_${it.id}" }) { task ->
                        CalendarAgendaTaskRow(
                            task = task,
                            onToggleComplete = { onToggleTaskComplete(task.id) },
                            onClick = { onSelectTask(task.id) }
                        )
                    }
                }

                // Inline Quick-Add directly bound to selected calendar day
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = quickAddTitle,
                            onValueChange = { quickAddTitle = it },
                            placeholder = { Text(stringResource(Res.string.add_task_placeholder)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    viewModel.createTaskOnDate(quickAddTitle, selectedIso) {
                                        quickAddTitle = ""
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            enabled = quickAddTitle.isNotBlank(),
                            onClick = {
                                viewModel.createTaskOnDate(quickAddTitle, selectedIso) {
                                    quickAddTitle = ""
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(Res.string.add_task_button))
                        }
                    }
                }
            }
        }

        if (isWideLayout) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                gridContent(Modifier.width(380.dp).fillMaxHeight().padding(14.dp))
                agendaContent(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                gridContent(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
                agendaContent(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }

    if (showSourcesDialog) {
        AlertDialog(
            onDismissRequest = { showSourcesDialog = false },
            title = { Text(stringResource(Res.string.cal_manage_sources)) },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "src_tasks") {
                        CalendarSourceSwitchRow(
                            title = stringResource(Res.string.cal_show_tasks),
                            checked = settings.showCalendarTasks,
                            onCheckedChange = viewModel::setShowCalendarTasks
                        )
                    }
                    item(key = "src_remote") {
                        CalendarSourceSwitchRow(
                            title = stringResource(Res.string.cal_show_remote),
                            checked = settings.showOpenTodoCalendars,
                            onCheckedChange = viewModel::setShowOpenTodoCalendars
                        )
                    }
                    if (calendarActions.supportsDeviceCalendars) {
                        item(key = "src_device_header") {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(modifier = Modifier.height(6.dp))
                            if (!calendarActions.hasCalendarPermission) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.cal_connect_google_desc),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Button(onClick = {
                                            calendarActions.requestCalendarPermission()
                                        }) {
                                            Text(stringResource(Res.string.cal_connect_google_btn))
                                        }
                                    }
                                }
                            } else {
                                CalendarSourceSwitchRow(
                                    title = stringResource(Res.string.cal_show_device),
                                    checked = settings.showDeviceCalendars,
                                    onCheckedChange = viewModel::setShowDeviceCalendars
                                )
                            }
                        }
                        if (calendarActions.hasCalendarPermission && settings.showDeviceCalendars) {
                            items(deviceCalendars, key = { "dcal_${it.id}" }) { cal ->
                                val isChecked = settings.enabledDeviceCalendarIds?.contains(cal.id) ?: true
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            viewModel.toggleDeviceCalendarEnabled(cal.id)
                                            scope.launch { reloadNonce += 1 }
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = {
                                            viewModel.toggleDeviceCalendarEnabled(cal.id)
                                            reloadNonce += 1
                                        }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(cal.colorInt))
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cal.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (cal.accountName.isNotBlank()) {
                                            Text(
                                                text = cal.accountName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSourcesDialog = false }) {
                    Text(stringResource(Res.string.dialog_done))
                }
            }
        )
    }
}

@Composable
private fun CalendarSourceSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MonthCalendarGrid(
    year: Int,
    month: Int,
    selectedDate: LocalDate,
    taskDates: Set<String>,
    eventDates: Set<String>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = DateHelpers.today()
    val firstOfMonth = remember(year, month) { LocalDate(year, month, 1) }
    val leadingBlanks = (firstOfMonth.dayOfWeek.ordinal) // Mon=0 .. Sun=6
    val totalDays = daysInMonth(year, month)
    val monthHeader = "$year-${month.toString().padStart(2, '0')}"

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onPrevMonth) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = null)
                }
                Text(
                    text = monthHeader,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { wd ->
                    Text(
                        text = wd,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val totalCells = leadingBlanks + totalDays
            val rows = (totalCells + 6) / 7
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    for (c in 0 until 7) {
                        val cellIdx = r * 7 + c
                        val dayNum = cellIdx - leadingBlanks + 1
                        if (dayNum !in 1..totalDays) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val cellDate = LocalDate(year, month, dayNum)
                            val iso = cellDate.toString()
                            val isSelected = cellDate == selectedDate
                            val isToday = cellDate == today
                            val hasTask = iso in taskDates
                            val hasEvent = iso in eventDates
                            val bg = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                else -> Color.Transparent
                            }
                            val fg = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                isToday -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .clickable { onSelectDate(cellDate) }
                                    .padding(2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = dayNum.toString(),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = fg
                                )
                                if (hasTask || hasEvent) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        if (hasTask) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color.White else DoFlowColors.Cobalt)
                                            )
                                        }
                                        if (hasEvent) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color.White else DoFlowColors.Emerald)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarAgendaEventRow(event: CalendarEventItem) {
    val accent = event.colorInt?.let { Color(it) } ?: DoFlowColors.Emerald
    val allDayText = stringResource(Res.string.cal_all_day)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.summary,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val timeDesc = buildString {
                    if (event.allDay) {
                        append(allDayText)
                    } else if (!event.startTime.isNullOrBlank()) {
                        append(event.startTime)
                        if (!event.endTime.isNullOrBlank()) {
                            append(" – ").append(event.endTime)
                        }
                    }
                    event.calendarDisplayName?.takeIf { it.isNotBlank() }?.let {
                        if (isNotEmpty()) append(" • ")
                        append(it)
                    }
                }
                if (timeDesc.isNotEmpty()) {
                    Text(
                        text = timeDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!event.location.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(12.dp), tint = accent)
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = event.location,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Icon(Icons.Rounded.Event, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun CalendarAgendaTaskRow(
    task: TaskItem,
    onToggleComplete: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (task.isCompleted) DoFlowColors.Cobalt else Color.Transparent)
                    .border(
                        width = 1.8.dp,
                        color = if (task.isCompleted) DoFlowColors.Cobalt else MaterialTheme.colorScheme.onSurfaceVariant,
                        shape = CircleShape
                    )
                    .clickable(onClick = onToggleComplete),
                contentAlignment = Alignment.Center
            ) {
                if (task.isCompleted) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    task.dueTime,
                    task.projectName
                ).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if ((year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)) 29 else 28
    else -> 30
}
