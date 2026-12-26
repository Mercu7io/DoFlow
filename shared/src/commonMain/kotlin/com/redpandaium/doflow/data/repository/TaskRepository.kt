package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.db.SavedViews
import com.redpandaium.doflow.db.Tasks
import com.redpandaium.doflow.data.remote.dto.ReminderDto
import com.redpandaium.doflow.data.sync.ReminderTimeResolver
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.LabelItem
import com.redpandaium.doflow.domain.model.SavedViewItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.SubtaskItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.domain.recurrence.RecurrenceEngine
import com.redpandaium.doflow.domain.validation.InputValidators
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.domain.view.SavedViewQueryEngine
import com.redpandaium.doflow.util.DateHelpers
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import com.redpandaium.doflow.util.currentTimeZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class SmartListCounts(
    val myDay: Int = 0,
    val important: Int = 0,
    val planned: Int = 0,
    val assignedToMe: Int = 0,
    val tasks: Int = 0
)

class TaskRepository(
    private val database: DoFlowDatabase,
    private val syncQueueRepository: SyncQueueRepository
) {
    private val taskQueries = database.tasksQueries
    private val subtaskQueries = database.subtasksQueries
    private val labelQueries = database.labelsQueries
    private val projectQueries = database.projectsQueries
    private val savedViewQueries = database.savedViewsQueries
    private val writeMutex = Mutex()

    private fun observeAllEnrichedTasks(): Flow<List<TaskItem>> {
        val tasksFlow = taskQueries.selectAllActive().asFlow().mapToList(Dispatchers.IO)
        val subtasksFlow = subtaskQueries.selectAllActive().asFlow().mapToList(Dispatchers.IO)
        val labelLinksFlow = labelQueries.selectAllTaskLabelLinks().asFlow().mapToList(Dispatchers.IO)
        val projectsFlow = projectQueries.selectAllActive().asFlow().mapToList(Dispatchers.IO)

        return combine(tasksFlow, subtasksFlow, labelLinksFlow, projectsFlow) { tasks, subtasks, links, projects ->
            val subtasksByTask = subtasks.groupBy { it.task_id }
            val labelsByTask = links.groupBy { it.task_id }
            val projectById = projects.associateBy { it.id }

            tasks.map { row ->
                val proj = row.project_id?.let { projectById[it] }
                val stepItems = subtasksByTask[row.id].orEmpty().map { s ->
                    SubtaskItem(
                        id = s.id,
                        taskId = s.task_id,
                        title = s.title,
                        isCompleted = s.is_completed,
                        completedAt = s.completed_at,
                        position = s.position,
                        createdAt = s.created_at,
                        updatedAt = s.updated_at,
                        deletedAt = s.deleted_at
                    )
                }
                val labelItems = labelsByTask[row.id].orEmpty().map { l ->
                    LabelItem(
                        id = l.label_id,
                        name = l.label_name,
                        colorHex = l.label_color
                    )
                }
                row.toDomain(
                    subtasks = stepItems,
                    labels = labelItems,
                    projectName = proj?.name,
                    projectColorHex = proj?.color_hex
                )
            }
        }
    }

    fun observeScheduledTasks(): Flow<List<TaskItem>> =
        observeAllEnrichedTasks().map { all ->
            all.filter { !it.dueDate.isNullOrBlank() || !it.startDate.isNullOrBlank() }
        }

    fun observeTasksForSelection(
        selection: TaskListSelection,
        currentUserId: String?
    ): Flow<List<TaskItem>> {
        val today = DateHelpers.todayIso()
        if (selection is TaskListSelection.SavedView) {
            return combine(
                observeAllEnrichedTasks(),
                savedViewQueries.selectSavedViewById(selection.viewId).asFlow().mapToOneOrNull(Dispatchers.IO)
            ) { all, viewRow ->
                val view = viewRow?.toSavedViewDomain() ?: return@combine emptyList()
                SavedViewQueryEngine.filterTasks(all, view, currentUserId, today)
            }
        }
        return observeAllEnrichedTasks().map { all ->
            when (selection) {
                is TaskListSelection.Smart -> when (selection.type) {
                    SmartListType.MY_DAY -> all.filter {
                        (it.isMyDay && (it.myDayDate == null || it.myDayDate == today)) || it.dueDate == today
                    }
                    SmartListType.IMPORTANT -> all.filter { it.isImportant || it.priority <= 2 }
                    SmartListType.PLANNED -> all.filter { !it.dueDate.isNullOrBlank() }
                    SmartListType.ASSIGNED_TO_ME -> all.filter {
                        currentUserId != null && it.assigneeId == currentUserId
                    }
                    SmartListType.TASKS -> all.filter { it.projectId == null }
                }
                is TaskListSelection.CustomProject -> all.filter { it.projectId == selection.projectId }
                is TaskListSelection.SavedView -> emptyList()
                is TaskListSelection.Search -> {
                    val q = selection.query.trim().lowercase()
                    if (q.isEmpty()) emptyList()
                    else all.filter {
                        it.title.lowercase().contains(q) ||
                            it.description.lowercase().contains(q) ||
                            it.labels.any { l -> l.name.lowercase().contains(q) } ||
                            it.subtasks.any { s -> s.title.lowercase().contains(q) }
                    }
                }
            }
        }
    }

    fun observeTaskById(taskId: String): Flow<TaskItem?> {
        return observeAllEnrichedTasks().map { list -> list.firstOrNull { it.id == taskId } }
    }

    fun observeAnyChangeSignal(): Flow<Int> {
        return combine(
            taskQueries.selectAllActive().asFlow().mapToList(Dispatchers.IO),
            projectQueries.selectAllActive().asFlow().mapToList(Dispatchers.IO)
        ) { tasks, projects -> tasks.size * 31 + projects.size }
    }

    fun observeSmartListCounts(currentUserId: String?): Flow<SmartListCounts> {
        val today = DateHelpers.todayIso()
        return taskQueries.selectAllActive().asFlow().mapToList(Dispatchers.IO).map { rows ->
            val open = rows.filter { it.completed_at == null }
            SmartListCounts(
                myDay = open.count {
                    (it.is_my_day && (it.my_day_date == null || it.my_day_date == today)) || it.due_date == today
                },
                important = open.count { it.is_important || it.priority <= 2 },
                planned = open.count { !it.due_date.isNullOrBlank() },
                assignedToMe = if (currentUserId != null) open.count { it.assignee_id == currentUserId } else 0,
                tasks = open.count { it.project_id == null }
            )
        }
    }

    internal suspend fun <T> runInWriteTransaction(block: () -> T): T = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            database.transactionWithResult { block() }
        }
    }

    internal fun getTaskByIdIncludeDeletedInTx(taskId: String): TaskItem? {
        return taskQueries.selectByIdIncludeDeleted(taskId).executeAsOneOrNull()?.toDomain()
    }

    suspend fun getTaskByIdIncludeDeleted(taskId: String): TaskItem? = withContext(Dispatchers.IO) {
        getTaskByIdIncludeDeletedInTx(taskId)
    }

    internal fun removeTaskRowInTx(taskId: String) {
        taskQueries.deleteTaskRow(taskId)
    }

    suspend fun removeTaskRow(taskId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            removeTaskRowInTx(taskId)
        }
    }

    suspend fun getTasksSnapshotForSelection(
        selection: TaskListSelection,
        currentUserId: String? = null
    ): List<TaskItem> = withContext(Dispatchers.IO) {
        val today = DateHelpers.todayIso()
        val rows = when (selection) {
            is TaskListSelection.Smart -> when (selection.type) {
                SmartListType.MY_DAY -> taskQueries.selectMyDayTasks(today).executeAsList()
                SmartListType.IMPORTANT -> taskQueries.selectImportantTasks().executeAsList()
                SmartListType.PLANNED -> taskQueries.selectAllActive().executeAsList()
                    .filter { !it.due_date.isNullOrBlank() }
                    .sortedWith(compareBy<Tasks> { it.completed_at != null }.thenBy { it.due_date }.thenBy { it.due_time }.thenBy { it.position })
                SmartListType.ASSIGNED_TO_ME ->
                    if (currentUserId != null) taskQueries.selectAssignedToMeTasks(currentUserId).executeAsList()
                    else emptyList<Tasks>()
                SmartListType.TASKS -> taskQueries.selectInboxTasks().executeAsList()
            }
            is TaskListSelection.CustomProject -> taskQueries.selectByProject(selection.projectId).executeAsList()
            is TaskListSelection.SavedView -> {
                val viewRow = savedViewQueries.selectSavedViewById(selection.viewId).executeAsOneOrNull()
                if (viewRow == null) emptyList() else {
                    val all = taskQueries.selectAllActive().executeAsList()
                    val subtasks = subtaskQueries.selectAllActive().executeAsList().groupBy { it.task_id }
                    val links = labelQueries.selectAllTaskLabelLinks().executeAsList().groupBy { it.task_id }
                    val projects = projectQueries.selectAllActive().executeAsList().associateBy { it.id }
                    val enriched = all.map { row ->
                        val proj = row.project_id?.let { projects[it] }
                        row.toDomain(
                            subtasks = subtasks[row.id].orEmpty().map {
                                SubtaskItem(it.id, it.task_id, it.title, it.is_completed, it.completed_at, it.position, it.created_at, it.updated_at, it.deleted_at)
                            },
                            labels = links[row.id].orEmpty().map {
                                LabelItem(it.label_id, it.label_name, it.label_color)
                            },
                            projectName = proj?.name,
                            projectColorHex = proj?.color_hex
                        )
                    }
                    return@withContext SavedViewQueryEngine.filterTasks(enriched, viewRow.toSavedViewDomain(), currentUserId, today)
                }
            }
            is TaskListSelection.Search -> taskQueries.searchTasks(selection.query).executeAsList()
        }
        val subtasks = subtaskQueries.selectAllActive().executeAsList().groupBy { it.task_id }
        val links = labelQueries.selectAllTaskLabelLinks().executeAsList().groupBy { it.task_id }
        rows.map { row ->
            row.toDomain(
                subtasks = subtasks[row.id].orEmpty().map {
                    SubtaskItem(it.id, it.task_id, it.title, it.is_completed, it.completed_at, it.position, it.created_at, it.updated_at, it.deleted_at)
                },
                labels = links[row.id].orEmpty().map {
                    LabelItem(it.label_id, it.label_name, it.label_color)
                }
            )
        }
    }

    suspend fun getScheduledTasksSnapshot(): List<TaskItem> = withContext(Dispatchers.IO) {
        val rows = taskQueries.selectAllActive().executeAsList()
            .filter { !it.due_date.isNullOrBlank() || !it.start_date.isNullOrBlank() }
        if (rows.isEmpty()) return@withContext emptyList()
        val subtasks = subtaskQueries.selectAllActive().executeAsList().groupBy { it.task_id }
        val links = labelQueries.selectAllTaskLabelLinks().executeAsList().groupBy { it.task_id }
        val projects = projectQueries.selectAllActive().executeAsList().associateBy { it.id }
        rows.map { row ->
            val proj = row.project_id?.let { projects[it] }
            row.toDomain(
                subtasks = subtasks[row.id].orEmpty().map {
                    SubtaskItem(it.id, it.task_id, it.title, it.is_completed, it.completed_at, it.position, it.created_at, it.updated_at, it.deleted_at)
                },
                labels = links[row.id].orEmpty().map {
                    LabelItem(it.label_id, it.label_name, it.label_color)
                },
                projectName = proj?.name,
                projectColorHex = proj?.color_hex
            )
        }
    }

    suspend fun createTask(
        title: String,
        description: String = "",
        projectId: String? = null,
        priority: Int = 4,
        isImportant: Boolean = false,
        isMyDay: Boolean = false,
        dueDate: String? = null,
        dueTime: String? = null,
        dueTz: String? = null,
        reminderAt: Long? = null,
        recurrence: String? = null,
        estimateMinutes: Int? = null
    ): ValidationResult<TaskItem> {
        val validated = InputValidators.validateTask(
            title = title,
            description = description,
            projectId = projectId,
            priority = priority,
            isImportant = isImportant,
            isMyDay = isMyDay,
            dueDate = dueDate,
            dueTime = dueTime,
            dueTz = dueTz,
            reminderAt = reminderAt,
            recurrence = recurrence,
            estimateMinutes = estimateMinutes
        )
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value

        val now = currentEpochMillis()
        val id = UuidGenerator.nextUuid()
        val reminderId = if (input.reminderAt != null) UuidGenerator.nextUuid() else null
        val today = DateHelpers.todayIso()
        val item = TaskItem(
            id = id,
            projectId = input.projectId,
            title = input.title,
            description = input.description,
            priority = input.priority,
            isImportant = input.isImportant,
            isMyDay = input.isMyDay,
            myDayDate = if (input.isMyDay) today else null,
            dueDate = input.dueDate,
            dueTime = input.dueTime,
            dueTz = input.dueTz,
            reminderAt = input.reminderAt,
            reminderId = reminderId,
            recurrence = input.recurrence,
            estimateMinutes = input.estimateMinutes,
            position = now.toDouble(),
            createdAt = now,
            updatedAt = now,
            syncDirty = true
        )

        writeMutex.withLock {
            withContext(Dispatchers.IO) {
                database.transaction {
                    upsertRow(item)
                    enqueueTaskCreateOps(item, now)
                }
            }
        }
        return ValidationResult.Valid(item)
    }

    suspend fun toggleTaskCompletion(taskId: String, currentUserId: String? = null): Boolean =
        toggleTaskCompletionWithNextDue(taskId, currentUserId).first

    suspend fun toggleTaskCompletionWithNextDue(
        taskId: String,
        currentUserId: String? = null
    ): Pair<Boolean, String?> = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val existing = taskQueries.selectById(taskId).executeAsOneOrNull() ?: return@withContext (false to null)
            val now = currentEpochMillis()
            val completing = existing.completed_at == null
            val completedAt = if (completing) now else null
            val completedBy = if (completing) currentUserId else null
            var createdNextDue: String? = null

            database.transaction {
                taskQueries.toggleTaskCompletion(
                    completed_at = completedAt,
                    completed_by = completedBy,
                    updated_at = now,
                    id = taskId
                )
                syncQueueRepository.enqueueInTransaction(
                    "task",
                    taskId,
                    "completed_at",
                    (completedAt?.let { JsonPrimitive(it) } ?: JsonNull).toString(),
                    "CRDT_OP",
                    now
                )
                if (completing) {
                    // Cascade completion to open subtasks locally & in SyncQueue (OpenTodo spec)
                    val openSubtasks = subtaskQueries.selectByTaskId(taskId).executeAsList()
                        .filter { !it.is_completed }
                    for (sub in openSubtasks) {
                        subtaskQueries.toggleSubtaskCompletion(true, now, now, sub.id)
                        syncQueueRepository.enqueueInTransaction(
                            "task", sub.id, "completed_at", JsonPrimitive(now).toString(), "CRDT_OP", now
                        )
                    }
                }
                if (completing && !existing.recurrence.isNullOrBlank()) {
                    val nextDue = RecurrenceEngine.nextOccurrence(
                        rule = existing.recurrence,
                        currentDueIso = existing.due_date,
                        completionDate = DateHelpers.today()
                    )
                    if (nextDue != null) {
                        createdNextDue = nextDue
                        val nextId = UuidGenerator.nextUuid()
                        val nextItem = TaskItem(
                            id = nextId,
                            projectId = existing.project_id,
                            sectionId = existing.section_id,
                            title = existing.title,
                            description = existing.description,
                            priority = existing.priority,
                            isImportant = existing.is_important,
                            isMyDay = false,
                            dueDate = nextDue,
                            dueTime = existing.due_time,
                            dueTz = existing.due_tz,
                            recurrence = existing.recurrence,
                            assigneeId = existing.assignee_id,
                            estimateMinutes = existing.estimate_minutes,
                            position = (now + 1).toDouble(),
                            createdAt = now + 1,
                            updatedAt = now + 1,
                            syncDirty = true
                        )
                        upsertRow(nextItem)
                        enqueueTaskCreateOps(nextItem, now + 1)
                    }
                }
            }
            completing to createdNextDue
        }
    }

    suspend fun toggleImportant(taskId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            database.transaction {
                val existing = taskQueries.selectById(taskId).executeAsOneOrNull() ?: return@transaction
                val nextImportant = !(existing.is_important || existing.priority <= 2)
                val nextPriority = if (nextImportant) 1 else 4
                taskQueries.toggleTaskImportant(nextImportant, nextPriority, now, taskId)
                syncQueueRepository.enqueueInTransaction("task", taskId, "priority", JsonPrimitive(nextPriority).toString(), "CRDT_OP", now)
            }
        }
    }

    suspend fun toggleMyDay(taskId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            val today = DateHelpers.todayIso()
            database.transaction {
                val existing = taskQueries.selectById(taskId).executeAsOneOrNull() ?: return@transaction
                val nextMyDay = !existing.is_my_day
                taskQueries.toggleTaskMyDay(nextMyDay, if (nextMyDay) today else null, now, taskId)
                if (nextMyDay && existing.due_date == null) {
                    val dueJson = buildJsonObject { put("date", today) }.toString()
                    syncQueueRepository.enqueueInTransaction("task", taskId, "due", dueJson, "CRDT_OP", now)
                }
            }
        }
    }

    suspend fun updateTaskTitleAndNotes(
        taskId: String,
        title: String,
        description: String
    ): ValidationResult<TaskItem> = mutateTaskAtomically(taskId) { cur ->
        validateAndMerge(
            cur = cur,
            title = title,
            description = description,
            projectId = cur.projectId,
            priority = cur.priority,
            isImportant = cur.isImportant,
            isMyDay = cur.isMyDay,
            dueDate = cur.dueDate,
            dueTime = cur.dueTime,
            dueTz = cur.dueTz,
            reminderAt = cur.reminderAt,
            recurrence = cur.recurrence,
            estimateMinutes = cur.estimateMinutes
        )
    }

    suspend fun updateTaskDue(
        taskId: String,
        dueDate: String?,
        dueTime: String?,
        dueTz: String?
    ): ValidationResult<TaskItem> = mutateTaskAtomically(taskId) { cur ->
        validateAndMerge(
            cur = cur,
            title = cur.title,
            description = cur.description,
            projectId = cur.projectId,
            priority = cur.priority,
            isImportant = cur.isImportant,
            isMyDay = cur.isMyDay,
            dueDate = dueDate,
            dueTime = dueTime,
            dueTz = dueTz,
            reminderAt = cur.reminderAt,
            recurrence = cur.recurrence,
            estimateMinutes = cur.estimateMinutes
        )
    }

    suspend fun updateTaskReminder(taskId: String, reminderAtMillis: Long?): ValidationResult<TaskItem> =
        mutateTaskAtomically(taskId) { cur ->
            validateAndMerge(
                cur = cur,
                title = cur.title,
                description = cur.description,
                projectId = cur.projectId,
                priority = cur.priority,
                isImportant = cur.isImportant,
                isMyDay = cur.isMyDay,
                dueDate = cur.dueDate,
                dueTime = cur.dueTime,
                dueTz = cur.dueTz,
                reminderAt = reminderAtMillis,
                recurrence = cur.recurrence,
                estimateMinutes = cur.estimateMinutes
            )
        }

    suspend fun updateTaskEstimateMinutes(taskId: String, estimateMinutes: Int?): ValidationResult<TaskItem> =
        mutateTaskAtomically(taskId) { cur ->
            validateAndMerge(
                cur = cur,
                title = cur.title,
                description = cur.description,
                projectId = cur.projectId,
                priority = cur.priority,
                isImportant = cur.isImportant,
                isMyDay = cur.isMyDay,
                dueDate = cur.dueDate,
                dueTime = cur.dueTime,
                dueTz = cur.dueTz,
                reminderAt = cur.reminderAt,
                recurrence = cur.recurrence,
                estimateMinutes = estimateMinutes
            )
        }

    suspend fun updateTaskRecurrence(taskId: String, recurrenceRule: String?): ValidationResult<TaskItem> =
        mutateTaskAtomically(taskId) { cur ->
            validateAndMerge(
                cur = cur,
                title = cur.title,
                description = cur.description,
                projectId = cur.projectId,
                priority = cur.priority,
                isImportant = cur.isImportant,
                isMyDay = cur.isMyDay,
                dueDate = cur.dueDate,
                dueTime = cur.dueTime,
                dueTz = cur.dueTz,
                reminderAt = cur.reminderAt,
                recurrence = recurrenceRule,
                estimateMinutes = cur.estimateMinutes
            )
        }

    suspend fun updateTaskPriority(taskId: String, priority: Int): ValidationResult<TaskItem> =
        mutateTaskAtomically(taskId) { cur ->
            validateAndMerge(
                cur = cur,
                title = cur.title,
                description = cur.description,
                projectId = cur.projectId,
                priority = priority,
                isImportant = priority <= 2,
                isMyDay = cur.isMyDay,
                dueDate = cur.dueDate,
                dueTime = cur.dueTime,
                dueTz = cur.dueTz,
                reminderAt = cur.reminderAt,
                recurrence = cur.recurrence,
                estimateMinutes = cur.estimateMinutes
            )
        }

    suspend fun moveTaskToProject(taskId: String, projectId: String?): ValidationResult<TaskItem> =
        mutateTaskAtomically(taskId) { cur ->
            validateAndMerge(
                cur = cur,
                title = cur.title,
                description = cur.description,
                projectId = projectId,
                priority = cur.priority,
                isImportant = cur.isImportant,
                isMyDay = cur.isMyDay,
                dueDate = cur.dueDate,
                dueTime = cur.dueTime,
                dueTz = cur.dueTz,
                reminderAt = cur.reminderAt,
                recurrence = cur.recurrence,
                estimateMinutes = cur.estimateMinutes
            ).let { res ->
                if (res is ValidationResult.Valid && cur.projectId != res.value.projectId) {
                    ValidationResult.Valid(res.value.copy(sectionId = null))
                } else {
                    res
                }
            }
        }

    suspend fun updateTaskDetails(
        taskId: String,
        title: String,
        description: String,
        projectId: String?,
        priority: Int,
        isImportant: Boolean,
        isMyDay: Boolean,
        dueDate: String?,
        dueTime: String?,
        dueTz: String?,
        reminderAt: Long?,
        recurrence: String?,
        estimateMinutes: Int?
    ): ValidationResult<TaskItem> = mutateTaskAtomically(taskId) { cur ->
        validateAndMerge(
            cur = cur,
            title = title,
            description = description,
            projectId = projectId,
            priority = priority,
            isImportant = isImportant,
            isMyDay = isMyDay,
            dueDate = dueDate,
            dueTime = dueTime,
            dueTz = dueTz,
            reminderAt = reminderAt,
            recurrence = recurrence,
            estimateMinutes = estimateMinutes
        )
    }

    private suspend fun mutateTaskAtomically(
        taskId: String,
        buildUpdated: (current: TaskItem) -> ValidationResult<TaskItem>
    ): ValidationResult<TaskItem> = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            database.transactionWithResult {
                val existingRow = taskQueries.selectById(taskId).executeAsOneOrNull()
                    ?: return@transactionWithResult ValidationResult.Invalid(emptyList())
                val cur = existingRow.toDomain()
                val res = buildUpdated(cur)
                if (res is ValidationResult.Valid) {
                    val updated = res.value.copy(updatedAt = now, syncDirty = true)
                    persistTaskUpdateDiffInTx(cur, updated, now)
                    ValidationResult.Valid(updated)
                } else {
                    res
                }
            }
        }
    }

    private fun validateAndMerge(
        cur: TaskItem,
        title: String,
        description: String,
        projectId: String?,
        priority: Int,
        isImportant: Boolean,
        isMyDay: Boolean,
        dueDate: String?,
        dueTime: String?,
        dueTz: String?,
        reminderAt: Long?,
        recurrence: String?,
        estimateMinutes: Int?
    ): ValidationResult<TaskItem> {
        val validated = InputValidators.validateTask(
            title = title,
            description = description,
            projectId = projectId,
            priority = priority,
            isImportant = isImportant,
            isMyDay = isMyDay,
            dueDate = dueDate,
            dueTime = dueTime,
            dueTz = dueTz,
            reminderAt = reminderAt,
            recurrence = recurrence,
            estimateMinutes = estimateMinutes
        )
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value
        val reminderId = when {
            input.reminderAt == null -> null
            cur.reminderId != null -> cur.reminderId
            else -> UuidGenerator.nextUuid()
        }
        return ValidationResult.Valid(
            cur.copy(
                title = input.title,
                description = input.description,
                projectId = input.projectId,
                priority = input.priority,
                isImportant = input.isImportant,
                isMyDay = input.isMyDay,
                myDayDate = if (input.isMyDay) (cur.myDayDate ?: DateHelpers.todayIso()) else null,
                dueDate = input.dueDate,
                dueTime = input.dueTime,
                dueTz = input.dueTz,
                reminderAt = input.reminderAt,
                reminderId = reminderId,
                recurrence = input.recurrence,
                estimateMinutes = input.estimateMinutes
            )
        )
    }

    private fun persistTaskUpdateDiffInTx(existing: TaskItem, updated: TaskItem, now: Long) {
        upsertRow(updated)
        if (existing.title != updated.title) {
            syncQueueRepository.enqueueInTransaction("task", updated.id, "title", JsonPrimitive(updated.title).toString(), "CRDT_OP", now)
        }
        if (existing.description != updated.description) {
            syncQueueRepository.enqueueInTransaction("task", updated.id, "description", JsonPrimitive(updated.description).toString(), "CRDT_OP", now)
        }
        if (existing.projectId != updated.projectId) {
            val pJson = updated.projectId?.let { JsonPrimitive(it) } ?: JsonNull
            syncQueueRepository.enqueueInTransaction("task", updated.id, "project_id", pJson.toString(), "CRDT_OP", now)
            subtaskQueries.selectByTaskId(updated.id).executeAsList().forEach { sub ->
                syncQueueRepository.enqueueInTransaction("task", sub.id, "project_id", pJson.toString(), "CRDT_OP", now)
            }
        }
        if (existing.sectionId != updated.sectionId) {
            val secJson = updated.sectionId?.let { JsonPrimitive(it) } ?: JsonNull
            syncQueueRepository.enqueueInTransaction("task", updated.id, "section_id", secJson.toString(), "CRDT_OP", now)
        }
        if (existing.priority != updated.priority) {
            syncQueueRepository.enqueueInTransaction("task", updated.id, "priority", JsonPrimitive(updated.priority).toString(), "CRDT_OP", now)
        }
        if (existing.dueDate != updated.dueDate || existing.dueTime != updated.dueTime || existing.dueTz != updated.dueTz) {
            val dueJson = encodeDueJson(updated.dueDate, updated.dueTime, updated.dueTz)
            syncQueueRepository.enqueueInTransaction("task", updated.id, "due", dueJson, "CRDT_OP", now)
        }
        if (existing.recurrence != updated.recurrence) {
            val recJson = updated.recurrence?.let { JsonPrimitive(it) } ?: JsonNull
            syncQueueRepository.enqueueInTransaction("task", updated.id, "recurrence", recJson.toString(), "CRDT_OP", now)
        }
        if (existing.estimateMinutes != updated.estimateMinutes) {
            val estJson = updated.estimateMinutes?.let { JsonPrimitive(it) } ?: JsonNull
            syncQueueRepository.enqueueInTransaction("task", updated.id, "estimate_minutes", estJson.toString(), "CRDT_OP", now)
        }
        if (existing.reminderAt != updated.reminderAt || existing.reminderId != updated.reminderId) {
            val oldReminderId = existing.reminderId
            if (oldReminderId != null && oldReminderId != updated.reminderId) {
                syncQueueRepository.enqueueInTransaction(
                    "reminder",
                    oldReminderId,
                    "deleted_at",
                    JsonPrimitive(now).toString(),
                    "CRDT_OP",
                    now
                )
            }
            if (updated.reminderAt != null && updated.reminderId != null) {
                enqueueReminderOps(updated.reminderId, updated.id, updated.reminderAt, now)
            }
        }
    }

    suspend fun linkCalendarEvent(
        taskId: String,
        eventUid: String?,
        subscriptionId: String?,
        eventSummary: String?
    ) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            database.transaction {
                taskQueries.linkCalendarEvent(eventUid, subscriptionId, eventSummary, now, taskId)
                val originJson = if (eventUid != null) {
                    Json.encodeToString(
                        buildJsonObject {
                            put("kind", "url")
                            put("url", "https://calendar.local/event/$eventUid")
                            put("title", eventSummary ?: "Calendar Event")
                        }
                    )
                } else {
                    JsonNull.toString()
                }
                syncQueueRepository.enqueueInTransaction("task", taskId, "origin", originJson, "CRDT_OP", now)
            }
        }
    }

    suspend fun reorderTasks(orderedTaskIds: List<String>) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            database.transaction {
                orderedTaskIds.forEachIndexed { idx, taskId ->
                    val pos = (idx + 1) * 1000.0
                    val existing = taskQueries.selectById(taskId).executeAsOneOrNull()
                    if (existing != null && existing.position != pos) {
                        taskQueries.updateTaskPosition(pos, now, taskId)
                        syncQueueRepository.enqueueInTransaction("task", taskId, "position", JsonPrimitive(pos).toString(), "CRDT_OP", now)
                    }
                }
            }
        }
    }

    suspend fun moveTaskToSection(taskId: String, sectionId: String?) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            val cleanSectionId = sectionId?.trim()?.takeIf { it.isNotEmpty() }
            database.transaction {
                taskQueries.updateTaskSection(cleanSectionId, now, taskId)
                val sectionJson = cleanSectionId?.let { JsonPrimitive(it) } ?: JsonNull
                syncQueueRepository.enqueueInTransaction("task", taskId, "section_id", sectionJson.toString(), "CRDT_OP", now)
            }
        }
    }

    suspend fun setTaskAssignee(taskId: String, assigneeId: String?) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            val cleanAssignee = assigneeId?.trim()?.takeIf { it.isNotEmpty() }
            database.transaction {
                taskQueries.updateTaskAssignee(cleanAssignee, now, taskId)
                val json = cleanAssignee?.let { JsonPrimitive(it) } ?: JsonNull
                syncQueueRepository.enqueueInTransaction("task", taskId, "assignee_id", json.toString(), "CRDT_OP", now)
            }
        }
    }

    suspend fun bulkCompleteTasks(taskIds: Collection<String>, currentUserId: String? = null) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            database.transaction {
                taskIds.forEach { id ->
                    val existing = taskQueries.selectById(id).executeAsOneOrNull() ?: return@forEach
                    if (existing.completed_at == null) {
                        taskQueries.toggleTaskCompletion(now, currentUserId, now, id)
                        syncQueueRepository.enqueueInTransaction("task", id, "completed_at", JsonPrimitive(now).toString(), "CRDT_OP", now)
                    }
                }
            }
        }
    }

    suspend fun bulkSetPriority(taskIds: Collection<String>, priority: Int) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val clamped = priority.coerceIn(1, 4)
            val important = clamped <= 2
            val now = currentEpochMillis()
            database.transaction {
                taskIds.forEach { id ->
                    taskQueries.toggleTaskImportant(important, clamped, now, id)
                    syncQueueRepository.enqueueInTransaction("task", id, "priority", JsonPrimitive(clamped).toString(), "CRDT_OP", now)
                }
            }
        }
    }

    suspend fun bulkDeleteTasks(taskIds: Collection<String>) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            database.transaction {
                taskIds.forEach { id ->
                    taskQueries.softDeleteTask(now, now, id)
                    syncQueueRepository.enqueueInTransaction("task", id, "deleted_at", JsonPrimitive(now).toString(), "CRDT_OP", now)
                }
            }
        }
    }

    suspend fun bulkMoveTasksToProject(taskIds: Collection<String>, projectId: String?) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            val cleanProjectId = projectId?.trim()?.takeIf { it.isNotEmpty() }
            database.transaction {
                val projectJson = cleanProjectId?.let { JsonPrimitive(it) } ?: JsonNull
                taskIds.forEach { id ->
                    taskQueries.updateTaskProject(cleanProjectId, now, id)
                    syncQueueRepository.enqueueInTransaction("task", id, "project_id", projectJson.toString(), "CRDT_OP", now)
                    syncQueueRepository.enqueueInTransaction("task", id, "section_id", JsonNull.toString(), "CRDT_OP", now)
                }
            }
        }
    }

    suspend fun snoozeTaskReminder(taskId: String, newReminderAtMillis: Long) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            database.transaction {
                val existing = taskQueries.selectById(taskId).executeAsOneOrNull() ?: return@transaction
                val reminderId = existing.reminder_id ?: UuidGenerator.nextUuid()
                taskQueries.updateTaskReminderAt(newReminderAtMillis, reminderId, now, taskId)
                enqueueReminderOps(reminderId, taskId, newReminderAtMillis, now)
            }
        }
    }

    suspend fun getTasksWithPendingReminders(): List<TaskItem> = withContext(Dispatchers.IO) {
        taskQueries.selectAllActive().executeAsList()
            .filter { it.completed_at == null && it.reminder_at != null }
            .sortedBy { it.reminder_at }
            .map { it.toDomain() }
    }

    suspend fun deleteTask(taskId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            database.transaction {
                taskQueries.softDeleteTask(now, now, taskId)
                syncQueueRepository.enqueueInTransaction("task", taskId, "deleted_at", JsonPrimitive(now).toString(), "CRDT_OP", now)
                subtaskQueries.selectByTaskId(taskId).executeAsList().forEach { sub ->
                    subtaskQueries.softDeleteSubtask(now, now, sub.id)
                    syncQueueRepository.enqueueInTransaction("task", sub.id, "deleted_at", JsonPrimitive(now).toString(), "CRDT_OP", now)
                }
            }
        }
    }

    /** Restores a recently soft-deleted task and any steps cascade-deleted in the same operation. */
    suspend fun restoreTask(taskId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = currentEpochMillis()
            database.transaction {
                val existing = taskQueries.selectByIdIncludeDeleted(taskId).executeAsOneOrNull() ?: return@transaction
                val deletedAt = existing.deleted_at ?: return@transaction
                taskQueries.restoreTask(now, taskId)
                syncQueueRepository.cancelOrUndoDeleteInTx("task", taskId, now)
                subtaskQueries.selectByTaskIdIncludeDeleted(taskId).executeAsList().forEach { sub ->
                    if (sub.deleted_at == deletedAt) {
                        subtaskQueries.restoreSubtask(now, sub.id)
                        syncQueueRepository.cancelOrUndoDeleteInTx("task", sub.id, now)
                    }
                }
            }
        }
    }

    internal fun applyRemoteTaskInTx(
        remote: TaskItem,
        policy: ConflictResolutionPolicy,
        authoritativeSnapshot: Boolean = false
    ) {
        val local = taskQueries.selectByIdIncludeDeleted(remote.id).executeAsOneOrNull()
        val hasLocalPending = (local?.sync_dirty == true) ||
            syncQueueRepository.hasQueuedForEntityInTx("task", remote.id)
        val shouldApply = when {
            local == null -> true
            policy == ConflictResolutionPolicy.SERVER_WINS -> true
            hasLocalPending -> false
            policy == ConflictResolutionPolicy.CLIENT_WINS -> false
            else -> true
        }
        if (shouldApply) {
            val merged = remote.copy(
                isMyDay = local?.is_my_day ?: remote.isMyDay,
                myDayDate = local?.my_day_date ?: remote.myDayDate,
                reminderAt = local?.reminder_at ?: remote.reminderAt,
                reminderId = local?.reminder_id ?: remote.reminderId,
                calendarEventUid = local?.calendar_event_uid ?: remote.calendarEventUid,
                calendarSubscriptionId = local?.calendar_subscription_id ?: remote.calendarSubscriptionId,
                calendarEventSummary = local?.calendar_event_summary ?: remote.calendarEventSummary,
                updatedAt = maxOf(remote.updatedAt, local?.updated_at ?: 0L),
                syncDirty = false
            )
            upsertRow(merged)
        }
    }

    suspend fun applyRemoteTask(
        remote: TaskItem,
        policy: ConflictResolutionPolicy,
        authoritativeSnapshot: Boolean = false
    ) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            database.transaction {
                applyRemoteTaskInTx(remote, policy, authoritativeSnapshot)
            }
        }
    }

    suspend fun markTaskSynced(taskId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            database.transaction {
                if (!syncQueueRepository.hasQueuedForEntityInTx("task", taskId)) {
                    taskQueries.markTaskSynced(taskId)
                }
            }
        }
    }

    internal fun applyRemoteRemindersInTx(remoteReminders: List<ReminderDto>) {
        val now = currentEpochMillis()
        val tasksById = taskQueries.selectAllActive().executeAsList().associateBy { it.id }

        val activeByTask = mutableMapOf<String, Pair<String, Long>>()
        for (dto in remoteReminders) {
            if (ReminderTimeResolver.isLocationKind(dto.kind)) continue
            val task = tasksById[dto.taskId] ?: continue
            val fireAt = ReminderTimeResolver.resolveFireAtMillis(
                dto = dto,
                dueDate = task.due_date,
                dueTime = task.due_time,
                deadline = task.deadline
            ) ?: continue
            val currentBest = activeByTask[dto.taskId]
            if (currentBest == null || fireAt < currentBest.second) {
                activeByTask[dto.taskId] = dto.id to fireAt
            }
        }

        // Apply earliest active time reminder per task (skipping tasks with pending local reminder edits)
        for ((taskId, pair) in activeByTask) {
            val (remId, fireAt) = pair
            val existing = tasksById[taskId] ?: continue
            val localRemId = existing.reminder_id
            val hasPendingLocal = (localRemId != null && syncQueueRepository.hasQueuedForEntityInTx("reminder", localRemId)) ||
                syncQueueRepository.hasQueuedForEntityInTx("reminder", remId)
            if (!hasPendingLocal && (existing.reminder_id != remId || existing.reminder_at != fireAt)) {
                taskQueries.updateTaskReminderFromRemote(fireAt, remId, maxOf(existing.updated_at, now), taskId)
            }
        }

        // Clear local reminders whose remote counterparts are gone/deleted/dismissed and have no pending op
        taskQueries.selectTasksWithAnyReminder().executeAsList().forEach { localTask ->
            if (localTask.id in activeByTask) return@forEach
            val localRemId = localTask.reminder_id
            val hasPendingLocal = localRemId != null && syncQueueRepository.hasQueuedForEntityInTx("reminder", localRemId)
            if (!hasPendingLocal) {
                taskQueries.updateTaskReminderFromRemote(null, null, maxOf(localTask.updated_at, now), localTask.id)
            }
        }
    }

    internal fun applyRemoteReminderOpInTx(
        reminderId: String,
        taskId: String?,
        kind: String,
        fireAt: Long?,
        offsetMinutes: Int?,
        dismissedAt: Long?,
        deletedAt: Long?,
        ts: Long
    ) {
        if (ReminderTimeResolver.isLocationKind(kind)) return
        if (syncQueueRepository.hasQueuedForEntityInTx("reminder", reminderId)) return

        val existingByRemId = taskQueries.selectByReminderId(reminderId).executeAsOneOrNull()
        if (deletedAt != null || dismissedAt != null) {
            if (existingByRemId != null) {
                taskQueries.updateTaskReminderFromRemote(null, null, maxOf(existingByRemId.updated_at, ts), existingByRemId.id)
            }
            return
        }

        val resolvedTask = (taskId?.let { taskQueries.selectByIdIncludeDeleted(it).executeAsOneOrNull() })
            ?: existingByRemId
            ?: return
        val localRemId = resolvedTask.reminder_id
        if (localRemId != null && localRemId != reminderId && syncQueueRepository.hasQueuedForEntityInTx("reminder", localRemId)) {
            return
        }
        val resolvedFireAt = ReminderTimeResolver.resolveFireAtMillis(
            kind = kind,
            fireAt = fireAt,
            offsetMinutes = offsetMinutes,
            dueDate = resolvedTask.due_date,
            dueTime = resolvedTask.due_time,
            deadline = resolvedTask.deadline,
            dismissedAt = dismissedAt,
            deletedAt = deletedAt
        ) ?: return
        taskQueries.updateTaskReminderFromRemote(resolvedFireAt, reminderId, maxOf(resolvedTask.updated_at, ts), resolvedTask.id)
    }

    internal fun purgeReminderInTx(reminderId: String) {
        val existing = taskQueries.selectByReminderId(reminderId).executeAsOneOrNull()
        if (existing != null && !syncQueueRepository.hasQueuedForEntityInTx("reminder", reminderId)) {
            taskQueries.updateTaskReminderFromRemote(null, null, currentEpochMillis(), existing.id)
        }
        syncQueueRepository.deleteQueuedForEntityInTx("reminder", reminderId)
    }

    internal fun getTaskByReminderIdInTx(reminderId: String) =
        taskQueries.selectByReminderId(reminderId).executeAsOneOrNull()

    internal fun purgeTaskInTx(taskId: String) {
        subtaskQueries.deleteSubtasksByTaskId(taskId)
        labelQueries.clearLabelsForTask(taskId)
        database.customFieldsQueries.deleteFieldValuesByTaskId(taskId)
        taskQueries.deleteTaskRow(taskId)
        syncQueueRepository.deleteQueuedForEntityInTx("task", taskId)
    }

    internal fun reconcileAbsentTasksInTx(remoteTaskIds: Set<String>) {
        taskQueries.selectAllIds().executeAsList().forEach { localId ->
            if (localId !in remoteTaskIds && !syncQueueRepository.hasQueuedForEntityInTx("task", localId)) {
                purgeTaskInTx(localId)
            }
        }
    }

    private fun upsertRow(item: TaskItem) {
        taskQueries.upsertTask(
            id = item.id,
            project_id = item.projectId,
            section_id = item.sectionId,
            title = item.title,
            description = item.description,
            priority = item.priority,
            is_important = item.isImportant,
            is_my_day = item.isMyDay,
            due_date = item.dueDate,
            due_time = item.dueTime,
            due_tz = item.dueTz,
            start_date = item.startDate,
            deadline = item.deadline,
            reminder_at = item.reminderAt,
            reminder_id = item.reminderId,
            recurrence = item.recurrence,
            assignee_id = item.assigneeId,
            estimate_minutes = item.estimateMinutes,
            position = item.position,
            completed_at = item.completedAt,
            completed_by = item.completedBy,
            created_at = item.createdAt,
            updated_at = item.updatedAt,
            deleted_at = item.deletedAt,
            sync_dirty = item.syncDirty,
            my_day_date = item.myDayDate,
            calendar_event_uid = item.calendarEventUid,
            calendar_subscription_id = item.calendarSubscriptionId,
            calendar_event_summary = item.calendarEventSummary
        )
    }

    private fun enqueueTaskCreateOps(item: TaskItem, ts: Long) {
        syncQueueRepository.enqueueInTransaction("task", item.id, "title", JsonPrimitive(item.title).toString(), "CRDT_OP", ts)
        if (item.description.isNotEmpty()) {
            syncQueueRepository.enqueueInTransaction("task", item.id, "description", JsonPrimitive(item.description).toString(), "CRDT_OP", ts)
        }
        val projectJson = item.projectId?.let { JsonPrimitive(it) } ?: JsonNull
        syncQueueRepository.enqueueInTransaction("task", item.id, "project_id", projectJson.toString(), "CRDT_OP", ts)
        syncQueueRepository.enqueueInTransaction("task", item.id, "priority", JsonPrimitive(item.priority).toString(), "CRDT_OP", ts)
        syncQueueRepository.enqueueInTransaction("task", item.id, "position", JsonPrimitive(item.position).toString(), "CRDT_OP", ts)
        syncQueueRepository.enqueueInTransaction("task", item.id, "created_at", JsonPrimitive(item.createdAt).toString(), "CRDT_OP", ts)
        if (item.dueDate != null) {
            syncQueueRepository.enqueueInTransaction("task", item.id, "due", encodeDueJson(item.dueDate, item.dueTime, item.dueTz), "CRDT_OP", ts)
        }
        if (item.recurrence != null) {
            syncQueueRepository.enqueueInTransaction("task", item.id, "recurrence", JsonPrimitive(item.recurrence).toString(), "CRDT_OP", ts)
        }
        if (item.estimateMinutes != null) {
            syncQueueRepository.enqueueInTransaction("task", item.id, "estimate_minutes", JsonPrimitive(item.estimateMinutes).toString(), "CRDT_OP", ts)
        }
        if (item.reminderAt != null && item.reminderId != null) {
            enqueueReminderOps(item.reminderId, item.id, item.reminderAt, ts)
        }
    }

    private fun enqueueReminderOps(reminderId: String, taskId: String, fireAtMillis: Long, ts: Long) {
        syncQueueRepository.enqueueInTransaction("reminder", reminderId, "task_id", JsonPrimitive(taskId).toString(), "CRDT_OP", ts)
        syncQueueRepository.enqueueInTransaction("reminder", reminderId, "kind", JsonPrimitive("absolute").toString(), "CRDT_OP", ts)
        syncQueueRepository.enqueueInTransaction("reminder", reminderId, "fire_at", JsonPrimitive(fireAtMillis).toString(), "CRDT_OP", ts)
        syncQueueRepository.enqueueInTransaction("reminder", reminderId, "created_at", JsonPrimitive(ts).toString(), "CRDT_OP", ts)
    }

    private fun encodeDueJson(date: String?, time: String?, tz: String?): String {
        if (date == null) return JsonNull.toString()
        val obj = buildJsonObject {
            put("date", date)
            if (time != null) {
                put("time", time)
                put("tz", tz ?: currentTimeZoneId())
            }
        }
        return Json.encodeToString(obj)
    }

    private fun Tasks.toDomain(
        subtasks: List<SubtaskItem> = emptyList(),
        labels: List<LabelItem> = emptyList(),
        projectName: String? = null,
        projectColorHex: String? = null
    ): TaskItem {
        return TaskItem(
            id = id,
            projectId = project_id,
            sectionId = section_id,
            title = title,
            description = description,
            priority = priority,
            isImportant = is_important,
            isMyDay = is_my_day,
            myDayDate = my_day_date,
            dueDate = due_date,
            dueTime = due_time,
            dueTz = due_tz,
            startDate = start_date,
            deadline = deadline,
            reminderAt = reminder_at,
            reminderId = reminder_id,
            recurrence = recurrence,
            assigneeId = assignee_id,
            estimateMinutes = estimate_minutes,
            calendarEventUid = calendar_event_uid,
            calendarSubscriptionId = calendar_subscription_id,
            calendarEventSummary = calendar_event_summary,
            position = position,
            completedAt = completed_at,
            completedBy = completed_by,
            createdAt = created_at,
            updatedAt = updated_at,
            deletedAt = deleted_at,
            syncDirty = sync_dirty,
            subtasks = subtasks,
            labels = labels,
            projectName = projectName,
            projectColorHex = projectColorHex
        )
    }

    private fun SavedViews.toSavedViewDomain(): SavedViewItem = SavedViewItem(
        id = id,
        name = name,
        query = query,
        kind = kind,
        iconName = icon_name,
        colorHex = color_hex,
        layout = layout,
        groupBy = group_by,
        sortBy = sort_by,
        sortDir = sort_dir,
        showCompleted = show_completed,
        pinned = pinned,
        position = position,
        workspaceId = workspace_id,
        createdAt = created_at,
        updatedAt = updated_at,
        deletedAt = deleted_at
    )
}
