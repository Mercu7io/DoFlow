package com.redpandaium.doflow.domain.model

data class LabelItem(
    val id: String,
    val name: String,
    val colorHex: String = "#64748B",
    val position: Double = 0.0,
    val workspaceId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)
