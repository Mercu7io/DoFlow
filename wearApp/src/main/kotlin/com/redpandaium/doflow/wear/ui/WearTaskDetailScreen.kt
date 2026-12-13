package com.redpandaium.doflow.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.redpandaium.doflow.ui.viewmodel.PomodoroViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskDetailViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskListViewModel
import com.redpandaium.doflow.wear.theme.WearPalette

@Composable
fun WearTaskDetailScreen(
    taskId: String,
    detailVm: TaskDetailViewModel,
    listVm: TaskListViewModel,
    pomodoroVm: PomodoroViewModel,
    onStartPomodoroForTask: () -> Unit,
    onDeleted: () -> Unit
) {
    LaunchedEffect(taskId) {
        detailVm.bindTaskId(taskId)
    }

    val task by detailVm.task.collectAsState()
    val scrollState = rememberScalingLazyListState()
    val launchAddStep = rememberWearTextInputLauncher("Add step") { stepTitle ->
        detailVm.addStep(stepTitle)
    }

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = scrollState) }
    ) {
        val current = task
        if (current == null) {
            ScalingLazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize().background(Color.Black),
                contentPadding = PaddingValues(32.dp)
            ) {
                item { Text("Task not found", color = WearPalette.TextSecondary) }
            }
            return@Scaffold
        }

        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentPadding = PaddingValues(top = 28.dp, bottom = 36.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text(
                    text = current.title,
                    color = WearPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (current.description.isNotBlank()) {
                item {
                    Text(
                        text = current.description,
                        color = WearPalette.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (current.subtasks.isNotEmpty()) {
                items(current.subtasks, key = { it.id }) { step ->
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { detailVm.toggleStep(step.id) },
                        label = {
                            Text(
                                text = step.title,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textDecoration = if (step.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = if (step.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (step.isCompleted) WearPalette.Cobalt else WearPalette.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                    )
                }
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = launchAddStep,
                    label = { Text("Add step") },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceElevated)
                )
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        pomodoroVm.bindTask(current.id, current.title, current.projectId)
                        onStartPomodoroForTask()
                    },
                    label = { Text("Focus Timer") },
                    icon = { Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.primaryChipColors(backgroundColor = WearPalette.Cobalt)
                )
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = detailVm::toggleMyDay,
                    label = { Text(if (current.isMyDay) "In My Day" else "Add to My Day") },
                    icon = {
                        Icon(
                            Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = if (current.isMyDay) WearPalette.Cobalt else WearPalette.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                )
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { listVm.toggleImportant(current.id) },
                    label = { Text(if (current.isImportant || current.priority <= 2) "Important" else "Mark Important") },
                    icon = {
                        Icon(
                            if (current.isImportant || current.priority <= 2) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = null,
                            tint = WearPalette.Amber,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                )
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { detailVm.deleteCurrentTask(onDeleted) },
                    label = { Text("Delete task", color = WearPalette.Crimson) },
                    icon = {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = WearPalette.Crimson, modifier = Modifier.size(18.dp))
                    },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                )
            }
        }
    }
}
