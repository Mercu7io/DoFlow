package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.dto.CreateCommentRequestDto
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.db.TaskComments
import com.redpandaium.doflow.domain.model.TaskCommentItem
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

class CommentRepository(
    private val database: DoFlowDatabase,
    private val apiClient: OpenTodoApiClient,
    private val authRepository: AuthRepository,
    private val e2eeRepository: E2eeRepository,
    private val syncQueueRepository: SyncQueueRepository? = null
) {
    private val queries = database.taskCommentsQueries

    fun observeCommentsForTask(taskId: String): Flow<List<TaskCommentItem>> =
        queries.selectCommentsByTask(taskId).asFlow().mapToList(Dispatchers.IO).map { rows ->
            rows.map { it.toDomain() }
        }

    suspend fun refreshComments(taskId: String) {
        val session = authRepository.session.value ?: return
        val remote = runCatching {
            apiClient.fetchTaskComments(session.serverUrl, session.bearerToken, taskId).comments
        }.getOrNull() ?: return

        withContext(Dispatchers.IO) {
            database.transaction {
                val remoteIds = hashSetOf<String>()
                remote.forEach { dto ->
                    remoteIds.add(dto.id)
                    val hasPending = syncQueueRepository?.hasQueuedForEntityInTx("comment", dto.id) == true
                    if (!hasPending) {
                        val decryptedBody = e2eeRepository.decryptField(
                            entity = "comment",
                            entityId = dto.id,
                            field = "body",
                            value = dto.body
                        )
                        queries.upsertTaskComment(
                            id = dto.id,
                            task_id = dto.taskId,
                            author_id = dto.authorId,
                            parent_id = dto.parentId,
                            body = decryptedBody,
                            edited_at = dto.editedAt,
                            created_at = dto.createdAt,
                            updated_at = dto.editedAt ?: dto.createdAt,
                            deleted_at = dto.deletedAt
                        )
                    }
                }
                queries.selectCommentsByTask(taskId).executeAsList().forEach { local ->
                    if (local.id !in remoteIds &&
                        syncQueueRepository?.hasQueuedForEntityInTx("comment", local.id) != true
                    ) {
                        queries.deleteTaskCommentRow(local.id)
                    }
                }
            }
        }
    }

    suspend fun addComment(taskId: String, body: String, parentId: String? = null): ValidationResult<TaskCommentItem> {
        val validated = InputValidators.validateComment(taskId, body, parentId)
        if (validated is ValidationResult.Invalid) return validated
        val input = (validated as ValidationResult.Valid).value

        val session = authRepository.session.value
        val now = currentEpochMillis()
        if (session != null) {
            val created = runCatching {
                apiClient.createTaskComment(
                    serverUrl = session.serverUrl,
                    bearerToken = session.bearerToken,
                    taskId = input.taskId,
                    request = CreateCommentRequestDto(body = input.body, parentId = input.parentId)
                )
            }.getOrNull()
            if (created != null) {
                val item = TaskCommentItem(
                    id = created.id,
                    taskId = created.taskId,
                    authorId = created.authorId,
                    parentId = created.parentId,
                    body = input.body,
                    editedAt = created.editedAt,
                    createdAt = created.createdAt,
                    updatedAt = created.editedAt ?: created.createdAt,
                    deletedAt = created.deletedAt
                )
                saveLocal(item)
                return ValidationResult.Valid(item)
            }
        }

        val localId = UuidGenerator.nextUuid()
        val item = TaskCommentItem(
            id = localId,
            taskId = input.taskId,
            authorId = session?.user?.id.orEmpty(),
            parentId = input.parentId,
            body = input.body,
            createdAt = now,
            updatedAt = now
        )
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.upsertTaskComment(
                    id = item.id,
                    task_id = item.taskId,
                    author_id = item.authorId,
                    parent_id = item.parentId,
                    body = item.body,
                    edited_at = item.editedAt,
                    created_at = item.createdAt,
                    updated_at = item.updatedAt,
                    deleted_at = item.deletedAt
                )
                val payload = buildJsonObject {
                    put("taskId", item.taskId)
                    put("body", item.body)
                    item.parentId?.let { put("parentId", it) }
                }.toString()
                syncQueueRepository?.enqueueInTransaction(
                    entityType = "comment",
                    entityId = localId,
                    fieldName = "create",
                    payloadJson = payload,
                    operationKind = "COMMENT_CREATE",
                    timestampMillis = now
                )
            }
        }
        return ValidationResult.Valid(item)
    }

    suspend fun deleteComment(commentId: String) {
        val session = authRepository.session.value
        val deletedRemote = if (session != null) {
            runCatching { apiClient.deleteComment(session.serverUrl, session.bearerToken, commentId) }.isSuccess
        } else {
            false
        }
        val now = currentEpochMillis()
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.softDeleteTaskComment(now, now, commentId)
                if (!deletedRemote) {
                    syncQueueRepository?.enqueueInTransaction(
                        entityType = "comment",
                        entityId = commentId,
                        fieldName = "delete",
                        payloadJson = JsonPrimitive(commentId).toString(),
                        operationKind = "COMMENT_DELETE",
                        timestampMillis = now
                    )
                }
            }
        }
    }

    internal suspend fun pushQueuedCommentCreate(
        localId: String,
        taskId: String,
        body: String,
        parentId: String?
    ) {
        val session = authRepository.session.value ?: error("No active session")
        val created = apiClient.createTaskComment(
            serverUrl = session.serverUrl,
            bearerToken = session.bearerToken,
            taskId = taskId,
            request = CreateCommentRequestDto(body = body, parentId = parentId)
        )
        withContext(Dispatchers.IO) {
            database.transaction {
                if (created.id != localId) {
                    queries.deleteTaskCommentRow(localId)
                }
                queries.upsertTaskComment(
                    id = created.id,
                    task_id = created.taskId.ifBlank { taskId },
                    author_id = created.authorId,
                    parent_id = created.parentId,
                    body = body,
                    edited_at = created.editedAt,
                    created_at = created.createdAt,
                    updated_at = created.editedAt ?: created.createdAt,
                    deleted_at = created.deletedAt
                )
            }
        }
    }

    internal suspend fun pushQueuedCommentDelete(commentId: String) {
        val session = authRepository.session.value ?: error("No active session")
        apiClient.deleteComment(session.serverUrl, session.bearerToken, commentId)
    }

    internal suspend fun saveLocal(item: TaskCommentItem) = withContext(Dispatchers.IO) {
        queries.upsertTaskComment(
            id = item.id,
            task_id = item.taskId,
            author_id = item.authorId,
            parent_id = item.parentId,
            body = item.body,
            edited_at = item.editedAt,
            created_at = item.createdAt,
            updated_at = item.updatedAt,
            deleted_at = item.deletedAt
        )
    }

    private fun TaskComments.toDomain(): TaskCommentItem = TaskCommentItem(
        id = id,
        taskId = task_id,
        authorId = author_id,
        parentId = parent_id,
        body = body,
        editedAt = edited_at,
        createdAt = created_at,
        updatedAt = updated_at,
        deletedAt = deleted_at
    )
}
