package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.redpandaium.doflow.data.repository.SmartListCounts
import com.redpandaium.doflow.domain.model.AuthSession
import com.redpandaium.doflow.domain.model.ConnectionStatus
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SavedViewItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.SmartListVisibility
import com.redpandaium.doflow.domain.model.SyncStatusState
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.action_delete
import com.redpandaium.doflow.resources.action_edit
import com.redpandaium.doflow.resources.app_name
import com.redpandaium.doflow.resources.doflow_logo
import com.redpandaium.doflow.resources.nav_account_connected
import com.redpandaium.doflow.resources.nav_add_sublist
import com.redpandaium.doflow.resources.nav_collapse_sublists
import com.redpandaium.doflow.resources.nav_custom_lists
import com.redpandaium.doflow.resources.nav_expand_sublists
import com.redpandaium.doflow.resources.nav_move_down
import com.redpandaium.doflow.resources.nav_move_up
import com.redpandaium.doflow.resources.nav_new_list
import com.redpandaium.doflow.resources.nav_new_view
import com.redpandaium.doflow.resources.nav_saved_views
import com.redpandaium.doflow.resources.nav_settings
import com.redpandaium.doflow.resources.nav_sign_in
import com.redpandaium.doflow.resources.nav_sync_now
import com.redpandaium.doflow.resources.search_placeholder
import com.redpandaium.doflow.resources.smart_assigned
import com.redpandaium.doflow.resources.smart_important
import com.redpandaium.doflow.resources.smart_my_day
import com.redpandaium.doflow.resources.smart_planned
import com.redpandaium.doflow.resources.smart_tasks
import com.redpandaium.doflow.resources.status_connected
import com.redpandaium.doflow.resources.status_disconnected
import com.redpandaium.doflow.resources.status_error
import com.redpandaium.doflow.resources.status_offline
import com.redpandaium.doflow.resources.status_syncing
import com.redpandaium.doflow.resources.vault_lock_all
import com.redpandaium.doflow.resources.vault_section_title
import com.redpandaium.doflow.resources.vault_unlock_title
import com.redpandaium.doflow.ui.haptics.LocalHapticsEnabled
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.theme.parseColorHex
import com.redpandaium.doflow.ui.theme.resolveListIconOrNull
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun NavigationSidebar(
    selection: TaskListSelection,
    searchQuery: String,
    smartListCounts: SmartListCounts,
    smartListVisibility: SmartListVisibility,
    projects: List<ProjectItem>,
    collapsedProjectIds: Set<String> = emptySet(),
    savedViews: List<SavedViewItem> = emptyList(),
    authSession: AuthSession?,
    syncStatus: SyncStatusState,
    onSearchChange: (String) -> Unit,
    onSelectList: (TaskListSelection) -> Unit,
    onToggleProjectCollapsed: (String) -> Unit = {},
    onOpenNewList: () -> Unit,
    onOpenNewView: () -> Unit = {},
    onDeleteSavedView: (String) -> Unit = {},
    onEditProject: (ProjectItem) -> Unit,
    onDeleteProject: (ProjectItem) -> Unit = {},
    onAddSublist: (ProjectItem) -> Unit = {},
    onMoveProject: (String, Int) -> Unit,
    onReorderProjects: (List<String>) -> Unit = {},
    onDraggingChange: (Boolean) -> Unit = {},
    focusSearchNonce: Int = 0,
    isCalendarSelected: Boolean = false,
    onOpenCalendar: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenAuth: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenUnlockVault: () -> Unit = {},
    onLockAllVaults: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val searchFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val dragState = rememberProjectDragReorderState(listState)
    val density = LocalDensity.current
    val edgeZonePx = with(density) { 48.dp.toPx() }
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    LaunchedEffect(focusSearchNonce) {
        if (focusSearchNonce > 0) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.fillMaxHeight().padding(horizontal = 12.dp, vertical = 12.dp)) {
            // Brand + User & Connection Status Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenAuth)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(Res.drawable.doflow_logo),
                    contentDescription = stringResource(Res.string.app_name),
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (authSession?.user != null) {
                            authSession.user.name.ifBlank { authSession.user.email }
                        } else {
                            stringResource(Res.string.app_name)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = when {
                        authSession == null -> stringResource(Res.string.nav_sign_in)
                        syncStatus.connectionStatus == ConnectionStatus.SYNCING -> stringResource(Res.string.status_syncing)
                        syncStatus.connectionStatus == ConnectionStatus.OFFLINE ->
                            stringResource(Res.string.status_offline, syncStatus.pendingCount)
                        syncStatus.connectionStatus == ConnectionStatus.ERROR -> stringResource(Res.string.status_error)
                        syncStatus.connectionStatus == ConnectionStatus.CONNECTED ->
                            stringResource(Res.string.nav_account_connected, authSession.user?.email ?: stringResource(Res.string.status_connected))
                        else -> stringResource(Res.string.status_disconnected)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val statusIcon = when (syncStatus.connectionStatus) {
                            ConnectionStatus.CONNECTED -> Icons.Rounded.CloudDone
                            ConnectionStatus.SYNCING -> Icons.Rounded.Sync
                            ConnectionStatus.OFFLINE, ConnectionStatus.ERROR -> Icons.Rounded.CloudOff
                            else -> Icons.Rounded.CloudQueue
                        }
                        val statusTint = when (syncStatus.connectionStatus) {
                            ConnectionStatus.CONNECTED -> DoFlowColors.Emerald
                            ConnectionStatus.SYNCING -> MaterialTheme.colorScheme.primary
                            ConnectionStatus.ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val hasVaultProjects = projects.any { it.isVault }
                val hasLockedVaults = projects.any { it.isVault && it.isVaultLocked }
                if (hasVaultProjects) {
                    IconButton(
                        onClick = { if (hasLockedVaults) onOpenUnlockVault() else onLockAllVaults() },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = if (hasLockedVaults) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = stringResource(
                                if (hasLockedVaults) Res.string.vault_unlock_title else Res.string.vault_lock_all
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                IconButton(onClick = onSyncNow, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = stringResource(Res.string.nav_sync_now),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = stringResource(Res.string.search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester)
            )

            Spacer(modifier = Modifier.height(10.dp))

            val visibleProjects = remember(projects) { projects.filter { !it.isVault } }
            val unlockedVaultProjects = remember(projects) { projects.filter { it.isVault && !it.isVaultLocked } }
            val displayedProjects = dragState.projectsForDisplay(visibleProjects)
            val selectedProjectId = (selection as? TaskListSelection.CustomProject)?.projectId
            val autoExpandedIds = remember(visibleProjects, selectedProjectId) {
                ProjectTreeBuilder.ancestorIdsOf(visibleProjects, selectedProjectId)
            }
            val effectiveCollapsedIds = remember(collapsedProjectIds, dragState.draggedProjectId) {
                val draggedId = dragState.draggedProjectId
                if (draggedId != null) collapsedProjectIds + draggedId else collapsedProjectIds
            }
            val orderedRows = remember(displayedProjects, effectiveCollapsedIds, autoExpandedIds) {
                ProjectTreeBuilder.buildVisibleRows(
                    projects = displayedProjects,
                    collapsedIds = effectiveCollapsedIds,
                    forceExpandedIds = autoExpandedIds
                )
            }
            val reserveChevronGutter = remember(orderedRows) { orderedRows.any { it.hasChildren } }

            // Smart Lists & Custom Lists
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (smartListVisibility.showMyDay) {
                    item(key = "smart_my_day") {
                        SidebarRow(
                            title = stringResource(Res.string.smart_my_day),
                            icon = Icons.Rounded.WbSunny,
                            accent = DoFlowColors.Cobalt,
                            count = smartListCounts.myDay,
                            selected = selection == TaskListSelection.Smart(SmartListType.MY_DAY),
                            onClick = { onSelectList(TaskListSelection.Smart(SmartListType.MY_DAY)) }
                        )
                    }
                }
                if (smartListVisibility.showImportant) {
                    item(key = "smart_important") {
                        SidebarRow(
                            title = stringResource(Res.string.smart_important),
                            icon = Icons.Rounded.StarOutline,
                            accent = DoFlowColors.Crimson,
                            count = smartListCounts.important,
                            selected = selection == TaskListSelection.Smart(SmartListType.IMPORTANT),
                            onClick = { onSelectList(TaskListSelection.Smart(SmartListType.IMPORTANT)) }
                        )
                    }
                }
                if (smartListVisibility.showPlanned) {
                    item(key = "smart_planned") {
                        SidebarRow(
                            title = stringResource(Res.string.smart_planned),
                            icon = Icons.Rounded.CalendarMonth,
                            accent = DoFlowColors.Teal,
                            count = smartListCounts.planned,
                            selected = selection == TaskListSelection.Smart(SmartListType.PLANNED),
                            onClick = { onSelectList(TaskListSelection.Smart(SmartListType.PLANNED)) }
                        )
                    }
                }
                if (smartListVisibility.showAssignedToMe) {
                    item(key = "smart_assigned") {
                        SidebarRow(
                            title = stringResource(Res.string.smart_assigned),
                            icon = Icons.Rounded.PersonOutline,
                            accent = DoFlowColors.Emerald,
                            count = smartListCounts.assignedToMe,
                            selected = selection == TaskListSelection.Smart(SmartListType.ASSIGNED_TO_ME),
                            onClick = { onSelectList(TaskListSelection.Smart(SmartListType.ASSIGNED_TO_ME)) }
                        )
                    }
                }
                if (smartListVisibility.showTasks) {
                    item(key = "smart_tasks") {
                        SidebarRow(
                            title = stringResource(Res.string.smart_tasks),
                            icon = Icons.Rounded.Inbox,
                            accent = DoFlowColors.Violet,
                            count = smartListCounts.tasks,
                            selected = selection == TaskListSelection.Smart(SmartListType.TASKS),
                            onClick = { onSelectList(TaskListSelection.Smart(SmartListType.TASKS)) }
                        )
                    }
                }

                item(key = "lists_divider") {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Text(
                        text = stringResource(Res.string.nav_custom_lists),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                items(orderedRows, key = { it.project.id }) { row ->
                    val project = row.project
                    val isSelected = selection == TaskListSelection.CustomProject(project.id)
                    val isDraggingThis = dragState.draggedProjectId == project.id
                    val sibIdx = row.siblingIds.indexOf(project.id)
                    val touchDragModifier = projectDragModifier(
                        state = dragState,
                        project = project,
                        allProjects = visibleProjects,
                        siblingIds = row.siblingIds,
                        edgeZonePx = edgeZonePx,
                        immediate = false,
                        onStartHaptic = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onSwapHaptic = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onDraggingChange = onDraggingChange,
                        onCommit = onReorderProjects
                    )
                    val handleDragModifier = projectDragModifier(
                        state = dragState,
                        project = project,
                        allProjects = visibleProjects,
                        siblingIds = row.siblingIds,
                        edgeZonePx = edgeZonePx,
                        immediate = true,
                        onStartHaptic = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onSwapHaptic = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onDraggingChange = onDraggingChange,
                        onCommit = onReorderProjects
                    )
                    CustomListRow(
                        row = row,
                        reserveChevronGutter = reserveChevronGutter,
                        selected = isSelected,
                        canMoveUp = sibIdx > 0,
                        canMoveDown = sibIdx in 0 until row.siblingIds.lastIndex,
                        isDragging = isDraggingThis,
                        dragOffsetY = if (isDraggingThis) dragState.draggingOffsetY else 0f,
                        rowDragModifier = touchDragModifier,
                        handleDragModifier = handleDragModifier,
                        onClick = { onSelectList(TaskListSelection.CustomProject(project.id)) },
                        onToggleCollapse = { onToggleProjectCollapsed(project.id) },
                        onEdit = { onEditProject(project) },
                        onDelete = { onDeleteProject(project) },
                        onAddSublist = { onAddSublist(project) },
                        onMoveUp = { onMoveProject(project.id, -1) },
                        onMoveDown = { onMoveProject(project.id, +1) }
                    )
                }

                item(key = "saved_views_header") {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(Res.string.nav_saved_views),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = onOpenNewView, modifier = Modifier.size(24.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(Res.string.nav_new_view),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                items(savedViews, key = { "view_${it.id}" }) { view ->
                    val isSelected = selection == TaskListSelection.SavedView(view.id)
                    val accent = parseColorHex(view.colorHex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent)
                            .clickable { onSelectList(TaskListSelection.SavedView(view.id)) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = resolveListIconOrNull(view.iconName) ?: Icons.Rounded.Bookmarks,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = view.name,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            IconButton(
                                onClick = { onDeleteSavedView(view.id) },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                if (unlockedVaultProjects.isNotEmpty()) {
                    item(key = "hidden_lists_header") {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(Res.string.vault_section_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onLockAllVaults) {
                                Text(stringResource(Res.string.vault_lock_all), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    items(unlockedVaultProjects, key = { "vault_${it.id}" }) { vault ->
                        val isSelected = selection == TaskListSelection.CustomProject(vault.id)
                        SidebarRow(
                            title = vault.name,
                            icon = Icons.Rounded.LockOpen,
                            accent = parseColorHex(vault.colorHex),
                            count = vault.activeTaskCount,
                            selected = isSelected,
                            onClick = { onSelectList(TaskListSelection.CustomProject(vault.id)) }
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // Bottom Actions: + New List & Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = onOpenNewList,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.nav_new_list).removePrefix("+ "),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onOpenCalendar) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = stringResource(Res.string.smart_planned),
                        tint = if (isCalendarSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(Res.string.nav_settings)
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarRow(
    title: String,
    icon: ImageVector,
    accent: Color,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (count > 0) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CustomListRow(
    row: FlattenedProjectRow,
    reserveChevronGutter: Boolean,
    selected: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    isDragging: Boolean,
    dragOffsetY: Float,
    rowDragModifier: Modifier,
    handleDragModifier: Modifier,
    onClick: () -> Unit,
    onToggleCollapse: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAddSublist: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val project = row.project
    val accent = parseColorHex(project.colorHex)
    val bg = when {
        isDragging -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
        selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        else -> Color.Transparent
    }
    val iconVector = resolveListIconOrNull(project.iconName)
    var menuExpanded by remember { mutableStateOf(false) }
    var isHovered by remember { mutableStateOf(false) }
    val showActions = selected || isHovered || menuExpanded
    val indentDp = ProjectTreeBuilder.visualIndentDp(row.depth).dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer { translationY = dragOffsetY }
            .padding(start = indentDp)
            .let { mod -> if (isDragging) mod.shadow(6.dp, RoundedCornerShape(10.dp)) else mod }
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .pointerInput(project.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter -> isHovered = true
                            PointerEventType.Exit -> isHovered = false
                            PointerEventType.Press -> if (event.buttons.isSecondaryPressed) {
                                event.changes.forEach { it.consume() }
                                menuExpanded = true
                            }
                            else -> Unit
                        }
                    }
                }
            }
            .then(rowDragModifier)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (row.hasChildren) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleCollapse),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (row.isCollapsed) {
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight
                        } else {
                            Icons.Rounded.KeyboardArrowDown
                        },
                        contentDescription = stringResource(
                            if (row.isCollapsed) Res.string.nav_expand_sublists else Res.string.nav_collapse_sublists
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else if (reserveChevronGutter) {
                Spacer(modifier = Modifier.width(22.dp))
            }

            if (iconVector != null) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            } else {
                Box(modifier = Modifier.size(19.dp), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = project.name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (isHovered && (canMoveUp || canMoveDown)) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .then(handleDragModifier),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            if (showActions) {
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(Res.string.action_edit),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (row.hasChildren) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (row.isCollapsed) Res.string.nav_expand_sublists else Res.string.nav_collapse_sublists
                                        )
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (row.isCollapsed) {
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight
                                        } else {
                                            Icons.Rounded.KeyboardArrowDown
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleCollapse()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.nav_add_sublist)) },
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuExpanded = false
                                onAddSublist()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.action_edit)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        if (canMoveUp) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.nav_move_up)) },
                                leadingIcon = { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveUp()
                                }
                            )
                        }
                        if (canMoveDown) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.nav_move_down)) },
                                leadingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveDown()
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.action_delete), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            if (row.displayCount > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = row.displayCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
