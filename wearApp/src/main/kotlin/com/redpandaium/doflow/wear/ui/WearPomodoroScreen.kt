package com.redpandaium.doflow.wear.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.platform.PlatformKeepScreenOn
import com.redpandaium.doflow.ui.viewmodel.PomodoroViewModel
import com.redpandaium.doflow.wear.theme.WearPalette

@Composable
fun WearPomodoroScreen(
    pomodoroVm: PomodoroViewModel
) {
    val state by pomodoroVm.state.collectAsState()
    val context = LocalContext.current
    PlatformKeepScreenOn(enabled = state.isRunning)

    var lastCompletedCycles by remember { mutableStateOf(state.completedFocusSessions) }
    LaunchedEffect(state.completedFocusSessions) {
        if (state.completedFocusSessions > lastCompletedCycles) {
            vibrateWatch(context)
        }
        lastCompletedCycles = state.completedFocusSessions
    }

    val minutes = state.remainingSeconds / 60
    val seconds = state.remainingSeconds % 60
    val clockText = "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    val progress = if (state.totalSeconds > 0) {
        1f - (state.remainingSeconds.toFloat() / state.totalSeconds.toFloat())
    } else 0f
    val arcColor = when (state.mode) {
        PomodoroMode.FOCUS -> WearPalette.Cobalt
        PomodoroMode.SHORT_BREAK -> WearPalette.Emerald
        PomodoroMode.LONG_BREAK -> WearPalette.Teal
    }

    Scaffold(
        timeText = { TimeText() }
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                progress = progress.coerceIn(0f, 1f),
                modifier = Modifier.fillMaxSize().padding(4.dp),
                indicatorColor = arcColor,
                trackColor = WearPalette.SurfaceCard,
                strokeWidth = 6.dp
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Text(
                    text = state.activeTaskTitle?.takeIf { it.isNotBlank() } ?: "Focus",
                    color = WearPalette.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = clockText,
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        PomodoroMode.FOCUS to "Focus",
                        PomodoroMode.SHORT_BREAK to "Short",
                        PomodoroMode.LONG_BREAK to "Long"
                    ).forEach { (mode, label) ->
                        CompactChip(
                            onClick = { pomodoroVm.switchMode(mode) },
                            label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                            colors = ChipDefaults.chipColors(
                                backgroundColor = if (state.mode == mode) arcColor else WearPalette.SurfaceCard
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { if (state.isRunning) pomodoroVm.pause() else pomodoroVm.startOrResume() },
                        colors = ButtonDefaults.primaryButtonColors(backgroundColor = arcColor),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isRunning) "Pause" else "Start",
                            tint = Color.White
                        )
                    }

                    if (state.sessionStartedAt != null) {
                        CompactChip(
                            onClick = pomodoroVm::finishAndLogCurrentSession,
                            label = { Text("Finish", fontSize = 11.sp, maxLines = 1) },
                            colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceElevated)
                        )
                    } else {
                        Button(
                            onClick = pomodoroVm::reset,
                            colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearPalette.SurfaceCard),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reset", modifier = Modifier.size(16.dp))
                        }
                    }

                    Button(
                        onClick = pomodoroVm::toggleFinishChime,
                        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearPalette.SurfaceCard),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (state.finishChimeEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = "Chime",
                            tint = if (state.finishChimeEnabled) arcColor else WearPalette.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun vibrateWatch(context: Context) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.vibrate(VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
