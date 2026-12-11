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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WbSunny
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.redpandaium.doflow.resources.app_name
import com.redpandaium.doflow.resources.doflow_logo
import com.redpandaium.doflow.resources.nav_account_connected
import com.redpandaium.doflow.resources.nav_add_sublist
import com.redpandaium.doflow.resources.nav_custom_lists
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
    savedViews: List<SavedViewItem> = emptyList(),
    authSession: AuthSession?,
    syncStatus: SyncStatusState,
    onSearchChange: (String) -> Unit,
    onSelectList: (TaskListSelection) -> Unit,
    onOpenNewList: () -> Unit,
    onOpenNewView: () -> Unit = {},
    onDeleteSavedView: (String) -> Unit = {},
    onEditProject: (ProjectItem) -> Unit,
    onAddSublist: (ProjectItem) -> Unit = {},
    onMoveProject: (String, Int) -> Unit,
    focusSearchNonce: Int = 0,
    isCalendarSelected: Boolean = false,
    onOpenCalendar: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenAuth: () -> Unit,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val searchFocusRequester = remember { FocusRequester() }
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

            // Smart Lists & Custom Lists
            LazyColumn(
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

                val projectIds = projects.map { it.id }.toSet()
                val topLevelProjects = projects.filter { it.parentId == null || it.parentId !in projectIds }
                val childrenByParent = projects.filter { it.parentId != null && it.parentId in projectIds }.groupBy { it.parentId }
                val orderedTree = buildList {
                    for (parent in topLevelProjects) {
                        add(parent to false)
                        childrenByParent[parent.id].orEmpty().forEach { child ->
                            add(child to true)
                        }
                    }
                }

                items(orderedTree.size, key = { idx -> orderedTree[idx].first.id }) { idx ->
                    val (project, isSubProject) = orderedTree[idx]
                    val isSelected = selection == TaskListSelection.CustomProject(project.id)
                    CustomListRow(
                        project = project,
                        isSubProject = isSubProject,
                        selected = isSelected,
                        index = idx,
                        totalCount = orderedTree.size,
                        onClick = { onSelectList(TaskListSelection.CustomProject(project.id)) },
                        onEdit = { onEditProject(project) },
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
    project: ProjectItem,
    isSubProject: Boolean = false,
    selected: Boolean,
    index: Int,
    totalCount: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onAddSublist: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val accent = parseColorHex(project.colorHex)
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent
    val iconVector = resolveListIconOrNull(project.iconName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isSubProject) 14.dp else 0.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            DragReorderHandle(
                index = index,
                itemCount = totalCount,
                onMoveStep = { dir -> if (dir < 0) onMoveUp() else onMoveDown() }
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        if (iconVector != null) {
            Icon(
                imageVector = iconVector,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(19.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(19.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }
        Spacer(modifier = Modifier.width(11.dp))
        Text(
            text = project.name,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            IconButton(onClick = onMoveUp, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onMoveDown, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onAddSublist, modifier = Modifier.size(22.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(Res.string.nav_add_sublist),
                    modifier = Modifier.size(14.dp)
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
            }
        }
        if (project.activeTaskCount > 0) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = project.activeTaskCount.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
