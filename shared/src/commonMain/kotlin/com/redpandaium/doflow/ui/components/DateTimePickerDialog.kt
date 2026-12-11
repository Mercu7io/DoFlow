package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.detail_add_due_date
import com.redpandaium.doflow.resources.detail_remind_me
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.dialog_save
import com.redpandaium.doflow.resources.due_clear
import com.redpandaium.doflow.resources.due_time_label
import com.redpandaium.doflow.util.DateHelpers
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
fun DueDateTimePickerDialog(
    initialDateIso: String?,
    initialTimeHhMm: String?,
    onConfirm: (dateIso: String, timeHhMm: String?) -> Unit,
    onClear: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val initialDate = DateHelpers.parseIsoDateOrNull(initialDateIso) ?: DateHelpers.today()
    val initialUtcMillis = remember(initialDate) {
        LocalDateTime(initialDate.year, initialDate.month.number, initialDate.day, 0, 0)
            .toInstant(TimeZone.UTC)
            .toEpochMilliseconds()
    }
    val dateState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

    val parsedParts = initialTimeHhMm?.split(":")?.mapNotNull { it.toIntOrNull() }
    var includeTime by remember { mutableStateOf(parsedParts?.size == 2) }
    val timeState = rememberTimePickerState(
        initialHour = parsedParts?.getOrNull(0)?.coerceIn(0, 23) ?: 9,
        initialMinute = parsedParts?.getOrNull(1)?.coerceIn(0, 59) ?: 0,
        is24Hour = true
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.detail_add_due_date),
                    style = MaterialTheme.typography.titleMedium
                )
                DatePicker(
                    state = dateState,
                    showModeToggle = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.due_time_label),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Switch(
                        checked = includeTime,
                        onCheckedChange = { includeTime = it }
                    )
                }
                if (includeTime) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(9 to 0, 12 to 0, 18 to 0).forEach { (h, m) ->
                            val label = "${h.toString().padStart(2, '0')}:00"
                            FilterChip(
                                selected = timeState.hour == h && timeState.minute == m,
                                onClick = {
                                    timeState.hour = h
                                    timeState.minute = m
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    TimeInput(state = timeState)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onClear != null) {
                        TextButton(onClick = { onClear(); onDismiss() }) {
                            Text(
                                stringResource(Res.string.due_clear),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(Res.string.dialog_cancel))
                        }
                        Button(onClick = {
                            val selectedMillis = dateState.selectedDateMillis ?: initialUtcMillis
                            val pickedDate = utcMillisToLocalDate(selectedMillis)
                            val timeStr = if (includeTime) {
                                "${timeState.hour.toString().padStart(2, '0')}:${timeState.minute.toString().padStart(2, '0')}"
                            } else {
                                null
                            }
                            onConfirm(pickedDate.toString(), timeStr)
                            onDismiss()
                        }) {
                            Text(stringResource(Res.string.dialog_save))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
fun ReminderDateTimePickerDialog(
    initialReminderAtMillis: Long?,
    onConfirm: (reminderAtMillis: Long) -> Unit,
    onClear: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val tz = TimeZone.currentSystemDefault()
    val seedMillis = initialReminderAtMillis ?: (currentEpochMillis() + 3_600_000L)
    val seedLocal = remember(seedMillis) {
        Instant.fromEpochMilliseconds(seedMillis).toLocalDateTime(tz)
    }
    val initialUtcMillis = remember(seedLocal) {
        LocalDateTime(seedLocal.year, seedLocal.month.number, seedLocal.day, 0, 0)
            .toInstant(TimeZone.UTC)
            .toEpochMilliseconds()
    }
    val dateState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
    val timeState = rememberTimePickerState(
        initialHour = seedLocal.hour,
        initialMinute = seedLocal.minute,
        is24Hour = true
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.detail_remind_me),
                    style = MaterialTheme.typography.titleMedium
                )
                DatePicker(state = dateState, showModeToggle = true)
                TimeInput(state = timeState)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onClear != null && initialReminderAtMillis != null) {
                        TextButton(onClick = { onClear(); onDismiss() }) {
                            Text(
                                stringResource(Res.string.due_clear),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(Res.string.dialog_cancel))
                        }
                        Button(onClick = {
                            val pickedDate = utcMillisToLocalDate(dateState.selectedDateMillis ?: initialUtcMillis)
                            val targetMillis = LocalDateTime(
                                pickedDate.year,
                                pickedDate.month.number,
                                pickedDate.day,
                                timeState.hour,
                                timeState.minute
                            ).toInstant(tz).toEpochMilliseconds()
                            onConfirm(targetMillis)
                            onDismiss()
                        }) {
                            Text(stringResource(Res.string.dialog_save))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTime::class)
private fun utcMillisToLocalDate(utcMillis: Long): LocalDate =
    Instant.fromEpochMilliseconds(utcMillis).toLocalDateTime(TimeZone.UTC).date
