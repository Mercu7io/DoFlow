package com.redpandaium.doflow.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.domain.model.PomodoroTimerState
import com.redpandaium.doflow.domain.model.SubtaskItem
import com.redpandaium.doflow.platform.PlatformKeepScreenOn
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.pomodoro_chime_label
import com.redpandaium.doflow.resources.pomodoro_edit_duration
import com.redpandaium.doflow.resources.pomodoro_finish
import com.redpandaium.doflow.resources.pomodoro_focus_free
import com.redpandaium.doflow.resources.pomodoro_focus_mode
import com.redpandaium.doflow.resources.pomodoro_mode_focus
import com.redpandaium.doflow.resources.pomodoro_mode_long_break
import com.redpandaium.doflow.resources.pomodoro_mode_short_break
import com.redpandaium.doflow.resources.pomodoro_pause
import com.redpandaium.doflow.resources.pomodoro_reset
import com.redpandaium.doflow.resources.pomodoro_resume
import com.redpandaium.doflow.resources.pomodoro_sessions_fmt
import com.redpandaium.doflow.resources.pomodoro_start
import com.redpandaium.doflow.resources.pomodoro_today_fmt
import com.redpandaium.doflow.ui.theme.DoFlowColors
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PomodoroFocusOverlay(
    state: PomodoroTimerState,
    subtasks: List<SubtaskItem> = emptyList(),
    onToggleSubtask: (String) -> Unit = {},
    onSwitchMode: (PomodoroMode) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onFinishAndLog: () -> Unit,
    onEditDuration: (() -> Unit)? = null,
    onToggleChime: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlatformKeepScreenOn(enabled = state.isRunning)

    val minutes = state.remainingSeconds / 60
    val seconds = state.remainingSeconds % 60
    val formattedClock = "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    val rawProgress = if (state.totalSeconds > 0) {
        1f - (state.remainingSeconds.toFloat() / state.totalSeconds.toFloat())
    } else 0f
    val progress by animateFloatAsState(targetValue = rawProgress.coerceIn(0f, 1f))
    val ringColor = when (state.mode) {
        PomodoroMode.FOCUS -> MaterialTheme.colorScheme.primary
        PomodoroMode.SHORT_BREAK -> DoFlowColors.Emerald
        PomodoroMode.LONG_BREAK -> DoFlowColors.Teal
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.pomodoro_focus_mode),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.CloseFullscreen,
                        contentDescription = stringResource(Res.string.pomodoro_focus_mode)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = state.activeTaskTitle?.takeIf { it.isNotBlank() }
                    ?: stringResource(Res.string.pomodoro_focus_free),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 540.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = state.mode == PomodoroMode.FOCUS,
                    onClick = { onSwitchMode(PomodoroMode.FOCUS) },
                    label = { Text(stringResource(Res.string.pomodoro_mode_focus), maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = state.mode == PomodoroMode.SHORT_BREAK,
                    onClick = { onSwitchMode(PomodoroMode.SHORT_BREAK) },
                    label = { Text(stringResource(Res.string.pomodoro_mode_short_break), maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = state.mode == PomodoroMode.LONG_BREAK,
                    onClick = { onSwitchMode(PomodoroMode.LONG_BREAK) },
                    label = { Text(stringResource(Res.string.pomodoro_mode_long_break), maxLines = 1, softWrap = false) }
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Immersive circular countdown ring
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(216.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 14.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                val canEditClock = onEditDuration != null && state.mode == PomodoroMode.FOCUS
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .let { mod -> if (canEditClock) mod.clickable { onEditDuration() } else mod }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = formattedClock,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = ringColor
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.pomodoro_today_fmt, state.todayFocusMinutes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (canEditClock) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(Res.string.pomodoro_edit_duration),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { if (state.isRunning) onPause() else onStartOrResume() },
                    modifier = Modifier.widthIn(min = 124.dp)
                ) {
                    Icon(
                        imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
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
                OutlinedButton(onClick = onReset) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(Res.string.pomodoro_reset),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (state.sessionStartedAt != null) {
                    OutlinedButton(onClick = onFinishAndLog) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(Res.string.pomodoro_finish),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (state.completedFocusSessions > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(Res.string.pomodoro_sessions_fmt, state.completedFocusSessions),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Dedicated Chime on completion switch
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleChime)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    ) {
                        Icon(
                            imageVector = if (state.finishChimeEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (state.finishChimeEnabled) ringColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(Res.string.pomodoro_chime_label),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    Switch(
                        checked = state.finishChimeEnabled,
                        onCheckedChange = { onToggleChime() }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (subtasks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        subtasks.forEach { step ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleSubtask(step.id) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (step.isCompleted) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = null,
                                    tint = if (step.isCompleted) ringColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDecoration = if (step.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (step.isCompleted) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
