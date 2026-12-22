package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.redpandaium.doflow.domain.focus.FreeWindowInfo
import com.redpandaium.doflow.domain.focus.FreeWindowSource
import com.redpandaium.doflow.domain.focus.SuggestionReason
import com.redpandaium.doflow.domain.focus.WhatToDoNowEngine
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.detail_close
import com.redpandaium.doflow.resources.pomodoro_minutes_short_fmt
import com.redpandaium.doflow.resources.pomodoro_start
import com.redpandaium.doflow.resources.what_now_busy_fmt
import com.redpandaium.doflow.resources.what_now_custom_min
import com.redpandaium.doflow.resources.what_now_empty
import com.redpandaium.doflow.resources.what_now_est_short_fmt
import com.redpandaium.doflow.resources.what_now_free_until_fmt
import com.redpandaium.doflow.resources.what_now_open_btn
import com.redpandaium.doflow.resources.what_now_open_schedule
import com.redpandaium.doflow.resources.what_now_reason_almost_done
import com.redpandaium.doflow.resources.what_now_reason_due_today
import com.redpandaium.doflow.resources.what_now_reason_fits
import com.redpandaium.doflow.resources.what_now_reason_high
import com.redpandaium.doflow.resources.what_now_reason_important
import com.redpandaium.doflow.resources.what_now_reason_long_term
import com.redpandaium.doflow.resources.what_now_reason_my_day
import com.redpandaium.doflow.resources.what_now_reason_overdue
import com.redpandaium.doflow.resources.what_now_reason_quick_win
import com.redpandaium.doflow.resources.what_now_reason_urgent
import com.redpandaium.doflow.resources.what_now_shuffle
import com.redpandaium.doflow.resources.what_now_title
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.theme.parseColorHex
import com.redpandaium.doflow.util.DateHelpers
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

private val WINDOW_PRESETS = listOf(10, 15, 30, 45, 60, 90)

