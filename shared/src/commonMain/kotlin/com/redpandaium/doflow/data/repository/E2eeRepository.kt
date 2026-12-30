package com.redpandaium.doflow.data.repository

import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.OpenTodoApiException
import com.redpandaium.doflow.data.security.OpenTodoE2eeCrypto
import com.redpandaium.doflow.domain.model.E2eeKeyRecord
import com.redpandaium.doflow.domain.model.E2eeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Manages OpenTodo End-to-End Encryption (E2EE) key discovery, passphrase/recovery-key
 * unwrapping, hardware/DPAPI key persistence, and transparent field-level seal/open.
 */
class E2eeRepository(
    private val apiClient: OpenTodoApiClient,
    private val authRepository: AuthRepository,
    private val debugLogRepository: DebugLogRepository
) {
    private val _state = MutableStateFlow(E2eeState())
    val state: StateFlow<E2eeState> = _state.asStateFlow()

    @Volatile
    private var accountKey: ByteArray? = null

    suspend fun initializeFromStore() {
        val storedB64 = authRepository.getStoredE2eeKeyB64()
        val decoded = OpenTodoE2eeCrypto.decodeKeyBase64(storedB64)
        accountKey = decoded
        _state.value = _state.value.copy(isUnlocked = decoded != null)
    }

    suspend fun refreshServerKeyRecord(serverUrl: String, bearerToken: String): E2eeKeyRecord? {
        return try {
            val response = apiClient.getEncryptionKeys(serverUrl, bearerToken)
            val record = response.keys
            val enabled = record != null
            if (!enabled && accountKey != null) {
                // OpenTodo v1.34.0 security policy: never silently downgrade an unlocked encrypted client to plaintext
                debugLogRepository.log("WARN", "E2EE", "Server returned no key record while device holds an active key; keeping encryption locked safely.")
                _state.value = _state.value.copy(
                    isEnabledOnServer = true,
                    isUnlocked = true,
                    errorMessage = "Server key record missing; kept device key"
                )
                return _state.value.keyRecord
            }
            _state.value = _state.value.copy(
                isEnabledOnServer = enabled,
                isUnlocked = enabled && accountKey != null,
                keyRecord = record,
                errorMessage = null
            )
            record
        } catch (e: OpenTodoApiException) {
            if ((e.statusCode == 404 || e.errorCode == "encryption_disabled") && accountKey == null) {
                _state.value = _state.value.copy(
                    isEnabledOnServer = false,
                    isUnlocked = false,
                    keyRecord = null,
                    errorMessage = null
                )
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun markEncryptedItemObserved() {
        if (!_state.value.encryptedItemDetected) {
            _state.value = _state.value.copy(encryptedItemDetected = true)
        }
    }

    fun getUnlockedKeyCopy(): ByteArray? = accountKey?.copyOf()

    fun isUnlocked(): Boolean = accountKey != null

    suspend fun unlockWithPassphrase(passphrase: String): Boolean {
        if (passphrase.isBlank()) {
            _state.value = _state.value.copy(errorMessage = "Passphrase is required")
            return false
        }
        return performUnlock { record ->
            OpenTodoE2eeCrypto.unwrapAccountKeyWithPassphrase(record, passphrase)
        }
    }

    suspend fun unlockWithRecoveryKey(recoveryKeyText: String): Boolean {
        if (recoveryKeyText.isBlank()) {
            _state.value = _state.value.copy(errorMessage = "Recovery key is required")
            return false
        }
        return performUnlock { record ->
            OpenTodoE2eeCrypto.unwrapAccountKeyWithRecoveryKey(record, recoveryKeyText)
        }
    }

    suspend fun lock() {
        accountKey?.fill(0)
        accountKey = null
        authRepository.saveStoredE2eeKeyB64(null)
        _state.value = _state.value.copy(isUnlocked = false, errorMessage = null)
    }

    /**
     * Fully resets in-memory and persisted E2EE state on sign-out or account switch
     * so a subsequent account never inherits key records or unlocked keys from an earlier session.
     */
    suspend fun clearOnLogout() {
        accountKey?.fill(0)
        accountKey = null
        authRepository.saveStoredE2eeKeyB64(null)
        _state.value = E2eeState()
    }

    fun decryptField(
        entity: String,
        entityId: String,
        field: String,
        value: String,
        opTimestamp: Long? = null
    ): String {
        if (OpenTodoE2eeCrypto.isCiphertext(value)) {
            markEncryptedItemObserved()
        } else {
            return value
        }
        val key = accountKey ?: return OpenTodoE2eeCrypto.PLACEHOLDER
        val decrypted = if (opTimestamp != null) {
            OpenTodoE2eeCrypto.openAt(key, entity, entityId, field, value, opTimestamp)
        } else {
            OpenTodoE2eeCrypto.open(key, entity, entityId, field, value)
        }
        return decrypted ?: OpenTodoE2eeCrypto.PLACEHOLDER
    }

    fun sealOutboundFieldIfNeeded(
        entity: String,
        entityId: String,
        field: String,
        plaintext: String,
        stamp: Long,
        isSharedScope: Boolean = false
    ): String {
        if (isSharedScope || !_state.value.isEnabledOnServer) return plaintext
        val key = accountKey ?: return plaintext
        if (!OpenTodoE2eeCrypto.isContentField(entity, field)) return plaintext
        return OpenTodoE2eeCrypto.sealV2(key, stamp, entity, entityId, field, plaintext)
    }

    private suspend fun performUnlock(unwrap: (E2eeKeyRecord) -> ByteArray?): Boolean {
        _state.value = _state.value.copy(isUnlocking = true, errorMessage = null)
        return try {
            var record = _state.value.keyRecord
            if (record == null) {
                val session = authRepository.session.value
                if (session != null) {
                    record = refreshServerKeyRecord(session.serverUrl, session.bearerToken)
                }
            }
            if (record == null) {
                _state.value = _state.value.copy(
                    isUnlocking = false,
                    errorMessage = "End-to-end encryption key record not found on server"
                )
                return false
            }
            val unwrapped = withContext(Dispatchers.Default) {
                unwrap(record)
            }
            if (unwrapped == null) {
                _state.value = _state.value.copy(
                    isUnlocking = false,
                    errorMessage = "Incorrect passphrase or recovery key"
                )
                return false
            }
            accountKey = unwrapped
            authRepository.saveStoredE2eeKeyB64(OpenTodoE2eeCrypto.encodeKeyBase64(unwrapped))
            _state.value = _state.value.copy(
                isEnabledOnServer = true,
                isUnlocked = true,
                isUnlocking = false,
                errorMessage = null
            )
            debugLogRepository.log("INFO", "E2EE", "Unlocked OpenTodo end-to-end encryption account key")
            true
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                isUnlocking = false,
                errorMessage = e.message ?: "Failed to unlock encryption key"
            )
            false
        }
    }
}
