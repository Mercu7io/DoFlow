package com.redpandaium.doflow.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class OpenTodoErrorEnvelope(
    val error: OpenTodoErrorDetail? = null
)

@Serializable
data class OpenTodoErrorDetail(
    val code: String = "unknown",
    val message: String = ""
)

@Serializable
data class HealthResponseDto(
    val status: String = "",
    val version: String = "",
    @SerialName("app_sign_in") val appSignIn: Boolean = false,
    @SerialName("app_sso") val appSso: Boolean = false
)

@Serializable
data class LoginRequestDto(
    val email: String,
    val password: String
)

@Serializable
data class LoginResponseDto(
    val user: UserDto? = null,
    val mfaRequired: Boolean = false,
    val challenge: String? = null,
    val expiresAt: Long? = null,
    val token: String? = null,
    @SerialName("access_token") val accessToken: String? = null
)

@Serializable
data class CreateTokenRequestDto(
    val name: String,
    val scope: String = "full"
)

@Serializable
data class TokenRecordDto(
    val id: String = "",
    val name: String = "",
    val scope: String = "full",
    val createdAt: Long = 0L,
    val lastUsedAt: Long? = null
)

@Serializable
data class CreateTokenResponseDto(
    val token: TokenRecordDto? = null,
    val secret: String? = null
)

@Serializable
data class UserDto(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "member",
    val createdAt: Long = 0L
)

@Serializable
data class MeResponseDto(
    val user: UserDto? = null
)

@Serializable
data class DueDto(
    val date: String,
    val time: String? = null,
    val tz: String? = null
)

@Serializable
data class ProjectDto(
    val id: String,
    val name: String = "",
    val description: String = "",
    val color: String = "#2564CF",
    val icon: String? = null,
    val position: Double = 0.0,
    val archived: Boolean = false,
    val status: String = "active",
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("workspace_id") val workspaceId: String? = null,
    @SerialName("created_at") val createdAt: Long = 0L,
    @SerialName("deleted_at") val deletedAt: Long? = null
)

@Serializable
data class ProjectsListResponseDto(
    val projects: List<ProjectDto> = emptyList()
)

@Serializable
data class TaskDto(
    val id: String,
    val title: String = "",
    val description: String = "",
    @SerialName("project_id") val projectId: String? = null,
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("section_id") val sectionId: String? = null,
    val priority: Int = 4,
    val due: DueDto? = null,
    val start: String? = null,
    val deadline: String? = null,
    val recurrence: String? = null,
    @SerialName("assignee_id") val assigneeId: String? = null,
    @SerialName("estimate_minutes") val estimateMinutes: Int? = null,
    val labels: List<String> = emptyList(),
    val position: Double = 0.0,
    @SerialName("completed_at") val completedAt: Long? = null,
    @SerialName("completed_by") val completedBy: String? = null,
    @SerialName("created_at") val createdAt: Long = 0L,
    @SerialName("deleted_at") val deletedAt: Long? = null
)

@Serializable
data class TasksListResponseDto(
    val tasks: List<TaskDto> = emptyList()
)

@Serializable
data class LabelDto(
    val id: String,
    val name: String = "",
    val color: String = "#64748B",
    val position: Double = 0.0,
    @SerialName("workspace_id") val workspaceId: String? = null,
    @SerialName("created_at") val createdAt: Long = 0L,
    @SerialName("deleted_at") val deletedAt: Long? = null
)

@Serializable
data class LabelsListResponseDto(
    val labels: List<LabelDto> = emptyList()
)

@Serializable
data class ReminderDto(
    val id: String,
    @SerialName("task_id") val taskId: String,
    val kind: String = "absolute",
    @SerialName("fire_at") val fireAt: Long? = null,
    @SerialName("offset_minutes") val offsetMinutes: Int? = null,
    @SerialName("created_at") val createdAt: Long = 0L,
    @SerialName("deleted_at") val deletedAt: Long? = null
)

@Serializable
data class RemindersListResponseDto(
    val reminders: List<ReminderDto> = emptyList()
)

@Serializable
data class SyncOpDto(
    val id: String,
    val entity: String,
    val entityId: String,
    val field: String,
    val value: JsonElement,
    val ts: Long,
    val device: String,
    val actor: String? = null
)

@Serializable
data class SyncRequestDto(
    val cursor: Long,
    val device: String,
    val ops: List<SyncOpDto> = emptyList()
)

@Serializable
data class SyncResponseDto(
    val applied: Int = 0,
    val cursor: Long = 0L,
    val duplicates: Int = 0,
    val generation: String? = null,
    val hasMore: Boolean = false,
    val ops: List<SyncOpDto> = emptyList(),
    val purged: List<String> = emptyList(),
    val rejected: List<JsonElement> = emptyList(),
    val serverTime: Long = 0L
)

@Serializable
data class CreateTimeEntryRequestDto(
    val taskId: String? = null,
    val startedAt: Long,
    val endedAt: Long,
    val note: String? = null
)

@Serializable
data class TimeEntryDto(
    val id: String = "",
    val taskId: String? = null,
    val startedAt: Long = 0L,
    val endedAt: Long? = null,
    val minutes: Int = 0,
    val note: String? = null
)

@Serializable
data class CalendarEventsResponseDto(
    val events: List<CalendarEventDto> = emptyList()
)

@Serializable
data class CalendarEventDto(
    val id: String = "",
    val uid: String = "",
    val subscriptionId: String = "",
    val summary: String = "",
    val allDay: Boolean = false,
    val location: String? = null,
    val start: DueDto? = null,
    val end: DueDto? = null
)
