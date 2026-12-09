package com.redpandaium.doflow.ui.viewmodel

import com.redpandaium.doflow.data.repository.AuthActionResult
import com.redpandaium.doflow.data.repository.AuthRepository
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
    private val syncEngine: DeltaSyncEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val session = authRepository.session

    init {
        scope.launch {
            authRepository.session.value?.let { existing ->
                _uiState.value = _uiState.value.copy(
                    authMode = existing.authMode,
                    serverUrl = existing.serverUrl,
                    emailOrUsername = existing.user?.email.orEmpty()
                )
            }
        }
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
        val url = _uiState.value.serverUrl
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, healthResult = null, remoteError = null)
            val result = authRepository.testConnection(url)
            _uiState.value = _uiState.value.copy(isLoading = false, healthResult = result)
        }
    }

    fun signIn(onSuccess: () -> Unit = {}) {
        val current = _uiState.value
        scope.launch {
            _uiState.value = current.copy(isLoading = true, validationError = null, remoteError = null)
            val result = when (current.authMode) {
                AuthMode.CREDENTIALS -> authRepository.loginWithCredentials(
                    serverUrl = current.serverUrl,
                    emailOrUsername = current.emailOrUsername,
                    password = current.password
                )
                AuthMode.PERSONAL_ACCESS_TOKEN -> authRepository.loginWithPat(
                    serverUrl = current.serverUrl,
                    token = current.patToken
                )
            }
            when (result) {
                is AuthActionResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        password = "",
                        patToken = "",
                        validationError = null,
                        remoteError = null
                    )
                    launch { syncEngine.syncNow(forceFullResync = true) }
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

    fun signOut() {
        scope.launch {
            authRepository.logout()
        }
    }

    fun clear() {
        scope.cancel()
    }
}