@OptIn(ExperimentalLayoutApi::class, ExperimentalTime::class)
@Composable
fun WhatToDoNowSheet(
    allOpenTasks: List<TaskItem>,
    calendarEvents: List<CalendarEventItem>,
    onStartFocus: (TaskItem, Int) -> Unit,
    onOpenTask: (TaskItem) -> Unit,
    onDismiss: () -> Unit
) {
    val nowMs = remember { currentEpochMillis() }
    val todayIso = remember { DateHelpers.todayIso() }
    val nowMinutesOfDay = remember(nowMs) {
        val local = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(TimeZone.currentSystemDefault())
        local.hour * 60 + local.minute
    }
    val detectedWindow: FreeWindowInfo = remember(allOpenTasks, calendarEvents, nowMinutesOfDay, todayIso) {
        WhatToDoNowEngine.detectFreeWindow(
            nowMinutesOfDay = nowMinutesOfDay,
            todayIso = todayIso,
            tasks = allOpenTasks,
            events = calendarEvents
        )
    }

    var selectedMinutes by remember(detectedWindow.availableMinutes) {
        mutableIntStateOf(detectedWindow.availableMinutes.coerceIn(5, 240))
    }
    var customMinutesText by remember(selectedMinutes) { mutableStateOf(selectedMinutes.toString()) }
    var excludedIds by remember { mutableStateOf(setOf<String>()) }

    val recommendations = remember(allOpenTasks, selectedMinutes, excludedIds, todayIso, nowMs) {
        val fresh = WhatToDoNowEngine.recommendTasks(
            availableMinutes = selectedMinutes,
            todayIso = todayIso,
            nowEpochMillis = nowMs,
            openTasks = allOpenTasks,
            limit = 5,
            excludedTaskIds = excludedIds
        )
        if (fresh.isEmpty() && excludedIds.isNotEmpty()) {
            WhatToDoNowEngine.recommendTasks(
                availableMinutes = selectedMinutes,
                todayIso = todayIso,
                nowEpochMillis = nowMs,
                openTasks = allOpenTasks,
                limit = 5
            )
        } else {
            fresh
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(Res.string.what_now_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            val currentIds = recommendations.map { it.task.id }.toSet()
                            excludedIds = if (excludedIds.containsAll(currentIds)) emptySet() else excludedIds + currentIds
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(Res.string.what_now_shuffle)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(Res.string.detail_close)
                            )
                        }
                    }
                }

                // Detected free window banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val bannerText = when (detectedWindow.source) {
                            FreeWindowSource.BEFORE_EVENT, FreeWindowSource.BEFORE_TASK -> stringResource(
                                Res.string.what_now_free_until_fmt,
                                detectedWindow.availableMinutes,
                                detectedWindow.nextTitle.orEmpty(),
                                detectedWindow.nextTimeHhMm.orEmpty()
                            )
                            FreeWindowSource.BUSY_UNTIL -> stringResource(
                                Res.string.what_now_busy_fmt,
                                detectedWindow.busyUntilHhMm.orEmpty()
                            )
                            FreeWindowSource.OPEN_SCHEDULE -> stringResource(Res.string.what_now_open_schedule)
                        }
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Quick time selector chips + custom minutes input
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WINDOW_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = selectedMinutes == preset,
                            onClick = {
                                selectedMinutes = preset
                                excludedIds = emptySet()
                            },
                            label = { Text(stringResource(Res.string.pomodoro_minutes_short_fmt, preset)) }
                        )
                    }
                }

                OutlinedTextField(
                    value = customMinutesText,
                    onValueChange = { raw ->
                        if (raw.length <= 3 && raw.all { it.isDigit() }) {
                            customMinutesText = raw
                            raw.toIntOrNull()?.takeIf { it in 5..240 }?.let {
                                selectedMinutes = it
                                excludedIds = emptySet()
                            }
                        }
                    },
                    label = { Text(stringResource(Res.string.what_now_custom_min)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                if (recommendations.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(Res.string.what_now_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recommendations.forEach { rec ->
                            val t = rec.task
                            val prioColor = when (t.priority) {
                                1 -> DoFlowColors.Crimson
                                2 -> DoFlowColors.Amber
                                3 -> DoFlowColors.Cobalt
                                else -> parseColorHex(t.projectColorHex, MaterialTheme.colorScheme.primary)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(prioColor)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = t.title,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        ) {
                                            Text(
                                                text = if (rec.isEstimatedFallback) {
                                                    stringResource(Res.string.what_now_est_short_fmt, rec.estimatedMinutes)
                                                } else {
                                                    stringResource(Res.string.pomodoro_minutes_short_fmt, rec.estimatedMinutes)
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (!t.projectName.isNullOrBlank()) {
                                            Text(
                                                text = t.projectName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = parseColorHex(t.projectColorHex, MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                        rec.reasons.forEach { reason ->
                                            val label = when (reason) {
                                                SuggestionReason.OVERDUE -> stringResource(Res.string.what_now_reason_overdue)
                                                SuggestionReason.DUE_TODAY -> stringResource(Res.string.what_now_reason_due_today)
                                                SuggestionReason.IN_MY_DAY -> stringResource(Res.string.what_now_reason_my_day)
                                                SuggestionReason.URGENT -> stringResource(Res.string.what_now_reason_urgent)
                                                SuggestionReason.HIGH_PRIORITY -> stringResource(Res.string.what_now_reason_high)
                                                SuggestionReason.IMPORTANT -> stringResource(Res.string.what_now_reason_important)
                                                SuggestionReason.FITS_WINDOW -> stringResource(Res.string.what_now_reason_fits)
                                                SuggestionReason.QUICK_WIN -> stringResource(Res.string.what_now_reason_quick_win)
                                                SuggestionReason.ALMOST_DONE -> stringResource(Res.string.what_now_reason_almost_done)
                                                SuggestionReason.LONG_TERM_NUDGE -> stringResource(Res.string.what_now_reason_long_term)
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = { onOpenTask(t); onDismiss() }) {
                                            Text(stringResource(Res.string.what_now_open_btn))
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Button(onClick = { onStartFocus(t, rec.estimatedMinutes); onDismiss() }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(stringResource(Res.string.pomodoro_start))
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
