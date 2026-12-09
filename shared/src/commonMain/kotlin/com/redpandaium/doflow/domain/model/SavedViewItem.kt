package com.redpandaium.doflow.domain.model

data class SavedViewItem(
    val id: String,
    val name: String,
    val query: String = "",
    val kind: String = "list",
    val iconName: String? = null,
    val colorHex: String = "#2564CF",
    val layout: String = "list",
    val groupBy: String = "none",
    val sortBy: String = "default",
    val sortDir: String = "asc",
    val showCompleted: Boolean = false,
    val pinned: Boolean = false,
    val position: Double = 0.0,
    val workspaceId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)
