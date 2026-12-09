package com.redpandaium.doflow.domain.model

enum class AuthMode {
    CREDENTIALS,
    PERSONAL_ACCESS_TOKEN
}

data class UserProfile(
    val id: String,
    val name: String,
    val email: String,
    val role: String = "member"
)

data class AuthSession(
    val serverUrl: String,
    val authMode: AuthMode,
    val bearerToken: String,
    val user: UserProfile? = null,
    val deviceId: String = "",
    val authenticatedAt: Long = 0L
)
