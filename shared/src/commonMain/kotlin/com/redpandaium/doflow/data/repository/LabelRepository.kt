package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.LabelItem
import com.redpandaium.doflow.domain.validation.InputValidators
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray

class LabelRepository(
    private val database: DoFlowDatabase,
    private val syncQueueRepository: SyncQueueRepository
) {
    private val queries = database.labelsQueries

    fun observeActiveLabels(): Flow<List<LabelItem>> {
        return queries.selectAllActiveLabels()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows ->
                rows.map { row ->
                    LabelItem(
                        id = row.id,
                        name = row.name,
                        colorHex = row.color_hex,
                        position = row.position,
                        workspaceId = row.workspace_id,
                        createdAt = row.created_at,
                        updatedAt = row.updated_at,
                        deletedAt = row.deleted_at
                    )
                }
            }
    }

    suspend fun createLabel(name: String, colorHex: String): ValidationResult<LabelItem> {
        val validation = InputValidators.validateLabel(name, colorHex)
        if (validation is ValidationResult.Invalid) return validation
        val input = (validation as ValidationResult.Valid).value
        val now = currentEpochMillis()
        val id = UuidGenerator.nextUuid()
        val item = LabelItem(
            id = id,
            name = input.name,
            colorHex = input.colorHex,
            position = now.toDouble(),
            createdAt = now,
            updatedAt = now
        )
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.upsertLabel(
                    id = item.id,
                    name = item.name,
                    color_hex = item.colorHex,
                    position = item.position,
                    workspace_id = null,
                    created_at = item.createdAt,
                    updated_at = item.updatedAt,
                    deleted_at = null
                )
                syncQueueRepository.enqueueInTransaction("label", id, "name", JsonPrimitive(item.name).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("label", id, "color", JsonPrimitive(item.colorHex).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("label", id, "position", JsonPrimitive(item.position).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("label", id, "created_at", JsonPrimitive(item.createdAt).toString(), "CRDT_OP", now)
            }
        }
        return ValidationResult.Valid(item)
    }

    suspend fun setTaskLabelAttached(taskId: String, labelId: String, attached: Boolean) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            if (attached) {
                queries.attachLabelToTask(taskId, labelId)
            } else {
                queries.detachLabelFromTask(taskId, labelId)
            }
            val allIds = queries.selectLabelsForTask(taskId).executeAsList().map { it.id }
            val jsonArray = buildJsonArray { allIds.forEach { add(JsonPrimitive(it)) } }.toString()
            syncQueueRepository.enqueueInTransaction("task", taskId, "labels", jsonArray, "CRDT_OP", now)
        }
    }

    internal fun replaceTaskLabelsFromRemoteInTx(taskId: String, labelIds: List<String>) {
        if (syncQueueRepository.hasQueuedForEntityFieldInTx("task", taskId, "labels")) return
        queries.clearLabelsForTask(taskId)
        labelIds.forEach { labelId ->
            queries.attachLabelToTask(taskId, labelId)
        }
    }

    suspend fun replaceTaskLabelsFromRemote(taskId: String, labelIds: List<String>) = withContext(Dispatchers.IO) {
        database.transaction {
            replaceTaskLabelsFromRemoteInTx(taskId, labelIds)
        }
    }

    internal fun applyRemoteLabelInTx(item: LabelItem) {
        if (syncQueueRepository.hasQueuedForEntityInTx("label", item.id)) return
        queries.upsertLabel(
            id = item.id,
            name = item.name,
            color_hex = item.colorHex,
            position = item.position,
            workspace_id = item.workspaceId,
            created_at = item.createdAt,
            updated_at = item.updatedAt,
            deleted_at = item.deletedAt
        )
    }

    suspend fun applyRemoteLabel(item: LabelItem) = withContext(Dispatchers.IO) {
        applyRemoteLabelInTx(item)
    }

    internal fun purgeLabelInTx(labelId: String) {
        queries.clearLabelTaskLinks(labelId)
        queries.deleteLabelRow(labelId)
        syncQueueRepository.deleteQueuedForEntityInTx("label", labelId)
    }

    internal fun reconcileAbsentLabelsInTx(remoteLabelIds: Set<String>) {
        queries.selectAllIds().executeAsList().forEach { localId ->
            if (localId !in remoteLabelIds && !syncQueueRepository.hasQueuedForEntityInTx("label", localId)) {
                purgeLabelInTx(localId)
            }
        }
    }
}
