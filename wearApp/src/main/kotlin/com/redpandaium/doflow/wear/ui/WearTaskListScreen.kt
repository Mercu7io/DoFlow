package com.redpandaium.doflow.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.redpandaium.doflow.domain.model.ConnectionStatus
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.parser.QuickAddParser
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskListViewModel
import com.redpandaium.doflow.wear.theme.WearPalette

@Composable
fun WearTaskListScreen(
    shellVm: MainShellViewModel,
    listVm: TaskListViewModel,
    triggerQuickAddOnOpen: Boolean,
    onQuickAddConsumed: () -> Unit,
    onOpenLists: () -> Unit,
    onOpenTask: (String) -> Unit,
    onOpenPomodoro: () -> Unit
) {
    val selection by shellVm.selection.collectAsState()
    val projects by shellVm.projects.collectAsState()
    val canvasState by listVm.canvasState.collectAsState()
    val syncStatus by shellVm.syncStatus.collectAsState()
    val haptics = LocalHapticFeedback.current
    val scrollState = rememberScalingLazyListState()

    val launchQuickAdd = rememberWearTextInputLauncher("Add task") { rawInput ->
        val parsed = QuickAddParser.parse(rawInput)
        val projectId = (selection as? TaskListSelection.CustomProject)?.projectId
        val resolvedDue = parsed.dueDate ?: if (selection == TaskListSelection.Smart(SmartListType.MY_DAY)) {
            com.redpandaium.doflow.util.DateHelpers.todayIso()
        } else null
        listVm.quickAddTask(
            title = parsed.title,
            selection = selection,
            overrideProjectId = projectId,
            dueDate = resolvedDue,
            dueTime = parsed.dueTime,
            reminderAt = null,
            priority = parsed.priority ?: 4
        )
    }

    LaunchedEffect(triggerQuickAddOnOpen) {
        if (triggerQuickAddOnOpen) {
            onQuickAddConsumed()
            launchQuickAdd()
        }
    }

    val headerTitle = resolveSelectionTitle(selection, projects)
    val openCount = canvasState.openTasks.size

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = scrollState) }
    ) {
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentPadding = PaddingValues(top = 28.dp, bottom = 36.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactChip(
                        onClick = onOpenLists,
                        label = {
                            Text(
                                text = "$headerTitle ($openCount)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        },
                        icon = {
                            Icon(Icons.AutoMirrored.Rounded.List, contentDescription = "Lists", modifier = Modifier.size(16.dp))
                        },
                        colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceElevated)
                    )
                    Button(
                        onClick = { shellVm.triggerManualSync() },
                        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearPalette.SurfaceCard),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Sync",
                            tint = if (syncStatus.connectionStatus == ConnectionStatus.SYNCING) WearPalette.Cobalt else WearPalette.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (canvasState.openTasks.isEmpty()) {
                item {
                    Text(
                        text = "No open tasks",
                        color = WearPalette.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(canvasState.openTasks, key = { it.id }) { task ->
                    WearTaskRow(
                        task = task,
                        onToggle = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            listVm.toggleTaskCompletion(task.id)
                        },
                        onClick = { onOpenTask(task.id) }
                    )
                }
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Button(
                        onClick = launchQuickAdd,
                        colors = ButtonDefaults.primaryButtonColors(backgroundColor = WearPalette.Cobalt),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add task", tint = Color.White)
                    }
                    Button(
                        onClick = onOpenPomodoro,
                        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearPalette.SurfaceElevated),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = "Focus", tint = WearPalette.TextPrimary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WearTaskRow(
    task: TaskItem,
    onToggle: () -> Unit,
    onClick: () -> Unit
) {
    val totalSteps = task.subtasks.size
    val doneSteps = task.subtasks.count { it.isCompleted }
    val priorityDotColor = when (task.priority) {
        1 -> WearPalette.Crimson
        2 -> WearPalette.Amber
        3 -> WearPalette.Cobalt
        else -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(WearPalette.SurfaceCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .border(
                    width = 2.dp,
                    color = if (task.isCompleted) WearPalette.Cobalt else (priorityDotColor ?: WearPalette.TextSecondary),
                    shape = CircleShape
                )
                .background(if (task.isCompleted) WearPalette.Cobalt else Color.Transparent)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            if (task.isCompleted) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                color = if (task.isCompleted) WearPalette.TextSecondary else WearPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
            )
            val metaParts = buildList {
                task.dueDate?.let { d ->
                    val suffix = task.dueTime?.let { " $it" }.orEmpty()
                    add("$d$suffix")
                }
                if (totalSteps > 0) add("$doneSteps/$totalSteps")
            }
            if (metaParts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = metaParts.joinToString(" • "),
                    color = WearPalette.TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (task.isImportant || task.priority <= 2) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = WearPalette.Amber,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

private fun resolveSelectionTitle(selection: TaskListSelection, projects: List<ProjectItem>): String {
    return when (selection) {
        is TaskListSelection.Smart -> when (selection.type) {
            SmartListType.MY_DAY -> "My Day"
            SmartListType.IMPORTANT -> "Important"
            SmartListType.PLANNED -> "Planned"
            SmartListType.ASSIGNED_TO_ME -> "Assigned"
            SmartListType.TASKS -> "Inbox"
        }
        is TaskListSelection.CustomProject -> projects.firstOrNull { it.id == selection.projectId }?.name ?: "List"
        is TaskListSelection.SavedView -> "View"
        is TaskListSelection.Search -> selection.query.ifBlank { "Search" }
    }
}
