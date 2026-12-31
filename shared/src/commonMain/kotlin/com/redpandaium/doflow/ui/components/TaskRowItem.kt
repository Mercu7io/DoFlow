package com.redpandaium.doflow.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.due_today
import com.redpandaium.doflow.resources.due_tomorrow
import com.redpandaium.doflow.resources.pomodoro_minutes_short_fmt
import com.redpandaium.doflow.resources.priority_high
import com.redpandaium.doflow.resources.priority_medium
import com.redpandaium.doflow.resources.priority_urgent
import com.redpandaium.doflow.resources.smart_my_day
import com.redpandaium.doflow.resources.steps_progress_fmt
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.theme.parseColorHex
import com.redpandaium.doflow.util.DateHelpers
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun TaskRowItem(
    task: TaskItem,
    accentColor: Color,
    isSelected: Boolean,
    showListBadge: Boolean,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onClick: () -> Unit,
    isMultiSelectMode: Boolean = false,
    isMultiSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onSecondaryClick: (() -> Unit)? = null,
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    rowDragModifier: Modifier = Modifier,
    handleDragModifier: Modifier? = null,
    dragIndex: Int? = null,
    dragTotalCount: Int = 0,
    onDragMoveStep: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isCompleted = task.isCompleted
    val isImportant = task.isImportant || task.priority <= 2
    val borderStroke = if (isSelected || isMultiSelected || isDragging) {
        BorderStroke(1.5.dp, accentColor)
    } else {
        BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    val latestOnSecondaryClick by rememberUpdatedState(onSecondaryClick)
    val rightClickModifier = if (onSecondaryClick != null) {
        Modifier.pointerInput(task.id) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                        event.changes.forEach { it.consume() }
                        latestOnSecondaryClick?.invoke()
                    }
                }
            }
        }
    } else Modifier

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = if (isDragging) dragOffsetY else 0f
                val s = if (isDragging) 1.02f else 1f
                scaleX = s
                scaleY = s
            }
            .then(rightClickModifier)
            .then(rowDragModifier)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected || isMultiSelected || isDragging) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDragging) 0.42f else 0.25f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = borderStroke,
        shadowElevation = if (isDragging) 8.dp else 0.dp,
        tonalElevation = when {
            isDragging -> 6.dp
            isCompleted -> 0.dp
            else -> 1.dp
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isMultiSelectMode) {
                Checkbox(
                    checked = isMultiSelected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.size(24.dp)
                )
            } else {
                if (dragIndex != null && (onDragMoveStep != null || handleDragModifier != null) && dragTotalCount > 1) {
                    DragReorderHandle(
                        index = dragIndex,
                        itemCount = dragTotalCount,
                        onMoveStep = onDragMoveStep ?: {},
                        customDragModifier = handleDragModifier
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                // Circular MS To Do completion checkbox
                val checkFill by animateColorAsState(
                    if (isCompleted) accentColor else Color.Transparent
                )
                val checkScale by animateFloatAsState(if (isCompleted) 1.05f else 1f)

                val checkCircleColor = when {
                    isCompleted -> accentColor
                    task.priority == 1 -> DoFlowColors.Crimson
                    task.priority == 2 -> DoFlowColors.Amber
                    task.priority == 3 -> DoFlowColors.Cobalt
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .scale(checkScale)
                        .clip(CircleShape)
                        .background(checkFill)
                        .border(
                            width = if (!isCompleted && task.priority <= 2) 2.2.dp else 1.8.dp,
                            color = checkCircleColor,
                            shape = CircleShape
                        )
                        .clickable(onClick = onToggleComplete),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCompleted) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (isCompleted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val hasMetadata = task.totalSteps > 0 ||
                    task.priority <= 3 ||
                    !task.dueDate.isNullOrBlank() ||
                    task.estimateMinutes != null ||
                    !task.recurrence.isNullOrBlank() ||
                    task.hasNotes ||
                    task.reminderAt != null ||
                    !task.calendarEventUid.isNullOrBlank() ||
                    (showListBadge && !task.projectName.isNullOrBlank()) ||
                    task.labels.isNotEmpty() ||
                    task.isMyDay

                if (hasMetadata) {
                    FlowRow(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (task.priority == 1) {
                            MetaChip(
                                icon = Icons.Rounded.Flag,
                                text = stringResource(Res.string.priority_urgent),
                                tint = DoFlowColors.Crimson
                            )
                        } else if (task.priority == 2) {
                            MetaChip(
                                icon = Icons.Rounded.Flag,
                                text = stringResource(Res.string.priority_high),
                                tint = DoFlowColors.Amber
                            )
                        } else if (task.priority == 3) {
                            MetaChip(
                                icon = Icons.Rounded.Flag,
                                text = stringResource(Res.string.priority_medium),
                                tint = DoFlowColors.Cobalt
                            )
                        }
                        if (showListBadge && !task.projectName.isNullOrBlank()) {
                            MetaChip(
                                text = task.projectName,
                                tint = parseColorHex(task.projectColorHex, accentColor)
                            )
                        }
                        if (task.isMyDay) {
                            MetaChip(
                                icon = Icons.Rounded.WbSunny,
                                text = stringResource(Res.string.smart_my_day),
                                tint = DoFlowColors.Cobalt
                            )
                        }
                        if (task.totalSteps > 0) {
                            MetaChip(
                                icon = Icons.Rounded.Checklist,
                                text = stringResource(Res.string.steps_progress_fmt, task.completedSteps, task.totalSteps),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (task.estimateMinutes != null && task.estimateMinutes > 0) {
                            MetaChip(
                                icon = Icons.Rounded.Timer,
                                text = stringResource(Res.string.pomodoro_minutes_short_fmt, task.estimateMinutes),
                                tint = accentColor
                            )
                        }
                        if (!task.dueDate.isNullOrBlank()) {
                            val overdue = DateHelpers.isOverdue(task.dueDate, isCompleted)
                            val today = DateHelpers.isToday(task.dueDate)
                            val tomorrow = DateHelpers.isTomorrow(task.dueDate)
                            val label = when {
                                today -> stringResource(Res.string.due_today)
                                tomorrow -> stringResource(Res.string.due_tomorrow)
                                else -> task.dueDate
                            }
                            val tint = when {
                                overdue -> MaterialTheme.colorScheme.error
                                today -> accentColor
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            MetaChip(
                                icon = Icons.Rounded.CalendarMonth,
                                text = if (task.dueTime != null) "$label ${task.dueTime}" else label,
                                tint = tint
                            )
                        }
                        if (!task.recurrence.isNullOrBlank()) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (task.reminderAt != null) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (!task.calendarEventUid.isNullOrBlank()) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.EventNote,
                                contentDescription = null,
                                tint = DoFlowColors.Teal,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (task.hasNotes) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        task.labels.forEach { label ->
                            val c = parseColorHex(label.colorHex)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = c.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = label.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = onToggleImportant,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = if (isImportant) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = null,
                    tint = if (isImportant) DoFlowColors.Crimson else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MetaChip(
    text: String,
    tint: Color,
    icon: ImageVector? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
