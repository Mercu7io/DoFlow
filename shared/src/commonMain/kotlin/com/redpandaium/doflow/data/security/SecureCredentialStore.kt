package com.redpandaium.doflow.data.security

import com.redpandaium.doflow.domain.model.AuthMode
import kotlinx.serialization.Serializable

@Serializable
data class StoredCredentialsPayload(
    val serverUrl: String,
    val authMode: AuthMode,
    val bearerToken: String,
    val usernameOrEmail: String? = null,
    val password: String? = null,
    val authenticatedAt: Long = 0L,
    val e2eeAccountKeyB64: String? = null
)

interface SecureCredentialStore {
    suspend fun saveCredentials(payload: StoredCredentialsPayload)
    suspend fun loadCredentials(): StoredCredentialsPayload?
    suspend fun clearCredentials()
}

expect class PlatformSecureCredentialStore : SecureCredentialStore {
    override suspend fun saveCredentials(payload: StoredCredentialsPayload)
    override suspend fun loadCredentials(): StoredCredentialsPayload?
    override suspend fun clearCredentials()
}
