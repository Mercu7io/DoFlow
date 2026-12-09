package com.redpandaium.doflow.domain.model

data class TaskItem(
    val id: String,
    val projectId: String? = null,
    val sectionId: String? = null,
    val title: String,
    val description: String = "",
    val priority: Int = 4,
    val isImportant: Boolean = false,
    val isMyDay: Boolean = false,
    val myDayDate: String? = null,
    val dueDate: String? = null,
    val dueTime: String? = null,
    val dueTz: String? = null,
    val startDate: String? = null,
    val deadline: String? = null,
    val reminderAt: Long? = null,
    val reminderId: String? = null,
    val recurrence: String? = null,
    val assigneeId: String? = null,
    val estimateMinutes: Int? = null,
    val calendarEventUid: String? = null,
    val calendarSubscriptionId: String? = null,
    val calendarEventSummary: String? = null,
    val position: Double = 0.0,
    val completedAt: Long? = null,
    val completedBy: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val syncDirty: Boolean = false,
    val subtasks: List<SubtaskItem> = emptyList(),
    val labels: List<LabelItem> = emptyList(),
    val projectName: String? = null,
    val projectColorHex: String? = null
) {
    val isCompleted: Boolean get() = completedAt != null
    val totalSteps: Int get() = subtasks.size
    val completedSteps: Int get() = subtasks.count { it.isCompleted }
    val hasNotes: Boolean get() = description.isNotBlank()
}
