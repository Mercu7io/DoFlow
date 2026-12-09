package com.redpandaium.doflow.data.remote

import com.redpandaium.doflow.data.remote.dto.CalendarEventsResponseDto
import com.redpandaium.doflow.data.remote.dto.CreateTimeEntryRequestDto
import com.redpandaium.doflow.data.remote.dto.CreateTokenRequestDto
import com.redpandaium.doflow.data.remote.dto.CreateTokenResponseDto
import com.redpandaium.doflow.data.remote.dto.HealthResponseDto
import com.redpandaium.doflow.data.remote.dto.LabelsListResponseDto
import com.redpandaium.doflow.data.remote.dto.LoginRequestDto
import com.redpandaium.doflow.data.remote.dto.LoginResponseDto
import com.redpandaium.doflow.data.remote.dto.MeResponseDto
import com.redpandaium.doflow.data.remote.dto.OpenTodoErrorEnvelope
import com.redpandaium.doflow.data.remote.dto.ProjectsListResponseDto
import com.redpandaium.doflow.data.remote.dto.RemindersListResponseDto
import com.redpandaium.doflow.data.remote.dto.SyncRequestDto
import com.redpandaium.doflow.data.remote.dto.SyncResponseDto
import com.redpandaium.doflow.data.remote.dto.TasksListResponseDto
import com.redpandaium.doflow.data.remote.dto.TimeEntryDto
import com.redpandaium.doflow.data.remote.dto.UserDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess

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

    suspend fun fetchTasks(serverUrl: String, bearerToken: String): TasksListResponseDto {
        val response = httpClient.get("${baseApiUrl(serverUrl)}/tasks") {
            header(HttpHeaders.Authorization, "Bearer $bearerToken")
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
