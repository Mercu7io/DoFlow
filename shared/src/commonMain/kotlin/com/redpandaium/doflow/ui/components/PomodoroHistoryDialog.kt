package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.domain.model.PomodoroSessionItem
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.pomodoro_history_empty
import com.redpandaium.doflow.resources.pomodoro_history_min_fmt
import com.redpandaium.doflow.resources.pomodoro_history_title
import com.redpandaium.doflow.resources.pomodoro_history_today_fmt
import com.redpandaium.doflow.resources.pomodoro_history_week_fmt
import com.redpandaium.doflow.resources.pomodoro_mode_focus
import com.redpandaium.doflow.resources.pomodoro_mode_long_break
import com.redpandaium.doflow.resources.pomodoro_mode_short_break
import com.redpandaium.doflow.util.DateHelpers
import com.redpandaium.doflow.util.currentEpochMillis
import com.redpandaium.doflow.util.formatLocalDateTimeShort
import org.jetbrains.compose.resources.stringResource

@Composable
fun PomodoroHistoryDialog(
    sessions: List<PomodoroSessionItem>,
    todayMinutes: Int,
    taskTitleLookup: Map<String, String> = emptyMap(),
    onDismiss: () -> Unit
) {
    val weekMinutes = remember(sessions) {
        val cutoff = currentEpochMillis() - 7L * 86_400_000L
        val totalSeconds = sessions
            .filter { it.mode == PomodoroMode.FOCUS && it.startedAt >= cutoff }
            .sumOf { s ->
                if (s.actualSeconds > 0) s.actualSeconds else if (s.completed) s.plannedMinutes * 60 else 0
            }
        totalSeconds / 60
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.pomodoro_history_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(Res.string.pomodoro_history_today_fmt, todayMinutes),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(Res.string.pomodoro_history_week_fmt, weekMinutes),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider()

                if (sessions.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.pomodoro_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sessions, key = { it.id }) { session ->
                            val modeLabel = when (session.mode) {
                                PomodoroMode.FOCUS -> stringResource(Res.string.pomodoro_mode_focus)
                                PomodoroMode.SHORT_BREAK -> stringResource(Res.string.pomodoro_mode_short_break)
                                PomodoroMode.LONG_BREAK -> stringResource(Res.string.pomodoro_mode_long_break)
                            }
                            val mins = if (session.actualSeconds > 0) {
                                (session.actualSeconds / 60).coerceAtLeast(1)
                            } else {
                                session.plannedMinutes
                            }
                            val linkedTitle = session.taskId?.let { taskTitleLookup[it] }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (session.mode == PomodoroMode.FOCUS) Icons.Rounded.Timer else Icons.Rounded.Coffee,
                                    contentDescription = null,
                                    tint = if (session.mode == PomodoroMode.FOCUS) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (!linkedTitle.isNullOrBlank()) "$modeLabel · $linkedTitle" else modeLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatLocalDateTimeShort(session.startedAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = stringResource(Res.string.pomodoro_history_min_fmt, mins),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (session.completed) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.dialog_cancel))
            }
        }
    )
}
