package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.db.Sections
import com.redpandaium.doflow.domain.model.SectionItem
import com.redpandaium.doflow.domain.validation.InputValidators
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive

class SectionRepository(
    private val database: DoFlowDatabase,
    private val syncQueueRepository: SyncQueueRepository
) {
    private val queries = database.sectionsQueries

    fun observeAllActiveSections(): Flow<List<SectionItem>> =
        queries.selectAllActiveSections().asFlow().mapToList(Dispatchers.IO).map { rows ->
            rows.map { it.toDomain() }
        }

    fun observeSectionsByProject(projectId: String): Flow<List<SectionItem>> =
        queries.selectSectionsByProject(projectId).asFlow().mapToList(Dispatchers.IO).map { rows ->
            rows.map { it.toDomain() }
        }

    internal fun getSectionByIdIncludeDeletedInTx(sectionId: String): SectionItem? =
        queries.selectSectionByIdIncludeDeleted(sectionId).executeAsOneOrNull()?.toDomain()

    internal fun applyRemoteSectionInTx(section: SectionItem) {
        if (syncQueueRepository.hasQueuedForEntityInTx("section", section.id)) return
        val local = queries.selectSectionByIdIncludeDeleted(section.id).executeAsOneOrNull()
        queries.upsertSection(
            id = section.id,
            project_id = section.projectId,
            name = section.name,
            icon_name = section.iconName,
            color_hex = section.colorHex,
            aisle = section.aisle,
            flow_mode = section.flowMode,
            position = section.position,
            created_at = section.createdAt,
            updated_at = maxOf(section.updatedAt, local?.updated_at ?: 0L),
            deleted_at = section.deletedAt
        )
    }

    suspend fun createSection(projectId: String, name: String): ValidationResult<SectionItem> {
        val validated = InputValidators.validateSection(projectId, name)
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value
        val now = currentEpochMillis()
        val id = UuidGenerator.nextUuid()
        val existingMax = withContext(Dispatchers.IO) {
            queries.selectSectionsByProject(input.projectId).executeAsList().maxOfOrNull { it.position } ?: 0.0
        }
        val pos = maxOf(existingMax + 1000.0, now.toDouble())
        val item = SectionItem(
            id = id,
            projectId = input.projectId,
            name = input.name,
            position = pos,
            createdAt = now,
            updatedAt = now
        )
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.upsertSection(
                    id = item.id,
                    project_id = item.projectId,
                    name = item.name,
                    icon_name = null,
                    color_hex = null,
                    aisle = null,
                    flow_mode = "",
                    position = item.position,
                    created_at = item.createdAt,
                    updated_at = item.updatedAt,
                    deleted_at = null
                )
                syncQueueRepository.enqueueInTransaction("section", id, "name", JsonPrimitive(item.name).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("section", id, "project_id", JsonPrimitive(item.projectId).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("section", id, "position", JsonPrimitive(item.position).toString(), "CRDT_OP", now)
                syncQueueRepository.enqueueInTransaction("section", id, "created_at", JsonPrimitive(item.createdAt).toString(), "CRDT_OP", now)
            }
        }
        return ValidationResult.Valid(item)
    }

    suspend fun renameSection(sectionId: String, name: String): ValidationResult<Unit> {
        val existing = withContext(Dispatchers.IO) {
            queries.selectSectionByIdIncludeDeleted(sectionId).executeAsOneOrNull()
        } ?: return ValidationResult.Valid(Unit)
        val validated = InputValidators.validateSection(existing.project_id, name)
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value
        val now = currentEpochMillis()
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.renameSection(input.name, now, sectionId)
                syncQueueRepository.enqueueInTransaction("section", sectionId, "name", JsonPrimitive(input.name).toString(), "CRDT_OP", now)
            }
        }
        return ValidationResult.Valid(Unit)
    }

    suspend fun deleteSection(sectionId: String) = withContext(Dispatchers.IO) {
        val now = currentEpochMillis()
        database.transaction {
            queries.softDeleteSection(now, now, sectionId)
            syncQueueRepository.enqueueInTransaction("section", sectionId, "deleted_at", JsonPrimitive(now).toString(), "CRDT_OP", now)
        }
    }

    internal fun purgeSectionInTx(sectionId: String) {
        queries.deleteSectionRow(sectionId)
        syncQueueRepository.deleteQueuedForEntityInTx("section", sectionId)
    }

    internal fun reconcileAbsentSectionsInTx(remoteSectionIds: Set<String>) {
        queries.selectAllIds().executeAsList().forEach { localId ->
            if (localId !in remoteSectionIds && !syncQueueRepository.hasQueuedForEntityInTx("section", localId)) {
                purgeSectionInTx(localId)
            }
        }
    }

    private fun Sections.toDomain(): SectionItem = SectionItem(
        id = id,
        projectId = project_id,
        name = name,
        iconName = icon_name,
        colorHex = color_hex,
        aisle = aisle,
        flowMode = flow_mode,
        position = position,
        createdAt = created_at,
        updatedAt = updated_at,
        deletedAt = deleted_at
    )
}
