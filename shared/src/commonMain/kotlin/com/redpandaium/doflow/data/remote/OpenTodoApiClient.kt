package com.redpandaium.doflow.data.remote

import com.redpandaium.doflow.data.remote.dto.CalendarEventsResponseDto
import com.redpandaium.doflow.data.remote.dto.CreateCommentRequestDto
import com.redpandaium.doflow.data.remote.dto.CreateLinkAttachmentRequestDto
import com.redpandaium.doflow.data.remote.dto.CreateTimeEntryRequestDto
import com.redpandaium.doflow.data.remote.dto.CreateTokenRequestDto
import com.redpandaium.doflow.data.remote.dto.CreateTokenResponseDto
import com.redpandaium.doflow.data.remote.dto.CustomFieldsListResponseDto
import com.redpandaium.doflow.data.remote.dto.EncryptionKeysResponseDto
import com.redpandaium.doflow.data.remote.dto.HealthResponseDto
import com.redpandaium.doflow.data.remote.dto.LabelsListResponseDto
import com.redpandaium.doflow.data.remote.dto.LoginRequestDto
import com.redpandaium.doflow.data.remote.dto.LoginResponseDto
import com.redpandaium.doflow.data.remote.dto.MeResponseDto
import com.redpandaium.doflow.data.remote.dto.OpenTodoErrorEnvelope
import com.redpandaium.doflow.data.remote.dto.ProjectMembersResponseDto
import com.redpandaium.doflow.data.remote.dto.ProjectsListResponseDto
import com.redpandaium.doflow.data.remote.dto.RemindersListResponseDto
import com.redpandaium.doflow.data.remote.dto.SavedViewsListResponseDto
import com.redpandaium.doflow.data.remote.dto.SectionsListResponseDto
import com.redpandaium.doflow.data.remote.dto.SyncEventCursorPayload
import com.redpandaium.doflow.data.remote.dto.SyncRequestDto
import com.redpandaium.doflow.data.remote.dto.SyncResponseDto
import com.redpandaium.doflow.data.remote.dto.TaskAttachmentDto
import com.redpandaium.doflow.data.remote.dto.TaskAttachmentEnvelopeDto
import com.redpandaium.doflow.data.remote.dto.TaskAttachmentsResponseDto
import com.redpandaium.doflow.data.remote.dto.TaskCommentDto
import com.redpandaium.doflow.data.remote.dto.TaskCommentsResponseDto
import com.redpandaium.doflow.data.remote.dto.TasksListResponseDto
import com.redpandaium.doflow.data.remote.dto.TimeEntryDto
import com.redpandaium.doflow.data.remote.dto.UserDto
import com.redpandaium.doflow.data.remote.dto.WorkspacesListResponseDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line

class OpenTodoApiException(
    val statusCode: Int,
    val errorCode: String,
    override val message: String
) : Exception(message)

data class CredentialLoginResult(
    val bearerToken: String,
    val user: UserDto?
)

