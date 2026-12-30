package com.redpandaium.doflow.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.E2eeState
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SavedViewItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.model.TaskSortOption
import com.redpandaium.doflow.domain.parser.QuickAddParser
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.add_task_button
import com.redpandaium.doflow.resources.bulk_cancel
import com.redpandaium.doflow.resources.bulk_complete
import com.redpandaium.doflow.resources.bulk_delete
import com.redpandaium.doflow.resources.bulk_move
import com.redpandaium.doflow.resources.bulk_priority
import com.redpandaium.doflow.resources.bulk_selected_fmt
import com.redpandaium.doflow.resources.completed_section
import com.redpandaium.doflow.resources.detail_delete_task
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.add_task_placeholder
import com.redpandaium.doflow.resources.due_apply
import com.redpandaium.doflow.resources.due_clear
import com.redpandaium.doflow.resources.due_pick_date
import com.redpandaium.doflow.resources.due_suggestion_fmt
import com.redpandaium.doflow.resources.due_today
import com.redpandaium.doflow.resources.due_tomorrow
import com.redpandaium.doflow.resources.empty_list_subtitle
import com.redpandaium.doflow.resources.empty_list_title
import com.redpandaium.doflow.resources.filter_hide_completed
import com.redpandaium.doflow.resources.filter_show_completed
import com.redpandaium.doflow.resources.group_later
import com.redpandaium.doflow.resources.group_overdue
import com.redpandaium.doflow.resources.group_this_week
import com.redpandaium.doflow.resources.group_today
import com.redpandaium.doflow.resources.group_tomorrow
import com.redpandaium.doflow.resources.nav_menu
import com.redpandaium.doflow.resources.nav_pin_mini_widget
import com.redpandaium.doflow.resources.priority_label
import com.redpandaium.doflow.resources.search_empty
import com.redpandaium.doflow.resources.search_results_title
import com.redpandaium.doflow.resources.smart_assigned
import com.redpandaium.doflow.resources.smart_important
import com.redpandaium.doflow.resources.smart_my_day
import com.redpandaium.doflow.resources.smart_planned
import com.redpandaium.doflow.resources.smart_tasks
import com.redpandaium.doflow.resources.sort_alphabetical
import com.redpandaium.doflow.resources.sort_by
import com.redpandaium.doflow.resources.sort_created
import com.redpandaium.doflow.resources.sort_due_date
import com.redpandaium.doflow.resources.sort_manual
import com.redpandaium.doflow.resources.sort_priority
import com.redpandaium.doflow.resources.task_action_copy_title
import com.redpandaium.doflow.resources.task_action_copy_with_steps
import com.redpandaium.doflow.resources.task_action_select_multiple
import com.redpandaium.doflow.resources.what_now_btn
import com.redpandaium.doflow.ui.haptics.rememberDoFlowHaptics
import com.redpandaium.doflow.util.TaskClipboardFormatter
import com.redpandaium.doflow.resources.detail_reminder_clear
import com.redpandaium.doflow.resources.detail_reminder_in_1h
import com.redpandaium.doflow.resources.detail_reminder_pick
import com.redpandaium.doflow.resources.detail_reminder_tonight
import com.redpandaium.doflow.resources.detail_reminder_tomorrow_morning
import com.redpandaium.doflow.resources.section_add
import com.redpandaium.doflow.resources.section_name_label
import com.redpandaium.doflow.resources.section_new_title
import com.redpandaium.doflow.resources.section_unsectioned
import com.redpandaium.doflow.resources.view_mode_board
import com.redpandaium.doflow.resources.view_mode_list
import com.redpandaium.doflow.ui.theme.priorityVisualFor
import com.redpandaium.doflow.util.formatLocalDateTimeShort
import com.redpandaium.doflow.ui.i18n.toStringResource
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.theme.isColorLight
import com.redpandaium.doflow.ui.theme.parseColorHex
import com.redpandaium.doflow.ui.viewmodel.PlannedGroupKey
import com.redpandaium.doflow.ui.viewmodel.TaskCanvasState
import com.redpandaium.doflow.ui.viewmodel.TaskViewLayout
import com.redpandaium.doflow.util.DateHelpers
import com.redpandaium.doflow.util.currentEpochMillis
import org.jetbrains.compose.resources.stringResource

