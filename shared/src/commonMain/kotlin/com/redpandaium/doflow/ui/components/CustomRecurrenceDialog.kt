package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.recurrence.RecurrenceEngine
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.dialog_save
import com.redpandaium.doflow.resources.repeat_after_completion
import com.redpandaium.doflow.resources.repeat_custom_title
import com.redpandaium.doflow.resources.repeat_every_label
import com.redpandaium.doflow.resources.repeat_no_end
import com.redpandaium.doflow.resources.repeat_preview_label
import com.redpandaium.doflow.resources.repeat_unit_days
import com.redpandaium.doflow.resources.repeat_unit_months
import com.redpandaium.doflow.resources.repeat_unit_weeks
import com.redpandaium.doflow.resources.repeat_unit_years
import com.redpandaium.doflow.resources.repeat_until_label
import org.jetbrains.compose.resources.stringResource

enum class RepeatUnit(val singular: String, val plural: String) {
    DAYS("day", "days"),
    WEEKS("week", "weeks"),
    MONTHS("month", "months"),
    YEARS("year", "years")
}

private data class WeekdayChip(val token: String, val shortLabel: String)

private val WEEKDAY_CHIPS = listOf(
    WeekdayChip("monday", "M"),
    WeekdayChip("tuesday", "T"),
    WeekdayChip("wednesday", "W"),
    WeekdayChip("thursday", "T"),
    WeekdayChip("friday", "F"),
    WeekdayChip("saturday", "S"),
    WeekdayChip("sunday", "S")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomRecurrenceDialog(
    initialRule: String?,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val parsed = remember(initialRule) { initialRule?.let { RecurrenceEngine.parse(it) } }
    val normalized = parsed?.canonicalRule ?: ""

    var interval by remember {
        mutableStateOf(
            Regex("^every (\\d+) ").find(normalized)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 99) ?: 1
        )
    }
    var unit by remember {
        mutableStateOf(
            when {
                normalized.contains("week") -> RepeatUnit.WEEKS
                normalized.contains("month") -> RepeatUnit.MONTHS
                normalized.contains("year") -> RepeatUnit.YEARS
                else -> RepeatUnit.DAYS
            }
        )
    }
    var selectedDays by remember {
        mutableStateOf(
            WEEKDAY_CHIPS.map { it.token }.filter { normalized.contains(it) }.toSet()
        )
    }
    var afterCompletion by remember { mutableStateOf(parsed?.afterCompletion ?: false) }
    var untilDateIso by remember { mutableStateOf(parsed?.untilDate?.toString()) }
    var showUntilPicker by remember { mutableStateOf(false) }

    val builtRule = remember(interval, unit, selectedDays, afterCompletion, untilDateIso) {
        buildString {
            append("every ")
            if (unit == RepeatUnit.WEEKS && selectedDays.isNotEmpty()) {
                if (interval > 1) {
                    append(interval).append(" weeks on ")
                }
                val ordered = WEEKDAY_CHIPS.map { it.token }.filter { it in selectedDays }
                append(ordered.joinToString(", "))
            } else {
                if (interval == 1) {
                    append(unit.singular)
                } else {
                    append(interval).append(' ').append(unit.plural)
                }
            }
            if (afterCompletion) {
                append(" after completion")
            }
            untilDateIso?.takeIf { it.isNotBlank() }?.let { until ->
                append(" until ").append(until)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.repeat_custom_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.repeat_every_label),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (interval > 1) interval -= 1 }) {
                            Icon(Icons.Rounded.Remove, contentDescription = null)
                        }
                        Text(
                            text = interval.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(onClick = { if (interval < 99) interval += 1 }) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RepeatUnit.entries.forEach { u ->
                        val label = when (u) {
                            RepeatUnit.DAYS -> stringResource(Res.string.repeat_unit_days)
                            RepeatUnit.WEEKS -> stringResource(Res.string.repeat_unit_weeks)
                            RepeatUnit.MONTHS -> stringResource(Res.string.repeat_unit_months)
                            RepeatUnit.YEARS -> stringResource(Res.string.repeat_unit_years)
                        }
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(label) }
                        )
                    }
                }

                if (unit == RepeatUnit.WEEKS) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WEEKDAY_CHIPS.forEach { chip ->
                            val active = chip.token in selectedDays
                            FilterChip(
                                selected = active,
                                onClick = {
                                    selectedDays = if (active) selectedDays - chip.token else selectedDays + chip.token
                                },
                                label = { Text(chip.shortLabel, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.repeat_after_completion),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Switch(
                        checked = afterCompletion,
                        onCheckedChange = { afterCompletion = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.repeat_until_label),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { showUntilPicker = true }) {
                            Text(untilDateIso ?: stringResource(Res.string.repeat_no_end))
                        }
                        if (untilDateIso != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            TextButton(onClick = { untilDateIso = null }) {
                                Text("×")
                            }
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = stringResource(Res.string.repeat_preview_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = builtRule,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = RecurrenceEngine.isValidRule(builtRule),
                onClick = {
                    onSave(builtRule)
                    onDismiss()
                }
            ) {
                Text(stringResource(Res.string.dialog_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.dialog_cancel))
            }
        }
    )

    if (showUntilPicker) {
        DueDateTimePickerDialog(
            initialDateIso = untilDateIso,
            initialTimeHhMm = null,
            onConfirm = { dateIso, _ -> untilDateIso = dateIso },
            onClear = { untilDateIso = null },
            onDismiss = { showUntilPicker = false }
        )
    }
}
