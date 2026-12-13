package com.redpandaium.doflow.data.sync

import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.domain.validation.InputValidators
import com.redpandaium.doflow.domain.validation.ValidationResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class WearCompanionAuthPayload(
    val version: Int = WearCompanionProtocol.CURRENT_VERSION,
    val serverUrl: String,
    val authMode: AuthMode,
    val bearerToken: String,
    val usernameOrEmail: String? = null,
    val userId: String? = null,
    val userName: String? = null,
    val e2eeKeyB64: String? = null,
    val defaultListId: String = "smart:my_day",
    val updatedAt: Long = 0L
)

/**
 * Shared Wearable Data Layer contract between :androidApp (phone) and :wearApp (watch).
 * Never serializes raw passwords or exposes tokens in redacted log summaries.
 */
object WearCompanionProtocol {
    const val CURRENT_VERSION = 1
    const val PATH_AUTH_SYNC = "/doflow/auth/sync"
    const val PATH_AUTH_DATA = "/doflow/auth/payload"
    const val PATH_AUTH_CLEAR = "/doflow/auth/clear"
    const val PATH_AUTH_REQUEST = "/doflow/auth/request"
    const val PATH_TRIGGER_SYNC = "/doflow/tasks/trigger_sync"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(payload: WearCompanionAuthPayload): ByteArray? {
        val cleanUrl = validatePayloadFields(payload) ?: return null
        val normalized = payload.copy(serverUrl = cleanUrl, version = CURRENT_VERSION)
        return json.encodeToString(normalized).encodeToByteArray()
    }

    fun decode(bytes: ByteArray): WearCompanionAuthPayload? = runCatching {
        if (bytes.isEmpty() || bytes.size > MAX_PAYLOAD_BYTES) return null
        val parsed = json.decodeFromString<WearCompanionAuthPayload>(bytes.decodeToString())
        if (parsed.version !in 1..CURRENT_VERSION) return null
        val cleanUrl = validatePayloadFields(parsed) ?: return null
        parsed.copy(serverUrl = cleanUrl)
    }.getOrNull()

    fun redactedSummary(payload: WearCompanionAuthPayload): String =
        "WearCompanionAuthPayload(v=${payload.version}, server=${payload.serverUrl}, mode=${payload.authMode}, hasE2ee=${!payload.e2eeKeyB64.isNullOrBlank()})"

    private fun validatePayloadFields(payload: WearCompanionAuthPayload): String? {
        return when (val res = InputValidators.validatePatAuth(payload.serverUrl, payload.bearerToken)) {
            is ValidationResult.Valid -> res.value.serverUrl
            is ValidationResult.Invalid -> null
        }
    }

    private const val MAX_PAYLOAD_BYTES = 32 * 1024
}
