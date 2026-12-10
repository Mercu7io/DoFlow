package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.SectionItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.section_add
import com.redpandaium.doflow.resources.section_unsectioned
import com.redpandaium.doflow.resources.steps_progress_fmt
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.util.DateHelpers
import org.jetbrains.compose.resources.stringResource

@Composable
fun BoardView(
    openTasks: List<TaskItem>,
    sections: List<SectionItem>,
    selectedTaskId: String?,
    accentColor: Color,
    onSelectTask: (String) -> Unit,
    onToggleComplete: (String) -> Unit,
    onToggleImportant: (String) -> Unit,
    onMoveTaskToSection: (taskId: String, sectionId: String?) -> Unit,
    onDeleteSection: (String) -> Unit,
    onOpenCreateSection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val validSectionIds = sections.map { it.id }.toSet()
    val unsectionedTasks = openTasks.filter { it.sectionId == null || it.sectionId !in validSectionIds }
    val tasksBySection = openTasks.groupBy { it.sectionId }

    LazyRow(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (sections.isEmpty() || unsectionedTasks.isNotEmpty()) {
            item(key = "__board_unsectioned") {
                BoardColumn(
                    title = stringResource(Res.string.section_unsectioned),
                    tasks = unsectionedTasks,
                    sections = sections,
                    selectedTaskId = selectedTaskId,
                    accentColor = accentColor,
                    onSelectTask = onSelectTask,
                    onToggleComplete = onToggleComplete,
                    onToggleImportant = onToggleImportant,
                    onMoveTaskToSection = onMoveTaskToSection,
                    onDeleteColumn = null
                )
            }
        }

        items(sections, key = { it.id }) { section ->
            BoardColumn(
                title = section.name,
                tasks = tasksBySection[section.id].orEmpty(),
                sections = sections,
                selectedTaskId = selectedTaskId,
                accentColor = accentColor,
                onSelectTask = onSelectTask,
                onToggleComplete = onToggleComplete,
                onToggleImportant = onToggleImportant,
                onMoveTaskToSection = onMoveTaskToSection,
                onDeleteColumn = { onDeleteSection(section.id) }
            )
        }

        item(key = "__board_add_section") {
            Box(
                modifier = Modifier
                    .width(240.dp)
                    .padding(top = 4.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenCreateSection,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(Res.string.section_add))
                }
            }
        }
    }
}

@Composable
private fun BoardColumn(
    title: String,
    tasks: List<TaskItem>,
    sections: List<SectionItem>,
    selectedTaskId: String?,
    accentColor: Color,
    onSelectTask: (String) -> Unit,
    onToggleComplete: (String) -> Unit,
    onToggleImportant: (String) -> Unit,
    onMoveTaskToSection: (taskId: String, sectionId: String?) -> Unit,
    onDeleteColumn: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .width(280.dp)
            .fillMaxHeight()
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = tasks.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                if (onDeleteColumn != null) {
                    IconButton(onClick = onDeleteColumn, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tasks, key = { it.id }) { task ->
                    BoardTaskCard(
                        task = task,
                        sections = sections,
                        isSelected = task.id == selectedTaskId,
                        accentColor = accentColor,
                        onSelect = { onSelectTask(task.id) },
                        onToggleComplete = { onToggleComplete(task.id) },
                        onToggleImportant = { onToggleImportant(task.id) },
                        onMoveToSection = { targetSectionId -> onMoveTaskToSection(task.id, targetSectionId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BoardTaskCard(
    task: TaskItem,
    sections: List<SectionItem>,
    isSelected: Boolean,
    accentColor: Color,
    onSelect: () -> Unit,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onMoveToSection: (String?) -> Unit
) {
    val isImportant = task.isImportant || task.priority <= 2
    var showMoveMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 0.7.dp,
            color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                val borderColor = when {
                    task.priority == 1 -> DoFlowColors.Crimson
                    task.priority == 2 -> DoFlowColors.Amber
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .border(1.8.dp, borderColor, CircleShape)
                        .clickable(onClick = onToggleComplete),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.isCompleted) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onToggleImportant, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = if (isImportant) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = null,
                        tint = if (isImportant) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!task.dueDate.isNullOrBlank()) {
                        val overdue = DateHelpers.isOverdue(task.dueDate, task.isCompleted)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = if (overdue) DoFlowColors.Crimson else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = task.dueDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (overdue) DoFlowColors.Crimson else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (task.subtasks.isNotEmpty()) {
                        val done = task.subtasks.count { it.isCompleted }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(Res.string.steps_progress_fmt, done, task.subtasks.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (sections.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { showMoveMenu = true }, modifier = Modifier.size(26.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showMoveMenu,
                            onDismissRequest = { showMoveMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.section_unsectioned)) },
                                onClick = {
                                    onMoveToSection(null)
                                    showMoveMenu = false
                                }
                            )
                            sections.forEach { sec ->
                                DropdownMenuItem(
                                    text = { Text(sec.name) },
                                    onClick = {
                                        onMoveToSection(sec.id)
                                        showMoveMenu = false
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