@Composable
fun TaskCanvas(
    selection: TaskListSelection,
    projects: List<ProjectItem>,
    savedViews: List<SavedViewItem> = emptyList(),
    e2eeState: E2eeState = E2eeState(),
    canvasState: TaskCanvasState,
    selectedTaskId: String?,
    quickAddError: ValidationError?,
    focusQuickAddNonce: Int,
    showDrawerButton: Boolean,
    showPinMiniWidgetButton: Boolean,
    onOpenDrawer: () -> Unit,
    onPinMiniWidget: () -> Unit,
    onUnlockE2eePassphrase: (String, (Boolean) -> Unit) -> Unit = { _, _ -> },
    onUnlockE2eeRecoveryKey: (String, (Boolean) -> Unit) -> Unit = { _, _ -> },
    onSortChange: (TaskSortOption) -> Unit,
    onToggleShowCompleted: () -> Unit,
    onToggleCompletedSection: () -> Unit,
    onSelectTask: (String) -> Unit,
    onToggleTaskComplete: (String) -> Unit,
    onToggleTaskImportant: (String) -> Unit,
    onDeleteTask: (String) -> Unit = {},
    onCopyText: (String) -> Unit = {},
    onMoveTask: (String, Int) -> Unit = { _, _ -> },
    onReorderTasks: (List<String>) -> Unit = {},
    onOpenWhatToDoNow: (() -> Unit)? = null,
    onNonManualReorderHint: () -> Unit = {},
    showDesktopDragHandle: Boolean = false,
    onCreateSection: (String, String) -> Unit = { _, _ -> },
    onDeleteSection: (String) -> Unit = {},
    onMoveTaskToSection: (String, String?) -> Unit = { _, _ -> },
    onSetViewLayout: (TaskViewLayout) -> Unit = {},
    multiSelectIds: Set<String> = emptySet(),
    onToggleMultiSelectTask: (String) -> Unit = {},
    onClearMultiSelect: () -> Unit = {},
    onBulkComplete: () -> Unit = {},
    onBulkSetPriority: (Int) -> Unit = {},
    onBulkMoveToProject: (String?) -> Unit = {},
    onBulkDelete: () -> Unit = {},
    onQuickAdd: (title: String, projectId: String?, dueDate: String?, dueTime: String?, reminderAt: Long?, priority: Int, clear: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeProject = (selection as? TaskListSelection.CustomProject)?.let { sel ->
        projects.firstOrNull { it.id == sel.projectId }
    }
    val activeView = (selection as? TaskListSelection.SavedView)?.let { sel ->
        savedViews.firstOrNull { it.id == sel.viewId }
    }

    val accentColor = when (selection) {
        is TaskListSelection.Smart -> parseColorHex(selection.type.accentHex)
        is TaskListSelection.CustomProject -> parseColorHex(activeProject?.colorHex)
        is TaskListSelection.SavedView -> parseColorHex(activeView?.colorHex)
        is TaskListSelection.Search -> DoFlowColors.Cobalt
    }
    val headerForeground = if (isColorLight(accentColor)) Color(0xFF1B1C1E) else Color.White

    val headerTitle = when (selection) {
        is TaskListSelection.Smart -> when (selection.type) {
            SmartListType.MY_DAY -> stringResource(Res.string.smart_my_day)
            SmartListType.IMPORTANT -> stringResource(Res.string.smart_important)
            SmartListType.PLANNED -> stringResource(Res.string.smart_planned)
            SmartListType.ASSIGNED_TO_ME -> stringResource(Res.string.smart_assigned)
            SmartListType.TASKS -> stringResource(Res.string.smart_tasks)
        }
        is TaskListSelection.CustomProject -> activeProject?.name ?: stringResource(Res.string.smart_tasks)
        is TaskListSelection.SavedView -> activeView?.name ?: stringResource(Res.string.smart_tasks)
        is TaskListSelection.Search -> stringResource(Res.string.search_results_title)
    }

    val headerSubtitle = when {
        selection == TaskListSelection.Smart(SmartListType.MY_DAY) -> DateHelpers.todayIso()
        selection is TaskListSelection.Search -> "\"${selection.query}\""
        selection is TaskListSelection.SavedView && activeView != null && activeView.query.isNotBlank() -> activeView.query
        else -> null
    }

    val showListBadges = selection !is TaskListSelection.CustomProject
    var sortMenuOpen by remember { mutableStateOf(false) }
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var collapsedSections by remember(selection.selectionId) { mutableStateOf(setOf<String>()) }
    var contextMenuTaskId by remember { mutableStateOf<String?>(null) }
    var selectModeActive by remember(selection.selectionId) { mutableStateOf(false) }

    val haptics = rememberDoFlowHaptics()
    val dragState = rememberTaskDragReorderState()
    val edgeZonePx = with(LocalDensity.current) { 56.dp.toPx() }

    LaunchedEffect(selection.selectionId) {
        dragState.cancelDrag()
    }
    LaunchedEffect(multiSelectIds.isEmpty()) {
        if (multiSelectIds.isEmpty() && selectModeActive) {
            // Keep selectModeActive only when explicitly activated before checking the first item
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Colored / Gradient Header Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.92f),
                            accentColor.copy(alpha = 0.72f)
                        )
                    )
                )
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showDrawerButton) {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = stringResource(Res.string.nav_menu),
                            tint = headerForeground
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = headerForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!headerSubtitle.isNullOrBlank()) {
                        Text(
                            text = headerSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = headerForeground.copy(alpha = 0.85f)
                        )
                    }
                }

                if (showPinMiniWidgetButton) {
                    TextButton(onClick = onPinMiniWidget) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = headerForeground,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(Res.string.nav_pin_mini_widget),
                            color = headerForeground,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                if (onOpenWhatToDoNow != null && selection !is TaskListSelection.Search) {
                    IconButton(onClick = onOpenWhatToDoNow) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(Res.string.what_now_btn),
                            tint = headerForeground
                        )
                    }
                }

                if (selection is TaskListSelection.CustomProject) {
                    val isBoard = canvasState.viewLayout == TaskViewLayout.BOARD
                    IconButton(
                        onClick = {
                            onSetViewLayout(if (isBoard) TaskViewLayout.LIST else TaskViewLayout.BOARD)
                        }
                    ) {
                        Icon(
                            imageVector = if (isBoard) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.ViewColumn,
                            contentDescription = stringResource(
                                if (isBoard) Res.string.view_mode_list else Res.string.view_mode_board
                            ),
                            tint = headerForeground
                        )
                    }
                }

                Box {
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(Res.string.sort_by),
                            tint = headerForeground
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false }
                    ) {
                        SortMenuOption(
                            label = stringResource(Res.string.sort_manual),
                            selected = canvasState.sortOption == TaskSortOption.MANUAL
                        ) {
                            onSortChange(TaskSortOption.MANUAL)
                            sortMenuOpen = false
                        }
                        SortMenuOption(
                            label = stringResource(Res.string.sort_due_date),
                            selected = canvasState.sortOption == TaskSortOption.DUE_DATE
                        ) {
                            onSortChange(TaskSortOption.DUE_DATE)
                            sortMenuOpen = false
                        }
                        SortMenuOption(
                            label = stringResource(Res.string.sort_priority),
                            selected = canvasState.sortOption == TaskSortOption.PRIORITY
                        ) {
                            onSortChange(TaskSortOption.PRIORITY)
                            sortMenuOpen = false
                        }
                        SortMenuOption(
                            label = stringResource(Res.string.sort_alphabetical),
                            selected = canvasState.sortOption == TaskSortOption.ALPHABETICAL
                        ) {
                            onSortChange(TaskSortOption.ALPHABETICAL)
                            sortMenuOpen = false
                        }
                        SortMenuOption(
                            label = stringResource(Res.string.sort_created),
                            selected = canvasState.sortOption == TaskSortOption.CREATED_DATE
                        ) {
                            onSortChange(TaskSortOption.CREATED_DATE)
                            sortMenuOpen = false
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (canvasState.showCompleted) {
                                        stringResource(Res.string.filter_hide_completed)
                                    } else {
                                        stringResource(Res.string.filter_show_completed)
                                    }
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (canvasState.showCompleted) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                onToggleShowCompleted()
                                sortMenuOpen = false
                            }
                        )
                        if (canvasState.openTasks.isNotEmpty() || canvasState.completedTasks.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.task_action_select_multiple)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    selectModeActive = !selectModeActive
                                    if (!selectModeActive) onClearMultiSelect()
                                    sortMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // E2EE Unlock Banner when account key is locked
        E2eeBannerIfLocked(
            e2eeState = e2eeState,
            onUnlockPassphrase = onUnlockE2eePassphrase,
            onUnlockRecoveryKey = onUnlockE2eeRecoveryKey
        )

        val isMultiMode = selectModeActive || multiSelectIds.isNotEmpty()
        AnimatedVisibility(visible = multiSelectIds.isNotEmpty()) {
            BulkActionToolbar(
                selectedCount = multiSelectIds.size,
                projects = projects,
                onComplete = {
                    selectModeActive = false
                    onBulkComplete()
                },
                onSetPriority = {
                    selectModeActive = false
                    onBulkSetPriority(it)
                },
                onMoveToProject = {
                    selectModeActive = false
                    onBulkMoveToProject(it)
                },
                onDelete = {
                    selectModeActive = false
                    onBulkDelete()
                },
                onClear = {
                    selectModeActive = false
                    onClearMultiSelect()
                }
            )
        }

        // Task List Content
        val rowClickFor: (String) -> Unit = { id ->
            if (isMultiMode) onToggleMultiSelectTask(id) else onSelectTask(id)
        }
        val isEmpty = canvasState.openTasks.isEmpty() &&
            canvasState.sections.isEmpty() &&
            (!canvasState.showCompleted || canvasState.completedTasks.isEmpty())

        if (canvasState.viewLayout == TaskViewLayout.BOARD && selection is TaskListSelection.CustomProject) {
            BoardView(
                openTasks = canvasState.openTasks,
                sections = canvasState.sections,
                selectedTaskId = selectedTaskId,
                accentColor = accentColor,
                onSelectTask = onSelectTask,
                onToggleComplete = onToggleTaskComplete,
                onToggleImportant = onToggleTaskImportant,
                onMoveTaskToSection = onMoveTaskToSection,
                onDeleteSection = onDeleteSection,
                onOpenCreateSection = { showAddSectionDialog = true },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else if (isEmpty) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (selection is TaskListSelection.Search) {
                            Icons.Rounded.Search
                        } else {
                            Icons.Rounded.FolderOpen
                        },
                        contentDescription = null,
                        tint = accentColor.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (selection is TaskListSelection.Search) {
                            stringResource(Res.string.search_empty)
                        } else {
                            stringResource(Res.string.empty_list_title)
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (selection !is TaskListSelection.Search) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(Res.string.empty_list_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                state = dragState.lazyListState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selection == TaskListSelection.Smart(SmartListType.PLANNED)) {
                    canvasState.plannedGroups.forEach { (group, groupTasks) ->
                        item(key = "header_${group.name}") {
                            val groupTitle = when (group) {
                                PlannedGroupKey.OVERDUE -> stringResource(Res.string.group_overdue)
                                PlannedGroupKey.TODAY -> stringResource(Res.string.group_today)
                                PlannedGroupKey.TOMORROW -> stringResource(Res.string.group_tomorrow)
                                PlannedGroupKey.THIS_WEEK -> stringResource(Res.string.group_this_week)
                                PlannedGroupKey.LATER -> stringResource(Res.string.group_later)
                            }
                            Text(
                                text = "$groupTitle (${groupTasks.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (group == PlannedGroupKey.OVERDUE) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    accentColor
                                },
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                            )
                        }
                        items(groupTasks, key = { it.id }) { task ->
                            SwipeableTaskRow(
                                task = task,
                                accentColor = accentColor,
                                isSelected = task.id == selectedTaskId,
                                showListBadge = true,
                                isMultiMode = isMultiMode,
                                isMultiSelected = task.id in multiSelectIds,
                                onToggleComplete = { onToggleTaskComplete(task.id) },
                                onToggleImportant = { onToggleTaskImportant(task.id) },
                                onDelete = { onDeleteTask(task.id) },
                                onClick = { rowClickFor(task.id) },
                                onLongClick = {
                                    if (isMultiMode) onToggleMultiSelectTask(task.id) else contextMenuTaskId = task.id
                                }
                            )
                        }
                    }
                } else if (selection is TaskListSelection.CustomProject && canvasState.sections.isNotEmpty()) {
                    val enableSectionDrag = canvasState.sortOption == TaskSortOption.MANUAL && !isMultiMode
                    val unsectionedRaw = canvasState.openTasks.filter { t ->
                        t.sectionId == null || canvasState.sections.none { it.id == t.sectionId }
                    }
                    val unsectioned = dragState.orderedTasksFor("sec:none", unsectionedRaw)
                    if (unsectioned.isNotEmpty()) {
                        item(key = "sec_header_none") {
                            Text(
                                text = "${stringResource(Res.string.section_unsectioned)} (${unsectioned.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp, start = 4.dp)
                            )
                        }
                        items(unsectioned.size, key = { idx -> unsectioned[idx].id }) { idx ->
                            val task = unsectioned[idx]
                            val isRowDragging = dragState.draggedTaskId == task.id
                            SwipeableTaskRow(
                                task = task,
                                accentColor = accentColor,
                                isSelected = task.id == selectedTaskId,
                                showListBadge = false,
                                isMultiMode = isMultiMode,
                                isMultiSelected = task.id in multiSelectIds,
                                isAnyDragging = dragState.isDragging,
                                isDragging = isRowDragging,
                                dragOffsetY = if (isRowDragging) dragState.draggingOffsetY else 0f,
                                onToggleComplete = {
                                    haptics.confirm()
                                    onToggleTaskComplete(task.id)
                                },
                                onToggleImportant = {
                                    haptics.confirm()
                                    onToggleTaskImportant(task.id)
                                },
                                onDelete = { onDeleteTask(task.id) },
                                onClick = { rowClickFor(task.id) },
                                onLongClick = if (enableSectionDrag || isMultiMode) null else onNonManualReorderHint,
                                onSecondaryClick = { contextMenuTaskId = task.id },
                                dragIndex = if (showDesktopDragHandle && enableSectionDrag) idx else null,
                                dragTotalCount = unsectioned.size,
                                onDragMoveStep = if (showDesktopDragHandle && enableSectionDrag) { dir ->
                                    val moved = TaskDragReorderState.moveItem(unsectioned.map { it.id }, idx, idx + dir)
                                    val merged = TaskDragReorderState.mergeSectionOrder(canvasState.openTasks.map { it.id }, moved)
                                    onReorderTasks(merged)
                                } else null,
                                rowDragModifier = Modifier.longPressDragReorder(
                                    enabled = enableSectionDrag && unsectioned.size > 1,
                                    dragState = dragState,
                                    containerKey = "sec:none",
                                    taskId = task.id,
                                    currentIdsProvider = { unsectionedRaw.map { it.id } },
                                    edgeZonePx = edgeZonePx,
                                    onDragStartHaptic = haptics::longPress,
                                    onSwapHaptic = haptics::stepSwap,
                                    onDrop = { _, finalIds ->
                                        val merged = TaskDragReorderState.mergeSectionOrder(
                                            canvasState.openTasks.map { it.id },
                                            finalIds
                                        )
                                        onReorderTasks(merged)
                                    }
                                ),
                                handleDragModifier = if (showDesktopDragHandle && enableSectionDrag && unsectioned.size > 1) {
                                    Modifier.immediateDragReorder(
                                        enabled = true,
                                        dragState = dragState,
                                        containerKey = "sec:none",
                                        taskId = task.id,
                                        currentIdsProvider = { unsectionedRaw.map { it.id } },
                                        edgeZonePx = edgeZonePx,
                                        onDragStartHaptic = haptics::longPress,
                                        onSwapHaptic = haptics::stepSwap,
                                        onDrop = { _, finalIds ->
                                            val merged = TaskDragReorderState.mergeSectionOrder(
                                                canvasState.openTasks.map { it.id },
                                                finalIds
                                            )
                                            onReorderTasks(merged)
                                        }
                                    )
                                } else null,
                                modifier = if (isRowDragging) Modifier else Modifier.animateItem()
                            )
                        }
                    }

                    canvasState.sections.forEach { section ->
                        val secContainerKey = "sec:${section.id}"
                        val secTasksRaw = canvasState.openTasks.filter { it.sectionId == section.id }
                        val secTasks = dragState.orderedTasksFor(secContainerKey, secTasksRaw)
                        val isCollapsed = section.id in collapsedSections
                        item(key = "sec_header_${section.id}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        collapsedSections = if (isCollapsed) {
                                            collapsedSections - section.id
                                        } else {
                                            collapsedSections + section.id
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${section.name} (${secTasks.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = accentColor,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onDeleteSection(section.id) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        if (!isCollapsed) {
                            items(secTasks.size, key = { idx -> secTasks[idx].id }) { idx ->
                                val task = secTasks[idx]
                                val isRowDragging = dragState.draggedTaskId == task.id
                                SwipeableTaskRow(
                                    task = task,
                                    accentColor = accentColor,
                                    isSelected = task.id == selectedTaskId,
                                    showListBadge = false,
                                    isMultiMode = isMultiMode,
                                    isMultiSelected = task.id in multiSelectIds,
                                    isAnyDragging = dragState.isDragging,
                                    isDragging = isRowDragging,
                                    dragOffsetY = if (isRowDragging) dragState.draggingOffsetY else 0f,
                                    onToggleComplete = {
                                        haptics.confirm()
                                        onToggleTaskComplete(task.id)
                                    },
                                    onToggleImportant = {
                                        haptics.confirm()
                                        onToggleTaskImportant(task.id)
                                    },
                                    onDelete = { onDeleteTask(task.id) },
                                    onClick = { rowClickFor(task.id) },
                                    onLongClick = if (enableSectionDrag || isMultiMode) null else onNonManualReorderHint,
                                    onSecondaryClick = { contextMenuTaskId = task.id },
                                    dragIndex = if (showDesktopDragHandle && enableSectionDrag) idx else null,
                                    dragTotalCount = secTasks.size,
                                    onDragMoveStep = if (showDesktopDragHandle && enableSectionDrag) { dir ->
                                        val moved = TaskDragReorderState.moveItem(secTasks.map { it.id }, idx, idx + dir)
                                        val merged = TaskDragReorderState.mergeSectionOrder(canvasState.openTasks.map { it.id }, moved)
                                        onReorderTasks(merged)
                                    } else null,
                                    rowDragModifier = Modifier.longPressDragReorder(
                                        enabled = enableSectionDrag && secTasks.size > 1,
                                        dragState = dragState,
                                        containerKey = secContainerKey,
                                        taskId = task.id,
                                        currentIdsProvider = { secTasksRaw.map { it.id } },
                                        edgeZonePx = edgeZonePx,
                                        onDragStartHaptic = haptics::longPress,
                                        onSwapHaptic = haptics::stepSwap,
                                        onDrop = { _, finalIds ->
                                            val merged = TaskDragReorderState.mergeSectionOrder(
                                                canvasState.openTasks.map { it.id },
                                                finalIds
                                            )
                                            onReorderTasks(merged)
                                        }
                                    ),
                                    handleDragModifier = if (showDesktopDragHandle && enableSectionDrag && secTasks.size > 1) {
                                        Modifier.immediateDragReorder(
                                            enabled = true,
                                            dragState = dragState,
                                            containerKey = secContainerKey,
                                            taskId = task.id,
                                            currentIdsProvider = { secTasksRaw.map { it.id } },
                                            edgeZonePx = edgeZonePx,
                                            onDragStartHaptic = haptics::longPress,
                                            onSwapHaptic = haptics::stepSwap,
                                            onDrop = { _, finalIds ->
                                                val merged = TaskDragReorderState.mergeSectionOrder(
                                                    canvasState.openTasks.map { it.id },
                                                    finalIds
                                                )
                                                onReorderTasks(merged)
                                            }
                                        )
                                    } else null,
                                    modifier = if (isRowDragging) Modifier else Modifier.animateItem()
                                )
                            }
                        }
                    }
                } else {
                    val enableDrag = canvasState.sortOption == TaskSortOption.MANUAL && !isMultiMode
                    val orderedOpen = dragState.orderedTasksFor("main", canvasState.openTasks)
                    items(orderedOpen.size, key = { idx -> orderedOpen[idx].id }) { idx ->
                        val task = orderedOpen[idx]
                        val isRowDragging = dragState.draggedTaskId == task.id
                        SwipeableTaskRow(
                            task = task,
                            accentColor = accentColor,
                            isSelected = task.id == selectedTaskId,
                            showListBadge = showListBadges,
                            isMultiMode = isMultiMode,
                            isMultiSelected = task.id in multiSelectIds,
                            isAnyDragging = dragState.isDragging,
                            isDragging = isRowDragging,
                            dragOffsetY = if (isRowDragging) dragState.draggingOffsetY else 0f,
                            onToggleComplete = {
                                haptics.confirm()
                                onToggleTaskComplete(task.id)
                            },
                            onToggleImportant = {
                                haptics.confirm()
                                onToggleTaskImportant(task.id)
                            },
                            onDelete = { onDeleteTask(task.id) },
                            onClick = { rowClickFor(task.id) },
                            onLongClick = if (enableDrag || isMultiMode) null else onNonManualReorderHint,
                            onSecondaryClick = { contextMenuTaskId = task.id },
                            dragIndex = if (showDesktopDragHandle && enableDrag) idx else null,
                            dragTotalCount = orderedOpen.size,
                            onDragMoveStep = if (showDesktopDragHandle && enableDrag) { dir -> onMoveTask(task.id, dir) } else null,
                            rowDragModifier = Modifier.longPressDragReorder(
                                enabled = enableDrag && orderedOpen.size > 1,
                                dragState = dragState,
                                containerKey = "main",
                                taskId = task.id,
                                currentIdsProvider = { canvasState.openTasks.map { it.id } },
                                edgeZonePx = edgeZonePx,
                                onDragStartHaptic = haptics::longPress,
                                onSwapHaptic = haptics::stepSwap,
                                onDrop = { _, finalIds -> onReorderTasks(finalIds) }
                            ),
                            handleDragModifier = if (showDesktopDragHandle && enableDrag && orderedOpen.size > 1) {
                                Modifier.immediateDragReorder(
                                    enabled = true,
                                    dragState = dragState,
                                    containerKey = "main",
                                    taskId = task.id,
                                    currentIdsProvider = { canvasState.openTasks.map { it.id } },
                                    edgeZonePx = edgeZonePx,
                                    onDragStartHaptic = haptics::longPress,
                                    onSwapHaptic = haptics::stepSwap,
                                    onDrop = { _, finalIds -> onReorderTasks(finalIds) }
                                )
                            } else null,
                            modifier = if (isRowDragging) Modifier else Modifier.animateItem()
                        )
                    }
                }

                if (selection is TaskListSelection.CustomProject) {
                    item(key = "add_section_btn") {
                        TextButton(onClick = { showAddSectionDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(Res.string.section_add).removePrefix("+ "), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (canvasState.showCompleted && canvasState.completedTasks.isNotEmpty()) {
                    item(key = "completed_header") {
                        Row(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onToggleCompletedSection)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (canvasState.completedSectionExpanded) {
                                    Icons.Rounded.ExpandMore
                                } else {
                                    Icons.Rounded.ExpandLess
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(Res.string.completed_section, canvasState.completedTasks.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (canvasState.completedSectionExpanded) {
                        items(canvasState.completedTasks, key = { "done_${it.id}" }) { task ->
                            SwipeableTaskRow(
                                task = task,
                                accentColor = accentColor,
                                isSelected = task.id == selectedTaskId,
                                showListBadge = showListBadges,
                                isMultiMode = isMultiMode,
                                isMultiSelected = task.id in multiSelectIds,
                                onToggleComplete = { onToggleTaskComplete(task.id) },
                                onToggleImportant = { onToggleTaskImportant(task.id) },
                                onDelete = { onDeleteTask(task.id) },
                                onClick = { onSelectTask(task.id) },
                                onLongClick = { contextMenuTaskId = task.id }
                            )
                        }
                    }
                }
            }
        }

        // Fixed Quick-Add Bottom Bar (hidden only during Search)
        if (selection !is TaskListSelection.Search) {
            QuickAddBar(
                accentColor = accentColor,
                projects = projects,
                activeProject = activeProject,
                quickAddError = quickAddError,
                focusNonce = focusQuickAddNonce,
                onSubmit = onQuickAdd
            )
        }
    }

    if (showAddSectionDialog && selection is TaskListSelection.CustomProject) {
        var secName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSectionDialog = false },
            title = { Text(stringResource(Res.string.section_new_title)) },
            text = {
                OutlinedTextField(
                    value = secName,
                    onValueChange = { secName = it },
                    label = { Text(stringResource(Res.string.section_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = secName.isNotBlank(),
                    onClick = {
                        onCreateSection(selection.projectId, secName)
                        showAddSectionDialog = false
                    }
                ) {
                    Text(stringResource(Res.string.add_task_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSectionDialog = false }) {
                    Text(stringResource(Res.string.dialog_cancel))
                }
            }
        )
    }
    val resolvedContextMenuTask = contextMenuTaskId?.let { id ->
        (canvasState.openTasks + canvasState.completedTasks).firstOrNull { it.id == id }
    }
    resolvedContextMenuTask?.let { t ->
        AlertDialog(
            onDismissRequest = { contextMenuTaskId = null },
            title = {
                Text(
                    text = t.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ContextActionRow(
                        icon = Icons.Rounded.ContentCopy,
                        label = stringResource(Res.string.task_action_copy_title),
                        onClick = {
                            onCopyText(t.title)
                            contextMenuTaskId = null
                        }
                    )
                    ContextActionRow(
                        icon = Icons.Rounded.Checklist,
                        label = stringResource(Res.string.task_action_copy_with_steps),
                        onClick = {
                            onCopyText(TaskClipboardFormatter.format(t, includeSteps = true))
                            contextMenuTaskId = null
                        }
                    )
                    ContextActionRow(
                        icon = Icons.Rounded.CheckCircle,
                        label = stringResource(Res.string.task_action_select_multiple),
                        onClick = {
                            onToggleMultiSelectTask(t.id)
                            contextMenuTaskId = null
                        }
                    )
                    ContextActionRow(
                        icon = Icons.Rounded.DeleteOutline,
                        label = stringResource(Res.string.detail_delete_task),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            onDeleteTask(t.id)
                            contextMenuTaskId = null
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { contextMenuTaskId = null }) {
                    Text(stringResource(Res.string.dialog_cancel))
                }
            }
        )
    }
}

@Composable
private fun ContextActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun SwipeableTaskRow(
    task: TaskItem,
    accentColor: Color,
    isSelected: Boolean,
    showListBadge: Boolean,
    isMultiMode: Boolean,
    isMultiSelected: Boolean,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onSecondaryClick: (() -> Unit)? = null,
    isAnyDragging: Boolean = false,
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    rowDragModifier: Modifier = Modifier,
    handleDragModifier: Modifier? = null,
    dragIndex: Int? = null,
    dragTotalCount: Int = 0,
    onDragMoveStep: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        when (dismissState.currentValue) {
            SwipeToDismissBoxValue.StartToEnd -> {
                onToggleComplete()
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
            SwipeToDismissBoxValue.EndToStart -> {
                onDelete()
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        enableDismissFromStartToEnd = !isMultiMode && !isAnyDragging,
        enableDismissFromEndToStart = !isMultiMode && !isAnyDragging,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            val bgColor = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> DoFlowColors.Emerald.copy(alpha = 0.85f)
                SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.error.copy(alpha = 0.88f)
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }
            val align = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgColor)
                    .padding(horizontal = 18.dp),
                contentAlignment = align
            ) {
                if (dir == SwipeToDismissBoxValue.StartToEnd) {
                    Icon(
                        imageVector = if (task.isCompleted) Icons.Rounded.Replay else Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White
                    )
                } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = Color.White
                    )
                }
            }
        }
    ) {
        TaskRowItem(
            task = task,
            accentColor = accentColor,
            isSelected = isSelected,
            showListBadge = showListBadge,
            onToggleComplete = onToggleComplete,
            onToggleImportant = onToggleImportant,
            onClick = onClick,
            isMultiSelectMode = isMultiMode,
            isMultiSelected = isMultiSelected,
            onLongClick = onLongClick,
            onSecondaryClick = onSecondaryClick,
            isDragging = isDragging,
            dragOffsetY = dragOffsetY,
            rowDragModifier = rowDragModifier,
            handleDragModifier = handleDragModifier,
            dragIndex = dragIndex,
            dragTotalCount = dragTotalCount,
            onDragMoveStep = onDragMoveStep
        )
    }
}

@Composable
private fun SortMenuOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        },
        onClick = onClick
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickAddBar(
    accentColor: Color,
    projects: List<ProjectItem>,
    activeProject: ProjectItem?,
    quickAddError: ValidationError?,
    focusNonce: Int,
    onSubmit: (title: String, projectId: String?, dueDate: String?, dueTime: String?, reminderAt: Long?, priority: Int, clear: () -> Unit) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var chosenDueDate by remember { mutableStateOf<String?>(null) }
    var chosenDueTime by remember { mutableStateOf<String?>(null) }
    var chosenReminderAt by remember { mutableStateOf<Long?>(null) }
    var chosenPriority by remember { mutableStateOf(4) }
    var chosenProjectId by remember(activeProject?.id) { mutableStateOf(activeProject?.id) }
    var dismissedSuggestionMatch by remember { mutableStateOf<String?>(null) }

    var showDueMenu by remember { mutableStateOf(false) }
    var showDuePickerDialog by remember { mutableStateOf(false) }
    var showReminderMenu by remember { mutableStateOf(false) }
    var showReminderPickerDialog by remember { mutableStateOf(false) }
    var showPriorityMenu by remember { mutableStateOf(false) }
    var showListMenu by remember { mutableStateOf(false) }

    val detectedDateSuggestion = remember(title, chosenDueDate) {
        if (chosenDueDate == null) QuickAddParser.detectDateSuggestion(title) else null
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusNonce) {
        if (focusNonce > 0) {
            kotlinx.coroutines.delay(80L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val resetQuickAdd = {
        title = ""
        chosenDueDate = null
        chosenDueTime = null
        chosenReminderAt = null
        chosenPriority = 4
        dismissedSuggestionMatch = null
    }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            if (detectedDateSuggestion != null && dismissedSuggestionMatch != detectedDateSuggestion.matchedText) {
                val preview = listOfNotNull(detectedDateSuggestion.dateIso, detectedDateSuggestion.timeHhMm).joinToString(" ")
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(Res.string.due_suggestion_fmt, preview),
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                chosenDueDate = detectedDateSuggestion.dateIso
                                chosenDueTime = detectedDateSuggestion.timeHhMm
                                title = detectedDateSuggestion.cleanedTitle
                            }) {
                                Text(stringResource(Res.string.due_apply), style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(
                                onClick = { dismissedSuggestionMatch = detectedDateSuggestion.matchedText },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (dismissedSuggestionMatch != null && it.isEmpty()) {
                            dismissedSuggestionMatch = null
                        }
                    },
                    placeholder = {
                        Text(
                            text = stringResource(Res.string.add_task_placeholder),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            onSubmit(title, chosenProjectId, chosenDueDate, chosenDueTime, chosenReminderAt, chosenPriority, resetQuickAdd)
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester)
                )

                TextButton(
                    onClick = {
                        onSubmit(title, chosenProjectId, chosenDueDate, chosenDueTime, chosenReminderAt, chosenPriority, resetQuickAdd)
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = accentColor)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(Res.string.add_task_button), color = accentColor)
                }
            }

            AnimatedVisibility(visible = title.isNotBlank() || chosenDueDate != null || chosenReminderAt != null || chosenPriority != 4) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp, start = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Due Date Quick Trigger
                    Box {
                        val dueChipText = if (chosenDueDate != null) {
                            listOfNotNull(chosenDueDate, chosenDueTime).joinToString(" ")
                        } else {
                            stringResource(Res.string.due_today)
                        }
                        FilterChip(
                            selected = chosenDueDate != null,
                            onClick = { showDueMenu = true },
                            leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text(dueChipText, style = MaterialTheme.typography.labelSmall) }
                        )
                        DropdownMenu(expanded = showDueMenu, onDismissRequest = { showDueMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.due_today)) },
                                onClick = { chosenDueDate = DateHelpers.todayIso(); showDueMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.due_tomorrow)) },
                                onClick = { chosenDueDate = DateHelpers.tomorrowIso(); showDueMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.due_pick_date)) },
                                onClick = {
                                    showDueMenu = false
                                    showDuePickerDialog = true
                                }
                            )
                            if (chosenDueDate != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.due_clear)) },
                                    onClick = { chosenDueDate = null; chosenDueTime = null; showDueMenu = false }
                                )
                            }
                        }
                    }

                    // Reminder Quick Trigger
                    Box {
                        val remLabel = chosenReminderAt?.let { formatLocalDateTimeShort(it) }
                            ?: stringResource(Res.string.detail_reminder_in_1h)
                        FilterChip(
                            selected = chosenReminderAt != null,
                            onClick = { showReminderMenu = true },
                            leadingIcon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text(remLabel, style = MaterialTheme.typography.labelSmall) }
                        )
                        DropdownMenu(expanded = showReminderMenu, onDismissRequest = { showReminderMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.detail_reminder_in_1h)) },
                                onClick = {
                                    chosenReminderAt = currentEpochMillis() + 3_600_000L
                                    showReminderMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.detail_reminder_tonight)) },
                                onClick = {
                                    chosenReminderAt = DateHelpers.dayStartMillis() + 18 * 3_600_000L
                                    showReminderMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.detail_reminder_tomorrow_morning)) },
                                onClick = {
                                    chosenReminderAt = DateHelpers.dayStartMillis() + (24 + 9) * 3_600_000L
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
                            if (chosenReminderAt != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.detail_reminder_clear)) },
                                    onClick = { chosenReminderAt = null; showReminderMenu = false }
                                )
                            }
                        }
                    }

                    // Priority Trigger
                    Box {
                        val pv = priorityVisualFor(chosenPriority)
                        val chipText = if (chosenPriority == 4) {
                            stringResource(Res.string.priority_label)
                        } else {
                            stringResource(pv.labelRes)
                        }
                        FilterChip(
                            selected = chosenPriority != 4,
                            onClick = { showPriorityMenu = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Flag,
                                    contentDescription = null,
                                    tint = pv.color,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(chipText, style = MaterialTheme.typography.labelSmall) }
                        )
                        DropdownMenu(expanded = showPriorityMenu, onDismissRequest = { showPriorityMenu = false }) {
                            listOf(1, 2, 3, 4).forEach { level ->
                                val itemVis = priorityVisualFor(level)
                                DropdownMenuItem(
                                    text = { Text(stringResource(itemVis.labelRes)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Flag,
                                            contentDescription = null,
                                            tint = itemVis.color,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = { chosenPriority = level; showPriorityMenu = false }
                                )
                            }
                        }
                    }

                    // List Picker (when in Smart Lists)
                    if (activeProject == null && projects.isNotEmpty()) {
                        Box {
                            val selectedProjectName = projects.firstOrNull { it.id == chosenProjectId }?.name
                                ?: stringResource(Res.string.smart_tasks)
                            FilterChip(
                                selected = chosenProjectId != null,
                                onClick = { showListMenu = true },
                                label = { Text(selectedProjectName, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                            DropdownMenu(expanded = showListMenu, onDismissRequest = { showListMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.smart_tasks)) },
                                    onClick = { chosenProjectId = null; showListMenu = false }
                                )
                                projects.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(p.name) },
                                        onClick = { chosenProjectId = p.id; showListMenu = false }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (quickAddError != null) {
                Text(
                    text = stringResource(quickAddError.toStringResource()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }

    if (showDuePickerDialog) {
        DueDateTimePickerDialog(
            initialDateIso = chosenDueDate,
            initialTimeHhMm = chosenDueTime,
            onConfirm = { dateIso, timeHhMm ->
                chosenDueDate = dateIso
                chosenDueTime = timeHhMm
            },
            onClear = {
                chosenDueDate = null
                chosenDueTime = null
            },
            onDismiss = { showDuePickerDialog = false }
        )
    }

    if (showReminderPickerDialog) {
        ReminderDateTimePickerDialog(
            initialReminderAtMillis = chosenReminderAt,
            onConfirm = { millis -> chosenReminderAt = millis },
            onClear = { chosenReminderAt = null },
            onDismiss = { showReminderPickerDialog = false }
        )
    }
}

@Composable
private fun BulkActionToolbar(
    selectedCount: Int,
    projects: List<ProjectItem>,
    onComplete: () -> Unit,
    onSetPriority: (Int) -> Unit,
    onMoveToProject: (String?) -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit
) {
    var showPriorityMenu by remember { mutableStateOf(false) }
    var showMoveMenu by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(Res.string.bulk_selected_fmt, selectedCount),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onComplete) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = stringResource(Res.string.bulk_complete))
            }
            Box {
                IconButton(onClick = { showPriorityMenu = true }) {
                    Icon(Icons.Rounded.Flag, contentDescription = stringResource(Res.string.bulk_priority))
                }
                DropdownMenu(expanded = showPriorityMenu, onDismissRequest = { showPriorityMenu = false }) {
                    listOf(1, 2, 3, 4).forEach { level ->
                        val itemVis = priorityVisualFor(level)
                        DropdownMenuItem(
                            text = { Text(stringResource(itemVis.labelRes)) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Flag,
                                    contentDescription = null,
                                    tint = itemVis.color,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = { onSetPriority(level); showPriorityMenu = false }
                        )
                    }
                }
            }
            Box {
                IconButton(onClick = { showMoveMenu = true }) {
                    Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = stringResource(Res.string.bulk_move))
                }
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
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(Res.string.bulk_delete),
                    tint = MaterialTheme.colorScheme.error
                )
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(Res.string.bulk_cancel))
            }
        }
    }
}
