package com.redpandaium.doflow.domain.model

data class ProjectItem(
    val id: String,
    val name: String,
    val description: String = "",
    val colorHex: String = "#2564CF",
    val iconName: String = "list",
    val position: Double = 0.0,
    val archived: Boolean = false,
    val status: String = "active",
    val parentId: String? = null,
    val workspaceId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val activeTaskCount: Int = 0,
    val isVault: Boolean = false,
    val isVaultLocked: Boolean = false
)
