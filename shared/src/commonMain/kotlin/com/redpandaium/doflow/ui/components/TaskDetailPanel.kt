package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.CustomFieldDefinitionItem
import com.redpandaium.doflow.domain.model.CustomFieldType
import com.redpandaium.doflow.domain.model.LabelItem
import com.redpandaium.doflow.domain.model.ModuleFlags
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.domain.model.PomodoroTimerState
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.ProjectMemberItem
import com.redpandaium.doflow.domain.model.SectionItem
import com.redpandaium.doflow.domain.model.TaskAttachmentItem
import com.redpandaium.doflow.domain.model.TaskCommentItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.recurrence.RecurrencePreset
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.detail_add_due_date
import com.redpandaium.doflow.resources.detail_add_step_placeholder
import com.redpandaium.doflow.resources.detail_add_to_my_day
import com.redpandaium.doflow.resources.detail_added_to_my_day
import com.redpandaium.doflow.resources.detail_assignee
import com.redpandaium.doflow.resources.detail_calendar_linked
import com.redpandaium.doflow.resources.detail_calendar_none
import com.redpandaium.doflow.resources.detail_calendar_unlink
import com.redpandaium.doflow.resources.detail_close
import com.redpandaium.doflow.resources.detail_create_label
import com.redpandaium.doflow.resources.detail_created_fmt
import com.redpandaium.doflow.resources.detail_delete_step
import com.redpandaium.doflow.resources.detail_delete_task
import com.redpandaium.doflow.resources.detail_labels
import com.redpandaium.doflow.resources.detail_link_calendar
import com.redpandaium.doflow.resources.detail_move_list
import com.redpandaium.doflow.resources.detail_notes_label
import com.redpandaium.doflow.resources.detail_notes_placeholder
import com.redpandaium.doflow.resources.detail_promote_step
import com.redpandaium.doflow.resources.detail_remind_me
import com.redpandaium.doflow.resources.detail_reminder_clear
import com.redpandaium.doflow.resources.detail_reminder_in_1h
import com.redpandaium.doflow.resources.detail_reminder_pick
import com.redpandaium.doflow.resources.detail_reminder_set
import com.redpandaium.doflow.resources.detail_section
import com.redpandaium.doflow.resources.detail_unassigned
import com.redpandaium.doflow.resources.section_unsectioned
import com.redpandaium.doflow.resources.detail_reminder_tomorrow_morning
import com.redpandaium.doflow.resources.detail_reminder_tonight
import com.redpandaium.doflow.resources.detail_repeat
import com.redpandaium.doflow.resources.detail_repeat_custom
import com.redpandaium.doflow.resources.detail_repeat_daily
import com.redpandaium.doflow.resources.detail_repeat_monthly
import com.redpandaium.doflow.resources.detail_repeat_none
import com.redpandaium.doflow.resources.detail_repeat_weekdays
import com.redpandaium.doflow.resources.detail_repeat_weekly
import com.redpandaium.doflow.resources.detail_repeat_yearly
import com.redpandaium.doflow.resources.detail_steps_title
import com.redpandaium.doflow.resources.dialog_save
import com.redpandaium.doflow.resources.due_clear
import com.redpandaium.doflow.resources.due_pick_date
import com.redpandaium.doflow.resources.due_today
import com.redpandaium.doflow.resources.due_tomorrow
import com.redpandaium.doflow.resources.priority_high
import com.redpandaium.doflow.resources.priority_label
import com.redpandaium.doflow.resources.priority_medium
import com.redpandaium.doflow.resources.priority_normal
import com.redpandaium.doflow.resources.priority_urgent
import com.redpandaium.doflow.resources.smart_tasks
import com.redpandaium.doflow.resources.task_action_copy_title
import com.redpandaium.doflow.resources.task_action_copy_with_steps
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.redpandaium.doflow.ui.haptics.LocalHapticsEnabled
import com.redpandaium.doflow.ui.i18n.toStringResource
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.theme.priorityVisualFor
import com.redpandaium.doflow.ui.theme.parseColorHex
import com.redpandaium.doflow.util.DateHelpers
import com.redpandaium.doflow.util.TaskClipboardFormatter
import com.redpandaium.doflow.util.currentEpochMillis
import com.redpandaium.doflow.util.formatLocalDateTimeShort
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskDetailPanel(
    task: TaskItem,
    projects: List<ProjectItem>,
    sections: List<SectionItem> = emptyList(),
    comments: List<TaskCommentItem> = emptyList(),
    attachments: List<TaskAttachmentItem> = emptyList(),
    customFields: List<CustomFieldDefinitionItem> = emptyList(),
    taskFieldValues: Map<String, String> = emptyMap(),
    projectMembers: List<ProjectMemberItem> = emptyList(),
    allLabels: List<LabelItem>,
    calendarEvents: List<CalendarEventItem>,
    modules: ModuleFlags,
    pomodoroState: PomodoroTimerState,
    detailError: ValidationError?,
    onClose: () -> Unit,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onSaveTitleAndNotes: (String, String) -> Unit,
    onAddStep: (String, () -> Unit) -> Unit,
    onToggleStep: (String) -> Unit,
    onUpdateStepTitle: (String, String, () -> Unit) -> Unit,
    onMoveStep: (String, Int) -> Unit,
    onDeleteStep: (String) -> Unit,
    onPromoteStep: (String) -> Unit,
    onToggleMyDay: () -> Unit,
    onSetReminder: (Long?) -> Unit,
    onSetDueDate: (String?, String?) -> Unit,
    onSetRecurrence: (String?) -> Unit,
    onSetPriority: (Int) -> Unit,
    onMoveToProject: (String?) -> Unit,
    onSetSection: (String?) -> Unit = {},
    onSetAssignee: (String?) -> Unit = {},
    onSetCustomFieldValue: (CustomFieldDefinitionItem, String) -> Unit = { _, _ -> },
    onCreateCustomField: (String, CustomFieldType, String) -> Unit = { _, _, _ -> },
    onToggleLabel: (String, Boolean) -> Unit,
    onCreateLabel: (String, String) -> Unit,
    onLoadCalendarEvents: () -> Unit,
    onLinkCalendarEvent: (CalendarEventItem?) -> Unit,
    onAddComment: (String) -> Unit = {},
    onDeleteComment: (String) -> Unit = {},
    onAddLinkAttachment: (String, String) -> Unit = { _, _ -> },
    onUploadFileAttachment: (() -> Unit)? = null,
    onPreviewAttachment: ((TaskAttachmentItem) -> Unit)? = null,
    onDownloadAttachment: ((TaskAttachmentItem) -> Unit)? = null,
    onDeleteAttachment: (String) -> Unit = {},
    onPomodoroMode: (PomodoroMode) -> Unit,
    onPomodoroStart: () -> Unit,
    onPomodoroPause: () -> Unit,
    onPomodoroReset: () -> Unit,
    onPomodoroFinish: () -> Unit,
    onPomodoroEditDuration: (() -> Unit)? = null,
    onOpenPomodoroHistory: (() -> Unit)? = null,
    onOpenPomodoroFocus: (() -> Unit)? = null,
    onCopyText: ((String) -> Unit)? = null,
    onDeleteTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    var titleDraft by remember(task.id, task.title) { mutableStateOf(task.title) }
    var notesDraft by remember(task.id, task.description) { mutableStateOf(task.description) }
    var newStepTitle by remember(task.id) { mutableStateOf("") }
    var newLabelName by remember { mutableStateOf("") }

    var showReminderMenu by remember { mutableStateOf(false) }
    var showReminderPickerDialog by remember { mutableStateOf(false) }
    var showDueMenu by remember { mutableStateOf(false) }
    var showDuePickerDialog by remember { mutableStateOf(false) }
    var showRepeatMenu by remember { mutableStateOf(false) }
    var showCustomRepeatDialog by remember { mutableStateOf(false) }
    var showPriorityMenu by remember { mutableStateOf(false) }
    var showMoveMenu by remember { mutableStateOf(false) }
    var showLabelsEditor by remember { mutableStateOf(false) }
    var showCalendarEditor by remember { mutableStateOf(false) }
    var showCopyMenu by remember { mutableStateOf(false) }
    val activeStepDrafts = remember(task.id) { mutableStateMapOf<String, String>() }
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current

    fun currentCopySnapshot(): com.redpandaium.doflow.domain.model.TaskItem {
        val updatedSubtasks = task.subtasks.map { sub ->
            val draft = activeStepDrafts[sub.id]
            if (draft != null && draft.isNotBlank()) sub.copy(title = draft.trim()) else sub
        }
        return task.copy(
            title = titleDraft.ifBlank { task.title },
            description = notesDraft,
            subtasks = updatedSubtasks
        )
    }

    val latestTask by rememberUpdatedState(task)
    val latestTitle by rememberUpdatedState(titleDraft)
    val latestNotes by rememberUpdatedState(notesDraft)
    val latestOnSave by rememberUpdatedState(onSaveTitleAndNotes)

    // Flush unsaved edits when switching tasks rapidly (e.g. desktop 3-pane click) or closing via Back
    DisposableEffect(task.id) {
        onDispose {
            if ((latestTitle != latestTask.title || latestNotes != latestTask.description) &&
                latestTitle.isNotBlank()
            ) {
                latestOnSave(latestTitle, latestNotes)
            }
        }
    }

    LaunchedEffect(showCalendarEditor) {
        if (showCalendarEditor) onLoadCalendarEvents()
    }

    LaunchedEffect(task.id, titleDraft, notesDraft) {
        if (titleDraft != task.title || notesDraft != task.description) {
            kotlinx.coroutines.delay(800L)
            if (titleDraft.isNotBlank()) {
                onSaveTitleAndNotes(titleDraft, notesDraft)
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            // Top Close bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = {
                    if (titleDraft != task.title || notesDraft != task.description) {
                        onSaveTitleAndNotes(titleDraft, notesDraft)
                    }
                    onClose()
                }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(Res.string.detail_close))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(Res.string.detail_close))
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (titleDraft != task.title || notesDraft != task.description) {
                        Button(onClick = { onSaveTitleAndNotes(titleDraft, notesDraft) }) {
                            Text(stringResource(Res.string.dialog_save))
                        }
                    }
                    if (onCopyText != null) {
                        Box {
                            IconButton(onClick = { showCopyMenu = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(Res.string.task_action_copy_title),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showCopyMenu,
                                onDismissRequest = { showCopyMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.task_action_copy_title)) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        val snap = currentCopySnapshot()
                                        if ((titleDraft != task.title || notesDraft != task.description) && titleDraft.isNotBlank()) {
                                            onSaveTitleAndNotes(titleDraft, notesDraft)
                                        }
                                        onCopyText(TaskClipboardFormatter.format(snap, includeSteps = false))
                                        showCopyMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.task_action_copy_with_steps)) },
                                    leadingIcon = { Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        val snap = currentCopySnapshot()
                                        if ((titleDraft != task.title || notesDraft != task.description) && titleDraft.isNotBlank()) {
                                            onSaveTitleAndNotes(titleDraft, notesDraft)
                                        }
                                        onCopyText(TaskClipboardFormatter.format(snap, includeSteps = true))
                                        showCopyMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (detailError != null) {
                    Text(
                        text = stringResource(detailError.toStringResource()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Editable Title + Checkbox + Star + Steps card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = task.isCompleted,
                                onCheckedChange = { onToggleComplete() }
                            )
                            OutlinedTextField(
                                value = titleDraft,
                                onValueChange = { titleDraft = it },
                                modifier = Modifier.weight(1f),
                                textStyle = MaterialTheme.typography.titleMedium,
                                singleLine = false,
                                maxLines = 3
                            )
                            IconButton(onClick = onToggleImportant) {
                                val imp = task.isImportant || task.priority <= 2
                                Icon(
                                    imageVector = if (imp) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = null,
                                    tint = if (imp) DoFlowColors.Crimson else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        val stepsHeader = if (task.totalSteps > 0) {
                            "${stringResource(Res.string.detail_steps_title)} (${task.completedSteps}/${task.totalSteps})"
                        } else {
                            stringResource(Res.string.detail_steps_title)
                        }
                        Text(
                            text = stepsHeader,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        task.subtasks.forEachIndexed { idx, step ->
                            key(step.id) {
                                var isEditingStep by remember(step.id) { mutableStateOf(false) }
                                var stepDraft by remember(step.id, step.title) { mutableStateOf(step.title) }
                                var stepMenuOpen by remember(step.id) { mutableStateOf(false) }
                                val dismissState = rememberSwipeToDismissBoxState()

                                LaunchedEffect(dismissState.currentValue) {
                                    if (dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd ||
                                        dismissState.currentValue == SwipeToDismissBoxValue.EndToStart
                                    ) {
                                        if (hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        activeStepDrafts.remove(step.id)
                                        onDeleteStep(step.id)
                                        dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                                    }
                                }

                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = !isEditingStep,
                                    enableDismissFromEndToStart = !isEditingStep,
                                    backgroundContent = {
                                        val dir = dismissState.dismissDirection
                                        val align = if (dir == SwipeToDismissBoxValue.StartToEnd) {
                                            Alignment.CenterStart
                                        } else {
                                            Alignment.CenterEnd
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (dir == SwipeToDismissBoxValue.Settled) Color.Transparent
                                                    else MaterialTheme.colorScheme.error.copy(alpha = 0.88f)
                                                )
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = align
                                        ) {
                                            if (dir != SwipeToDismissBoxValue.Settled) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = stringResource(Res.string.detail_delete_step),
                                                    tint = MaterialTheme.colorScheme.onError,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                            .padding(vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (task.subtasks.size > 1) {
                                            DragReorderHandle(
                                                index = idx,
                                                itemCount = task.subtasks.size,
                                                onMoveStep = { dir -> onMoveStep(step.id, dir) }
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                        }
                                        IconButton(
                                            onClick = { onToggleStep(step.id) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (step.isCompleted) {
                                                    Icons.Rounded.CheckCircle
                                                } else {
                                                    Icons.Rounded.RadioButtonUnchecked
                                                },
                                                contentDescription = null,
                                                tint = if (step.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        if (isEditingStep) {
                                            OutlinedTextField(
                                                value = stepDraft,
                                                onValueChange = {
                                                    stepDraft = it
                                                    activeStepDrafts[step.id] = it
                                                },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                                keyboardActions = KeyboardActions(
                                                    onDone = {
                                                        onUpdateStepTitle(step.id, stepDraft) {
                                                            activeStepDrafts.remove(step.id)
                                                            isEditingStep = false
                                                        }
                                                    }
                                                ),
                                                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                                            )
                                            IconButton(
                                                onClick = {
                                                    onUpdateStepTitle(step.id, stepDraft) {
                                                        activeStepDrafts.remove(step.id)
                                                        isEditingStep = false
                                                    }
                                                },
                                                modifier = Modifier.size(26.dp)
                                            ) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    stepDraft = step.title
                                                    activeStepDrafts.remove(step.id)
                                                    isEditingStep = false
                                                },
                                                modifier = Modifier.size(26.dp)
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            }
                                        } else {
                                            Text(
                                                text = step.title,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    textDecoration = if (step.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                                ),
                                                color = if (step.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        activeStepDrafts[step.id] = stepDraft
                                                        isEditingStep = true
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                            )
                                            Box {
                                                IconButton(
                                                    onClick = { stepMenuOpen = true },
                                                    modifier = Modifier.size(26.dp)
                                                ) {
                                                    Icon(Icons.Rounded.MoreVert, contentDescription = null, modifier = Modifier.size(16.dp))
                                                }
                                                DropdownMenu(expanded = stepMenuOpen, onDismissRequest = { stepMenuOpen = false }) {
                                                    DropdownMenuItem(
                                                        text = { Text(step.title.take(24)) },
                                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                        onClick = {
                                                            activeStepDrafts[step.id] = stepDraft
                                                            isEditingStep = true
                                                            stepMenuOpen = false
                                                        }
                                                    )
                                                    if (idx > 0) {
                                                        DropdownMenuItem(
                                                            text = { Text("↑") },
                                                            leadingIcon = { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                            onClick = { onMoveStep(step.id, -1); stepMenuOpen = false }
                                                        )
                                                    }
                                                    if (idx < task.subtasks.lastIndex) {
                                                        DropdownMenuItem(
                                                            text = { Text("↓") },
                                                            leadingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                            onClick = { onMoveStep(step.id, +1); stepMenuOpen = false }
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(Res.string.detail_promote_step)) },
                                                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                        onClick = { onPromoteStep(step.id); stepMenuOpen = false }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(Res.string.detail_delete_step), color = MaterialTheme.colorScheme.error) },
                                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp)) },
                                                        onClick = { onDeleteStep(step.id); stepMenuOpen = false }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newStepTitle,
                                onValueChange = { newStepTitle = it },
                                placeholder = { Text(stringResource(Res.string.detail_add_step_placeholder), style = MaterialTheme.typography.bodyMedium) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        onAddStep(newStepTitle) { newStepTitle = "" }
                                    }
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onAddStep(newStepTitle) { newStepTitle = "" } }) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                            }
                        }
                    }
                }

                // Add to My Day toggle
                DetailActionRow(
                    icon = Icons.Rounded.WbSunny,
                    label = if (task.isMyDay) {
                        stringResource(Res.string.detail_added_to_my_day)
                    } else {
                        stringResource(Res.string.detail_add_to_my_day)
                    },
                    highlighted = task.isMyDay,
                    accentColor = DoFlowColors.Cobalt,
                    onClick = onToggleMyDay
                )

                // Reminder / Due / Repeat / Priority / Move / Calendar card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Remind me
                        Box {
                            DetailActionRow(
                                icon = Icons.Rounded.NotificationsActive,
                                label = if (task.reminderAt != null) {
                                    stringResource(Res.string.detail_reminder_set, formatLocalDateTimeShort(task.reminderAt))
                                } else {
                                    stringResource(Res.string.detail_remind_me)
                                },
                                highlighted = task.reminderAt != null,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { showReminderMenu = true },
                                embedded = true
                            )
                            DropdownMenu(expanded = showReminderMenu, onDismissRequest = { showReminderMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.detail_reminder_in_1h)) },
                                    onClick = {
                                        onSetReminder(currentEpochMillis() + 3_600_000L)
                                        showReminderMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.detail_reminder_tonight)) },
                                    onClick = {
                                        onSetReminder(DateHelpers.dayStartMillis() + 18 * 3_600_000L)
                                        showReminderMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.detail_reminder_tomorrow_morning)) },
                                    onClick = {
                                        onSetReminder(DateHelpers.dayStartMillis() + (24 + 9) * 3_600_000L)
                                        showReminderMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.detail_reminder_pick)) },
                                    onClick = {
                                        showReminderMenu = false
                                        showReminderPickerDialog = true
                                    }
                                )
                                if (task.reminderAt != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.detail_reminder_clear)) },
                                        onClick = { onSetReminder(null); showReminderMenu = false }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Due date
                        Box {
                            val dueLabel = if (!task.dueDate.isNullOrBlank()) {
                                listOfNotNull(task.dueDate, task.dueTime).joinToString(" ")
                            } else {
                                stringResource(Res.string.detail_add_due_date)
                            }
                            DetailActionRow(
                                icon = Icons.Rounded.CalendarMonth,
                                label = dueLabel,
                                highlighted = !task.dueDate.isNullOrBlank(),
                                accentColor = DoFlowColors.Teal,
                                onClick = { showDueMenu = true },
                                embedded = true
                            )
                            DropdownMenu(expanded = showDueMenu, onDismissRequest = { showDueMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.due_today)) },
                                    onClick = { onSetDueDate(DateHelpers.todayIso(), task.dueTime); showDueMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.due_tomorrow)) },
                                    onClick = { onSetDueDate(DateHelpers.tomorrowIso(), task.dueTime); showDueMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.due_pick_date)) },
                                    onClick = {
                                        showDueMenu = false
                                        showDuePickerDialog = true
                                    }
                                )
                                if (!task.dueDate.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.due_clear)) },
                                        onClick = { onSetDueDate(null, null); showDueMenu = false }
                                    )
                                }
                            }
                        }

                        // Recurrence (optional module)
                        if (modules.recurrenceEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Box {
                                DetailActionRow(
                                    icon = Icons.Rounded.Repeat,
                                    label = task.recurrence ?: stringResource(Res.string.detail_repeat),
                                    highlighted = !task.recurrence.isNullOrBlank(),
                                    accentColor = DoFlowColors.Violet,
                                    onClick = { showRepeatMenu = true },
                                    embedded = true
                                )
                                DropdownMenu(expanded = showRepeatMenu, onDismissRequest = { showRepeatMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.detail_repeat_none)) },
                                        onClick = { onSetRecurrence(null); showRepeatMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.detail_repeat_daily)) },
                                        onClick = { onSetRecurrence(RecurrencePreset.DAILY.rule); showRepeatMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.detail_repeat_weekdays)) },
                                        onClick = { onSetRecurrence(RecurrencePreset.WEEKDAYS.rule); showRepeatMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.detail_repeat_weekly)) },
                                        onClick = { onSetRecurrence(RecurrencePreset.WEEKLY.rule); showRepeatMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.detail_repeat_monthly)) },
                                        onClick = { onSetRecurrence(RecurrencePreset.MONTHLY.rule); showRepeatMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.detail_repeat_yearly)) },
                                        onClick = { onSetRecurrence(RecurrencePreset.YEARLY.rule); showRepeatMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.detail_repeat_custom)) },
                                        onClick = {
                                            showRepeatMenu = false
                                            showCustomRepeatDialog = true
                                        }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Priority
                        Box {
                            val priorityVis = priorityVisualFor(task.priority)
                            val priorityText = stringResource(priorityVis.labelRes)
                            DetailActionRow(
                                icon = Icons.Rounded.Flag,
                                label = "${stringResource(Res.string.priority_label)}: $priorityText",
                                highlighted = task.priority != 4,
                                accentColor = priorityVis.color,
                                onClick = { showPriorityMenu = true },
                                embedded = true
                            )
                            DropdownMenu(expanded = showPriorityMenu, onDismissRequest = { showPriorityMenu = false }) {
                                listOf(1, 2, 3, 4).forEach { level ->
                                    val pv = priorityVisualFor(level)
                                    DropdownMenuItem(
                                        text = { Text(stringResource(pv.labelRes)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Flag,
                                                contentDescription = null,
                                                tint = pv.color,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = { onSetPriority(level); showPriorityMenu = false }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Move to List
                        Box {
                            val currentListName = projects.firstOrNull { it.id == task.projectId }?.name
                                ?: stringResource(Res.string.smart_tasks)
                            DetailActionRow(
                                icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                                label = "${stringResource(Res.string.detail_move_list)}: $currentListName",
                                highlighted = false,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { showMoveMenu = true },
                                embedded = true
                            )
                            DropdownMenu(expanded = showMoveMenu, onDismissRequest = { showMoveMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.smart_tasks)) },
                                    onClick = { onMoveToProject(null); showMoveMenu = false }
                                )
                                projects.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(p.name) },
                                        onClick = { onMoveToProject(p.id); showMoveMenu = false }
                                    )
                                }
                            }
                        }

                        if (sections.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            var showSectionMenu by remember { mutableStateOf(false) }
                            val currentSectionName = sections.firstOrNull { it.id == task.sectionId }?.name
                                ?: stringResource(Res.string.section_unsectioned)
                            Box {
                                DetailActionRow(
                                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                                    label = "${stringResource(Res.string.detail_section)}: $currentSectionName",
                                    highlighted = task.sectionId != null,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    onClick = { showSectionMenu = true },
                                    embedded = true
                                )
                                DropdownMenu(expanded = showSectionMenu, onDismissRequest = { showSectionMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.section_unsectioned)) },
                                        onClick = { onSetSection(null); showSectionMenu = false }
                                    )
                                    sections.forEach { sec ->
                                        DropdownMenuItem(
                                            text = { Text(sec.name) },
                                            onClick = { onSetSection(sec.id); showSectionMenu = false }
                                        )
                                    }
                                }
                            }
                        }

                        if (projectMembers.isNotEmpty() || task.assigneeId != null) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            var showAssigneeMenu by remember { mutableStateOf(false) }
                            val assigneeLabel = projectMembers.firstOrNull { it.userId == task.assigneeId }?.name
                                ?: task.assigneeId
                                ?: stringResource(Res.string.detail_unassigned)
                            Box {
                                DetailActionRow(
                                    icon = Icons.Rounded.PersonOutline,
                                    label = "${stringResource(Res.string.detail_assignee)}: $assigneeLabel",
                                    highlighted = !task.assigneeId.isNullOrBlank(),
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    onClick = { showAssigneeMenu = true },
                                    embedded = true
                                )
                                DropdownMenu(
                                    expanded = showAssigneeMenu,
                                    onDismissRequest = { showAssigneeMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.detail_unassigned)) },
                                        onClick = {
                                            onSetAssignee(null)
                                            showAssigneeMenu = false
                                        }
                                    )
                                    projectMembers.forEach { member ->
                                        DropdownMenuItem(
                                            text = { Text(member.name) },
                                            onClick = {
                                                onSetAssignee(member.userId)
                                                showAssigneeMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Labels picker
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DetailActionRow(
                            icon = Icons.AutoMirrored.Rounded.Label,
                            label = stringResource(Res.string.detail_labels),
                            highlighted = task.labels.isNotEmpty(),
                            accentColor = DoFlowColors.Amber,
                            onClick = { showLabelsEditor = !showLabelsEditor },
                            embedded = true
                        )
                        if (showLabelsEditor) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    allLabels.forEach { label ->
                                        val attached = task.labels.any { it.id == label.id }
                                        FilterChip(
                                            selected = attached,
                                            onClick = { onToggleLabel(label.id, attached) },
                                            label = { Text(label.name, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = newLabelName,
                                        onValueChange = { newLabelName = it },
                                        placeholder = { Text(stringResource(Res.string.detail_create_label), style = MaterialTheme.typography.labelMedium) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        onCreateLabel(newLabelName, DoFlowColors.PresetListSwatches.first())
                                        newLabelName = ""
                                    }) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                    }
                                }
                            }
                        }

                        // Calendar Link (optional module)
                        if (modules.calendarLinkingEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailActionRow(
                                icon = Icons.AutoMirrored.Rounded.EventNote,
                                label = if (!task.calendarEventSummary.isNullOrBlank()) {
                                    stringResource(Res.string.detail_calendar_linked, task.calendarEventSummary)
                                } else {
                                    stringResource(Res.string.detail_link_calendar)
                                },
                                highlighted = !task.calendarEventUid.isNullOrBlank(),
                                accentColor = DoFlowColors.Teal,
                                onClick = { showCalendarEditor = !showCalendarEditor },
                                embedded = true
                            )
                            if (showCalendarEditor) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    if (!task.calendarEventUid.isNullOrBlank()) {
                                        TextButton(onClick = { onLinkCalendarEvent(null); showCalendarEditor = false }) {
                                            Text(stringResource(Res.string.detail_calendar_unlink))
                                        }
                                    }
                                    if (calendarEvents.isEmpty()) {
                                        Text(
                                            text = stringResource(Res.string.detail_calendar_none),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        calendarEvents.take(6).forEach { ev ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        onLinkCalendarEvent(ev)
                                                        showCalendarEditor = false
                                                    }
                                                    .padding(vertical = 6.dp, horizontal = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${ev.startDate} • ${ev.summary}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Embedded Pomodoro Timer Card (optional module)
                if (modules.pomodoroEnabled) {
                    PomodoroTimerCard(
                        state = pomodoroState,
                        onSwitchMode = onPomodoroMode,
                        onStartOrResume = onPomodoroStart,
                        onPause = onPomodoroPause,
                        onReset = onPomodoroReset,
                        onFinishAndLog = onPomodoroFinish,
                        onEditDuration = onPomodoroEditDuration,
                        onOpenHistory = onOpenPomodoroHistory,
                        onOpenFocus = onOpenPomodoroFocus
                    )
                }

                // Custom Fields
                if (customFields.isNotEmpty() || task.projectId != null) {
                    CustomFieldsSection(
                        fields = customFields,
                        values = taskFieldValues,
                        onSetValue = onSetCustomFieldValue,
                        onCreateField = onCreateCustomField
                    )
                }

                // Rich Markdown Notes Editor & Preview
                MarkdownNotesCard(
                    notesDraft = notesDraft,
                    onNotesChange = { notesDraft = it },
                    onNotesSave = {
                        if (titleDraft.isNotBlank()) {
                            onSaveTitleAndNotes(titleDraft, notesDraft)
                        }
                    }
                )

                // Attachments (Links & Files)
                TaskAttachmentsSection(
                    attachments = attachments,
                    onAddLink = onAddLinkAttachment,
                    onDeleteAttachment = onDeleteAttachment,
                    onUploadFile = onUploadFileAttachment,
                    onPreviewAttachment = onPreviewAttachment,
                    onDownloadAttachment = onDownloadAttachment
                )

                // Task Comments
                TaskCommentsSection(
                    comments = comments,
                    onAddComment = onAddComment,
                    onDeleteComment = onDeleteComment
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Footer with creation timestamp and Delete Task
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(Res.string.detail_created_fmt, formatLocalDateTimeShort(task.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDeleteTask) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(Res.string.detail_delete_task),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (showDuePickerDialog) {
        DueDateTimePickerDialog(
            initialDateIso = task.dueDate,
            initialTimeHhMm = task.dueTime,
            onConfirm = { dateIso, timeHhMm -> onSetDueDate(dateIso, timeHhMm) },
            onClear = { onSetDueDate(null, null) },
            onDismiss = { showDuePickerDialog = false }
        )
    }

    if (showReminderPickerDialog) {
        ReminderDateTimePickerDialog(
            initialReminderAtMillis = task.reminderAt,
            onConfirm = { millis -> onSetReminder(millis) },
            onClear = { onSetReminder(null) },
            onDismiss = { showReminderPickerDialog = false }
        )
    }

    if (showCustomRepeatDialog) {
        CustomRecurrenceDialog(
            initialRule = task.recurrence,
            onSave = { rule -> onSetRecurrence(rule) },
            onDismiss = { showCustomRepeatDialog = false }
        )
    }
}

@Composable
private fun DetailActionRow(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    embedded: Boolean = false
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (highlighted) accentColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (embedded) {
        content()
    } else {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            content()
        }
    }
}
