package com.redpandaium.doflow.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.ui.components.NavigationSidebar
import com.redpandaium.doflow.ui.components.ProjectEditorDialog
import com.redpandaium.doflow.ui.components.SavedViewEditorDialog
import com.redpandaium.doflow.ui.components.TaskCanvas
import com.redpandaium.doflow.ui.components.TaskDetailPanel
import com.redpandaium.doflow.ui.i18n.LocalAppLocale
import com.redpandaium.doflow.ui.screens.AuthDialog
import com.redpandaium.doflow.ui.screens.SettingsScreen
import com.redpandaium.doflow.ui.theme.DoFlowTheme
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.ui.viewmodel.PomodoroViewModel
import com.redpandaium.doflow.ui.viewmodel.SettingsViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskDetailViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskListViewModel
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun DoFlowApp(
    showPinMiniWidgetButton: Boolean = false,
    onPinMiniWidget: () -> Unit = {}
) {
    val shellVm: MainShellViewModel = koinInject()
    val listVm: TaskListViewModel = koinInject()
    val detailVm: TaskDetailViewModel = koinInject()
    val pomodoroVm: PomodoroViewModel = koinInject()
    val settingsVm: SettingsViewModel = koinInject()
    val authVm: AuthViewModel = koinInject()

    val settings by shellVm.settings.collectAsState()
    val selection by shellVm.selection.collectAsState()
    val searchQuery by shellVm.searchQuery.collectAsState()
    val selectedTaskId by shellVm.selectedTaskId.collectAsState()
    val showSettings by shellVm.showSettings.collectAsState()
    val showAuthModal by shellVm.showAuthModal.collectAsState()
    val projects by shellVm.projects.collectAsState()
    val savedViews by shellVm.savedViews.collectAsState()
    val e2eeState by shellVm.e2eeState.collectAsState()
    val smartListCounts by shellVm.smartListCounts.collectAsState()
    val authSession by shellVm.authSession.collectAsState()
    val syncStatus by shellVm.syncStatus.collectAsState()
    val projectDialogError by shellVm.projectDialogError.collectAsState()
    val focusQuickAddNonce by shellVm.focusQuickAddNonce.collectAsState()

    val canvasState by listVm.canvasState.collectAsState()
    val quickAddError by listVm.quickAddError.collectAsState()
    val selectedTask by detailVm.task.collectAsState()
    val projectSections by detailVm.projectSections.collectAsState()
    val taskComments by detailVm.comments.collectAsState()
    val taskAttachments by detailVm.attachments.collectAsState()
    val allLabels by detailVm.allLabels.collectAsState()
    val calendarEvents by detailVm.calendarEvents.collectAsState()
    val detailError by detailVm.detailError.collectAsState()
    val pomodoroState by pomodoroVm.state.collectAsState()

    LaunchedEffect(selection) {
        listVm.bindSelection(selection)
    }

    LaunchedEffect(selectedTaskId) {
        detailVm.bindTaskId(selectedTaskId)
    }

    LaunchedEffect(selectedTask?.id, selectedTask?.title) {
        pomodoroVm.bindTask(selectedTask?.id, selectedTask?.title, selectedTask?.projectId)
    }

    var showNewListDialog by remember { mutableStateOf(false) }
    var showNewViewDialog by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<ProjectItem?>(null) }

    CompositionLocalProvider(*LocalAppLocale.provideValues(settings.language)) {
        key(settings.language.tag) {
            DoFlowTheme(themeMode = settings.themeMode) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 720.dp
                    val drawerState = rememberDrawerState(DrawerValue.Closed)
                    val scope = rememberCoroutineScope()

                    val sidebarContent: @Composable (Modifier) -> Unit = { mod ->
                        NavigationSidebar(
                            selection = selection,
                            searchQuery = searchQuery,
                            smartListCounts = smartListCounts,
                            smartListVisibility = settings.smartListVisibility,
                            projects = projects,
                            savedViews = savedViews,
                            authSession = authSession,
                            syncStatus = syncStatus,
                            onSearchChange = shellVm::updateSearchQuery,
                            onSelectList = { sel ->
                                shellVm.selectList(sel)
                                if (isCompact) scope.launch { drawerState.close() }
                            },
                            onOpenNewList = {
                                shellVm.clearProjectDialogError()
                                editingProject = null
                                showNewListDialog = true
                            },
                            onOpenNewView = { showNewViewDialog = true },
                            onDeleteSavedView = shellVm::deleteSavedView,
                            onEditProject = { proj ->
                                shellVm.clearProjectDialogError()
                                editingProject = proj
                                showNewListDialog = true
                            },
                            onMoveProject = shellVm::moveProject,
                            onOpenSettings = {
                                shellVm.setShowSettings(true)
                                if (isCompact) scope.launch { drawerState.close() }
                            },
                            onOpenAuth = {
                                shellVm.setShowAuthModal(true)
                                if (isCompact) scope.launch { drawerState.close() }
                            },
                            onSyncNow = shellVm::triggerManualSync,
                            modifier = mod
                        )
                    }

                    val detailPanelContent: @Composable (TaskItemModifier: Modifier) -> Unit = { mod ->
                        selectedTask?.let { task ->
                            TaskDetailPanel(
                                task = task,
                                projects = projects,
                                sections = projectSections,
                                comments = taskComments,
                                attachments = taskAttachments,
                                allLabels = allLabels,
                                calendarEvents = calendarEvents,
                                modules = settings.modules,
                                pomodoroState = pomodoroState,
                                detailError = detailError,
                                onClose = { shellVm.selectTask(null) },
                                onToggleComplete = { listVm.toggleTaskCompletion(task.id) },
                                onToggleImportant = { listVm.toggleImportant(task.id) },
                                onSaveTitleAndNotes = detailVm::updateTitleAndNotes,
                                onAddStep = detailVm::addStep,
                                onToggleStep = detailVm::toggleStep,
                                onUpdateStepTitle = detailVm::updateStepTitle,
                                onMoveStep = detailVm::moveStep,
                                onDeleteStep = detailVm::deleteStep,
                                onPromoteStep = detailVm::promoteStepToTask,
                                onToggleMyDay = detailVm::toggleMyDay,
                                onSetReminder = detailVm::setReminder,
                                onSetDueDate = detailVm::setDueDate,
                                onSetRecurrence = detailVm::setRecurrence,
                                onSetPriority = detailVm::setPriority,
                                onMoveToProject = detailVm::moveToProject,
                                onSetSection = detailVm::setSection,
                                onToggleLabel = detailVm::toggleLabel,
                                onCreateLabel = detailVm::createAndAttachLabel,
                                onLoadCalendarEvents = detailVm::loadCalendarEvents,
                                onLinkCalendarEvent = detailVm::linkCalendarEvent,
                                onAddComment = detailVm::addComment,
                                onDeleteComment = detailVm::deleteComment,
                                onAddLinkAttachment = detailVm::addLinkAttachment,
                                onDeleteAttachment = detailVm::deleteAttachment,
                                onPomodoroMode = pomodoroVm::switchMode,
                                onPomodoroStart = pomodoroVm::startOrResume,
                                onPomodoroPause = pomodoroVm::pause,
                                onPomodoroReset = pomodoroVm::reset,
                                onPomodoroFinish = pomodoroVm::finishAndLogCurrentSession,
                                onDeleteTask = {
                                    detailVm.deleteCurrentTask { shellVm.selectTask(null) }
                                },
                                modifier = mod
                            )
                        }
                    }

                    if (isCompact) {
                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            drawerContent = {
                                ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                                    sidebarContent(Modifier.fillMaxSize())
                                }
                            }
                        ) {
                            when {
                                showSettings -> {
                                    Surface(modifier = Modifier.fillMaxSize()) {
                                        SettingsScreen(
                                            viewModel = settingsVm,
                                            projects = projects,
                                            authSession = authSession,
                                            syncStatus = syncStatus,
                                            e2eeState = e2eeState,
                                            onUnlockE2eePassphrase = shellVm::unlockE2eeWithPassphrase,
                                            onUnlockE2eeRecoveryKey = shellVm::unlockE2eeWithRecoveryKey,
                                            onLockE2ee = shellVm::lockE2ee,
                                            onOpenAuth = { shellVm.setShowAuthModal(true) },
                                            onClose = { shellVm.setShowSettings(false) }
                                        )
                                    }
                                }
                                selectedTask != null -> {
                                    detailPanelContent(Modifier.fillMaxSize())
                                }
                                else -> {
                                    TaskCanvas(
                                        selection = selection,
                                        projects = projects,
                                        savedViews = savedViews,
                                        e2eeState = e2eeState,
                                        canvasState = canvasState,
                                        selectedTaskId = selectedTaskId,
                                        quickAddError = quickAddError,
                                        focusQuickAddNonce = focusQuickAddNonce,
                                        showDrawerButton = true,
                                        showPinMiniWidgetButton = showPinMiniWidgetButton,
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onPinMiniWidget = onPinMiniWidget,
                                        onUnlockE2eePassphrase = shellVm::unlockE2eeWithPassphrase,
                                        onUnlockE2eeRecoveryKey = shellVm::unlockE2eeWithRecoveryKey,
                                        onSortChange = listVm::setSortOption,
                                        onToggleShowCompleted = listVm::toggleShowCompleted,
                                        onToggleCompletedSection = listVm::toggleCompletedSectionExpanded,
                                        onSelectTask = shellVm::selectTask,
                                        onToggleTaskComplete = listVm::toggleTaskCompletion,
                                        onToggleTaskImportant = listVm::toggleImportant,
                                        onMoveTask = listVm::moveTask,
                                        onCreateSection = listVm::createSection,
                                        onDeleteSection = listVm::deleteSection,
                                        onQuickAdd = { title, projId, due, rem, prio, clear ->
                                            listVm.quickAddTask(title, selection, projId, due, rem, prio, clear)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    } else {
                        // Windows Desktop & Tablet Layout: Persistent 260dp Sidebar + Main Canvas + Sliding 340dp Detail Panel
                        Row(modifier = Modifier.fillMaxSize()) {
                            sidebarContent(Modifier.width(260.dp))
                            VerticalDivider()

                            if (showSettings) {
                                Surface(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    SettingsScreen(
                                        viewModel = settingsVm,
                                        projects = projects,
                                        authSession = authSession,
                                        syncStatus = syncStatus,
                                        e2eeState = e2eeState,
                                        onUnlockE2eePassphrase = shellVm::unlockE2eeWithPassphrase,
                                        onUnlockE2eeRecoveryKey = shellVm::unlockE2eeWithRecoveryKey,
                                        onLockE2ee = shellVm::lockE2ee,
                                        onOpenAuth = { shellVm.setShowAuthModal(true) },
                                        onClose = { shellVm.setShowSettings(false) }
                                    )
                                }
                            } else {
                                TaskCanvas(
                                    selection = selection,
                                    projects = projects,
                                    savedViews = savedViews,
                                    e2eeState = e2eeState,
                                    canvasState = canvasState,
                                    selectedTaskId = selectedTaskId,
                                    quickAddError = quickAddError,
                                    focusQuickAddNonce = focusQuickAddNonce,
                                    showDrawerButton = false,
                                    showPinMiniWidgetButton = showPinMiniWidgetButton,
                                    onOpenDrawer = {},
                                    onPinMiniWidget = onPinMiniWidget,
                                    onUnlockE2eePassphrase = shellVm::unlockE2eeWithPassphrase,
                                    onUnlockE2eeRecoveryKey = shellVm::unlockE2eeWithRecoveryKey,
                                    onSortChange = listVm::setSortOption,
                                    onToggleShowCompleted = listVm::toggleShowCompleted,
                                    onToggleCompletedSection = listVm::toggleCompletedSectionExpanded,
                                    onSelectTask = shellVm::selectTask,
                                    onToggleTaskComplete = listVm::toggleTaskCompletion,
                                    onToggleTaskImportant = listVm::toggleImportant,
                                    onMoveTask = listVm::moveTask,
                                    onCreateSection = listVm::createSection,
                                    onDeleteSection = listVm::deleteSection,
                                    onQuickAdd = { title, projId, due, rem, prio, clear ->
                                        listVm.quickAddTask(title, selection, projId, due, rem, prio, clear)
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )

                                AnimatedVisibility(
                                    visible = selectedTask != null,
                                    enter = slideInHorizontally { it },
                                    exit = slideOutHorizontally { it }
                                ) {
                                    Row(modifier = Modifier.fillMaxHeight()) {
                                        VerticalDivider()
                                        detailPanelContent(Modifier.width(340.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (showNewListDialog) {
                        ProjectEditorDialog(
                            existingProject = editingProject,
                            error = projectDialogError,
                            onDismiss = { showNewListDialog = false },
                            onSave = { name, colorHex, iconName ->
                                val editing = editingProject
                                if (editing == null) {
                                    shellVm.createProject(name, colorHex, iconName) {
                                        showNewListDialog = false
                                    }
                                } else {
                                    shellVm.updateProject(editing.id, name, colorHex, iconName) {
                                        showNewListDialog = false
                                    }
                                }
                            },
                            onDelete = editingProject?.let { editing ->
                                {
                                    shellVm.deleteProject(editing.id)
                                    showNewListDialog = false
                                }
                            }
                        )
                    }

                    if (showAuthModal) {
                        AuthDialog(
                            viewModel = authVm,
                            onDismiss = { shellVm.setShowAuthModal(false) }
                        )
                    }

                    if (showNewViewDialog) {
                        SavedViewEditorDialog(
                            onDismiss = { showNewViewDialog = false },
                            onCreate = { name, query, colorHex ->
                                shellVm.createSavedView(name, query, colorHex)
                            }
                        )
                    }
                }
            }
        }
    }
}
