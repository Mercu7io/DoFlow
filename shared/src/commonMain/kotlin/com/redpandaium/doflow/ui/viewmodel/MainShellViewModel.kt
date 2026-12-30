package com.redpandaium.doflow.ui.viewmodel

import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.E2eeRepository
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SavedViewRepository
import com.redpandaium.doflow.data.repository.SectionRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.SmartListCounts
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.AppSettings
import com.redpandaium.doflow.domain.model.AuthSession
import com.redpandaium.doflow.domain.model.E2eeState
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SavedViewItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.SyncStatusState
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.ui.components.ProjectTreeBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@OptIn(ExperimentalCoroutinesApi::class)
class MainShellViewModel(
    private val projectRepository: ProjectRepository,
    private val taskRepository: TaskRepository,
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    private val syncEngine: DeltaSyncEngine,
    private val sectionRepository: SectionRepository,
    private val savedViewRepository: SavedViewRepository,
    private val e2eeRepository: E2eeRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _selection = MutableStateFlow<TaskListSelection>(TaskListSelection.Smart(SmartListType.MY_DAY))
    val selection: StateFlow<TaskListSelection> = _selection.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedTaskId = MutableStateFlow<String?>(null)
    val selectedTaskId: StateFlow<String?> = _selectedTaskId.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _showCalendar = MutableStateFlow(false)
    val showCalendar: StateFlow<Boolean> = _showCalendar.asStateFlow()

    private val _showAuthModal = MutableStateFlow(false)
    val showAuthModal: StateFlow<Boolean> = _showAuthModal.asStateFlow()

    private val _projectDialogError = MutableStateFlow<ValidationError?>(null)
    val projectDialogError: StateFlow<ValidationError?> = _projectDialogError.asStateFlow()

    private val _focusQuickAddNonce = MutableStateFlow(0)
    val focusQuickAddNonce: StateFlow<Int> = _focusQuickAddNonce.asStateFlow()

    private val _optimisticProjectOrder = MutableStateFlow<List<String>?>(null)
    private val reorderMutex = Mutex()
    private var reorderVersion = 0L

    val settings: StateFlow<AppSettings> = settingsRepository.observeSettings()
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    val projects: StateFlow<List<ProjectItem>> = combine(
        projectRepository.observeActiveProjects(),
        _optimisticProjectOrder
    ) { dbProjects, optimisticIds ->
        if (optimisticIds == null) {
            dbProjects
        } else {
            val rank = optimisticIds.withIndex().associate { (i, id) -> id to i }
            dbProjects.sortedWith(compareBy { rank[it.id] ?: Int.MAX_VALUE })
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val savedViews: StateFlow<List<SavedViewItem>> = savedViewRepository.observeActiveViews()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val e2eeState: StateFlow<E2eeState> = e2eeRepository.state

    val authSession: StateFlow<AuthSession?> = authRepository.session

    val syncStatus: StateFlow<SyncStatusState> = syncEngine.syncStatus

    val smartListCounts: StateFlow<SmartListCounts> = authSession
        .flatMapLatest { session -> taskRepository.observeSmartListCounts(session?.user?.id) }
        .stateIn(scope, SharingStarted.Eagerly, SmartListCounts())

    @kotlin.concurrent.Volatile
    private var explicitSelectionApplied = false

    init {
        syncEngine.startBackgroundLoop(scope)
        scope.launch {
            val savedDefault = settingsRepository.getSettings().defaultListId
            if (!explicitSelectionApplied) {
                selectListById(savedDefault)
            }
        }
    }

    fun selectList(selection: TaskListSelection) {
        explicitSelectionApplied = true
        _searchQuery.value = ""
        _selection.value = selection
        _selectedTaskId.value = null
        _showSettings.value = false
        _showCalendar.value = false
    }

    fun selectListById(stableOrProjectId: String) {
        val smart = SmartListType.fromStableId(stableOrProjectId)
        when {
            smart != null -> selectList(TaskListSelection.Smart(smart))
            stableOrProjectId.startsWith("view:") -> {
                selectList(TaskListSelection.SavedView(stableOrProjectId.removePrefix("view:")))
            }
            else -> selectList(TaskListSelection.CustomProject(stableOrProjectId))
        }
    }

    fun openQuickAddForList(stableOrProjectId: String?) {
        if (!stableOrProjectId.isNullOrBlank()) {
            selectListById(stableOrProjectId)
        }
        _focusQuickAddNonce.value += 1
    }

    fun openTaskFromWidget(listId: String?, taskId: String?) {
        if (!listId.isNullOrBlank()) {
            selectListById(listId)
        } else {
            explicitSelectionApplied = true
        }
        _showSettings.value = false
        _showCalendar.value = false
        _selectedTaskId.value = taskId
    }

    fun openListFromWidget(listId: String?) {
        if (!listId.isNullOrBlank()) {
            selectListById(listId)
        } else {
            explicitSelectionApplied = true
        }
        _showSettings.value = false
        _showCalendar.value = false
        _selectedTaskId.value = null
    }

    fun updateSearchQuery(query: String) {
        explicitSelectionApplied = true
        _searchQuery.value = query
        if (query.isNotBlank()) {
            _showCalendar.value = false
            _selection.value = TaskListSelection.Search(query)
        } else if (_selection.value is TaskListSelection.Search) {
            _selection.value = TaskListSelection.Smart(SmartListType.MY_DAY)
        }
    }

    fun selectTask(taskId: String?) {
        _selectedTaskId.value = taskId
    }

    fun setShowSettings(visible: Boolean) {
        _showSettings.value = visible
        if (visible) _showCalendar.value = false
    }

    fun setShowCalendar(visible: Boolean) {
        _showCalendar.value = visible
        if (visible) {
            _showSettings.value = false
            _selectedTaskId.value = null
        }
    }

    fun setShowAuthModal(visible: Boolean) {
        _showAuthModal.value = visible
    }

    fun triggerManualSync() {
        scope.launch {
            syncEngine.syncNow(forceFullResync = false, reconcileSnapshot = true)
        }
    }

    fun createProject(
        name: String,
        colorHex: String,
        iconName: String,
        parentId: String? = null,
        onSuccess: (ProjectItem) -> Unit = {}
    ) {
        scope.launch {
            when (val res = projectRepository.createProject(name, colorHex, iconName, parentId)) {
                is ValidationResult.Valid -> {
                    _projectDialogError.value = null
                    expandProjectAncestors(res.value.id)
                    selectList(TaskListSelection.CustomProject(res.value.id))
                    onSuccess(res.value)
                }
                is ValidationResult.Invalid -> {
                    _projectDialogError.value = res.errors.firstOrNull()
                }
            }
        }
    }

    fun toggleProjectCollapsed(projectId: String) {
        scope.launch {
            settingsRepository.toggleProjectCollapsed(projectId)
        }
    }

    fun createHiddenVaultProject(
        name: String,
        password: String,
        keepUnlocked: Boolean,
        onSuccess: (ProjectItem) -> Unit = {}
    ) {
        scope.launch {
            when (val res = projectRepository.createHiddenVaultProject(name, password, keepUnlocked = keepUnlocked)) {
                is ValidationResult.Valid -> {
                    _projectDialogError.value = null
                    selectList(TaskListSelection.CustomProject(res.value.id))
                    onSuccess(res.value)
                }
                is ValidationResult.Invalid -> {
                    _projectDialogError.value = res.errors.firstOrNull()
                }
            }
        }
    }

    suspend fun getRawProjectsForVaultUnlock(): List<ProjectItem> =
        projectRepository.getAllActiveRawProjectsSnapshot()

    suspend fun getPersistedAppLockEnabled(): Boolean =
        settingsRepository.getSettings().appLockEnabled

    fun expandProjectAncestors(projectId: String) {
        scope.launch {
            val all = projectRepository.getActiveProjectsSnapshot()
            val ancestors = ProjectTreeBuilder.ancestorIdsOf(all, projectId)
            if (ancestors.isNotEmpty()) {
                val cur = settingsRepository.getSettings().collapsedProjectIds
                val updated = cur - ancestors
                if (updated != cur) {
                    settingsRepository.updateCollapsedProjectIds(updated)
                }
            }
        }
    }

    fun updateProject(
        projectId: String,
        name: String,
        colorHex: String,
        iconName: String,
        parentId: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        scope.launch {
            when (val res = projectRepository.updateProject(projectId, name, colorHex, iconName, parentId)) {
                is ValidationResult.Valid -> {
                    _projectDialogError.value = null
                    onSuccess()
                }
                is ValidationResult.Invalid -> {
                    _projectDialogError.value = res.errors.firstOrNull()
                }
            }
        }
    }

    fun deleteProject(projectId: String) {
        scope.launch {
            projectRepository.deleteProject(projectId)
            val current = _selection.value
            if (current is TaskListSelection.CustomProject && current.projectId == projectId) {
                _selection.value = TaskListSelection.Smart(SmartListType.MY_DAY)
            }
        }
    }

    fun moveProject(projectId: String, direction: Int) {
        val reordered = ProjectTreeBuilder.moveSibling(projects.value, projectId, direction) ?: return
        reorderProjects(reordered)
    }

    fun reorderProjects(orderedProjectIds: List<String>) {
        if (orderedProjectIds.isEmpty()) return
        val myVersion = ++reorderVersion
        _optimisticProjectOrder.value = orderedProjectIds
        scope.launch {
            reorderMutex.withLock {
                projectRepository.reorderProjects(orderedProjectIds)
            }
            if (reorderVersion == myVersion) {
                _optimisticProjectOrder.value = null
            }
        }
    }

    fun createSavedView(name: String, query: String, colorHex: String = "#2564CF") {
        scope.launch {
            when (val res = savedViewRepository.createSavedView(name, query, colorHex)) {
                is ValidationResult.Valid -> {
                    _projectDialogError.value = null
                    selectList(TaskListSelection.SavedView(res.value.id))
                }
                is ValidationResult.Invalid -> {
                    _projectDialogError.value = res.errors.firstOrNull()
                }
            }
        }
    }

    fun deleteSavedView(viewId: String) {
        scope.launch {
            savedViewRepository.deleteSavedView(viewId)
            val current = _selection.value
            if (current is TaskListSelection.SavedView && current.viewId == viewId) {
                _selection.value = TaskListSelection.Smart(SmartListType.MY_DAY)
            }
        }
    }

    fun unlockE2eeWithPassphrase(passphrase: String, onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = e2eeRepository.unlockWithPassphrase(passphrase)
            if (ok) {
                syncEngine.syncNow(forceFullResync = true)
            }
            onResult(ok)
        }
    }

    fun unlockE2eeWithRecoveryKey(recoveryKeyText: String, onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = e2eeRepository.unlockWithRecoveryKey(recoveryKeyText)
            if (ok) {
                syncEngine.syncNow(forceFullResync = true)
            }
            onResult(ok)
        }
    }

    fun lockE2ee() {
        scope.launch { e2eeRepository.lock() }
    }

    fun clearProjectDialogError() {
        _projectDialogError.value = null
    }

    fun clear() {
        scope.cancel()
    }

    internal suspend fun clearAndJoin() = scope.cancelAndAwaitChildren()
}
