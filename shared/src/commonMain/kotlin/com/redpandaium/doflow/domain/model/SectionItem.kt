package com.redpandaium.doflow.domain.model

data class SectionItem(
    val id: String,
    val projectId: String,
    val name: String,
    val iconName: String? = null,
    val colorHex: String? = null,
    val aisle: String? = null,
    val flowMode: String = "",
    val position: Double = 0.0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)
