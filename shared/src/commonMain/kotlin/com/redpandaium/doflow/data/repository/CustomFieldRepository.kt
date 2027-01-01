package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.db.CustomFieldDefinitions
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.CustomFieldDefinitionItem
import com.redpandaium.doflow.domain.model.CustomFieldType
import com.redpandaium.doflow.domain.model.TaskCustomFieldValueItem
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

class CustomFieldRepository(
    private val database: DoFlowDatabase,
    private val syncQueueRepository: SyncQueueRepository
) {
    private val queries = database.customFieldsQueries

    fun observeFieldsForProject(projectId: String?): Flow<List<CustomFieldDefinitionItem>> =
        queries.selectFieldsForProjectOrGlobal(projectId.orEmpty())
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows -> rows.map { it.toDomain() } }

    fun observeValuesForTask(taskId: String): Flow<Map<String, String>> =
        queries.selectValuesForTask(taskId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows -> rows.associate { it.field_id to it.value_text } }

    internal fun getFieldByIdIncludeDeletedInTx(fieldId: String): CustomFieldDefinitionItem? =
        queries.selectFieldByIdIncludeDeleted(fieldId).executeAsOneOrNull()?.toDomain()

    internal fun applyRemoteFieldInTx(field: CustomFieldDefinitionItem) {
        if (syncQueueRepository.hasQueuedForEntityInTx("field", field.id)) return
        val local = queries.selectFieldByIdIncludeDeleted(field.id).executeAsOneOrNull()
        queries.upsertFieldDefinition(
            id = field.id,
            project_id = field.projectId,
            workspace_id = field.workspaceId,
            name = field.name,
            field_type = field.type.wireName,
            options_text = field.optionsText,
            position = field.position,
            created_at = field.createdAt,
            updated_at = maxOf(field.updatedAt, local?.updated_at ?: 0L),
            deleted_at = field.deletedAt
        )
    }

    internal fun applyRemoteTaskFieldValueInTx(item: TaskCustomFieldValueItem) {
        if (syncQueueRepository.hasQueuedForEntityFieldInTx("task", item.taskId, "fields.${item.fieldId}")) return
        if (item.value.isEmpty()) {
            queries.deleteTaskFieldValue(item.taskId, item.fieldId)
        } else {
            queries.upsertTaskFieldValue(item.taskId, item.fieldId, item.value, item.updatedAt)
        }
    }

    suspend fun createField(
        projectId: String,
        name: String,
        type: CustomFieldType,
        optionsText: String = ""
    ): CustomFieldDefinitionItem? {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return null
        val now = currentEpochMillis()
        val id = UuidGenerator.nextUuid()
        val item = CustomFieldDefinitionItem(
            id = id,
            projectId = projectId.trim(),
            name = cleanName,
            type = type,
            optionsText = optionsText.trim(),
            position = now.toDouble(),
            createdAt = now,
            updatedAt = now
        )
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.upsertFieldDefinition(
                    id = item.id,
                    project_id = item.projectId,
                    workspace_id = null,
                    name = item.name,
                    field_type = item.type.wireName,
                    options_text = item.optionsText,
                    position = item.position,
                    created_at = item.createdAt,
                    updated_at = item.updatedAt,
                    deleted_at = null
                )
                syncQueueRepository.enqueueInTransaction("field", id, "name", JsonPrimitive(item.name).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("field", id, "project_id", JsonPrimitive(item.projectId).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("field", id, "type", JsonPrimitive(item.type.wireName).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("field", id, "options", JsonPrimitive(item.optionsText).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("field", id, "position", JsonPrimitive(item.position).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("field", id, "created_at", JsonPrimitive(item.createdAt).toString(), "CRDT_OP", now)
            }
        }
        return item
    }

    suspend fun setTaskFieldValue(
        taskId: String,
        field: CustomFieldDefinitionItem,
        rawValue: String
    ) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        val trimmed = rawValue.trim()
        database.transaction {
            if (trimmed.isEmpty()) {
                queries.deleteTaskFieldValue(taskId, field.id)
                syncQueueRepository.enqueueInTransaction("task", taskId, "fields.${field.id}", JsonNull.toString(), "CRDT_OP", now)
            } else {
                queries.upsertTaskFieldValue(taskId, field.id, trimmed, now)
                val payload = when (field.type) {
                    CustomFieldType.CHECKBOX -> JsonPrimitive(trimmed.equals("true", ignoreCase = true) || trimmed == "1").toString()
                    CustomFieldType.NUMBER -> trimmed.toDoubleOrNull()?.let { JsonPrimitive(it).toString() }
                        ?: JsonPrimitive(trimmed).toString()
                    else -> JsonPrimitive(trimmed).toString()
                }
                syncQueueRepository.enqueueInTransaction("task", taskId, "fields.${field.id}", payload, "CRDT_OP", now)
            }
        }
    }

    internal fun purgeFieldInTx(fieldId: String) {
        queries.deleteFieldValuesByFieldId(fieldId)
        queries.deleteFieldDefinitionRow(fieldId)
        syncQueueRepository.deleteQueuedForEntityInTx("field", fieldId)
    }

    internal fun reconcileAbsentFieldsInTx(remoteFieldIds: Set<String>) {
        queries.selectAllIds().executeAsList().forEach { localId ->
            if (localId !in remoteFieldIds && !syncQueueRepository.hasQueuedForEntityInTx("field", localId)) {
                purgeFieldInTx(localId)
            }
        }
    }

    private fun CustomFieldDefinitions.toDomain(): CustomFieldDefinitionItem = CustomFieldDefinitionItem(
        id = id,
        projectId = project_id,
        workspaceId = workspace_id,
        name = name,
        type = CustomFieldType.fromWire(field_type),
        optionsText = options_text,
        position = position,
        createdAt = created_at,
        updatedAt = updated_at,
        deletedAt = deleted_at
    )
}
