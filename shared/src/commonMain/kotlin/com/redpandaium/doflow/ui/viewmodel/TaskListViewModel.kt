package com.redpandaium.doflow.ui.viewmodel

import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.LabelRepository
import com.redpandaium.doflow.data.repository.SectionRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.domain.model.SectionItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.model.TaskSortOption
import com.redpandaium.doflow.domain.parser.QuickAddParser
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.platform.SoundEffects
import com.redpandaium.doflow.util.DateHelpers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class PlannedGroupKey {
    OVERDUE, TODAY, TOMORROW, THIS_WEEK, LATER
}

enum class TaskViewLayout {
    LIST, BOARD
}

data class TaskCanvasState(
    val openTasks: List<TaskItem> = emptyList(),
    val completedTasks: List<TaskItem> = emptyList(),
    val sections: List<SectionItem> = emptyList(),
    val plannedGroups: Map<PlannedGroupKey, List<TaskItem>> = emptyMap(),
    val sortOption: TaskSortOption = TaskSortOption.MANUAL,
    val showCompleted: Boolean = true,
    val completedSectionExpanded: Boolean = true,
    val viewLayout: TaskViewLayout = TaskViewLayout.LIST
)

@OptIn(ExperimentalCoroutinesApi::class)
class TaskListViewModel(
    private val taskRepository: TaskRepository,
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val soundEffects: SoundEffects,
    private val sectionRepository: SectionRepository,
    private val labelRepository: LabelRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val currentSelection = MutableStateFlow<TaskListSelection>(TaskListSelection.Smart(SmartListType.MY_DAY))
    private val _sortOption = MutableStateFlow(TaskSortOption.MANUAL)
    private val _showCompleted = MutableStateFlow(true)
    private val _completedSectionExpanded = MutableStateFlow(true)
    private val _viewLayout = MutableStateFlow(TaskViewLayout.LIST)
    private val _quickAddError = MutableStateFlow<ValidationError?>(null)
    val quickAddError: StateFlow<ValidationError?> = _quickAddError.asStateFlow()

    private val _optimisticTaskOrder = MutableStateFlow<Pair<String, List<String>>?>(null)
    private val taskReorderMutex = Mutex()
    private var taskReorderVersion = 0L

    private val _recurrenceNextEvent = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 4)
    val recurrenceNextEvent: SharedFlow<Pair<String, String>> = _recurrenceNextEvent.asSharedFlow()

    private val _taskDeletedUndoEvent = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 8)
    val taskDeletedUndoEvent: SharedFlow<Pair<String, String>> = _taskDeletedUndoEvent.asSharedFlow()

    val canvasState: StateFlow<TaskCanvasState> = combine(
        currentSelection,
        authRepository.session,
        _sortOption,
        _showCompleted,
        _completedSectionExpanded
    ) { sel, session, sort, showComp, compExpanded ->
        Params(sel, session?.user?.id, sort, showComp, compExpanded)
    }.flatMapLatest { p ->
        val sectionsFlow = if (p.selection is TaskListSelection.CustomProject) {
            sectionRepository.observeSectionsByProject(p.selection.projectId)
        } else {
            flowOf(emptyList())
        }
        combine(
            taskRepository.observeTasksForSelection(p.selection, p.userId),
            sectionsFlow,
            _viewLayout,
            _optimisticTaskOrder
        ) { tasks, sections, layout, optimistic ->
            val openRaw = tasks.filter { !it.isCompleted }
            val sortedOpen = if (p.sortOption == TaskSortOption.MANUAL &&
                optimistic != null &&
                optimistic.first == p.selection.selectionId
            ) {
                val rank = optimistic.second.withIndex().associate { (i, id) -> id to i }
                openRaw.sortedWith(compareBy<TaskItem> { rank[it.id] ?: Int.MAX_VALUE }.thenBy { it.position })
            } else {
                sortTasks(openRaw, p.sortOption)
            }
            val completed = tasks.filter { it.isCompleted }.sortedByDescending { it.completedAt ?: 0L }
            val plannedGroups = if (p.selection == TaskListSelection.Smart(SmartListType.PLANNED)) {
                groupPlannedTasks(sortedOpen)
            } else {
                emptyMap()
            }
            val effectiveLayout = if (p.selection is TaskListSelection.CustomProject) layout else TaskViewLayout.LIST
            TaskCanvasState(
                openTasks = sortedOpen,
                completedTasks = completed,
                sections = sections,
                plannedGroups = plannedGroups,
                sortOption = p.sortOption,
                showCompleted = p.showCompleted,
                completedSectionExpanded = p.completedExpanded,
                viewLayout = effectiveLayout
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, TaskCanvasState())

    fun bindSelection(selection: TaskListSelection) {
        currentSelection.value = selection
    }

    fun setSortOption(option: TaskSortOption) {
        _sortOption.value = option
        scope.launch { settingsRepository.updateDefaultSortOption(option) }
    }

    fun toggleShowCompleted() {
        val next = !_showCompleted.value
        _showCompleted.value = next
        scope.launch { settingsRepository.updateShowCompleted(next) }
    }

    fun toggleCompletedSectionExpanded() {
        _completedSectionExpanded.value = !_completedSectionExpanded.value
    }

    fun setViewLayout(layout: TaskViewLayout) {
        _viewLayout.value = layout
    }

    fun quickAddTask(
        title: String,
        selection: TaskListSelection,
        overrideProjectId: String? = null,
        dueDate: String? = null,
        dueTime: String? = null,
        reminderAt: Long? = null,
        priority: Int = 4,
        onAdded: () -> Unit = {}
    ) {
        val parsed = QuickAddParser.parse(title)
        val targetProjectId = overrideProjectId ?: when (selection) {
            is TaskListSelection.CustomProject -> selection.projectId
            else -> null
        }
        val isMyDay = selection == TaskListSelection.Smart(SmartListType.MY_DAY)
        val parsedPriority = parsed.priority ?: priority
        val isImportant = selection == TaskListSelection.Smart(SmartListType.IMPORTANT) ||
            parsed.isImportant ||
            parsedPriority <= 2
        val effectiveDueDate = dueDate ?: parsed.dueDate ?: when (selection) {
            is TaskListSelection.Smart -> when (selection.type) {
                SmartListType.MY_DAY, SmartListType.PLANNED -> DateHelpers.todayIso()
                else -> null
            }
            else -> null
        }
        val effectiveDueTime = dueTime ?: parsed.dueTime
        val effectivePriority = parsed.priority ?: if (isImportant && priority > 2) 2 else priority

        scope.launch {
            when (
                val res = taskRepository.createTask(
                    title = parsed.title,
                    projectId = targetProjectId,
                    priority = effectivePriority,
                    isImportant = isImportant,
                    isMyDay = isMyDay,
                    dueDate = effectiveDueDate,
                    dueTime = effectiveDueTime,
                    reminderAt = reminderAt
                )
            ) {
                is ValidationResult.Valid -> {
                    if (parsed.labelNames.isNotEmpty()) {
                        val existingLabels = runCatching { labelRepository.observeActiveLabels().first() }.getOrDefault(emptyList())
                        for (labelName in parsed.labelNames) {
                            val match = existingLabels.firstOrNull { it.name.equals(labelName, ignoreCase = true) }
                                ?: when (val created = labelRepository.createLabel(labelName, "#2564CF")) {
                                    is ValidationResult.Valid -> created.value
                                    is ValidationResult.Invalid -> null
                                }
                            if (match != null) {
                                labelRepository.setTaskLabelAttached(res.value.id, match.id, true)
                            }
                        }
                    }
                    _quickAddError.value = null
                    onAdded()
                }
                is ValidationResult.Invalid -> {
                    _quickAddError.value = res.errors.firstOrNull()
                }
            }
        }
    }

    fun toggleTaskCompletion(taskId: String) {
        val taskTitle = canvasState.value.openTasks.firstOrNull { it.id == taskId }?.title.orEmpty()
        scope.launch {
            val (completedNow, nextDue) = taskRepository.toggleTaskCompletionWithNextDue(
                taskId,
                authRepository.session.value?.user?.id
            )
            if (completedNow && settingsRepository.getSettings().completionSoundEnabled) {
                soundEffects.playCompletionChime()
            }
            if (nextDue != null && taskTitle.isNotEmpty()) {
                _recurrenceNextEvent.tryEmit(taskTitle to nextDue)
            }
        }
    }

    fun bulkComplete(taskIds: Set<String>) {
        if (taskIds.isEmpty()) return
        scope.launch {
            taskRepository.bulkCompleteTasks(taskIds, authRepository.session.value?.user?.id)
            if (settingsRepository.getSettings().completionSoundEnabled) {
                soundEffects.playCompletionChime()
            }
        }
    }

    fun bulkSetPriority(taskIds: Set<String>, priority: Int) {
        if (taskIds.isEmpty()) return
        scope.launch { taskRepository.bulkSetPriority(taskIds, priority) }
    }

    fun bulkMoveToProject(taskIds: Set<String>, projectId: String?) {
        if (taskIds.isEmpty()) return
        scope.launch { taskRepository.bulkMoveTasksToProject(taskIds, projectId) }
    }

    fun bulkDelete(taskIds: Set<String>) {
        if (taskIds.isEmpty()) return
        scope.launch { taskRepository.bulkDeleteTasks(taskIds) }
    }

    fun deleteTaskWithUndo(taskId: String) {
        val knownTitle = (canvasState.value.openTasks + canvasState.value.completedTasks)
            .firstOrNull { it.id == taskId }?.title.orEmpty()
        scope.launch {
            val resolvedTitle = knownTitle.ifBlank {
                taskRepository.getTaskByIdIncludeDeleted(taskId)?.title.orEmpty()
            }
            taskRepository.deleteTask(taskId)
            _taskDeletedUndoEvent.tryEmit(taskId to resolvedTitle)
        }
    }

    fun restoreTask(taskId: String) {
        scope.launch { taskRepository.restoreTask(taskId) }
    }

    fun toggleImportant(taskId: String) {
        scope.launch { taskRepository.toggleImportant(taskId) }
    }

    fun moveTask(taskId: String, direction: Int) {
        val ids = canvasState.value.openTasks.map { it.id }.toMutableList()
        val idx = ids.indexOf(taskId)
        val target = idx + direction
        if (idx >= 0 && target in ids.indices) {
            ids.removeAt(idx)
            ids.add(target, taskId)
            reorderTasks(ids)
        }
    }

    fun reorderTasks(orderedTaskIds: List<String>) {
        if (orderedTaskIds.isEmpty()) return
        val selId = currentSelection.value.selectionId
        val myVersion = ++taskReorderVersion
        _optimisticTaskOrder.value = selId to orderedTaskIds
        scope.launch {
            taskReorderMutex.withLock {
                taskRepository.reorderTasks(orderedTaskIds)
            }
            if (taskReorderVersion == myVersion) {
                _optimisticTaskOrder.value = null
            }
        }
    }

    fun createSection(projectId: String, name: String) {
        scope.launch { sectionRepository.createSection(projectId, name) }
    }

    fun renameSection(sectionId: String, name: String) {
        scope.launch { sectionRepository.renameSection(sectionId, name) }
    }

    fun deleteSection(sectionId: String) {
        scope.launch { sectionRepository.deleteSection(sectionId) }
    }

    fun moveTaskToSection(taskId: String, sectionId: String?) {
        scope.launch { taskRepository.moveTaskToSection(taskId, sectionId) }
    }

    fun clearQuickAddError() {
        _quickAddError.value = null
    }

    fun clear() {
        scope.cancel()
    }

    internal suspend fun clearAndJoin() = scope.cancelAndAwaitChildren()

    private fun sortTasks(list: List<TaskItem>, option: TaskSortOption): List<TaskItem> = when (option) {
        TaskSortOption.MANUAL -> list.sortedBy { it.position }
        TaskSortOption.DUE_DATE -> list.sortedWith(compareBy(nullsLast()) { it.dueDate })
        TaskSortOption.PRIORITY -> list.sortedWith(
            compareBy<TaskItem> { !(it.isImportant || it.priority <= 2) }.thenBy { it.priority }.thenBy { it.position }
        )
        TaskSortOption.ALPHABETICAL -> list.sortedBy { it.title.lowercase() }
        TaskSortOption.CREATED_DATE -> list.sortedByDescending { it.createdAt }
    }

    private fun groupPlannedTasks(list: List<TaskItem>): Map<PlannedGroupKey, List<TaskItem>> {
        val today = DateHelpers.today()
        val grouped = linkedMapOf<PlannedGroupKey, MutableList<TaskItem>>()
        for (task in list) {
            val key = when {
                DateHelpers.isOverdue(task.dueDate, false, today) -> PlannedGroupKey.OVERDUE
                DateHelpers.isToday(task.dueDate, today) -> PlannedGroupKey.TODAY
                DateHelpers.isTomorrow(task.dueDate, today) -> PlannedGroupKey.TOMORROW
                DateHelpers.isThisWeek(task.dueDate, today) -> PlannedGroupKey.THIS_WEEK
                else -> PlannedGroupKey.LATER
            }
            grouped.getOrPut(key) { mutableListOf() }.add(task)
        }
        return grouped
    }

    private data class Params(
        val selection: TaskListSelection,
        val userId: String?,
        val sortOption: TaskSortOption,
        val showCompleted: Boolean,
        val completedExpanded: Boolean
    )
}
