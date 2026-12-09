package com.redpandaium.doflow.domain.model

data class SubtaskItem(
    val id: String,
    val taskId: String,
    val title: String,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val position: Double = 0.0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)
