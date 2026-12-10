package com.redpandaium.doflow.domain.model

data class ProjectMemberItem(
    val projectId: String,
    val userId: String,
    val name: String,
    val email: String = "",
    val role: String = "member",
    val updatedAt: Long = 0L
)
