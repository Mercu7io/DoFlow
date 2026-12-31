package com.redpandaium.doflow.data.security

import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@Serializable
internal data class AppLockRecord(
    val saltB64: String,
    val hashB64: String,
    val iterations: Int = AppLockManager.DEFAULT_ITERATIONS
)

/**
 * Manages full-app password/PIN lock state, salted PBKDF2-SHA-256 verification,
 * exponential failed-attempt cooldown, and background auto-lock timeout tracking.
 */
@OptIn(ExperimentalEncodingApi::class)
class AppLockManager(
    private val blobStore: SecurityBlobStore
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _hasPasswordConfigured = MutableStateFlow(false)
    val hasPasswordConfigured: StateFlow<Boolean> = _hasPasswordConfigured.asStateFlow()

    private val _cooldownUntilMs = MutableStateFlow(0L)
    val cooldownUntilMs: StateFlow<Long> = _cooldownUntilMs.asStateFlow()

    private var failedAttempts: Int = 0
    private var backgroundedAtMs: Long? = null

    suspend fun initialize(appLockEnabled: Boolean) {
        val hasRecord = loadRecord() != null
        _hasPasswordConfigured.value = hasRecord
        _isLocked.value = appLockEnabled && hasRecord
    }

    suspend fun setPassword(rawPassword: String): Boolean {
        val normalized = PlatformE2eeCrypto.normalizeNfc(rawPassword)
        if (normalized.length < MIN_PASSWORD_LENGTH) return false
        val record = withContext(Dispatchers.Default) {
            val salt = PlatformE2eeCrypto.secureRandomBytes(SALT_BYTES)
            val hash = PlatformE2eeCrypto.pbkdf2Sha256(normalized, salt, DEFAULT_ITERATIONS, HASH_BYTES)
            AppLockRecord(
                saltB64 = b64.encode(salt),
                hashB64 = b64.encode(hash),
                iterations = DEFAULT_ITERATIONS
            )
        }
        blobStore.saveBlob(BLOB_KEY_APP_LOCK, json.encodeToString(record))
        _hasPasswordConfigured.value = true
        failedAttempts = 0
        _cooldownUntilMs.value = 0L
        return true
    }

    suspend fun clearPassword() {
        blobStore.removeBlob(BLOB_KEY_APP_LOCK)
        _hasPasswordConfigured.value = false
        _isLocked.value = false
        failedAttempts = 0
        _cooldownUntilMs.value = 0L
    }

    suspend fun verifyPassword(rawPassword: String, nowMs: Long = currentEpochMillis()): Boolean {
        if (nowMs < _cooldownUntilMs.value) return false
        val record = loadRecord() ?: return false
        val normalized = PlatformE2eeCrypto.normalizeNfc(rawPassword)
        val ok = withContext(Dispatchers.Default) {
            val salt = runCatching { b64.decode(record.saltB64) }.getOrNull() ?: return@withContext false
            val expected = runCatching { b64.decode(record.hashB64) }.getOrNull() ?: return@withContext false
            val actual = PlatformE2eeCrypto.pbkdf2Sha256(normalized, salt, record.iterations.coerceIn(100_000, 10_000_000), expected.size)
            constantTimeEquals(expected, actual)
        }
        if (ok) {
            failedAttempts = 0
            _cooldownUntilMs.value = 0L
        } else {
            failedAttempts += 1
            val cooldownSec = cooldownSecondsFor(failedAttempts)
            if (cooldownSec > 0L) {
                _cooldownUntilMs.value = nowMs + cooldownSec * 1_000L
            }
        }
        return ok
    }

    suspend fun unlockWithPassword(rawPassword: String, nowMs: Long = currentEpochMillis()): Boolean {
        val ok = verifyPassword(rawPassword, nowMs)
        if (ok) _isLocked.value = false
        return ok
    }

    fun unlockWithBiometrics() {
        if (_hasPasswordConfigured.value) {
            failedAttempts = 0
            _cooldownUntilMs.value = 0L
            _isLocked.value = false
        }
    }

    fun lockNow() {
        if (_hasPasswordConfigured.value) {
            _isLocked.value = true
        }
    }

    fun onAppBackgrounded(nowMs: Long = currentEpochMillis()) {
        backgroundedAtMs = nowMs
    }

    fun onAppForegrounded(
        appLockEnabled: Boolean,
        timeoutMinutes: Int,
        nowMs: Long = currentEpochMillis()
    ) {
        val bgAt = backgroundedAtMs
        backgroundedAtMs = null
        if (!appLockEnabled || !_hasPasswordConfigured.value || bgAt == null) return
        val timeoutMs = timeoutMinutes.coerceAtLeast(0).toLong() * 60_000L
        if (nowMs - bgAt >= timeoutMs) {
            _isLocked.value = true
        }
    }

    private suspend fun loadRecord(): AppLockRecord? {
        val raw = blobStore.loadBlob(BLOB_KEY_APP_LOCK) ?: return null
        return runCatching { json.decodeFromString<AppLockRecord>(raw) }.getOrNull()
    }

    companion object {
        const val BLOB_KEY_APP_LOCK = "app_lock_record_v1"
        const val DEFAULT_ITERATIONS = 600_000
        const val MIN_PASSWORD_LENGTH = 4
        private const val SALT_BYTES = 16
        private const val HASH_BYTES = 32

        fun cooldownSecondsFor(failedAttempts: Int): Long = when {
            failedAttempts < 5 -> 0L
            failedAttempts == 5 -> 5L
            failedAttempts == 6 -> 15L
            failedAttempts == 7 -> 30L
            else -> 60L
        }

        fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
            if (a.size != b.size) return false
            var diff = 0
            for (i in a.indices) {
                diff = diff or (a[i].toInt() xor b[i].toInt())
            }
            return diff == 0
        }
    }
}
