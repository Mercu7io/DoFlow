package com.redpandaium.doflow.data.repository

import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.OpenTodoApiException
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.StoredCredentialsPayload
import com.redpandaium.doflow.data.sync.WearCompanionAuthPayload
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.model.AuthSession
import com.redpandaium.doflow.domain.model.ConnectionHealthResult
import com.redpandaium.doflow.domain.model.UserProfile
import com.redpandaium.doflow.domain.validation.InputValidators
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.domain.validation.ValidationResult
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface AuthActionResult {
    data class Success(
        val session: AuthSession,
        val switchedAccount: Boolean = false
    ) : AuthActionResult
    data class ValidationFailed(val errors: List<ValidationError>) : AuthActionResult
    data class RemoteError(val code: String, val message: String) : AuthActionResult
}

class AuthRepository(
    private val apiClient: OpenTodoApiClient,
    private val credentialStore: SecureCredentialStore,
    private val settingsRepository: SettingsRepository,
    private val debugLogRepository: DebugLogRepository
) {
    private val _session = MutableStateFlow<AuthSession?>(null)
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    private val refreshMutex = Mutex()

    suspend fun initialize() {
        val stored = credentialStore.loadCredentials() ?: return
        val cachedUser = settingsRepository.getCachedUserProfile()
        val deviceId = settingsRepository.getOrCreateDeviceId()
        _session.value = AuthSession(
            serverUrl = stored.serverUrl,
            authMode = stored.authMode,
            bearerToken = stored.bearerToken,
            user = cachedUser,
            deviceId = deviceId,
            authenticatedAt = stored.authenticatedAt
        )
    }

    suspend fun loginWithCredentials(
        serverUrl: String,
        emailOrUsername: String,
        password: String
    ): AuthActionResult {
        val validated = InputValidators.validateCredentialsAuth(serverUrl, emailOrUsername, password)
        if (validated is ValidationResult.Invalid) {
            return AuthActionResult.ValidationFailed(validated.errors)
        }
        val input = (validated as ValidationResult.Valid).value
        return try {
            val deviceId = settingsRepository.getOrCreateDeviceId()
            val result = apiClient.loginWithCredentials(
                serverUrl = input.serverUrl,
                emailOrUsername = input.emailOrUsername,
                password = input.password,
                deviceTokenName = "DoFlow@$deviceId"
            )
            val userDto = result.user ?: runCatching {
                apiClient.getMe(input.serverUrl, result.bearerToken).user
            }.getOrNull()
            val profile = userDto?.let {
                UserProfile(id = it.id, name = it.name.ifBlank { input.emailOrUsername }, email = it.email.ifBlank { input.emailOrUsername }, role = it.role)
            } ?: UserProfile(id = "", name = input.emailOrUsername, email = input.emailOrUsername)

            val now = currentEpochMillis()
            val (existingE2eeKey, switchedAccount) = resolveAccountContinuity(
                newServerUrl = input.serverUrl,
                newUserId = profile.id,
                newEmailOrUser = input.emailOrUsername
            )
            if (switchedAccount) {
                settingsRepository.resetSyncState()
            }
            credentialStore.saveCredentials(
                StoredCredentialsPayload(
                    serverUrl = input.serverUrl,
                    authMode = AuthMode.CREDENTIALS,
                    bearerToken = result.bearerToken,
                    usernameOrEmail = input.emailOrUsername,
                    password = input.password,
                    authenticatedAt = now,
                    e2eeAccountKeyB64 = existingE2eeKey
                )
            )
            settingsRepository.saveUserProfile(profile)
            val newSession = AuthSession(
                serverUrl = input.serverUrl,
                authMode = AuthMode.CREDENTIALS,
                bearerToken = result.bearerToken,
                user = profile,
                deviceId = deviceId,
                authenticatedAt = now
            )
            _session.value = newSession
            debugLogRepository.log("INFO", "Auth", "Authenticated via credentials as ${profile.email}")
            AuthActionResult.Success(newSession, switchedAccount = switchedAccount)
        } catch (e: OpenTodoApiException) {
            debugLogRepository.log("ERROR", "Auth", "Credentials login failed (${e.errorCode}): ${e.message}")
            AuthActionResult.RemoteError(e.errorCode, e.message)
        } catch (e: Exception) {
            debugLogRepository.log("ERROR", "Auth", "Credentials login error: ${e.message}")
            AuthActionResult.RemoteError("network_error", e.message ?: "Connection failed")
        }
    }

    suspend fun loginWithPat(
        serverUrl: String,
        token: String
    ): AuthActionResult {
        val validated = InputValidators.validatePatAuth(serverUrl, token)
        if (validated is ValidationResult.Invalid) {
            return AuthActionResult.ValidationFailed(validated.errors)
        }
        val input = (validated as ValidationResult.Valid).value
        return try {
            val deviceId = settingsRepository.getOrCreateDeviceId()
            val me = apiClient.getMe(input.serverUrl, input.token)
            val userDto = me.user
            val profile = userDto?.let {
                UserProfile(id = it.id, name = it.name.ifBlank { it.email }, email = it.email, role = it.role)
            }
            val now = currentEpochMillis()
            val (existingE2eeKey, switchedAccount) = resolveAccountContinuity(
                newServerUrl = input.serverUrl,
                newUserId = profile?.id,
                newEmailOrUser = profile?.email
            )
            if (switchedAccount) {
                settingsRepository.resetSyncState()
            }
            credentialStore.saveCredentials(
                StoredCredentialsPayload(
                    serverUrl = input.serverUrl,
                    authMode = AuthMode.PERSONAL_ACCESS_TOKEN,
                    bearerToken = input.token,
                    usernameOrEmail = profile?.email,
                    password = null,
                    authenticatedAt = now,
                    e2eeAccountKeyB64 = existingE2eeKey
                )
            )
            settingsRepository.saveUserProfile(profile)
            val newSession = AuthSession(
                serverUrl = input.serverUrl,
                authMode = AuthMode.PERSONAL_ACCESS_TOKEN,
                bearerToken = input.token,
                user = profile,
                deviceId = deviceId,
                authenticatedAt = now
            )
            _session.value = newSession
            debugLogRepository.log("INFO", "Auth", "Authenticated via PAT (${profile?.email ?: "token"})")
            AuthActionResult.Success(newSession, switchedAccount = switchedAccount)
        } catch (e: OpenTodoApiException) {
            debugLogRepository.log("ERROR", "Auth", "PAT login failed (${e.errorCode}): ${e.message}")
            AuthActionResult.RemoteError(e.errorCode, e.message)
        } catch (e: Exception) {
            debugLogRepository.log("ERROR", "Auth", "PAT login error: ${e.message}")
            AuthActionResult.RemoteError("network_error", e.message ?: "Connection failed")
        }
    }

    suspend fun refreshTokenIfPossible(): AuthSession? = refreshMutex.withLock {
        val stored = credentialStore.loadCredentials() ?: return@withLock null
        if (stored.authMode != AuthMode.CREDENTIALS ||
            stored.usernameOrEmail.isNullOrBlank() ||
            stored.password.isNullOrBlank()
        ) {
            return@withLock null
        }
        val result = loginWithCredentials(stored.serverUrl, stored.usernameOrEmail, stored.password)
        return@withLock if (result is AuthActionResult.Success) {
            debugLogRepository.log("INFO", "Auth", "Automatically refreshed OpenTodo session token")
            result.session
        } else {
            null
        }
    }

    suspend fun testConnection(serverUrl: String): ConnectionHealthResult {
        val cleanUrl = InputValidators.normalizeServerUrl(serverUrl)
        if (cleanUrl.isBlank()) {
            return ConnectionHealthResult(healthy = false, message = "Invalid server URL")
        }
        return try {
            val health = apiClient.getHealth(cleanUrl)
            val activeSession = _session.value
            val userEmail = if (activeSession != null && activeSession.serverUrl == cleanUrl) {
                runCatching { apiClient.getMe(cleanUrl, activeSession.bearerToken).user?.email }.getOrNull()
            } else null
            ConnectionHealthResult(
                healthy = health.status.equals("ok", ignoreCase = true) || health.version.isNotBlank(),
                serverVersion = health.version,
                authenticatedUserEmail = userEmail,
                message = "OK (${health.version})"
            )
        } catch (e: Exception) {
            ConnectionHealthResult(
                healthy = false,
                message = e.message ?: "Unable to reach server"
            )
        }
    }

    suspend fun getStoredUsernameHint(): String? =
        credentialStore.loadCredentials()?.usernameOrEmail?.takeIf { it.isNotBlank() }

    suspend fun getStoredE2eeKeyB64(): String? = credentialStore.loadCredentials()?.e2eeAccountKeyB64

    suspend fun saveStoredE2eeKeyB64(keyB64: String?) {
        val current = credentialStore.loadCredentials() ?: return
        credentialStore.saveCredentials(current.copy(e2eeAccountKeyB64 = keyB64))
    }

    suspend fun exportWearCompanionPayload(): WearCompanionAuthPayload? {
        val stored = credentialStore.loadCredentials() ?: return null
        if (stored.bearerToken.isBlank() || stored.serverUrl.isBlank()) return null
        val profile = settingsRepository.getCachedUserProfile()
        val settings = settingsRepository.getSettings()
        return WearCompanionAuthPayload(
            serverUrl = stored.serverUrl,
            authMode = stored.authMode,
            bearerToken = stored.bearerToken,
            usernameOrEmail = stored.usernameOrEmail,
            userId = profile?.id?.takeIf { it.isNotBlank() },
            userName = profile?.name?.takeIf { it.isNotBlank() },
            e2eeKeyB64 = stored.e2eeAccountKeyB64,
            defaultListId = settings.defaultListId,
            updatedAt = currentEpochMillis()
        )
    }

    suspend fun applyWearCompanionPayload(payload: WearCompanionAuthPayload): Boolean {
        val (_, switchedAccount) = resolveAccountContinuity(
            newServerUrl = payload.serverUrl,
            newUserId = payload.userId,
            newEmailOrUser = payload.usernameOrEmail
        )
        if (switchedAccount) {
            settingsRepository.resetSyncState()
        }
        val deviceId = settingsRepository.getOrCreateDeviceId()
        val now = currentEpochMillis()
        credentialStore.saveCredentials(
            StoredCredentialsPayload(
                serverUrl = payload.serverUrl,
                authMode = payload.authMode,
                bearerToken = payload.bearerToken,
                usernameOrEmail = payload.usernameOrEmail,
                authenticatedAt = payload.updatedAt.takeIf { it > 0L } ?: now,
                e2eeAccountKeyB64 = payload.e2eeKeyB64
            )
        )
        val profile = UserProfile(
            id = payload.userId.orEmpty(),
            name = payload.userName ?: payload.usernameOrEmail.orEmpty(),
            email = payload.usernameOrEmail.orEmpty()
        )
        settingsRepository.saveUserProfile(profile)
        _session.value = AuthSession(
            serverUrl = payload.serverUrl,
            authMode = payload.authMode,
            bearerToken = payload.bearerToken,
            user = profile,
            deviceId = deviceId,
            authenticatedAt = now
        )
        return switchedAccount
    }

    suspend fun logout() {
        credentialStore.clearCredentials()
        settingsRepository.saveUserProfile(null)
        settingsRepository.resetSyncState()
        _session.value = null
        debugLogRepository.log("INFO", "Auth", "Signed out and cleared encrypted credentials")
    }

    /**
     * Checks whether the new sign-in targets a different server or user than any stored
     * session so we never carry over stale E2EE keys or sync cursors across accounts.
     */
    private suspend fun resolveAccountContinuity(
        newServerUrl: String,
        newUserId: String?,
        newEmailOrUser: String?
    ): Pair<String?, Boolean> {
        val previous = credentialStore.loadCredentials() ?: return null to false
        val previousProfile = settingsRepository.getCachedUserProfile()
        val sameServer = previous.serverUrl.trim().trimEnd('/')
            .equals(newServerUrl.trim().trimEnd('/'), ignoreCase = true)
        val sameUser = when {
            !previousProfile?.id.isNullOrBlank() && !newUserId.isNullOrBlank() ->
                previousProfile.id == newUserId
            !previous.usernameOrEmail.isNullOrBlank() && !newEmailOrUser.isNullOrBlank() ->
                previous.usernameOrEmail.equals(newEmailOrUser.trim(), ignoreCase = true)
            else -> false
        }
        val sameAccount = sameServer && sameUser
        return if (sameAccount) {
            previous.e2eeAccountKeyB64 to false
        } else {
            null to true
        }
    }
}
