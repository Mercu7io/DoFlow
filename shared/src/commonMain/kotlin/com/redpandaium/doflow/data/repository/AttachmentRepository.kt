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

class AttachmentRepository(
    private val database: DoFlowDatabase,
    private val apiClient: OpenTodoApiClient,
    private val authRepository: AuthRepository,
    private val e2eeRepository: E2eeRepository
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
        }.getOrNull() ?: return

        withContext(Dispatchers.IO) {
            database.transaction {
                remote.forEach { dto ->
                    val name = e2eeRepository.decryptField("attachment", dto.id, "name", dto.name)
                    val mime = e2eeRepository.decryptField("attachment", dto.id, "mime", dto.mime)
                    val url = e2eeRepository.decryptField("attachment", dto.id, "url", dto.url)
                    queries.upsertTaskAttachment(
                        id = dto.id,
                        task_id = dto.taskId.ifBlank { taskId },
                        name = name,
                        kind = dto.kind,
                        mime = mime,
                        url = url,
                        size = dto.size,
                        sha256 = dto.sha256,
                        uploaded = dto.uploaded,
                        created_at = dto.createdAt,
                        updated_at = dto.createdAt,
                        deleted_at = dto.deletedAt
                    )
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

        val item = TaskAttachmentItem(
            id = UuidGenerator.nextUuid(),
            taskId = input.taskId,
            name = input.name,
            kind = "link",
            url = input.url,
            createdAt = now,
            updatedAt = now
        )
        saveLocal(item)
        return ValidationResult.Valid(item)
    }

    suspend fun uploadFileAttachment(
        taskId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): TaskAttachmentItem? {
        val session = authRepository.session.value ?: return null
        val created = runCatching {
            apiClient.uploadFileAttachment(
                serverUrl = session.serverUrl,
                bearerToken = session.bearerToken,
                taskId = taskId,
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes
            )
        }.getOrNull() ?: return null
        val now = currentEpochMillis()
        val item = TaskAttachmentItem(
            id = created.id,
            taskId = taskId,
            name = fileName,
            kind = created.kind.ifBlank { "file" },
            mime = mimeType,
            url = "${session.serverUrl.trimEnd('/')}/api/v1/attachments/${created.id}/content",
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
            apiClient.downloadAttachmentContent(session.serverUrl, session.bearerToken, attachmentId)
        }.getOrNull()
    }

    suspend fun deleteAttachment(attachmentId: String) {
        val session = authRepository.session.value
        if (session != null) {
            runCatching { apiClient.deleteAttachment(session.serverUrl, session.bearerToken, attachmentId) }
        }
        val now = currentEpochMillis()
        withContext(Dispatchers.IO) {
            queries.softDeleteTaskAttachment(now, now, attachmentId)
        }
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
