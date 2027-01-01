package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.data.security.VaultCrypto
import com.redpandaium.doflow.data.security.VaultKeyManager
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.SubtaskItem
import com.redpandaium.doflow.domain.validation.InputValidators
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

class SubtaskRepository(
    private val database: DoFlowDatabase,
    private val syncQueueRepository: SyncQueueRepository,
    private val vaultKeyManager: VaultKeyManager? = null
) {
    private val queries = database.subtasksQueries
    private val taskQueries = database.tasksQueries
    private val projectQueries = database.projectsQueries

    private fun vaultProjectIdForTask(taskId: String): String? {
        val pid = taskQueries.selectById(taskId).executeAsOneOrNull()?.project_id ?: return null
        val desc = projectQueries.selectById(pid).executeAsOneOrNull()?.description
        return if (VaultCrypto.isVaultMetadata(desc)) pid else null
    }

    fun observeSubtasksForTask(taskId: String): Flow<List<SubtaskItem>> {
        return queries.selectByTaskId(taskId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows ->
                rows.map { row ->
                    SubtaskItem(
                        id = row.id,
                        taskId = row.task_id,
                        title = row.title,
                        isCompleted = row.is_completed,
                        completedAt = row.completed_at,
                        position = row.position,
                        createdAt = row.created_at,
                        updatedAt = row.updated_at,
                        deletedAt = row.deleted_at
                    )
                }
            }
    }

    internal fun getSubtaskByIdIncludeDeletedInTx(subtaskId: String): SubtaskItem? {
        return queries.selectByIdIncludeDeleted(subtaskId).executeAsOneOrNull()?.let { row ->
            SubtaskItem(
                id = row.id,
                taskId = row.task_id,
                title = row.title,
                isCompleted = row.is_completed,
                completedAt = row.completed_at,
                position = row.position,
                createdAt = row.created_at,
                updatedAt = row.updated_at,
                deletedAt = row.deleted_at
            )
        }
    }

    suspend fun getSubtaskByIdIncludeDeleted(subtaskId: String): SubtaskItem? = withContext(Dispatchers.IO) {
        getSubtaskByIdIncludeDeletedInTx(subtaskId)
    }

    suspend fun addSubtask(taskId: String, title: String): ValidationResult<SubtaskItem> {
        val validated = InputValidators.validateSubtask(taskId, title)
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value
        val now = currentEpochMillis()
        val id = UuidGenerator.nextUuid()
        var step = SubtaskItem(
            id = id,
            taskId = input.taskId,
            title = input.title,
            isCompleted = false,
            completedAt = null,
            position = now.toDouble(),
            createdAt = now,
            updatedAt = now
        )
        withContext(Dispatchers.IO) {
            val parentTask = taskQueries.selectById(input.taskId).executeAsOneOrNull()
            val vaultProjectId = vaultProjectIdForTask(input.taskId)
            val storedTitle = if (vaultProjectId != null) {
                vaultKeyManager?.encryptIfVault(vaultProjectId, "task", id, "title", step.title) ?: step.title
            } else step.title
            val existingMaxPos = queries.selectByTaskId(input.taskId).executeAsList().maxOfOrNull { it.position } ?: 0.0
            val nextPos = maxOf(existingMaxPos + 1000.0, now.toDouble())
            step = step.copy(position = nextPos)

            database.transaction {
                queries.upsertSubtask(
                    id = step.id,
                    task_id = step.taskId,
                    title = storedTitle,
                    is_completed = false,
                    completed_at = null,
                    position = step.position,
                    created_at = step.createdAt,
                    updated_at = step.updatedAt,
                    deleted_at = null
                )
                // Ensure subtask op timestamp is strictly >= parent creation timestamp so OpenTodo creates parent first
                val opTs = maxOf(now, (parentTask?.created_at ?: 0L) + 1L)
                syncQueueRepository.enqueueInTransaction("task", id, "title", JsonPrimitive(storedTitle).toString(), "CRDT_OP", opTs)
                syncQueueRepository.enqueueInTransaction("task", id, "parent_id", JsonPrimitive(step.taskId).toString(), "CRDT_OP", opTs)
                val projectVal = parentTask?.project_id?.let { JsonPrimitive(it) } ?: JsonNull
                syncQueueRepository.enqueueInTransaction("task", id, "project_id", projectVal.toString(), "CRDT_OP", opTs)
                syncQueueRepository.enqueueInTransaction("task", id, "position", JsonPrimitive(step.position).toString(), "CRDT_OP", opTs)
                syncQueueRepository.enqueueInTransaction("task", id, "created_at", JsonPrimitive(step.createdAt).toString(), "CRDT_OP", opTs)
            }
        }
        return ValidationResult.Valid(step)
    }

    suspend fun toggleSubtask(subtaskId: String, currentUserId: String? = null): Boolean =
        withContext(Dispatchers.IO) {
            val existing = queries.selectById(subtaskId).executeAsOneOrNull() ?: return@withContext false
            val now = currentEpochMillis()
            val nextCompleted = !existing.is_completed
            val completedAt = if (nextCompleted) now else null
            database.transaction {
                queries.toggleSubtaskCompletion(
                    is_completed = nextCompleted,
                    completed_at = completedAt,
                    updated_at = now,
                    id = subtaskId
                )
                val jsonVal = completedAt?.let { JsonPrimitive(it) } ?: JsonNull
                syncQueueRepository.enqueueInTransaction("task", subtaskId, "completed_at", jsonVal.toString(), "CRDT_OP", now)
                if (nextCompleted && !currentUserId.isNullOrBlank()) {
                    syncQueueRepository.enqueueInTransaction("task", subtaskId, "completed_by", JsonPrimitive(currentUserId).toString(), "CRDT_OP", now)
                } else if (!nextCompleted) {
                    syncQueueRepository.enqueueInTransaction("task", subtaskId, "completed_by", JsonNull.toString(), "CRDT_OP", now)
                }
            }
            nextCompleted
        }

    suspend fun updateSubtaskTitle(subtaskId: String, title: String): ValidationResult<Unit> {
        val existing = withContext(Dispatchers.IO) { queries.selectById(subtaskId).executeAsOneOrNull() }
            ?: return ValidationResult.Invalid(emptyList())
        val validated = InputValidators.validateSubtask(existing.task_id, title)
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value
        val now = currentEpochMillis()
        withContext(Dispatchers.IO) {
            val vaultProjectId = vaultProjectIdForTask(existing.task_id)
            val storedTitle = if (vaultProjectId != null) {
                vaultKeyManager?.encryptIfVault(vaultProjectId, "task", subtaskId, "title", input.title) ?: input.title
            } else input.title
            database.transaction {
                queries.updateSubtaskTitle(storedTitle, now, subtaskId)
                syncQueueRepository.enqueueInTransaction("task", subtaskId, "title", JsonPrimitive(storedTitle).toString(), "CRDT_OP", now)
            }
        }
        return ValidationResult.Valid(Unit)
    }

    suspend fun reorderSubtasks(orderedSubtaskIds: List<String>) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            orderedSubtaskIds.forEachIndexed { idx, subtaskId ->
                val pos = (idx + 1) * 1000.0
                queries.updateSubtaskPosition(pos, now, subtaskId)
                syncQueueRepository.enqueueInTransaction("task", subtaskId, "position", JsonPrimitive(pos).toString(), "CRDT_OP", now)
            }
        }
    }

    suspend fun deleteSubtask(subtaskId: String) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            queries.softDeleteSubtask(now, now, subtaskId)
            syncQueueRepository.enqueueInTransaction("task", subtaskId, "deleted_at", JsonPrimitive(now).toString(), "CRDT_OP", now)
        }
    }

    suspend fun restoreSubtask(subtaskId: String) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            val existing = queries.selectByIdIncludeDeleted(subtaskId).executeAsOneOrNull() ?: return@transaction
            if (existing.deleted_at == null) return@transaction
            queries.restoreSubtask(now, subtaskId)
            syncQueueRepository.cancelOrUndoDeleteInTx("task", subtaskId, now)
        }
    }

    suspend fun promoteSubtaskToTask(subtaskId: String): String? = withContext(Dispatchers.IO) {
        val step = queries.selectById(subtaskId).executeAsOneOrNull() ?: return@withContext null
        val parent = taskQueries.selectById(step.task_id).executeAsOneOrNull()
        val now = currentEpochMillis()
        database.transaction {
            queries.deleteSubtaskRow(subtaskId)
            taskQueries.upsertTask(
                id = step.id,
                project_id = parent?.project_id,
                section_id = parent?.section_id,
                title = step.title,
                description = "",
                priority = 4,
                is_important = false,
                is_my_day = parent?.is_my_day ?: false,
                due_date = null,
                due_time = null,
                due_tz = null,
                start_date = null,
                deadline = null,
                reminder_at = null,
                reminder_id = null,
                recurrence = null,
                assignee_id = null,
                estimate_minutes = null,
                position = now.toDouble(),
                completed_at = step.completed_at,
                completed_by = null,
                created_at = step.created_at,
                updated_at = now,
                deleted_at = null,
                sync_dirty = true,
                my_day_date = parent?.my_day_date,
                calendar_event_uid = null,
                calendar_subscription_id = null,
                calendar_event_summary = null
            )
            syncQueueRepository.enqueueInTransaction("task", step.id, "parent_id", JsonNull.toString(), "CRDT_OP", now)
            val pJson = parent?.project_id?.let { JsonPrimitive(it) } ?: JsonNull
            syncQueueRepository.enqueueInTransaction("task", step.id, "project_id", pJson.toString(), "CRDT_OP", now)
            syncQueueRepository.enqueueInTransaction("task", step.id, "position", JsonPrimitive(now.toDouble()).toString(), "CRDT_OP", now)
        }
        step.id
    }

    internal fun upsertRemoteSubtaskInTx(item: SubtaskItem) {
        if (syncQueueRepository.hasQueuedForEntityInTx("task", item.id)) return
        queries.upsertSubtask(
            id = item.id,
            task_id = item.taskId,
            title = item.title,
            is_completed = item.isCompleted,
            completed_at = item.completedAt,
            position = item.position,
            created_at = item.createdAt,
            updated_at = item.updatedAt,
            deleted_at = item.deletedAt
        )
    }

    suspend fun upsertRemoteSubtask(item: SubtaskItem) = withContext(Dispatchers.IO) {
        upsertRemoteSubtaskInTx(item)
    }

    internal fun removeSubtaskRowInTx(subtaskId: String) {
        queries.deleteSubtaskRow(subtaskId)
    }

    internal fun purgeSubtaskInTx(subtaskId: String) {
        queries.deleteSubtaskRow(subtaskId)
        syncQueueRepository.deleteQueuedForEntityInTx("task", subtaskId)
    }

    internal fun reconcileAbsentSubtasksInTx(remoteSubtaskIds: Set<String>) {
        queries.selectAllIds().executeAsList().forEach { localId ->
            if (localId !in remoteSubtaskIds && !syncQueueRepository.hasQueuedForEntityInTx("task", localId)) {
                purgeSubtaskInTx(localId)
            }
        }
    }

    suspend fun removeSubtaskRow(subtaskId: String) = withContext(Dispatchers.IO) {
        removeSubtaskRowInTx(subtaskId)
    }
}
