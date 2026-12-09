package com.redpandaium.doflow.domain.model

data class TaskAttachmentItem(
    val id: String,
    val taskId: String,
    val name: String,
    val kind: String = "file",
    val mime: String = "",
    val url: String = "",
    val size: Long = 0L,
    val sha256: String = "",
    val uploaded: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
) {
    val isLink: Boolean get() = kind.equals("link", ignoreCase = true) || url.startsWith("http", ignoreCase = true)
}
