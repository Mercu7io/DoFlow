package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.dialog_save
import com.redpandaium.doflow.resources.pomodoro_clear_estimate
import com.redpandaium.doflow.resources.pomodoro_duration_hint
import com.redpandaium.doflow.resources.pomodoro_edit_duration
import com.redpandaium.doflow.resources.pomodoro_minutes_short_fmt
import org.jetbrains.compose.resources.stringResource

private val PRESET_MINUTES = listOf(5, 10, 15, 20, 25, 30, 45, 60, 90)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PomodoroDurationDialog(
    currentMinutes: Int,
    hasTaskEstimate: Boolean,
    isTaskBound: Boolean,
    onConfirmMinutes: (Int) -> Unit,
    onClearTaskEstimate: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var minutesText by remember(currentMinutes) { mutableStateOf(currentMinutes.coerceIn(1, 180).toString()) }
    val parsedMinutes = minutesText.trim().toIntOrNull()
    val isValid = parsedMinutes != null && parsedMinutes in 1..180

    val submit = {
        if (parsedMinutes != null && parsedMinutes in 1..180) {
            onConfirmMinutes(parsedMinutes)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.pomodoro_edit_duration)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(Res.string.pomodoro_duration_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PRESET_MINUTES.forEach { preset ->
                        FilterChip(
                            selected = parsedMinutes == preset,
                            onClick = { minutesText = preset.toString() },
                            label = { Text(stringResource(Res.string.pomodoro_minutes_short_fmt, preset)) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = {
                        val base = parsedMinutes ?: currentMinutes
                        minutesText = (base - 5).coerceIn(1, 180).toString()
                    }) {
                        Text("-5")
                    }
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { raw ->
                            if (raw.length <= 3 && raw.all { it.isDigit() }) {
                                minutesText = raw
                            }
                        },
                        singleLine = true,
                        isError = minutesText.isNotEmpty() && !isValid,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        val base = parsedMinutes ?: currentMinutes
                        minutesText = (base + 5).coerceIn(1, 180).toString()
                    }) {
                        Text("+5")
                    }
                }

                if (isTaskBound && hasTaskEstimate && onClearTaskEstimate != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    TextButton(onClick = {
                        onClearTaskEstimate()
                        onDismiss()
                    }) {
                        Text(
                            text = stringResource(Res.string.pomodoro_clear_estimate),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = isValid, onClick = submit) {
                Text(stringResource(Res.string.dialog_save))
            }
        },
        dismissButton = {
            Row {
                Spacer(modifier = Modifier.width(2.dp))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.dialog_cancel))
                }
            }
        }
    )
}
