package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.domain.model.PomodoroTimerState
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.pomodoro_edit_duration
import com.redpandaium.doflow.resources.pomodoro_finish
import com.redpandaium.doflow.resources.pomodoro_focus_mode
import com.redpandaium.doflow.resources.pomodoro_history
import com.redpandaium.doflow.resources.pomodoro_mode_focus
import com.redpandaium.doflow.resources.pomodoro_mode_long_break
import com.redpandaium.doflow.resources.pomodoro_mode_short_break
import com.redpandaium.doflow.resources.pomodoro_pause
import com.redpandaium.doflow.resources.pomodoro_reset
import com.redpandaium.doflow.resources.pomodoro_resume
import com.redpandaium.doflow.resources.pomodoro_sessions_fmt
import com.redpandaium.doflow.resources.pomodoro_start
import com.redpandaium.doflow.resources.pomodoro_title
import com.redpandaium.doflow.resources.pomodoro_today_fmt
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PomodoroTimerCard(
    state: PomodoroTimerState,
    onSwitchMode: (PomodoroMode) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onFinishAndLog: () -> Unit,
    onEditDuration: (() -> Unit)? = null,
    onOpenHistory: (() -> Unit)? = null,
    onOpenFocus: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val minutes = state.remainingSeconds / 60
    val seconds = state.remainingSeconds % 60
    val formattedClock = "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    val progress = if (state.totalSeconds > 0) {
        1f - (state.remainingSeconds.toFloat() / state.totalSeconds.toFloat())
    } else 0f

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.pomodoro_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.pomodoro_today_fmt, state.todayFocusMinutes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onOpenHistory != null) {
                        IconButton(onClick = onOpenHistory, modifier = Modifier.size(24.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = stringResource(Res.string.pomodoro_history),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (onOpenFocus != null) {
                        IconButton(onClick = onOpenFocus, modifier = Modifier.size(24.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = stringResource(Res.string.pomodoro_focus_mode),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = state.mode == PomodoroMode.FOCUS,
                    onClick = { onSwitchMode(PomodoroMode.FOCUS) },
                    label = { Text(stringResource(Res.string.pomodoro_mode_focus), style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = state.mode == PomodoroMode.SHORT_BREAK,
                    onClick = { onSwitchMode(PomodoroMode.SHORT_BREAK) },
                    label = { Text(stringResource(Res.string.pomodoro_mode_short_break), style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = state.mode == PomodoroMode.LONG_BREAK,
                    onClick = { onSwitchMode(PomodoroMode.LONG_BREAK) },
                    label = { Text(stringResource(Res.string.pomodoro_mode_long_break), style = MaterialTheme.typography.labelSmall) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val canEditDuration = onEditDuration != null && state.mode == PomodoroMode.FOCUS
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .let { mod -> if (canEditDuration) mod.clickable { onEditDuration() } else mod }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formattedClock,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                if (canEditDuration) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(Res.string.pomodoro_edit_duration),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { if (state.isRunning) onPause() else onStartOrResume() }
                ) {
                    Icon(
                        imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            state.isRunning -> stringResource(Res.string.pomodoro_pause)
                            state.sessionStartedAt != null -> stringResource(Res.string.pomodoro_resume)
                            else -> stringResource(Res.string.pomodoro_start)
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }

                IconButton(onClick = onReset) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(Res.string.pomodoro_reset)
                    )
                }

                if (state.sessionStartedAt != null) {
                    OutlinedButton(onClick = onFinishAndLog) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(Res.string.pomodoro_finish),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (state.completedFocusSessions > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.pomodoro_sessions_fmt, state.completedFocusSessions),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
