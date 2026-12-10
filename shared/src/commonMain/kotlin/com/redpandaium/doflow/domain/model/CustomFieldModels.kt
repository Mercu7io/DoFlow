package com.redpandaium.doflow.domain.model

enum class CustomFieldType(val wireName: String) {
    TEXT("text"),
    NUMBER("number"),
    DATE("date"),
    CHOICE("choice"),
    LINK("link"),
    CHECKBOX("checkbox");

    companion object {
        fun fromWire(value: String?): CustomFieldType =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: TEXT
    }
}

data class CustomFieldDefinitionItem(
    val id: String,
    val projectId: String = "",
    val workspaceId: String? = null,
    val name: String,
    val type: CustomFieldType = CustomFieldType.TEXT,
    val optionsText: String = "",
    val position: Double = 0.0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
) {
    val optionsList: List<String>
        get() = optionsText.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
}

data class TaskCustomFieldValueItem(
    val taskId: String,
    val fieldId: String,
    val value: String,
    val updatedAt: Long = 0L
)
