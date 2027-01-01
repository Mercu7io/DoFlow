package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.db.SavedViews
import com.redpandaium.doflow.domain.model.SavedViewItem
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

class SavedViewRepository(
    private val database: DoFlowDatabase,
    private val syncQueueRepository: SyncQueueRepository
) {
    private val queries = database.savedViewsQueries

    fun observeActiveViews(): Flow<List<SavedViewItem>> =
        queries.selectAllActiveSavedViews().asFlow().mapToList(Dispatchers.IO).map { rows ->
            rows.map { it.toDomain() }
        }

    suspend fun getViewById(viewId: String): SavedViewItem? = withContext(Dispatchers.IO) {
        queries.selectSavedViewById(viewId).executeAsOneOrNull()?.toDomain()
    }

    internal fun getViewByIdInTx(viewId: String): SavedViewItem? =
        queries.selectSavedViewById(viewId).executeAsOneOrNull()?.toDomain()

    internal fun applyRemoteViewInTx(view: SavedViewItem) {
        if (syncQueueRepository.hasQueuedForEntityInTx("view", view.id)) return
        val local = queries.selectSavedViewById(view.id).executeAsOneOrNull()
        queries.upsertSavedView(
            id = view.id,
            name = view.name,
            query = view.query,
            kind = view.kind,
            icon_name = view.iconName,
            color_hex = view.colorHex,
            layout = view.layout,
            group_by = view.groupBy,
            sort_by = view.sortBy,
            sort_dir = view.sortDir,
            show_completed = view.showCompleted,
            pinned = view.pinned,
            position = view.position,
            workspace_id = view.workspaceId,
            created_at = view.createdAt,
            updated_at = maxOf(view.updatedAt, local?.updated_at ?: 0L),
            deleted_at = view.deletedAt
        )
    }

    suspend fun createSavedView(
        name: String,
        query: String,
        colorHex: String = "#2564CF",
        iconName: String? = "filter-list",
        pinned: Boolean = true
    ): ValidationResult<SavedViewItem> {
        val validated = InputValidators.validateSavedView(name, query, colorHex, iconName, pinned)
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value
        val now = currentEpochMillis()
        val id = UuidGenerator.nextUuid()
        val item = SavedViewItem(
            id = id,
            name = input.name,
            query = input.query,
            kind = "list",
            iconName = input.iconName,
            colorHex = input.colorHex,
            pinned = input.pinned,
            position = now.toDouble(),
            createdAt = now,
            updatedAt = now
        )
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.upsertSavedView(
                    id = item.id,
                    name = item.name,
                    query = item.query,
                    kind = item.kind,
                    icon_name = item.iconName,
                    color_hex = item.colorHex,
                    layout = item.layout,
                    group_by = item.groupBy,
                    sort_by = item.sortBy,
                    sort_dir = item.sortDir,
                    show_completed = item.showCompleted,
                    pinned = item.pinned,
                    position = item.position,
                    workspace_id = null,
                    created_at = item.createdAt,
                    updated_at = item.updatedAt,
                    deleted_at = null
                )
                syncQueueRepository.enqueueInTransaction("view", id, "name", JsonPrimitive(item.name).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("view", id, "query", JsonPrimitive(item.query).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("view", id, "kind", JsonPrimitive(item.kind).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("view", id, "color", JsonPrimitive(item.colorHex).toString(), "CRDT_OP", now)
                val iconJson = item.iconName?.let { JsonPrimitive(it) } ?: JsonNull
                syncQueueRepository.enqueueInTransaction("view", id, "icon", iconJson.toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("view", id, "pinned", JsonPrimitive(item.pinned).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("view", id, "position", JsonPrimitive(item.position).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("view", id, "created_at", JsonPrimitive(item.createdAt).toString(), "CRDT_OP", now)
            }
        }
        return ValidationResult.Valid(item)
    }

    suspend fun deleteSavedView(viewId: String) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            queries.softDeleteSavedView(now, now, viewId)
            syncQueueRepository.enqueueInTransaction("view", viewId, "deleted_at", JsonPrimitive(now).toString(), "CRDT_OP", now)
        }
    }

    internal fun purgeViewInTx(viewId: String) {
        queries.deleteSavedViewRow(viewId)
        syncQueueRepository.deleteQueuedForEntityInTx("view", viewId)
    }

    internal fun reconcileAbsentViewsInTx(remoteViewIds: Set<String>) {
        queries.selectAllIds().executeAsList().forEach { localId ->
            if (localId !in remoteViewIds && !syncQueueRepository.hasQueuedForEntityInTx("view", localId)) {
                purgeViewInTx(localId)
            }
        }
    }

    private fun SavedViews.toDomain(): SavedViewItem = SavedViewItem(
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
