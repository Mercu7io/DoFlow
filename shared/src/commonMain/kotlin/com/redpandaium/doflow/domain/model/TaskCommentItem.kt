package com.redpandaium.doflow.domain.model

data class TaskCommentItem(
    val id: String,
    val taskId: String,
    val authorId: String = "",
    val parentId: String? = null,
    val body: String,
    val editedAt: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)
