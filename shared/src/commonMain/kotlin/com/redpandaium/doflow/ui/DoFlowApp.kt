package com.redpandaium.doflow.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.data.security.AppLockManager
import com.redpandaium.doflow.data.security.VaultKeyManager
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskAttachmentItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.platform.PlatformBackHandler
import com.redpandaium.doflow.platform.rememberAttachmentFileActions
import com.redpandaium.doflow.platform.rememberCopyToClipboard
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.action_cancel
import com.redpandaium.doflow.resources.action_delete
import com.redpandaium.doflow.resources.attachment_saved_msg
import com.redpandaium.doflow.resources.attachment_upload_failed
import com.redpandaium.doflow.resources.nav_delete_list_confirm_fmt
import com.redpandaium.doflow.resources.step_deleted_undo_fmt
import com.redpandaium.doflow.resources.vault_no_match
import com.redpandaium.doflow.resources.recurrence_next_scheduled_fmt
import com.redpandaium.doflow.resources.reorder_manual_hint
import com.redpandaium.doflow.resources.reorder_switch_manual
import com.redpandaium.doflow.resources.task_copied_msg
import com.redpandaium.doflow.resources.task_deleted_undo_fmt
import com.redpandaium.doflow.resources.undo_action
import com.redpandaium.doflow.ui.components.AppLockScreen
import com.redpandaium.doflow.ui.components.AttachmentPreviewDialog
import com.redpandaium.doflow.ui.components.CreateHiddenListDialog
import com.redpandaium.doflow.ui.components.DesktopPaneBounds
import com.redpandaium.doflow.ui.components.NavigationSidebar
import com.redpandaium.doflow.ui.components.PomodoroFocusOverlay
import com.redpandaium.doflow.ui.components.PomodoroDurationDialog
import com.redpandaium.doflow.ui.components.PomodoroHistoryDialog
import com.redpandaium.doflow.ui.components.ProjectEditorDialog
import com.redpandaium.doflow.ui.components.ResizablePaneDivider
import com.redpandaium.doflow.ui.components.SavedViewEditorDialog
import com.redpandaium.doflow.ui.components.TaskCanvas
import com.redpandaium.doflow.ui.components.TaskDetailPanel
import com.redpandaium.doflow.ui.components.UnlockHiddenListDialog
import com.redpandaium.doflow.ui.components.WhatToDoNowSheet
import com.redpandaium.doflow.ui.haptics.LocalHapticsEnabled
import com.redpandaium.doflow.ui.i18n.LocalAppLocale
import com.redpandaium.doflow.ui.screens.AuthDialog
import com.redpandaium.doflow.ui.screens.CalendarScreen
import com.redpandaium.doflow.ui.screens.SettingsScreen
import com.redpandaium.doflow.ui.theme.DoFlowTheme
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import com.redpandaium.doflow.ui.viewmodel.CalendarViewModel
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.ui.viewmodel.PomodoroViewModel
import com.redpandaium.doflow.ui.viewmodel.SettingsViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskDetailViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskListViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun DoFlowApp(
    showPinMiniWidgetButton: Boolean = false,
    onPinMiniWidget: () -> Unit = {},
    biometricsAvailable: Boolean = false,
    onPromptBiometrics: ((Boolean) -> Unit) -> Unit = { it(false) }
) {
    val shellVm: MainShellViewModel = koinInject()
    val listVm: TaskListViewModel = koinInject()
    val detailVm: TaskDetailViewModel = koinInject()
    val pomodoroVm: PomodoroViewModel = koinInject()
    val settingsVm: SettingsViewModel = koinInject()
    val authVm: AuthViewModel = koinInject()
    val calendarVm: CalendarViewModel = koinInject()
    val appLockManager: AppLockManager = koinInject()
    val vaultKeyManager: VaultKeyManager = koinInject()

    val isAppLocked by appLockManager.isLocked.collectAsState()
    val appLockCooldownUntil by appLockManager.cooldownUntilMs.collectAsState()

    val settings by shellVm.settings.collectAsState()
    val selection by shellVm.selection.collectAsState()
    val searchQuery by shellVm.searchQuery.collectAsState()
    val selectedTaskId by shellVm.selectedTaskId.collectAsState()
    val showSettings by shellVm.showSettings.collectAsState()
    val showCalendar by shellVm.showCalendar.collectAsState()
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
    val customFields by detailVm.customFields.collectAsState()
    val taskFieldValues by detailVm.taskFieldValues.collectAsState()
    val projectMembers by detailVm.projectMembers.collectAsState()
    val allLabels by detailVm.allLabels.collectAsState()
    val calendarEvents by detailVm.calendarEvents.collectAsState()
    val detailError by detailVm.detailError.collectAsState()
    val pomodoroState by pomodoroVm.state.collectAsState()
    val recentPomodoroSessions by pomodoroVm.recentSessions.collectAsState()
    val calendarScheduledTasks by calendarVm.scheduledTasks.collectAsState()
    val calendarRemoteEvents by calendarVm.remoteEvents.collectAsState()
    val calendarDeviceEvents by calendarVm.deviceEvents.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val outerScope = rememberCoroutineScope()

    LaunchedEffect(selection) {
        listVm.bindSelection(selection)
    }

    LaunchedEffect(selectedTaskId) {
        detailVm.bindTaskId(selectedTaskId)
    }

    // Auto-close detail panel if the currently opened task was deleted or purged by remote sync
    var hadLoadedSelectedTask by remember(selectedTaskId) { mutableStateOf(false) }
    LaunchedEffect(selectedTaskId, selectedTask) {
        if (selectedTask != null && selectedTask?.id == selectedTaskId) {
            hadLoadedSelectedTask = true
        } else if (hadLoadedSelectedTask && selectedTaskId != null && selectedTask == null) {
            shellVm.selectTask(null)
        }
    }

    LaunchedEffect(selectedTask?.id, selectedTask?.title, selectedTask?.estimateMinutes) {
        pomodoroVm.bindTask(
            taskId = selectedTask?.id,
            taskTitle = selectedTask?.title,
            projectId = selectedTask?.projectId,
            estimateMinutes = selectedTask?.estimateMinutes
        )
    }

    LaunchedEffect(listVm) {
        listVm.recurrenceNextEvent.collectLatest { (title, nextDue) ->
            val msg = runCatching {
                getString(Res.string.recurrence_next_scheduled_fmt, title, nextDue)
            }.getOrDefault("$title -> $nextDue")
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(listVm) {
        listVm.taskDeletedUndoEvent.collectLatest { (deletedTaskId, title) ->
            val deletedMsg = runCatching {
                getString(Res.string.task_deleted_undo_fmt, title)
            }.getOrDefault("Deleted $title")
            val undoLabel = runCatching { getString(Res.string.undo_action) }.getOrDefault("Undo")
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = withTimeoutOrNull(3_000L) {
                snackbarHostState.showSnackbar(
                    message = deletedMsg,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Indefinite
                )
            }
            if (result == SnackbarResult.ActionPerformed) {
                listVm.restoreTask(deletedTaskId)
            } else {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }
    }

    LaunchedEffect(Unit) {
        vaultKeyManager.initializeFromStore()
        appLockManager.initialize(shellVm.getPersistedAppLockEnabled())
    }

    LaunchedEffect(detailVm) {
        detailVm.stepDeletedUndoEvent.collectLatest { (deletedStepId, stepTitle) ->
            val deletedMsg = runCatching {
                getString(Res.string.step_deleted_undo_fmt, stepTitle)
            }.getOrDefault("Deleted $stepTitle")
            val undoLabel = runCatching { getString(Res.string.undo_action) }.getOrDefault("Undo")
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = withTimeoutOrNull(3_000L) {
                snackbarHostState.showSnackbar(
                    message = deletedMsg,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Indefinite
                )
            }
            if (result == SnackbarResult.ActionPerformed) {
                detailVm.restoreStep(deletedStepId)
            } else {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }
    }

    var showNewListDialog by remember { mutableStateOf(false) }
    var showCreateHiddenListDialog by remember { mutableStateOf(false) }
    var showUnlockHiddenListDialog by remember { mutableStateOf(false) }
    var showNewViewDialog by remember { mutableStateOf(false) }
    var showPomodoroHistory by remember { mutableStateOf(false) }
    var showPomodoroFocusOverlay by remember { mutableStateOf(false) }
    var isSidebarDragging by remember { mutableStateOf(false) }
    var projectPendingDelete by remember { mutableStateOf<com.redpandaium.doflow.domain.model.ProjectItem?>(null) }
    var showPomodoroDurationDialog by remember { mutableStateOf(false) }
    var showWhatToDoNowSheet by remember { mutableStateOf(false) }
    var previewingAttachment by remember { mutableStateOf<Pair<TaskAttachmentItem, ByteArray>?>(null) }
    var editingProject by remember { mutableStateOf<ProjectItem?>(null) }
    var newSublistParentId by remember { mutableStateOf<String?>(null) }
    var focusSearchNonce by remember { mutableStateOf(0) }
    var multiSelectIds by remember(selection.selectionId) { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(canvasState.openTasks, canvasState.completedTasks) {
        if (multiSelectIds.isNotEmpty()) {
            val validIds = (canvasState.openTasks + canvasState.completedTasks).map { it.id }.toSet()
            val pruned = multiSelectIds.intersect(validIds)
            if (pruned.size != multiSelectIds.size) {
                multiSelectIds = pruned
            }
        }
    }

    LaunchedEffect(showWhatToDoNowSheet) {
        if (showWhatToDoNowSheet) {
            calendarVm.refreshRemoteEvents()
        }
    }

    CompositionLocalProvider(
        *LocalAppLocale.provideValues(settings.language),
        LocalHapticsEnabled provides settings.hapticsEnabled
    ) {
        key(settings.language.tag) {
            DoFlowTheme(themeMode = settings.themeMode) {
                if (isAppLocked) {
                    AppLockScreen(
                        biometricsAvailable = biometricsAvailable,
                        cooldownUntilMs = appLockCooldownUntil,
                        onUnlockWithPassword = { pw -> appLockManager.unlockWithPassword(pw) },
                        onPromptBiometrics = onPromptBiometrics,
                        onBiometricsSuccess = { appLockManager.unlockWithBiometrics() }
                    )
                    return@DoFlowTheme
                }

                val uploadFailedMsg = stringResource(Res.string.attachment_upload_failed)
                val attachmentSavedMsg = stringResource(Res.string.attachment_saved_msg)
                val taskCopiedMsg = stringResource(Res.string.task_copied_msg)
                val reorderManualHintMsg = stringResource(Res.string.reorder_manual_hint)
                val reorderSwitchLabel = stringResource(Res.string.reorder_switch_manual)
                val copyToClipboard = rememberCopyToClipboard()
                val attachmentFileActions = rememberAttachmentFileActions(
                    onFilePicked = { picked ->
                        detailVm.uploadFileAttachment(picked.fileName, picked.mimeType, picked.bytes) { ok ->
                            if (!ok) {
                                outerScope.launch { snackbarHostState.showSnackbar(uploadFailedMsg) }
                            }
                        }
                    },
                    onFileSaved = { ok ->
                        if (ok) {
                            outerScope.launch { snackbarHostState.showSnackbar(attachmentSavedMsg) }
                        }
                    },
                    onError = { msg ->
                        outerScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed
                            when {
                                ctrlOrMeta && event.key == Key.N -> {
                                    shellVm.openQuickAddForList(null)
                                    true
                                }
                                ctrlOrMeta && event.key == Key.F -> {
                                    focusSearchNonce += 1
                                    true
                                }
                                ctrlOrMeta && event.key == Key.Comma -> {
                                    shellVm.setShowSettings(true)
                                    true
                                }
                                event.key == Key.Escape -> {
                                    when {
                                        showPomodoroDurationDialog -> {
                                            showPomodoroDurationDialog = false
                                            true
                                        }
                                        showWhatToDoNowSheet -> {
                                            showWhatToDoNowSheet = false
                                            true
                                        }
                                        multiSelectIds.isNotEmpty() -> {
                                            multiSelectIds = emptySet()
                                            true
                                        }
                                        selectedTaskId != null -> {
                                            shellVm.selectTask(null)
                                            true
                                        }
                                        showSettings -> {
                                            shellVm.setShowSettings(false)
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                event.key == Key.Delete && multiSelectIds.isNotEmpty() -> {
                                    listVm.bulkDelete(multiSelectIds)
                                    multiSelectIds = emptySet()
                                    true
                                }
                                ctrlOrMeta && event.key == Key.Delete && selectedTaskId != null && !showSettings && !showCalendar -> {
                                    selectedTaskId?.let { id ->
                                        listVm.deleteTaskWithUndo(id)
                                        shellVm.selectTask(null)
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxWidth < 720.dp
                    val drawerState = rememberDrawerState(DrawerValue.Closed)
                    val scope = rememberCoroutineScope()

                    val canNavigateBack = (isCompact && drawerState.isOpen) ||
                        previewingAttachment != null ||
                        showPomodoroDurationDialog ||
                        showWhatToDoNowSheet ||
                        showPomodoroFocusOverlay ||
                        showPomodoroHistory ||
                        showNewListDialog ||
                        showNewViewDialog ||
                        showAuthModal ||
                        multiSelectIds.isNotEmpty() ||
                        selectedTaskId != null ||
                        showCalendar ||
                        showSettings ||
                        searchQuery.isNotEmpty() ||
                        selection is TaskListSelection.Search

                    PlatformBackHandler(enabled = canNavigateBack) {
                        when {
                            isCompact && drawerState.isOpen -> {
                                scope.launch { drawerState.close() }
                            }
                            previewingAttachment != null -> previewingAttachment = null
                            showPomodoroDurationDialog -> showPomodoroDurationDialog = false
                            showWhatToDoNowSheet -> showWhatToDoNowSheet = false
                            showPomodoroFocusOverlay -> showPomodoroFocusOverlay = false
                            showPomodoroHistory -> showPomodoroHistory = false
                            showNewListDialog -> showNewListDialog = false
                            showNewViewDialog -> showNewViewDialog = false
                            showAuthModal -> shellVm.setShowAuthModal(false)
                            multiSelectIds.isNotEmpty() -> multiSelectIds = emptySet()
                            selectedTaskId != null -> shellVm.selectTask(null)
                            showCalendar -> shellVm.setShowCalendar(false)
                            showSettings -> shellVm.setShowSettings(false)
                            searchQuery.isNotEmpty() || selection is TaskListSelection.Search -> {
                                shellVm.updateSearchQuery("")
                            }
                        }
                    }

                    val sidebarContent: @Composable (Modifier) -> Unit = { mod ->
                        NavigationSidebar(
                            selection = selection,
                            searchQuery = searchQuery,
                            smartListCounts = smartListCounts,
                            smartListVisibility = settings.smartListVisibility,
                            projects = projects,
                            collapsedProjectIds = settings.collapsedProjectIds,
                            savedViews = savedViews,
                            authSession = authSession,
                            syncStatus = syncStatus,
                            onSearchChange = shellVm::updateSearchQuery,
                            onSelectList = { sel ->
                                shellVm.selectList(sel)
                                if (isCompact) scope.launch { drawerState.close() }
                            },
                            onToggleProjectCollapsed = shellVm::toggleProjectCollapsed,
                            onOpenNewList = {
                                shellVm.clearProjectDialogError()
                                editingProject = null
                                newSublistParentId = null
                                showNewListDialog = true
                            },
                            onOpenNewView = { showNewViewDialog = true },
                            onDeleteSavedView = shellVm::deleteSavedView,
                            onEditProject = { proj ->
                                shellVm.clearProjectDialogError()
                                editingProject = proj
                                newSublistParentId = proj.parentId
                                showNewListDialog = true
                            },
                            onDeleteProject = { proj ->
                                projectPendingDelete = proj
                            },
                            onAddSublist = { parent ->
                                shellVm.clearProjectDialogError()
                                editingProject = null
                                newSublistParentId = parent.id
                                showNewListDialog = true
                            },
                            onMoveProject = shellVm::moveProject,
                            onReorderProjects = shellVm::reorderProjects,
                            onDraggingChange = { isSidebarDragging = it },
                            focusSearchNonce = focusSearchNonce,
                            isCalendarSelected = showCalendar,
                            onOpenCalendar = {
                                shellVm.setShowCalendar(true)
                                if (isCompact) scope.launch { drawerState.close() }
                            },
                            onOpenSettings = {
                                shellVm.setShowSettings(true)
                                if (isCompact) scope.launch { drawerState.close() }
                            },
                            onOpenAuth = {
                                shellVm.setShowAuthModal(true)
                                if (isCompact) scope.launch { drawerState.close() }
                            },
                            onSyncNow = shellVm::triggerManualSync,
                            onOpenUnlockVault = { showUnlockHiddenListDialog = true },
                            onLockAllVaults = {
                                scope.launch {
                                    vaultKeyManager.lockAll(forgetPersistedKeys = false)
                                    val sel = selection
                                    val curTask = selectedTask
                                    if (sel is TaskListSelection.CustomProject && projects.any { it.id == sel.projectId && it.isVault }) {
                                        shellVm.selectTask(null)
                                        shellVm.selectList(TaskListSelection.Smart(SmartListType.MY_DAY))
                                    } else if (curTask?.projectId != null && projects.any { it.id == curTask.projectId && it.isVault }) {
                                        shellVm.selectTask(null)
                                    }
                                }
                            },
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
                                customFields = customFields,
                                taskFieldValues = taskFieldValues,
                                projectMembers = projectMembers,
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
                                onSetAssignee = detailVm::setAssignee,
                                onSetCustomFieldValue = detailVm::setCustomFieldValue,
                                onCreateCustomField = { name, type, opts ->
                                    detailVm.createCustomField(name, type, opts)
                                },
                                onToggleLabel = detailVm::toggleLabel,
                                onCreateLabel = detailVm::createAndAttachLabel,
                                onLoadCalendarEvents = detailVm::loadCalendarEvents,
                                onLinkCalendarEvent = detailVm::linkCalendarEvent,
                                onAddComment = detailVm::addComment,
                                onDeleteComment = detailVm::deleteComment,
                                onAddLinkAttachment = detailVm::addLinkAttachment,
                                onUploadFileAttachment = { attachmentFileActions.pickFileToUpload() },
                                onPreviewAttachment = { att ->
                                    detailVm.downloadAttachment(att) { bytes ->
                                        if (bytes != null) {
                                            previewingAttachment = att to bytes
                                        }
                                    }
                                },
                                onDownloadAttachment = { att ->
                                    detailVm.downloadAttachment(att) { bytes ->
                                        if (bytes != null) {
                                            attachmentFileActions.saveBytesToDisk(
                                                att.name,
                                                att.mime.ifBlank { "application/octet-stream" },
                                                bytes
                                            )
                                        }
                                    }
                                },
                                onDeleteAttachment = detailVm::deleteAttachment,
                                onPomodoroMode = pomodoroVm::switchMode,
                                onPomodoroStart = {
                                    pomodoroVm.startOrResume()
                                    if (settings.pomodoroConfig.defaultFullScreen) {
                                        showPomodoroFocusOverlay = true
                                    }
                                },
                                onPomodoroPause = pomodoroVm::pause,
                                onPomodoroReset = pomodoroVm::reset,
                                onPomodoroFinish = pomodoroVm::finishAndLogCurrentSession,
                                onPomodoroEditDuration = { showPomodoroDurationDialog = true },
                                onOpenPomodoroHistory = { showPomodoroHistory = true },
                                onOpenPomodoroFocus = { showPomodoroFocusOverlay = true },
                                onCopyText = { text ->
                                    copyToClipboard(text)
                                    outerScope.launch { snackbarHostState.showSnackbar(taskCopiedMsg) }
                                },
                                onDeleteTask = {
                                    listVm.deleteTaskWithUndo(task.id)
                                    shellVm.selectTask(null)
                                },
                                modifier = mod
                            )
                        }
                    }

                    if (isCompact) {
                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            gesturesEnabled = !isSidebarDragging,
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
                                            onSignOut = { clearLocalData, onDone ->
                                                authVm.signOut(clearLocalData) {
                                                    if (clearLocalData) {
                                                        outerScope.launch { vaultKeyManager.clearAllPersistedKeys() }
                                                        shellVm.selectTask(null)
                                                        shellVm.selectList(TaskListSelection.Smart(SmartListType.MY_DAY))
                                                    }
                                                    onDone()
                                                }
                                            },
                                            onSetupAppLockPassword = { pw ->
                                                val ok = appLockManager.setPassword(pw)
                                                if (ok) settingsVm.setAppLockPrefs(enabled = true)
                                                ok
                                            },
                                            onVerifyDisableAppLock = { pw ->
                                                val ok = appLockManager.verifyPassword(pw)
                                                if (ok) {
                                                    appLockManager.clearPassword()
                                                    settingsVm.setAppLockPrefs(enabled = false)
                                                }
                                                ok
                                            },
                                            onLockAppNow = { appLockManager.lockNow() },
                                            onOpenCreateHiddenList = { showCreateHiddenListDialog = true },
                                            onOpenUnlockHiddenList = { showUnlockHiddenListDialog = true },
                                            onLockAllVaults = {
                                                outerScope.launch {
                                                    vaultKeyManager.lockAll(forgetPersistedKeys = false)
                                                    val sel = selection
                                                    if (sel is TaskListSelection.CustomProject && projects.any { it.id == sel.projectId && it.isVault }) {
                                                        shellVm.selectTask(null)
                                                        shellVm.selectList(TaskListSelection.Smart(SmartListType.MY_DAY))
                                                    }
                                                }
                                            },
                                            onToggleVaultKeepUnlocked = { pid, keep ->
                                                outerScope.launch { vaultKeyManager.setKeepUnlocked(pid, keep) }
                                            },
                                            isVaultKeepUnlocked = { pid -> vaultKeyManager.isKeepUnlocked(pid) },
                                            onClose = { shellVm.setShowSettings(false) }
                                        )
                                    }
                                }
                                showCalendar -> {
                                    CalendarScreen(
                                        viewModel = calendarVm,
                                        showDrawerButton = true,
                                        isWideLayout = false,
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onSelectTask = { tid ->
                                            shellVm.setShowCalendar(false)
                                            shellVm.selectTask(tid)
                                        },
                                        onToggleTaskComplete = listVm::toggleTaskCompletion,
                                        onClose = { shellVm.setShowCalendar(false) }
                                    )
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
                                        onDeleteTask = { tid ->
                                            listVm.deleteTaskWithUndo(tid)
                                            if (selectedTaskId == tid) shellVm.selectTask(null)
                                        },
                                        onCopyText = { text ->
                                            copyToClipboard(text)
                                            outerScope.launch { snackbarHostState.showSnackbar(taskCopiedMsg) }
                                        },
                                        onMoveTask = listVm::moveTask,
                                        onReorderTasks = listVm::reorderTasks,
                                        onOpenWhatToDoNow = if (settings.modules.whatToDoNowEnabled) {
                                            { showWhatToDoNowSheet = true }
                                        } else null,
                                        onNonManualReorderHint = {
                                            outerScope.launch {
                                                val res = snackbarHostState.showSnackbar(
                                                    message = reorderManualHintMsg,
                                                    actionLabel = reorderSwitchLabel,
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (res == SnackbarResult.ActionPerformed) {
                                                    listVm.setSortOption(com.redpandaium.doflow.domain.model.TaskSortOption.MANUAL)
                                                }
                                            }
                                        },
                                        showDesktopDragHandle = false,
                                        onCreateSection = listVm::createSection,
                                        onDeleteSection = listVm::deleteSection,
                                        onMoveTaskToSection = listVm::moveTaskToSection,
                                        onSetViewLayout = listVm::setViewLayout,
                                        multiSelectIds = multiSelectIds,
                                        onToggleMultiSelectTask = { tid ->
                                            multiSelectIds = if (tid in multiSelectIds) multiSelectIds - tid else multiSelectIds + tid
                                        },
                                        onClearMultiSelect = { multiSelectIds = emptySet() },
                                        onBulkComplete = {
                                            listVm.bulkComplete(multiSelectIds)
                                            multiSelectIds = emptySet()
                                        },
                                        onBulkSetPriority = { p ->
                                            listVm.bulkSetPriority(multiSelectIds, p)
                                            multiSelectIds = emptySet()
                                        },
                                        onBulkMoveToProject = { pid ->
                                            listVm.bulkMoveToProject(multiSelectIds, pid)
                                            multiSelectIds = emptySet()
                                        },
                                        onBulkDelete = {
                                            listVm.bulkDelete(multiSelectIds)
                                            multiSelectIds = emptySet()
                                        },
                                        onQuickAdd = { title, projId, due, dueTime, rem, prio, clear ->
                                            listVm.quickAddTask(title, selection, projId, due, dueTime, rem, prio, clear)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    } else {
                        // Windows Desktop & Tablet Layout: Resizable 3-Pane Layout (Lists | Tasks | Task Detail)
                        var liveSidebarDp by remember(settings.desktopSidebarWidthDp) {
                            mutableStateOf(settings.desktopSidebarWidthDp.toFloat())
                        }
                        var liveDetailDp by remember(settings.desktopDetailWidthDp) {
                            mutableStateOf(settings.desktopDetailWidthDp.toFloat())
                        }
                        val totalWidthDp = maxWidth.value
                        val detailOpen = !showSettings && !showCalendar && selectedTask != null
                        val clampedSidebarDp = DesktopPaneBounds.clampSidebarWidthDp(
                            requestedDp = liveSidebarDp,
                            totalWidthDp = totalWidthDp,
                            detailWidthDp = liveDetailDp,
                            isDetailVisible = detailOpen
                        )
                        val clampedDetailDp = DesktopPaneBounds.clampDetailWidthDp(
                            requestedDp = liveDetailDp,
                            totalWidthDp = totalWidthDp,
                            sidebarWidthDp = clampedSidebarDp
                        )

                        Row(modifier = Modifier.fillMaxSize()) {
                            sidebarContent(Modifier.width(clampedSidebarDp.dp))
                            ResizablePaneDivider(
                                growsWithPointerRight = true,
                                onDeltaDp = { delta ->
                                    liveSidebarDp = DesktopPaneBounds.clampSidebarWidthDp(
                                        requestedDp = liveSidebarDp + delta,
                                        totalWidthDp = totalWidthDp,
                                        detailWidthDp = liveDetailDp,
                                        isDetailVisible = detailOpen
                                    )
                                },
                                onDragFinished = {
                                    settingsVm.setDesktopPaneWidths(liveSidebarDp.roundToInt(), liveDetailDp.roundToInt())
                                },
                                onDoubleClickReset = {
                                    liveSidebarDp = DesktopPaneBounds.DEFAULT_SIDEBAR_DP.toFloat()
                                    settingsVm.setDesktopPaneWidths(DesktopPaneBounds.DEFAULT_SIDEBAR_DP, liveDetailDp.roundToInt())
                                }
                            )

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
                                        onSignOut = { clearLocalData, onDone ->
                                            authVm.signOut(clearLocalData) {
                                                if (clearLocalData) {
                                                    outerScope.launch { vaultKeyManager.clearAllPersistedKeys() }
                                                    shellVm.selectTask(null)
                                                    shellVm.selectList(TaskListSelection.Smart(SmartListType.MY_DAY))
                                                }
                                                onDone()
                                            }
                                        },
                                        onSetupAppLockPassword = { pw ->
                                            val ok = appLockManager.setPassword(pw)
                                            if (ok) settingsVm.setAppLockPrefs(enabled = true)
                                            ok
                                        },
                                        onVerifyDisableAppLock = { pw ->
                                            val ok = appLockManager.verifyPassword(pw)
                                            if (ok) {
                                                appLockManager.clearPassword()
                                                settingsVm.setAppLockPrefs(enabled = false)
                                            }
                                            ok
                                        },
                                        onLockAppNow = { appLockManager.lockNow() },
                                        onOpenCreateHiddenList = { showCreateHiddenListDialog = true },
                                        onOpenUnlockHiddenList = { showUnlockHiddenListDialog = true },
                                        onLockAllVaults = {
                                            outerScope.launch {
                                                vaultKeyManager.lockAll(forgetPersistedKeys = false)
                                                val sel = selection
                                                if (sel is TaskListSelection.CustomProject && projects.any { it.id == sel.projectId && it.isVault }) {
                                                    shellVm.selectTask(null)
                                                    shellVm.selectList(TaskListSelection.Smart(SmartListType.MY_DAY))
                                                }
                                            }
                                        },
                                        onToggleVaultKeepUnlocked = { pid, keep ->
                                            outerScope.launch { vaultKeyManager.setKeepUnlocked(pid, keep) }
                                        },
                                        isVaultKeepUnlocked = { pid -> vaultKeyManager.isKeepUnlocked(pid) },
                                        onClose = { shellVm.setShowSettings(false) }
                                    )
                                }
                            } else if (showCalendar) {
                                CalendarScreen(
                                    viewModel = calendarVm,
                                    showDrawerButton = false,
                                    isWideLayout = true,
                                    onOpenDrawer = {},
                                    onSelectTask = { tid ->
                                        shellVm.setShowCalendar(false)
                                        shellVm.selectTask(tid)
                                    },
                                    onToggleTaskComplete = listVm::toggleTaskCompletion,
                                    onClose = { shellVm.setShowCalendar(false) },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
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
                                    onDeleteTask = { tid ->
                                        listVm.deleteTaskWithUndo(tid)
                                        if (selectedTaskId == tid) shellVm.selectTask(null)
                                    },
                                    onCopyText = { text ->
                                        copyToClipboard(text)
                                        outerScope.launch { snackbarHostState.showSnackbar(taskCopiedMsg) }
                                    },
                                    onMoveTask = listVm::moveTask,
                                    onReorderTasks = listVm::reorderTasks,
                                    onOpenWhatToDoNow = if (settings.modules.whatToDoNowEnabled) {
                                        { showWhatToDoNowSheet = true }
                                    } else null,
                                    onNonManualReorderHint = {
                                        outerScope.launch {
                                            val res = snackbarHostState.showSnackbar(
                                                message = reorderManualHintMsg,
                                                actionLabel = reorderSwitchLabel,
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                listVm.setSortOption(com.redpandaium.doflow.domain.model.TaskSortOption.MANUAL)
                                            }
                                        }
                                    },
                                    showDesktopDragHandle = true,
                                    onCreateSection = listVm::createSection,
                                    onDeleteSection = listVm::deleteSection,
                                    onMoveTaskToSection = listVm::moveTaskToSection,
                                    onSetViewLayout = listVm::setViewLayout,
                                    multiSelectIds = multiSelectIds,
                                    onToggleMultiSelectTask = { tid ->
                                        multiSelectIds = if (tid in multiSelectIds) multiSelectIds - tid else multiSelectIds + tid
                                    },
                                    onClearMultiSelect = { multiSelectIds = emptySet() },
                                    onBulkComplete = {
                                        listVm.bulkComplete(multiSelectIds)
                                        multiSelectIds = emptySet()
                                    },
                                    onBulkSetPriority = { p ->
                                        listVm.bulkSetPriority(multiSelectIds, p)
                                        multiSelectIds = emptySet()
                                    },
                                    onBulkMoveToProject = { pid ->
                                        listVm.bulkMoveToProject(multiSelectIds, pid)
                                        multiSelectIds = emptySet()
                                    },
                                    onBulkDelete = {
                                        listVm.bulkDelete(multiSelectIds)
                                        multiSelectIds = emptySet()
                                    },
                                    onQuickAdd = { title, projId, due, dueTime, rem, prio, clear ->
                                        listVm.quickAddTask(title, selection, projId, due, dueTime, rem, prio, clear)
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )

                                AnimatedVisibility(
                                    visible = selectedTask != null,
                                    enter = slideInHorizontally { it },
                                    exit = slideOutHorizontally { it }
                                ) {
                                    Row(modifier = Modifier.fillMaxHeight()) {
                                        ResizablePaneDivider(
                                            growsWithPointerRight = false,
                                            onDeltaDp = { delta ->
                                                liveDetailDp = DesktopPaneBounds.clampDetailWidthDp(
                                                    requestedDp = liveDetailDp + delta,
                                                    totalWidthDp = totalWidthDp,
                                                    sidebarWidthDp = clampedSidebarDp
                                                )
                                            },
                                            onDragFinished = {
                                                settingsVm.setDesktopPaneWidths(liveSidebarDp.roundToInt(), liveDetailDp.roundToInt())
                                            },
                                            onDoubleClickReset = {
                                                liveDetailDp = DesktopPaneBounds.DEFAULT_DETAIL_DP.toFloat()
                                                settingsVm.setDesktopPaneWidths(liveSidebarDp.roundToInt(), DesktopPaneBounds.DEFAULT_DETAIL_DP)
                                            }
                                        )
                                        detailPanelContent(Modifier.width(clampedDetailDp.dp))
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
                            allProjects = projects,
                            initialParentId = newSublistParentId,
                            onSave = { name, colorHex, iconName, parentId ->
                                val editing = editingProject
                                if (editing == null) {
                                    shellVm.createProject(name, colorHex, iconName, parentId) {
                                        showNewListDialog = false
                                    }
                                } else {
                                    shellVm.updateProject(editing.id, name, colorHex, iconName, parentId) {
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

                    projectPendingDelete?.let { proj ->
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { projectPendingDelete = null },
                            title = { androidx.compose.material3.Text(stringResource(Res.string.action_delete)) },
                            text = {
                                androidx.compose.material3.Text(
                                    stringResource(Res.string.nav_delete_list_confirm_fmt, proj.name)
                                )
                            },
                            confirmButton = {
                                androidx.compose.material3.TextButton(
                                    onClick = {
                                        shellVm.deleteProject(proj.id)
                                        projectPendingDelete = null
                                    }
                                ) {
                                    androidx.compose.material3.Text(
                                        stringResource(Res.string.action_delete),
                                        color = androidx.compose.material3.MaterialTheme.colorScheme.error
                                    )
                                }
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(onClick = { projectPendingDelete = null }) {
                                    androidx.compose.material3.Text(stringResource(Res.string.action_cancel))
                                }
                            }
                        )
                    }

                    if (showCreateHiddenListDialog) {
                        CreateHiddenListDialog(
                            onDismiss = { showCreateHiddenListDialog = false },
                            onCreate = { name, pw, keep ->
                                shellVm.createHiddenVaultProject(name, pw, keep) {
                                    showCreateHiddenListDialog = false
                                }
                            }
                        )
                    }

                    if (showUnlockHiddenListDialog) {
                        val noMatchMsg = stringResource(Res.string.vault_no_match)
                        UnlockHiddenListDialog(
                            onDismiss = { showUnlockHiddenListDialog = false },
                            onUnlock = { pw, keep ->
                                val rawProjects = shellVm.getRawProjectsForVaultUnlock()
                                val unlocked = vaultKeyManager.unlockMatchingProjects(rawProjects, pw, keep)
                                if (unlocked.isEmpty()) {
                                    outerScope.launch { snackbarHostState.showSnackbar(noMatchMsg) }
                                    false
                                } else {
                                    shellVm.selectList(TaskListSelection.CustomProject(unlocked.first()))
                                    true
                                }
                            }
                        )
                    }

                    if (showAuthModal) {
                        AuthDialog(
                            viewModel = authVm,
                            onDismiss = { shellVm.setShowAuthModal(false) },
                            onSignedOut = { clearLocalData ->
                                if (clearLocalData) {
                                    outerScope.launch { vaultKeyManager.clearAllPersistedKeys() }
                                    shellVm.selectTask(null)
                                    shellVm.selectList(TaskListSelection.Smart(SmartListType.MY_DAY))
                                }
                            }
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

                    if (showPomodoroHistory) {
                        val titleLookup = remember(canvasState.openTasks, canvasState.completedTasks) {
                            (canvasState.openTasks + canvasState.completedTasks).associate { it.id to it.title }
                        }
                        PomodoroHistoryDialog(
                            sessions = recentPomodoroSessions,
                            todayMinutes = pomodoroState.todayFocusMinutes,
                            taskTitleLookup = titleLookup,
                            onDismiss = { showPomodoroHistory = false }
                        )
                    }

                    previewingAttachment?.let { (att, bytes) ->
                        AttachmentPreviewDialog(
                            attachment = att,
                            bytes = bytes,
                            onSaveToDisk = {
                                attachmentFileActions.saveBytesToDisk(
                                    att.name,
                                    att.mime.ifBlank { "application/octet-stream" },
                                    bytes
                                )
                            },
                            onOpenExternally = {
                                attachmentFileActions.openAttachmentExternally(
                                    att.name,
                                    att.mime.ifBlank { "application/octet-stream" },
                                    bytes
                                )
                            },
                            onDismiss = { previewingAttachment = null }
                        )
                    }

                    if (showPomodoroFocusOverlay) {
                        PomodoroFocusOverlay(
                            state = pomodoroState,
                            subtasks = selectedTask?.subtasks.orEmpty(),
                            onToggleSubtask = detailVm::toggleStep,
                            onSwitchMode = pomodoroVm::switchMode,
                            onStartOrResume = pomodoroVm::startOrResume,
                            onPause = pomodoroVm::pause,
                            onReset = pomodoroVm::reset,
                            onFinishAndLog = pomodoroVm::finishAndLogCurrentSession,
                            onEditDuration = { showPomodoroDurationDialog = true },
                            onToggleChime = pomodoroVm::toggleFinishChime,
                            onClose = { showPomodoroFocusOverlay = false }
                        )
                    }

                    if (showPomodoroDurationDialog) {
                        val currentMin = (pomodoroState.totalSeconds / 60).coerceIn(1, 180)
                        PomodoroDurationDialog(
                            currentMinutes = currentMin,
                            hasTaskEstimate = pomodoroState.activeTaskEstimateMinutes != null,
                            isTaskBound = pomodoroState.activeTaskId != null,
                            onConfirmMinutes = { minutes ->
                                pomodoroVm.setTaskFocusDurationMinutes(minutes) { tid, est ->
                                    detailVm.setTaskEstimateMinutes(tid, est)
                                }
                            },
                            onClearTaskEstimate = {
                                pomodoroVm.setTaskFocusDurationMinutes(null) { tid, est ->
                                    detailVm.setTaskEstimateMinutes(tid, est)
                                }
                            },
                            onDismiss = { showPomodoroDurationDialog = false }
                        )
                    }

                    if (showWhatToDoNowSheet) {
                        val candidateTasks = remember(calendarScheduledTasks, canvasState.openTasks) {
                            (calendarScheduledTasks.filter { !it.isCompleted } + canvasState.openTasks)
                                .distinctBy { it.id }
                        }
                        val combinedEvents = remember(calendarRemoteEvents, calendarDeviceEvents) {
                            (calendarRemoteEvents + calendarDeviceEvents).distinctBy { it.id }
                        }
                        WhatToDoNowSheet(
                            allOpenTasks = candidateTasks,
                            calendarEvents = combinedEvents,
                            onStartFocus = { task, minutes ->
                                shellVm.selectTask(task.id)
                                pomodoroVm.bindTask(task.id, task.title, task.projectId, minutes.coerceIn(1, 180))
                                pomodoroVm.startOrResume()
                                showPomodoroFocusOverlay = true
                            },
                            onOpenTask = { task -> shellVm.selectTask(task.id) },
                            onDismiss = { showWhatToDoNowSheet = false }
                        )
                    }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 68.dp)
                    )
                }
            }
        }
    }
}