class OpenTodoApiClient(
    private val httpClient: HttpClient
) {
    private fun baseApiUrl(serverUrl: String): String {
        val clean = serverUrl.trim().trimEnd('/')
        return if (clean.endsWith("/api/v1", ignoreCase = true)) clean else "$clean/api/v1"
    }

    suspend fun getHealth(serverUrl: String): HealthResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/health")
        return parseOrThrow(response)
    }

    /**
     * Authenticates with OpenTodo using email/username + password via `/api/v1/auth/login`.
     * Supports both direct JWT/token responses and OpenTodo's standard cookie -> `/api/v1/tokens` flow.
     */
    suspend fun loginWithCredentials(
        serverUrl: String,
        emailOrUsername: String,
        password: String,
        deviceTokenName: String
    ): CredentialLoginResult {
        val api = baseApiUrl(serverUrl)
        val loginResponse: LoginResponseDto = parseOrThrow(
            httpClient.post("$api/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(LoginRequestDto(email = emailOrUsername, password = password))
            }
        )

        if (loginResponse.mfaRequired) {
            throw OpenTodoApiException(
                statusCode = 403,
                errorCode = "mfa_required",
                message = "Two-factor authentication is enabled on this account; please use a Personal Access Token."
            )
        }

        val directToken = loginResponse.token ?: loginResponse.accessToken
        if (!directToken.isNullOrBlank()) {
            return CredentialLoginResult(bearerToken = directToken, user = loginResponse.user)
        }

        // Standard OpenTodo flow: mint a scoped personal API token using the active session cookie
        val tokenResponse: CreateTokenResponseDto = parseOrThrow(
            httpClient.post("$api/tokens") {
                contentType(ContentType.Application.Json)
                setBody(CreateTokenRequestDto(name = deviceTokenName, scope = "full"))
            }
        )

        val secret = tokenResponse.secret
        if (secret.isNullOrBlank()) {
            throw OpenTodoApiException(
                statusCode = 500,
                errorCode = "missing_token_secret",
                message = "Server did not return a Bearer token secret after login."
            )
        }

        // Best-effort cookie logout so only the scoped Bearer token persists
        runCatching {
            httpClient.post("$api/auth/logout") {
                contentType(ContentType.Application.Json)
            }
        }

        return CredentialLoginResult(bearerToken = secret, user = loginResponse.user)
    }

    suspend fun getMe(serverUrl: String, bearerToken: String): MeResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/me") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchProjects(serverUrl: String, bearerToken: String): ProjectsListResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/projects") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchTasks(
        serverUrl: String,
        bearerToken: String,
        includeDeleted: Boolean = false
    ): TasksListResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/tasks") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
            if (includeDeleted) {
                parameter("include_deleted", "true")
            }
        }
        return parseOrThrow(response)
    }

    suspend fun fetchLabels(serverUrl: String, bearerToken: String): LabelsListResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/labels") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchReminders(serverUrl: String, bearerToken: String): RemindersListResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/reminders") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchCalendarEvents(serverUrl: String, bearerToken: String): CalendarEventsResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/calendar-feeds/events") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun sync(
        serverUrl: String,
        bearerToken: String,
        request: SyncRequestDto
    ): SyncResponseDto {
        val response = httpClient.post("${baseApiUrl(serverUrl)}/sync") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        return parseOrThrow(response)
    }

    suspend fun createTimeEntry(
        serverUrl: String,
        bearerToken: String,
        request: CreateTimeEntryRequestDto
    ): TimeEntryDto {
        val response = httpClient.post("${baseApiUrl(serverUrl)}/time-entries") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        return parseOrThrow(response)
    }

    suspend fun getEncryptionKeys(serverUrl: String, bearerToken: String): EncryptionKeysResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/encryption/keys") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchSections(serverUrl: String, bearerToken: String): SectionsListResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/sections") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchViews(serverUrl: String, bearerToken: String): SavedViewsListResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/views") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchFields(serverUrl: String, bearerToken: String): CustomFieldsListResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/fields") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchWorkspaces(serverUrl: String, bearerToken: String): WorkspacesListResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/workspaces") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchProjectMembers(
        serverUrl: String,
        bearerToken: String,
        projectId: String
    ): ProjectMembersResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/projects/$projectId/members") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun fetchTaskComments(
        serverUrl: String,
        bearerToken: String,
        taskId: String
    ): TaskCommentsResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/tasks/$taskId/comments") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        return parseOrThrow(response)
    }

    suspend fun createTaskComment(
        serverUrl: String,
        bearerToken: String,
        taskId: String,
        request: CreateCommentRequestDto
    ): TaskCommentDto {
        val response = httpClient.post("${baseApiUrl(serverUrl)}/tasks/$taskId/comments") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        return parseOrThrow(response)
    }

    suspend fun deleteComment(serverUrl: String, bearerToken: String, commentId: String) {
        val response = httpClient.delete("${baseApiUrl(serverUrl)}/comments/$commentId") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        if (!response.status.isSuccess()) {
            parseOrThrow<Unit>(response)
        }
    }

    suspend fun fetchTaskAttachments(
        serverUrl: String,
        bearerToken: String,
        taskId: String
    ): TaskAttachmentsResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/tasks/$taskId/attachments") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        if (!response.status.isSuccess()) {
            parseOrThrow<Unit>(response)
        }
        val rawBody = runCatching { response.bodyAsText() }.getOrDefault("").trim()
        if (rawBody.isEmpty()) return TaskAttachmentsResponseDto()
        return if (rawBody.startsWith("[")) {
            val list = runCatching {
                HttpClientFactory.json.decodeFromString<List<TaskAttachmentDto>>(rawBody)
            }.getOrDefault(emptyList())
            TaskAttachmentsResponseDto(attachments = list)
        } else {
            runCatching {
                HttpClientFactory.json.decodeFromString<TaskAttachmentsResponseDto>(rawBody)
            }.getOrElse {
                val single = runCatching {
                    HttpClientFactory.json.decodeFromString<TaskAttachmentEnvelopeDto>(rawBody).attachment
                }.getOrNull()
                TaskAttachmentsResponseDto(attachments = listOfNotNull(single))
            }
        }
    }

    suspend fun createLinkAttachment(
        serverUrl: String,
        bearerToken: String,
        taskId: String,
        request: CreateLinkAttachmentRequestDto
    ): TaskAttachmentDto {
        val response = httpClient.post("${baseApiUrl(serverUrl)}/tasks/$taskId/attachments") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        return parseAttachmentOrEnvelope(response)
    }

    suspend fun uploadFileAttachment(
        serverUrl: String,
        bearerToken: String,
        taskId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): TaskAttachmentDto {
        val response = httpClient.post("${baseApiUrl(serverUrl)}/tasks/$taskId/attachments") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
            headers.remove(HttpHeaders.ContentType)
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append(
                            key = "file",
                            value = bytes,
                            headers = Headers.build {
                                append(HttpHeaders.ContentDisposition, "filename=\"${fileName.replace("\"", "_")}\"")
                                append(HttpHeaders.ContentType, mimeType.ifBlank { "application/octet-stream" })
                            }
                        )
                    }
                )
            )
        }
        return parseAttachmentOrEnvelope(response)
    }

    private suspend fun parseAttachmentOrEnvelope(response: HttpResponse): TaskAttachmentDto {
        if (!response.status.isSuccess()) {
            parseOrThrow<Unit>(response)
        }
        val rawBody = runCatching { response.bodyAsText() }.getOrDefault("").trim()
        if (rawBody.isEmpty()) return TaskAttachmentDto()
        val unwrapped = runCatching {
            HttpClientFactory.json.decodeFromString<TaskAttachmentEnvelopeDto>(rawBody).attachment
        }.getOrNull()
        if (unwrapped != null && unwrapped.id.isNotBlank()) return unwrapped
        return runCatching {
            HttpClientFactory.json.decodeFromString<TaskAttachmentDto>(rawBody)
        }.getOrDefault(TaskAttachmentDto())
    }

    suspend fun downloadAttachmentContent(
        serverUrl: String,
        bearerToken: String,
        attachmentId: String
    ): ByteArray {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/attachments/$attachmentId/content") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        if (!response.status.isSuccess()) {
            parseOrThrow<Unit>(response)
        }
        return response.bodyAsBytes()
    }

    suspend fun deleteAttachment(serverUrl: String, bearerToken: String, attachmentId: String) {
        val response = httpClient.delete("${baseApiUrl(serverUrl)}/attachments/$attachmentId") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
        }
        if (!response.status.isSuccess()) {
            parseOrThrow<Unit>(response)
        }
    }

    /**
     * Connects to OpenTodo's SSE stream (`GET /api/v1/sync/events?device=<id>`).
     * Emits remote cursor updates from `event: ops` / `data: {"cursor":...}` lines until disconnected.
     */
    suspend fun streamSyncEvents(
        serverUrl: String,
        bearerToken: String,
        deviceId: String,
        onCursorEvent: suspend (Long) -> Unit
    ) {
        httpClient.prepareGet("${baseApiUrl(serverUrl)}/sync/events") {
            parameter("device", deviceId)
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
            header(HttpHeaders.Accept, "text/event-stream")
            header(HttpHeaders.CacheControl, "no-cache")
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = 60_000L
            }
        }.execute { response ->
            if (!response.status.isSuccess()) {
                parseOrThrow<Unit>(response)
            }
            val channel = response.bodyAsChannel()
            var currentEvent = ""
            while (true) {
                val line = channel.readUTF8Line() ?: break
                when {
                    line.isEmpty() -> currentEvent = ""
                    line.startsWith(":") -> Unit // server ping heartbeat every ~25s
                    line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                    line.startsWith("data:") -> {
                        val payload = line.removePrefix("data:").trim()
                        if (currentEvent.isEmpty() || currentEvent == "ops") {
                            val parsed = runCatching {
                                HttpClientFactory.json.decodeFromString<SyncEventCursorPayload>(payload)
                            }.getOrNull()
                            if (parsed != null && parsed.cursor > 0L) {
                                onCursorEvent(parsed.cursor)
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend inline fun <reified T> parseOrThrow(response: HttpResponse): T {
        if (response.status.isSuccess()) {
            return response.body()
        }
        val rawBody = runCatching { response.bodyAsText() }.getOrDefault("")
        val parsed = runCatching {
            HttpClientFactory.json.decodeFromString<OpenTodoErrorEnvelope>(rawBody)
        }.getOrNull()
        val code = parsed?.error?.code ?: "http_${response.status.value}"
        val msg = parsed?.error?.message?.takeIf { it.isNotBlank() }
            ?: "HTTP ${response.status.value}: ${response.status.description}"
        throw OpenTodoApiException(response.status.value, code, msg)
    }
}
