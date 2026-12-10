package com.redpandaium.doflow.ui.viewmodel

import com.redpandaium.doflow.data.repository.AttachmentRepository
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CommentRepository
import com.redpandaium.doflow.data.repository.CustomFieldRepository
import com.redpandaium.doflow.data.repository.LabelRepository
import com.redpandaium.doflow.data.repository.ProjectMemberRepository
import com.redpandaium.doflow.data.repository.SectionRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.SubtaskRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.CustomFieldDefinitionItem
import com.redpandaium.doflow.domain.model.CustomFieldType
import com.redpandaium.doflow.domain.model.LabelItem
import com.redpandaium.doflow.domain.model.ProjectMemberItem
import com.redpandaium.doflow.domain.model.SectionItem
import com.redpandaium.doflow.domain.model.TaskAttachmentItem
import com.redpandaium.doflow.domain.model.TaskCommentItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.platform.SoundEffects
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class TaskDetailViewModel(
    private val taskRepository: TaskRepository,
    private val subtaskRepository: SubtaskRepository,
    private val labelRepository: LabelRepository,
    private val syncEngine: DeltaSyncEngine,
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val soundEffects: SoundEffects,
    private val commentRepository: CommentRepository,
    private val attachmentRepository: AttachmentRepository,
    private val sectionRepository: SectionRepository,
    private val customFieldRepository: CustomFieldRepository,
    private val projectMemberRepository: ProjectMemberRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val selectedTaskId = MutableStateFlow<String?>(null)

    val task: StateFlow<TaskItem?> = selectedTaskId
        .flatMapLatest { id -> if (id == null) flowOf(null) else taskRepository.observeTaskById(id) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val allLabels: StateFlow<List<LabelItem>> = labelRepository.observeActiveLabels()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val comments: StateFlow<List<TaskCommentItem>> = selectedTaskId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else commentRepository.observeCommentsForTask(id) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val attachments: StateFlow<List<TaskAttachmentItem>> = selectedTaskId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else attachmentRepository.observeAttachmentsForTask(id) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val projectSections: StateFlow<List<SectionItem>> = task
        .flatMapLatest { t ->
            val pid = t?.projectId
            if (pid == null) flowOf(emptyList()) else sectionRepository.observeSectionsByProject(pid)
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val customFields: StateFlow<List<CustomFieldDefinitionItem>> = task
        .flatMapLatest { t -> customFieldRepository.observeFieldsForProject(t?.projectId) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val taskFieldValues: StateFlow<Map<String, String>> = selectedTaskId
        .flatMapLatest { id -> if (id == null) flowOf(emptyMap()) else customFieldRepository.observeValuesForTask(id) }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val projectMembers: StateFlow<List<ProjectMemberItem>> = task
        .flatMapLatest { t ->
            val pid = t?.projectId
            if (pid == null) flowOf(emptyList()) else projectMemberRepository.observeMembersForProject(pid)
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _calendarEvents = MutableStateFlow<List<CalendarEventItem>>(emptyList())
    val calendarEvents: StateFlow<List<CalendarEventItem>> = _calendarEvents.asStateFlow()

    private val _detailError = MutableStateFlow<ValidationError?>(null)
    val detailError: StateFlow<ValidationError?> = _detailError.asStateFlow()

    private var bindRefreshJob: Job? = null

    init {
        scope.launch {
            task.map { it?.projectId }
                .distinctUntilChanged()
                .collectLatest { pid ->
                    if (!pid.isNullOrBlank()) {
                        projectMemberRepository.refreshMembers(pid)
                    }
                }
        }
    }

    fun bindTaskId(taskId: String?) {
        selectedTaskId.value = taskId
        _detailError.value = null
        bindRefreshJob?.cancel()
        if (taskId != null) {
            bindRefreshJob = scope.launch {
                launch { commentRepository.refreshComments(taskId) }
                launch { attachmentRepository.refreshAttachments(taskId) }
            }
        }
    }

    fun updateTitleAndNotes(newTitle: String, newNotes: String) {
        val t = task.value ?: return
        scope.launch {
            when (
                val res = taskRepository.updateTaskDetails(
                    taskId = t.id,
                    title = newTitle,
                    description = newNotes,
                    projectId = t.projectId,
                    priority = t.priority,
                    isImportant = t.isImportant,
                    isMyDay = t.isMyDay,
                    dueDate = t.dueDate,
                    dueTime = t.dueTime,
                    dueTz = t.dueTz,
                    reminderAt = t.reminderAt,
                    recurrence = t.recurrence,
                    estimateMinutes = t.estimateMinutes
                )
            ) {
                is ValidationResult.Valid -> _detailError.value = null
                is ValidationResult.Invalid -> _detailError.value = res.errors.firstOrNull()
            }
        }
    }

    fun setDueDate(dueDate: String?, dueTime: String? = null) {
        val t = task.value ?: return
        scope.launch {
            val res = taskRepository.updateTaskDetails(
                taskId = t.id,
                title = t.title,
                description = t.description,
                projectId = t.projectId,
                priority = t.priority,
                isImportant = t.isImportant,
                isMyDay = t.isMyDay,
                dueDate = dueDate,
                dueTime = dueTime,
                dueTz = t.dueTz,
                reminderAt = t.reminderAt,
                recurrence = t.recurrence,
                estimateMinutes = t.estimateMinutes
            )
            if (res is ValidationResult.Invalid) {
                _detailError.value = res.errors.firstOrNull()
            } else {
                _detailError.value = null
            }
        }
    }

    fun setReminder(reminderAtMillis: Long?) {
        val t = task.value ?: return
        scope.launch {
            taskRepository.updateTaskDetails(
                taskId = t.id,
                title = t.title,
                description = t.description,
                projectId = t.projectId,
                priority = t.priority,
                isImportant = t.isImportant,
                isMyDay = t.isMyDay,
                dueDate = t.dueDate,
                dueTime = t.dueTime,
                dueTz = t.dueTz,
                reminderAt = reminderAtMillis,
                recurrence = t.recurrence,
                estimateMinutes = t.estimateMinutes
            )
        }
    }

    fun setRecurrence(rule: String?) {
        val t = task.value ?: return
        scope.launch {
            val res = taskRepository.updateTaskDetails(
                taskId = t.id,
                title = t.title,
                description = t.description,
                projectId = t.projectId,
                priority = t.priority,
                isImportant = t.isImportant,
                isMyDay = t.isMyDay,
                dueDate = t.dueDate,
                dueTime = t.dueTime,
                dueTz = t.dueTz,
                reminderAt = t.reminderAt,
                recurrence = rule,
                estimateMinutes = t.estimateMinutes
            )
            if (res is ValidationResult.Invalid) {
                _detailError.value = res.errors.firstOrNull()
            } else {
                _detailError.value = null
            }
        }
    }

    fun setPriority(priority: Int) {
        val t = task.value ?: return
        scope.launch {
            taskRepository.updateTaskDetails(
                taskId = t.id,
                title = t.title,
                description = t.description,
                projectId = t.projectId,
                priority = priority,
                isImportant = priority <= 2,
                isMyDay = t.isMyDay,
                dueDate = t.dueDate,
                dueTime = t.dueTime,
                dueTz = t.dueTz,
                reminderAt = t.reminderAt,
                recurrence = t.recurrence,
                estimateMinutes = t.estimateMinutes
            )
        }
    }

    fun moveToProject(projectId: String?) {
        val t = task.value ?: return
        scope.launch {
            taskRepository.updateTaskDetails(
                taskId = t.id,
                title = t.title,
                description = t.description,
                projectId = projectId,
                priority = t.priority,
                isImportant = t.isImportant,
                isMyDay = t.isMyDay,
                dueDate = t.dueDate,
                dueTime = t.dueTime,
                dueTz = t.dueTz,
                reminderAt = t.reminderAt,
                recurrence = t.recurrence,
                estimateMinutes = t.estimateMinutes
            )
        }
    }

    fun toggleMyDay() {
        val t = task.value ?: return
        scope.launch { taskRepository.toggleMyDay(t.id) }
    }

    fun addStep(title: String, onAdded: () -> Unit = {}) {
        val t = task.value ?: return
        scope.launch {
            when (val res = subtaskRepository.addSubtask(t.id, title)) {
                is ValidationResult.Valid -> {
                    _detailError.value = null
                    onAdded()
                }
                is ValidationResult.Invalid -> {
                    _detailError.value = res.errors.firstOrNull()
                }
            }
        }
    }

    fun toggleStep(subtaskId: String) {
        scope.launch {
            val completedNow = subtaskRepository.toggleSubtask(subtaskId, authRepository.session.value?.user?.id)
            if (completedNow && settingsRepository.getSettings().completionSoundEnabled) {
                soundEffects.playCompletionChime()
            }
        }
    }

    fun updateStepTitle(subtaskId: String, newTitle: String, onSaved: () -> Unit = {}) {
        scope.launch {
            when (val res = subtaskRepository.updateSubtaskTitle(subtaskId, newTitle)) {
                is ValidationResult.Valid -> {
                    _detailError.value = null
                    onSaved()
                }
                is ValidationResult.Invalid -> {
                    _detailError.value = res.errors.firstOrNull()
                }
            }
        }
    }

    fun moveStep(subtaskId: String, direction: Int) {
        val t = task.value ?: return
        val ids = t.subtasks.map { it.id }.toMutableList()
        val idx = ids.indexOf(subtaskId)
        val target = idx + direction
        if (idx >= 0 && target in ids.indices) {
            ids.removeAt(idx)
            ids.add(target, subtaskId)
            scope.launch { subtaskRepository.reorderSubtasks(ids) }
        }
    }

    fun deleteStep(subtaskId: String) {
        scope.launch { subtaskRepository.deleteSubtask(subtaskId) }
    }

    fun promoteStepToTask(subtaskId: String) {
        scope.launch { subtaskRepository.promoteSubtaskToTask(subtaskId) }
    }

    fun reorderSteps(orderedStepIds: List<String>) {
        if (orderedStepIds.isNotEmpty()) {
            scope.launch { subtaskRepository.reorderSubtasks(orderedStepIds) }
        }
    }

    fun setSection(sectionId: String?) {
        val t = task.value ?: return
        scope.launch { taskRepository.moveTaskToSection(t.id, sectionId) }
    }

    fun addComment(body: String) {
        val t = task.value ?: return
        scope.launch {
            when (val res = commentRepository.addComment(t.id, body)) {
                is ValidationResult.Valid -> _detailError.value = null
                is ValidationResult.Invalid -> _detailError.value = res.errors.firstOrNull()
            }
        }
    }

    fun deleteComment(commentId: String) {
        scope.launch { commentRepository.deleteComment(commentId) }
    }

    fun addLinkAttachment(name: String, url: String) {
        val t = task.value ?: return
        scope.launch {
            when (val res = attachmentRepository.addLinkAttachment(t.id, name, url)) {
                is ValidationResult.Valid -> _detailError.value = null
                is ValidationResult.Invalid -> _detailError.value = res.errors.firstOrNull()
            }
        }
    }

    fun deleteAttachment(attachmentId: String) {
        scope.launch { attachmentRepository.deleteAttachment(attachmentId) }
    }

    fun uploadFileAttachment(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        onCompleted: (Boolean) -> Unit = {}
    ) {
        val t = task.value ?: return
        scope.launch {
            val created = attachmentRepository.uploadFileAttachment(t.id, fileName, mimeType, bytes)
            onCompleted(created != null)
        }
    }

    fun downloadAttachment(
        attachment: TaskAttachmentItem,
        onDownloaded: (ByteArray?) -> Unit
    ) {
        scope.launch {
            val bytes = attachmentRepository.downloadAttachmentBytes(attachment.id)
            onDownloaded(bytes)
        }
    }

    fun setAssignee(assigneeId: String?) {
        val t = task.value ?: return
        scope.launch { taskRepository.setTaskAssignee(t.id, assigneeId) }
    }

    fun setCustomFieldValue(field: CustomFieldDefinitionItem, value: String) {
        val t = task.value ?: return
        scope.launch { customFieldRepository.setTaskFieldValue(t.id, field, value) }
    }

    fun createCustomField(
        name: String,
        type: CustomFieldType,
        optionsText: String = "",
        onCreated: () -> Unit = {}
    ) {
        val pid = task.value?.projectId.orEmpty()
        scope.launch {
            val created = customFieldRepository.createField(pid, name, type, optionsText)
            if (created != null) onCreated()
        }
    }

    fun toggleLabel(labelId: String, currentlyAttached: Boolean) {
        val t = task.value ?: return
        scope.launch { labelRepository.setTaskLabelAttached(t.id, labelId, !currentlyAttached) }
    }

    fun createAndAttachLabel(name: String, colorHex: String) {
        val t = task.value ?: return
        scope.launch {
            val res = labelRepository.createLabel(name, colorHex)
            if (res is ValidationResult.Valid) {
                labelRepository.setTaskLabelAttached(t.id, res.value.id, true)
                _detailError.value = null
            } else if (res is ValidationResult.Invalid) {
                _detailError.value = res.errors.firstOrNull()
            }
        }
    }

    fun loadCalendarEvents() {
        scope.launch {
            _calendarEvents.value = syncEngine.fetchCalendarEvents()
        }
    }

    fun linkCalendarEvent(event: CalendarEventItem?) {
        val t = task.value ?: return
        scope.launch {
            taskRepository.linkCalendarEvent(
                taskId = t.id,
                eventUid = event?.uid,
                subscriptionId = event?.subscriptionId,
                eventSummary = event?.summary
            )
        }
    }

    fun deleteCurrentTask(onDeleted: () -> Unit = {}) {
        val t = task.value ?: return
        scope.launch {
            taskRepository.deleteTask(t.id)
            onDeleted()
        }
    }

    fun clear() {
        scope.cancel()
    }
}
