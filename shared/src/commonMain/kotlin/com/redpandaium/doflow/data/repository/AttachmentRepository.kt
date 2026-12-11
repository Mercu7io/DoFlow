package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.dto.CreateLinkAttachmentRequestDto
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.db.TaskAttachments
import com.redpandaium.doflow.domain.model.TaskAttachmentItem
import com.redpandaium.doflow.domain.validation.InputValidators
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AttachmentRepository(
    private val database: DoFlowDatabase,
    private val apiClient: OpenTodoApiClient,
    private val authRepository: AuthRepository,
    private val e2eeRepository: E2eeRepository,
    private val syncQueueRepository: SyncQueueRepository? = null,
    private val debugLogRepository: DebugLogRepository? = null
) {
    private val queries = database.taskAttachmentsQueries

    fun observeAttachmentsForTask(taskId: String): Flow<List<TaskAttachmentItem>> =
        queries.selectAttachmentsByTask(taskId).asFlow().mapToList(Dispatchers.IO).map { rows ->
            rows.map { it.toDomain() }
        }

    suspend fun refreshAttachments(taskId: String) {
        val session = authRepository.session.value ?: return
        val remote = runCatching {
            apiClient.fetchTaskAttachments(session.serverUrl, session.bearerToken, taskId).attachments
        }.onFailure { err ->
            debugLogRepository?.log("WARN", "Attachments", "Refresh attachments failed for $taskId: ${err.message}")
        }.getOrNull() ?: return

        withContext(Dispatchers.IO) {
            database.transaction {
                val remoteIds = hashSetOf<String>()
                remote.forEach { dto ->
                    if (dto.id.isBlank()) return@forEach
                    remoteIds.add(dto.id)
                    if (syncQueueRepository?.hasQueuedForEntityInTx("attachment", dto.id) != true) {
                        val name = e2eeRepository.decryptField("attachment", dto.id, "name", dto.name)
                        val mime = e2eeRepository.decryptField("attachment", dto.id, "mime", dto.mime)
                        val rawUrl = e2eeRepository.decryptField("attachment", dto.id, "url", dto.url)
                        val normalizedUrl = when {
                            rawUrl.isBlank() && dto.kind != "link" ->
                                "${session.serverUrl.trimEnd('/')}/api/v1/attachments/${dto.id}/content"
                            rawUrl.startsWith("/") ->
                                "${session.serverUrl.trimEnd('/')}$rawUrl"
                            else -> rawUrl
                        }
                        queries.upsertTaskAttachment(
                            id = dto.id,
                            task_id = dto.taskId.ifBlank { taskId },
                            name = name,
                            kind = dto.kind.ifBlank { "file" },
                            mime = mime,
                            url = normalizedUrl,
                            size = dto.size,
                            sha256 = dto.sha256,
                            uploaded = dto.uploaded,
                            created_at = dto.createdAt,
                            updated_at = dto.createdAt,
                            deleted_at = dto.deletedAt
                        )
                    }
                }
                queries.selectAttachmentsByTask(taskId).executeAsList().forEach { local ->
                    if (local.id !in remoteIds &&
                        syncQueueRepository?.hasQueuedForEntityInTx("attachment", local.id) != true
                    ) {
                        queries.deleteTaskAttachmentRow(local.id)
                    }
                }
            }
        }
    }

    suspend fun addLinkAttachment(
        taskId: String,
        name: String,
        url: String
    ): ValidationResult<TaskAttachmentItem> {
        val validated = InputValidators.validateAttachmentLink(taskId, name, url)
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value

        val session = authRepository.session.value
        val now = currentEpochMillis()
        if (session != null) {
            val created = runCatching {
                apiClient.createLinkAttachment(
                    serverUrl = session.serverUrl,
                    bearerToken = session.bearerToken,
                    taskId = input.taskId,
                    request = CreateLinkAttachmentRequestDto(name = input.name, url = input.url)
                )
            }.getOrNull()
            if (created != null) {
                val item = TaskAttachmentItem(
                    id = created.id,
                    taskId = input.taskId,
                    name = input.name,
                    kind = created.kind.ifBlank { "link" },
                    mime = created.mime,
                    url = input.url,
                    size = created.size,
                    sha256 = created.sha256,
                    uploaded = created.uploaded,
                    createdAt = created.createdAt.takeIf { it > 0L } ?: now,
                    updatedAt = now
                )
                saveLocal(item)
                return ValidationResult.Valid(item)
            }
        }

        val localId = UuidGenerator.nextUuid()
        val item = TaskAttachmentItem(
            id = localId,
            taskId = input.taskId,
            name = input.name,
            kind = "link",
            url = input.url,
            createdAt = now,
            updatedAt = now
        )
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.upsertTaskAttachment(
                    id = item.id,
                    task_id = item.taskId,
                    name = item.name,
                    kind = item.kind,
                    mime = item.mime,
                    url = item.url,
                    size = item.size,
                    sha256 = item.sha256,
                    uploaded = item.uploaded,
                    created_at = item.createdAt,
                    updated_at = item.updatedAt,
                    deleted_at = item.deletedAt
                )
                val payload = buildJsonObject {
                    put("taskId", item.taskId)
                    put("name", item.name)
                    put("url", item.url)
                }.toString()
                syncQueueRepository?.enqueueInTransaction(
                    entityType = "attachment",
                    entityId = localId,
                    fieldName = "create_link",
                    payloadJson = payload,
                    operationKind = "ATTACHMENT_LINK",
                    timestampMillis = now
                )
            }
        }
        return ValidationResult.Valid(item)
    }

    suspend fun uploadFileAttachment(
        taskId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): TaskAttachmentItem? {
        val session = authRepository.session.value ?: return null
        val uploadResult = runCatching {
            apiClient.uploadFileAttachment(
                serverUrl = session.serverUrl,
                bearerToken = session.bearerToken,
                taskId = taskId,
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes
            )
        }
        val created = uploadResult.getOrElse { err ->
            debugLogRepository?.log("ERROR", "Attachments", "Upload failed for $fileName: ${err.message}")
            // Verify whether server persisted the attachment despite a transport/timeout hiccup
            refreshAttachments(taskId)
            val recovered = withContext(Dispatchers.IO) {
                queries.selectAttachmentsByTask(taskId).executeAsList()
                    .firstOrNull { it.name == fileName }
                    ?.toDomain()
            }
            return recovered
        }
        if (created.id.isBlank()) {
            // Upload succeeded (HTTP 2xx) with minimal/empty body -> fetch authoritative list from server
            refreshAttachments(taskId)
            val refreshed = withContext(Dispatchers.IO) {
                queries.selectAttachmentsByTask(taskId).executeAsList()
                    .firstOrNull { it.name == fileName }
                    ?.toDomain()
            }
            if (refreshed != null) return refreshed
        }
        val effectiveId = created.id.ifBlank { UuidGenerator.nextUuid() }
        val now = currentEpochMillis()
        val rawUrl = created.url
        val resolvedUrl = when {
            rawUrl.startsWith("http://") || rawUrl.startsWith("https://") -> rawUrl
            rawUrl.startsWith("/") -> "${session.serverUrl.trimEnd('/')}$rawUrl"
            created.id.isNotBlank() -> "${session.serverUrl.trimEnd('/')}/api/v1/attachments/${created.id}/content"
            else -> ""
        }
        val item = TaskAttachmentItem(
            id = effectiveId,
            taskId = taskId,
            name = created.name.ifBlank { fileName },
            kind = created.kind.ifBlank { "file" },
            mime = created.mime.ifBlank { mimeType },
            url = resolvedUrl,
            size = created.size.takeIf { it > 0L } ?: bytes.size.toLong(),
            sha256 = created.sha256,
            uploaded = created.uploaded,
            createdAt = created.createdAt.takeIf { it > 0L } ?: now,
            updatedAt = now
        )
        saveLocal(item)
        return item
    }

    suspend fun downloadAttachmentBytes(attachmentId: String): ByteArray? {
        val session = authRepository.session.value ?: return null
        return runCatching {
            val bytes = apiClient.downloadAttachmentContent(session.serverUrl, session.bearerToken, attachmentId)
            if (bytes.size > MAX_ATTACHMENT_BYTES) null else bytes
        }.getOrNull()
    }

    companion object {
        private const val MAX_ATTACHMENT_BYTES = 25 * 1024 * 1024
    }

    suspend fun deleteAttachment(attachmentId: String) {
        val session = authRepository.session.value
        val deletedRemote = if (session != null) {
            runCatching { apiClient.deleteAttachment(session.serverUrl, session.bearerToken, attachmentId) }.isSuccess
        } else {
            false
        }
        val now = currentEpochMillis()
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.softDeleteTaskAttachment(now, now, attachmentId)
                if (!deletedRemote) {
                    syncQueueRepository?.enqueueInTransaction(
                        entityType = "attachment",
                        entityId = attachmentId,
                        fieldName = "delete",
                        payloadJson = JsonPrimitive(attachmentId).toString(),
                        operationKind = "ATTACHMENT_DELETE",
                        timestampMillis = now
                    )
                }
            }
        }
    }

    internal suspend fun pushQueuedLinkAttachment(
        localId: String,
        taskId: String,
        name: String,
        url: String
    ) {
        val session = authRepository.session.value ?: error("No active session")
        val created = apiClient.createLinkAttachment(
            serverUrl = session.serverUrl,
            bearerToken = session.bearerToken,
            taskId = taskId,
            request = CreateLinkAttachmentRequestDto(name = name, url = url)
        )
        withContext(Dispatchers.IO) {
            database.transaction {
                if (created.id != localId) {
                    queries.deleteTaskAttachmentRow(localId)
                }
                queries.upsertTaskAttachment(
                    id = created.id,
                    task_id = taskId,
                    name = name,
                    kind = created.kind.ifBlank { "link" },
                    mime = created.mime,
                    url = url,
                    size = created.size,
                    sha256 = created.sha256,
                    uploaded = created.uploaded,
                    created_at = created.createdAt.takeIf { it > 0L } ?: currentEpochMillis(),
                    updated_at = currentEpochMillis(),
                    deleted_at = created.deletedAt
                )
            }
        }
    }

    internal suspend fun pushQueuedAttachmentDelete(attachmentId: String) {
        val session = authRepository.session.value ?: error("No active session")
        apiClient.deleteAttachment(session.serverUrl, session.bearerToken, attachmentId)
    }

    private suspend fun saveLocal(item: TaskAttachmentItem) = withContext(Dispatchers.IO) {
        queries.upsertTaskAttachment(
            id = item.id,
            task_id = item.taskId,
            name = item.name,
            kind = item.kind,
            mime = item.mime,
            url = item.url,
            size = item.size,
            sha256 = item.sha256,
            uploaded = item.uploaded,
            created_at = item.createdAt,
            updated_at = item.updatedAt,
            deleted_at = item.deletedAt
        )
    }

    private fun TaskAttachments.toDomain(): TaskAttachmentItem = TaskAttachmentItem(
        id = id,
        taskId = task_id,
        name = name,
        kind = kind,
        mime = mime,
        url = url,
        size = size,
        sha256 = sha256,
        uploaded = uploaded,
        createdAt = created_at,
        updatedAt = updated_at,
        deletedAt = deleted_at
    )
}
