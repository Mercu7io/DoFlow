package com.redpandaium.doflow.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.AppSettings
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.platform.SoundEffects
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.add_task_placeholder
import com.redpandaium.doflow.resources.doflow_logo
import com.redpandaium.doflow.resources.nav_sync_now
import com.redpandaium.doflow.resources.overlay_dock_left
import com.redpandaium.doflow.resources.overlay_dock_right
import com.redpandaium.doflow.resources.overlay_title
import com.redpandaium.doflow.resources.overlay_unpin
import com.redpandaium.doflow.resources.smart_assigned
import com.redpandaium.doflow.resources.smart_important
import com.redpandaium.doflow.resources.smart_my_day
import com.redpandaium.doflow.resources.smart_planned
import com.redpandaium.doflow.resources.smart_tasks
import com.redpandaium.doflow.resources.tray_show_main
import com.redpandaium.doflow.resources.widget_empty
import com.redpandaium.doflow.resources.widget_quick_add
import com.redpandaium.doflow.ui.i18n.LocalAppLocale
import com.redpandaium.doflow.ui.i18n.toStringResource
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.theme.DoFlowTheme
import com.redpandaium.doflow.util.DateHelpers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import java.awt.Toolkit

@Composable
fun CompactOverlayWindow(
    onCloseOverlay: () -> Unit,
    onShowMainWindow: () -> Unit
) {
    val taskRepository: TaskRepository = koinInject()
    val projectRepository: ProjectRepository = koinInject()
    val settingsRepository: SettingsRepository = koinInject()
    val authRepository: AuthRepository = koinInject()
    val syncEngine: DeltaSyncEngine = koinInject()
    val soundEffects: SoundEffects = koinInject()

    val settings by settingsRepository.observeSettings().collectAsState(initial = AppSettings())
    val projects by projectRepository.observeActiveProjects().collectAsState(initial = emptyList())
    val session by authRepository.session.collectAsState()

    val screenSize = remember { Toolkit.getDefaultToolkit().screenSize }
    val overlayWidth = 340
    val overlayHeight = 470
    val windowState = rememberWindowState(
        size = DpSize(overlayWidth.dp, overlayHeight.dp),
        position = WindowPosition((screenSize.width - overlayWidth - 28).dp, 72.dp)
    )

    var selectedListId by remember { mutableStateOf(SmartListType.MY_DAY.stableId) }
    val selection = remember(selectedListId) {
        SmartListType.fromStableId(selectedListId)
            ?.let { TaskListSelection.Smart(it) }
            ?: TaskListSelection.CustomProject(selectedListId)
    }
    val tasks by remember(selection, session?.user?.id) {
        taskRepository.observeTasksForSelection(selection, session?.user?.id)
    }.collectAsState(initial = emptyList())

    val scope = rememberCoroutineScope()
    var showQuickInput by remember { mutableStateOf(false) }
    var quickInputTitle by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<com.redpandaium.doflow.domain.validation.ValidationError?>(null) }
    var selectorExpanded by remember { mutableStateOf(false) }

    Window(
        onCloseRequest = onCloseOverlay,
        state = windowState,
        title = stringResource(Res.string.overlay_title),
        icon = painterResource(Res.drawable.doflow_logo),
        undecorated = true,
        transparent = true,
        alwaysOnTop = true,
        resizable = true
    ) {
        CompositionLocalProvider(*LocalAppLocale.provideValues(settings.language)) {
            key(settings.language.tag) {
                DoFlowTheme(themeMode = settings.themeMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Draggable Compact Header
                            WindowDraggableArea {
                                val selectedTitle = when (SmartListType.fromStableId(selectedListId)) {
                                    SmartListType.MY_DAY -> stringResource(Res.string.smart_my_day)
                                    SmartListType.IMPORTANT -> stringResource(Res.string.smart_important)
                                    SmartListType.PLANNED -> stringResource(Res.string.smart_planned)
                                    SmartListType.ASSIGNED_TO_ME -> stringResource(Res.string.smart_assigned)
                                    SmartListType.TASKS -> stringResource(Res.string.smart_tasks)
                                    null -> projects.firstOrNull { it.id == selectedListId }?.name
                                        ?: stringResource(Res.string.smart_tasks)
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(DoFlowColors.Cobalt)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { selectorExpanded = true }
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = selectedTitle,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = Color.White)
                                        }

                                        DropdownMenu(
                                            expanded = selectorExpanded,
                                            onDismissRequest = { selectorExpanded = false }
                                        ) {
                                            listOf(
                                                SmartListType.MY_DAY to stringResource(Res.string.smart_my_day),
                                                SmartListType.IMPORTANT to stringResource(Res.string.smart_important),
                                                SmartListType.PLANNED to stringResource(Res.string.smart_planned),
                                                SmartListType.ASSIGNED_TO_ME to stringResource(Res.string.smart_assigned),
                                                SmartListType.TASKS to stringResource(Res.string.smart_tasks)
                                            ).forEach { (smart, label) ->
                                                DropdownMenuItem(
                                                    text = { Text(label) },
                                                    onClick = {
                                                        selectedListId = smart.stableId
                                                        selectorExpanded = false
                                                    }
                                                )
                                            }
                                            if (projects.isNotEmpty()) HorizontalDivider()
                                            projects.forEach { proj ->
                                                DropdownMenuItem(
                                                    text = { Text(proj.name) },
                                                    onClick = {
                                                        selectedListId = proj.id
                                                        selectorExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = { showQuickInput = !showQuickInput },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Add,
                                            contentDescription = stringResource(Res.string.widget_quick_add),
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            windowState.position = WindowPosition(16.dp, 64.dp)
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Dock,
                                            contentDescription = stringResource(Res.string.overlay_dock_left),
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            windowState.position = WindowPosition((screenSize.width - overlayWidth - 16).dp, 64.dp)
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Dock,
                                            contentDescription = stringResource(Res.string.overlay_dock_right),
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { scope.launch { syncEngine.syncNow() } },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Sync,
                                            contentDescription = stringResource(Res.string.nav_sync_now),
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = onShowMainWindow,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.OpenInFull,
                                            contentDescription = stringResource(Res.string.tray_show_main),
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = onCloseOverlay,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(Res.string.overlay_unpin),
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            // Inline Quick Task Input
                            if (showQuickInput) {
                                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = quickInputTitle,
                                            onValueChange = { quickInputTitle = it; inputError = null },
                                            placeholder = { Text(stringResource(Res.string.add_task_placeholder), style = MaterialTheme.typography.bodyMedium) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(
                                                onDone = {
                                                    scope.launch {
                                                        val targetProject = (selection as? TaskListSelection.CustomProject)?.projectId
                                                        val res = taskRepository.createTask(
                                                            title = quickInputTitle,
                                                            projectId = targetProject,
                                                            isMyDay = selection == TaskListSelection.Smart(SmartListType.MY_DAY),
                                                            isImportant = selection == TaskListSelection.Smart(SmartListType.IMPORTANT),
                                                            dueDate = if (selection == TaskListSelection.Smart(SmartListType.PLANNED)) DateHelpers.todayIso() else null
                                                        )
                                                        when (res) {
                                                            is ValidationResult.Valid -> {
                                                                quickInputTitle = ""
                                                                inputError = null
                                                            }
                                                            is ValidationResult.Invalid -> {
                                                                inputError = res.errors.firstOrNull()
                                                            }
                                                        }
                                                    }
                                                }
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = {
                                            scope.launch {
                                                val targetProject = (selection as? TaskListSelection.CustomProject)?.projectId
                                                val res = taskRepository.createTask(
                                                    title = quickInputTitle,
                                                    projectId = targetProject,
                                                    isMyDay = selection == TaskListSelection.Smart(SmartListType.MY_DAY),
                                                    isImportant = selection == TaskListSelection.Smart(SmartListType.IMPORTANT),
                                                    dueDate = if (selection == TaskListSelection.Smart(SmartListType.PLANNED)) DateHelpers.todayIso() else null
                                                )
                                                when (res) {
                                                    is ValidationResult.Valid -> {
                                                        quickInputTitle = ""
                                                        inputError = null
                                                    }
                                                    is ValidationResult.Invalid -> {
                                                        inputError = res.errors.firstOrNull()
                                                    }
                                                }
                                            }
                                        }) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    if (inputError != null) {
                                        Text(
                                            text = stringResource(inputError!!.toStringResource()),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                HorizontalDivider()
                            }

                            // Live Task List
                            val openTasks = tasks.filter { !it.isCompleted }
                            if (openTasks.isEmpty()) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(Res.string.widget_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f).fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(openTasks, key = { it.id }) { task ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        scope.launch {
                                                            val completed = taskRepository.toggleTaskCompletion(task.id, session?.user?.id)
                                                            if (completed && settings.completionSoundEnabled) {
                                                                soundEffects.playCompletionChime()
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clip(CircleShape)
                                                        .border(1.5.dp, DoFlowColors.Cobalt, CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (task.isCompleted) {
                                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(12.dp))
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = task.title,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (task.totalSteps > 0 || !task.dueDate.isNullOrBlank()) {
                                                        val meta = buildList {
                                                            if (task.totalSteps > 0) add("${task.completedSteps}/${task.totalSteps}")
                                                            task.dueDate?.let { add(it) }
                                                        }.joinToString(" • ")
                                                        Text(
                                                            text = meta,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
