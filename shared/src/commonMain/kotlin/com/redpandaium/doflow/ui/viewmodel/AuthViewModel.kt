package com.redpandaium.doflow.ui.viewmodel

import com.redpandaium.doflow.data.repository.AuthActionResult
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CacheMaintenanceRepository
import com.redpandaium.doflow.data.repository.E2eeRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.model.ConnectionHealthResult
import com.redpandaium.doflow.domain.validation.ValidationError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class AuthUiState(
    val authMode: AuthMode = AuthMode.CREDENTIALS,
    val serverUrl: String = "",
    val emailOrUsername: String = "",
    val password: String = "",
    val patToken: String = "",
    val isLoading: Boolean = false,
    val validationError: ValidationError? = null,
    val remoteError: String? = null,
    val healthResult: ConnectionHealthResult? = null
)

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val syncEngine: DeltaSyncEngine,
    private val cacheMaintenanceRepository: CacheMaintenanceRepository,
    private val e2eeRepository: E2eeRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val session = authRepository.session

    init {
        scope.launch {
            authRepository.session.collectLatest { existing ->
                if (existing != null) {
                    applySessionPrefill(existing)
                }
            }
        }
    }

    fun syncFromCurrentSession() {
        val existing = authRepository.session.value ?: return
        scope.launch { applySessionPrefill(existing) }
    }

    private suspend fun applySessionPrefill(existing: com.redpandaium.doflow.domain.model.AuthSession) {
        val hintUser = existing.user?.email?.takeIf { it.isNotBlank() }
            ?: existing.user?.name?.takeIf { it.isNotBlank() }
            ?: authRepository.getStoredUsernameHint()
            ?: ""
        _uiState.value = _uiState.value.copy(
            authMode = existing.authMode,
            serverUrl = _uiState.value.serverUrl.ifBlank { existing.serverUrl },
            emailOrUsername = _uiState.value.emailOrUsername.ifBlank { hintUser }
        )
    }

    fun setAuthMode(mode: AuthMode) {
        _uiState.value = _uiState.value.copy(authMode = mode, validationError = null, remoteError = null)
    }

    fun updateServerUrl(value: String) {
        _uiState.value = _uiState.value.copy(serverUrl = value, validationError = null, remoteError = null)
    }

    fun updateEmail(value: String) {
        _uiState.value = _uiState.value.copy(emailOrUsername = value, validationError = null, remoteError = null)
    }

    fun updatePassword(value: String) {
        _uiState.value = _uiState.value.copy(password = value, validationError = null, remoteError = null)
    }

    fun updatePatToken(value: String) {
        _uiState.value = _uiState.value.copy(patToken = value, validationError = null, remoteError = null)
    }

    fun testConnection() {
        val url = com.redpandaium.doflow.domain.validation.InputValidators.normalizeServerUrl(_uiState.value.serverUrl)
        scope.launch {
            _uiState.value = _uiState.value.copy(serverUrl = url, isLoading = true, healthResult = null, remoteError = null)
            val result = authRepository.testConnection(url)
            _uiState.value = _uiState.value.copy(isLoading = false, healthResult = result)
        }
    }

    fun signIn(onSuccess: () -> Unit = {}) {
        val current = _uiState.value
        val normalizedUrl = com.redpandaium.doflow.domain.validation.InputValidators.normalizeServerUrl(current.serverUrl)
        scope.launch {
            _uiState.value = current.copy(serverUrl = normalizedUrl, isLoading = true, validationError = null, remoteError = null)
            val result = when (current.authMode) {
                AuthMode.CREDENTIALS -> authRepository.loginWithCredentials(
                    serverUrl = normalizedUrl,
                    emailOrUsername = current.emailOrUsername,
                    password = current.password
                )
                AuthMode.PERSONAL_ACCESS_TOKEN -> authRepository.loginWithPat(
                    serverUrl = normalizedUrl,
                    token = current.patToken
                )
            }
            when (result) {
                is AuthActionResult.Success -> {
                    if (result.switchedAccount) {
                        e2eeRepository.clearOnLogout()
                    }
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        password = "",
                        patToken = "",
                        validationError = null,
                        remoteError = null
                    )
                    scope.launch { syncEngine.syncNow(forceFullResync = true) }
                    onSuccess()
                }
                is AuthActionResult.ValidationFailed -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        validationError = result.errors.firstOrNull()
                    )
                }
                is AuthActionResult.RemoteError -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        remoteError = result.message
                    )
                }
            }
        }
    }

    fun signOut(clearLocalData: Boolean = true, onCompleted: () -> Unit = {}) {
        scope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                validationError = null,
                remoteError = null,
                healthResult = null
            )
            e2eeRepository.clearOnLogout()
            if (clearLocalData) {
                cacheMaintenanceRepository.clearLocalCache()
            }
            authRepository.logout()
            syncEngine.resetAfterSignOut(clearedCache = clearLocalData)
            _uiState.value = _uiState.value.copy(
                emailOrUsername = if (clearLocalData) "" else _uiState.value.emailOrUsername,
                password = "",
                patToken = "",
                isLoading = false
            )
            onCompleted()
        }
    }

    fun clear() {
        scope.cancel()
    }

    internal suspend fun clearAndJoin() = scope.cancelAndAwaitChildren()
}
