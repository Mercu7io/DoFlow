package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.validation.InputValidators
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.domain.validation.ValidationErrorCode
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

class ProjectRepository(
    private val database: DoFlowDatabase,
    private val syncQueueRepository: SyncQueueRepository
) {
    private val queries = database.projectsQueries

    fun observeActiveProjects(): Flow<List<ProjectItem>> {
        return queries.selectActiveWithCounts()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows ->
                rows.map { row ->
                    ProjectItem(
                        id = row.id,
                        name = row.name,
                        description = row.description,
                        colorHex = row.color_hex,
                        iconName = row.icon_name,
                        position = row.position,
                        archived = row.archived,
                        status = row.status,
                        parentId = row.parent_id,
                        workspaceId = row.workspace_id,
                        createdAt = row.created_at,
                        updatedAt = row.updated_at,
                        deletedAt = row.deleted_at,
                        activeTaskCount = row.active_task_count.toInt()
                    )
                }
            }
    }

    suspend fun getActiveProjectsSnapshot(): List<ProjectItem> = withContext(Dispatchers.IO) {
        queries.selectActiveWithCounts().executeAsList().map { row ->
            ProjectItem(
                id = row.id,
                name = row.name,
                description = row.description,
                colorHex = row.color_hex,
                iconName = row.icon_name,
                position = row.position,
                archived = row.archived,
                status = row.status,
                parentId = row.parent_id,
                workspaceId = row.workspace_id,
                createdAt = row.created_at,
                updatedAt = row.updated_at,
                deletedAt = row.deleted_at,
                activeTaskCount = row.active_task_count.toInt()
            )
        }
    }

    internal fun getProjectByIdInTx(projectId: String): ProjectItem? {
        return queries.selectById(projectId).executeAsOneOrNull()?.let { row ->
            ProjectItem(
                id = row.id,
                name = row.name,
                description = row.description,
                colorHex = row.color_hex,
                iconName = row.icon_name,
                position = row.position,
                archived = row.archived,
                status = row.status,
                parentId = row.parent_id,
                workspaceId = row.workspace_id,
                createdAt = row.created_at,
                updatedAt = row.updated_at,
                deletedAt = row.deleted_at
            )
        }
    }

    internal fun getProjectByIdIncludeDeletedInTx(projectId: String): ProjectItem? {
        return queries.selectByIdIncludeDeleted(projectId).executeAsOneOrNull()?.let { row ->
            ProjectItem(
                id = row.id,
                name = row.name,
                description = row.description,
                colorHex = row.color_hex,
                iconName = row.icon_name,
                position = row.position,
                archived = row.archived,
                status = row.status,
                parentId = row.parent_id,
                workspaceId = row.workspace_id,
                createdAt = row.created_at,
                updatedAt = row.updated_at,
                deletedAt = row.deleted_at
            )
        }
    }

    suspend fun getProjectById(projectId: String): ProjectItem? = withContext(Dispatchers.IO) {
        getProjectByIdInTx(projectId)
    }

    suspend fun createProject(
        name: String,
        colorHex: String = "#2564CF",
        iconName: String = "list",
        parentId: String? = null
    ): ValidationResult<ProjectItem> {
        val validated = InputValidators.validateProject(name, colorHex, iconName)
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value
        val cleanParentId = parentId?.trim()?.takeIf { it.isNotEmpty() }
        val now = currentEpochMillis()
        val id = UuidGenerator.nextUuid()
        val item = ProjectItem(
            id = id,
            name = input.name,
            colorHex = input.colorHex,
            iconName = input.iconName,
            position = now.toDouble(),
            parentId = cleanParentId,
            createdAt = now,
            updatedAt = now
        )
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.upsertProject(
                    id = item.id,
                    name = item.name,
                    description = item.description,
                    color_hex = item.colorHex,
                    icon_name = item.iconName,
                    position = item.position,
                    archived = false,
                    status = "active",
                    parent_id = cleanParentId,
                    workspace_id = null,
                    created_at = item.createdAt,
                    updated_at = item.updatedAt,
                    deleted_at = null
                )
                syncQueueRepository.enqueueInTransaction("project", id, "name", JsonPrimitive(item.name).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("project", id, "color", JsonPrimitive(item.colorHex).toString(), "CRDT_OP", now)
                val iconJson = if (item.iconName == "dot" || item.iconName.isBlank()) JsonNull else JsonPrimitive(item.iconName)
                syncQueueRepository.enqueueInTransaction("project", id, "icon", iconJson.toString(), "CRDT_OP", now)
                if (cleanParentId != null) {
                    syncQueueRepository.enqueueInTransaction("project", id, "parent_id", JsonPrimitive(cleanParentId).toString(), "CRDT_OP", now)
                }
                syncQueueRepository.enqueueInTransaction("project", id, "position", JsonPrimitive(item.position).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("project", id, "created_at", JsonPrimitive(item.createdAt).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("project", id, "archived", JsonPrimitive(false).toString(), "CRDT_OP", now)
            }
        }
        return ValidationResult.Valid(item)
    }

    suspend fun updateProject(
        projectId: String,
        name: String,
        colorHex: String,
        iconName: String,
        parentId: String? = null
    ): ValidationResult<Unit> {
        val validated = InputValidators.validateProject(name, colorHex, iconName)
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value
        val cleanParentId = parentId?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanParentId != null && wouldCreateCycle(projectId, cleanParentId)) {
            return ValidationResult.Invalid(listOf(ValidationError("parentId", ValidationErrorCode.INVALID_PARENT_PROJECT)))
        }
        val now = currentEpochMillis()
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.updateProjectMeta(
                    name = input.name,
                    color_hex = input.colorHex,
                    icon_name = input.iconName,
                    parent_id = cleanParentId,
                    updated_at = now,
                    id = projectId
                )
                syncQueueRepository.enqueueInTransaction("project", projectId, "name", JsonPrimitive(input.name).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("project", projectId, "color", JsonPrimitive(input.colorHex).toString(), "CRDT_OP", now)
                val iconJson = if (input.iconName == "dot" || input.iconName.isBlank()) JsonNull else JsonPrimitive(input.iconName)
                syncQueueRepository.enqueueInTransaction("project", projectId, "icon", iconJson.toString(), "CRDT_OP", now)
                val parentJson = cleanParentId?.let { JsonPrimitive(it) } ?: JsonNull
                syncQueueRepository.enqueueInTransaction("project", projectId, "parent_id", parentJson.toString(), "CRDT_OP", now)
            }
        }
        return ValidationResult.Valid(Unit)
    }

    private suspend fun wouldCreateCycle(projectId: String, candidateParentId: String): Boolean =
        withContext(Dispatchers.IO) {
            var cursor: String? = candidateParentId
            val visited = hashSetOf(projectId)
            while (cursor != null) {
                if (!visited.add(cursor)) return@withContext true
                cursor = queries.selectById(cursor).executeAsOneOrNull()?.parent_id
            }
            false
        }

    suspend fun reorderProjects(orderedProjectIds: List<String>) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            orderedProjectIds.forEachIndexed { index, projectId ->
                val pos = (index + 1) * 1000.0
                val existing = queries.selectById(projectId).executeAsOneOrNull()
                if (existing != null && existing.position != pos) {
                    queries.updateProjectPosition(pos, now, projectId)
                    syncQueueRepository.enqueueInTransaction("project", projectId, "position", JsonPrimitive(pos).toString(), "CRDT_OP", now)
                }
            }
        }
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            queries.softDeleteProject(now, now, projectId)
            syncQueueRepository.enqueueInTransaction("project", projectId, "deleted_at", JsonPrimitive(now).toString(), "CRDT_OP", now)
        }
    }

    internal fun applyRemoteProjectInTx(
        remote: ProjectItem,
        policy: ConflictResolutionPolicy,
        authoritativeSnapshot: Boolean = false
    ) {
        val local = queries.selectByIdIncludeDeleted(remote.id).executeAsOneOrNull()
        val hasPendingLocal = syncQueueRepository.hasQueuedForEntityInTx("project", remote.id)
        val shouldApply = when {
            local == null -> true
            policy == ConflictResolutionPolicy.SERVER_WINS -> true
            hasPendingLocal -> false
            policy == ConflictResolutionPolicy.CLIENT_WINS -> false
            else -> true
        }
        if (shouldApply) {
            queries.upsertProject(
                id = remote.id,
                name = remote.name,
                description = remote.description,
                color_hex = remote.colorHex,
                icon_name = remote.iconName,
                position = remote.position,
                archived = remote.archived,
                status = remote.status,
                parent_id = remote.parentId,
                workspace_id = remote.workspaceId,
                created_at = remote.createdAt,
                updated_at = maxOf(remote.updatedAt, local?.updated_at ?: 0L),
                deleted_at = remote.deletedAt
            )
        }
    }

    internal fun purgeProjectInTx(projectId: String) {
        queries.deleteProjectRow(projectId)
        syncQueueRepository.deleteQueuedForEntityInTx("project", projectId)
    }

    internal fun reconcileAbsentProjectsInTx(remoteProjectIds: Set<String>) {
        queries.selectAllIds().executeAsList().forEach { localId ->
            if (localId !in remoteProjectIds && !syncQueueRepository.hasQueuedForEntityInTx("project", localId)) {
                purgeProjectInTx(localId)
            }
        }
    }

    suspend fun applyRemoteProject(
        remote: ProjectItem,
        policy: ConflictResolutionPolicy,
        authoritativeSnapshot: Boolean = false
    ) = withContext(Dispatchers.IO) {
        applyRemoteProjectInTx(remote, policy, authoritativeSnapshot)
    }
}
