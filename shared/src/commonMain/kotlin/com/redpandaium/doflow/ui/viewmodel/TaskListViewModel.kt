package com.redpandaium.doflow.ui.viewmodel

import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.SectionRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.domain.model.SectionItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.model.TaskSortOption
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.platform.SoundEffects
import com.redpandaium.doflow.util.DateHelpers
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class PlannedGroupKey {
    OVERDUE, TODAY, TOMORROW, THIS_WEEK, LATER
}

data class TaskCanvasState(
    val openTasks: List<TaskItem> = emptyList(),
    val completedTasks: List<TaskItem> = emptyList(),
    val sections: List<SectionItem> = emptyList(),
    val plannedGroups: Map<PlannedGroupKey, List<TaskItem>> = emptyMap(),
    val sortOption: TaskSortOption = TaskSortOption.MANUAL,
    val showCompleted: Boolean = true,
    val completedSectionExpanded: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class TaskListViewModel(
    private val taskRepository: TaskRepository,
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val soundEffects: SoundEffects,
    private val sectionRepository: SectionRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val currentSelection = MutableStateFlow<TaskListSelection>(TaskListSelection.Smart(SmartListType.MY_DAY))
    private val _sortOption = MutableStateFlow(TaskSortOption.MANUAL)
    private val _showCompleted = MutableStateFlow(true)
    private val _completedSectionExpanded = MutableStateFlow(true)
    private val _quickAddError = MutableStateFlow<ValidationError?>(null)
    val quickAddError: StateFlow<ValidationError?> = _quickAddError.asStateFlow()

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
            sectionsFlow
        ) { tasks, sections ->
            val sortedOpen = sortTasks(tasks.filter { !it.isCompleted }, p.sortOption)
            val completed = tasks.filter { it.isCompleted }.sortedByDescending { it.completedAt ?: 0L }
            val plannedGroups = if (p.selection == TaskListSelection.Smart(SmartListType.PLANNED)) {
                groupPlannedTasks(sortedOpen)
            } else {
                emptyMap()
            }
            TaskCanvasState(
                openTasks = sortedOpen,
                completedTasks = completed,
                sections = sections,
                plannedGroups = plannedGroups,
                sortOption = p.sortOption,
                showCompleted = p.showCompleted,
                completedSectionExpanded = p.completedExpanded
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

    fun quickAddTask(
        title: String,
        selection: TaskListSelection,
        overrideProjectId: String? = null,
        dueDate: String? = null,
        reminderAt: Long? = null,
        priority: Int = 4,
        onAdded: () -> Unit = {}
    ) {
        val targetProjectId = overrideProjectId ?: when (selection) {
            is TaskListSelection.CustomProject -> selection.projectId
            else -> null
        }
        val isMyDay = selection == TaskListSelection.Smart(SmartListType.MY_DAY)
        val isImportant = selection == TaskListSelection.Smart(SmartListType.IMPORTANT) || priority <= 2
        val effectiveDueDate = dueDate ?: when (selection) {
            is TaskListSelection.Smart -> when (selection.type) {
                SmartListType.MY_DAY, SmartListType.PLANNED -> DateHelpers.todayIso()
                else -> null
            }
            else -> null
        }
        val effectivePriority = if (isImportant && priority > 2) 2 else priority

        scope.launch {
            when (
                val res = taskRepository.createTask(
                    title = title,
                    projectId = targetProjectId,
                    priority = effectivePriority,
                    isImportant = isImportant,
                    isMyDay = isMyDay,
                    dueDate = effectiveDueDate,
                    reminderAt = reminderAt
                )
            ) {
                is ValidationResult.Valid -> {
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
        scope.launch {
            val completedNow = taskRepository.toggleTaskCompletion(taskId, authRepository.session.value?.user?.id)
            if (completedNow && settingsRepository.getSettings().completionSoundEnabled) {
                soundEffects.playCompletionChime()
            }
        }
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
            scope.launch { taskRepository.reorderTasks(ids) }
        }
    }

    fun reorderTasks(orderedTaskIds: List<String>) {
        if (orderedTaskIds.isNotEmpty()) {
            scope.launch { taskRepository.reorderTasks(orderedTaskIds) }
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
