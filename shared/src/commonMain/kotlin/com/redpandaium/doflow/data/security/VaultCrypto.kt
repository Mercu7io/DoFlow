package com.redpandaium.doflow.data.security

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@Serializable
data class VaultMetadataPayload(
    val v: Int = 1,
    val kdf: String = "pbkdf2-sha256",
    val iter: Int = VaultCrypto.DEFAULT_ITERATIONS,
    val salt: String,
    val check: String
)

data class CreatedVault(
    val metadataString: String,
    val key: ByteArray
)

/**
 * Pure-Kotlin per-list password encryption (`dfvault:v1:`) reusing [PlatformE2eeCrypto].
 *
 * - Metadata stored inside `project.description` (`dfvault:meta:v1:<b64url json>`) syncs
 *   across OpenTodo devices automatically with zero server changes.
 * - Field ciphertexts (`dfvault:v1:<b64url(nonce12 || AES-256-GCM)>`) bind entity, ID, and
 *   field via AAD so ciphertexts cannot be swapped between items or decoded by other apps.
 */
@OptIn(ExperimentalEncodingApi::class)
object VaultCrypto {
    const val META_PREFIX = "dfvault:meta:v1:"
    const val FIELD_PREFIX = "dfvault:v1:"
    const val PLACEHOLDER = "Locked item"
    const val KEY_BYTES = 32
    const val DEFAULT_ITERATIONS = 600_000
    const val MIN_ITERATIONS = 600_000
    const val MAX_ITERATIONS = 10_000_000
    const val MIN_PASSWORD_LENGTH = 6
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val CHECK_MARKER = "doflow-vault-ok"

    private val json = Json { ignoreUnknownKeys = true }
    private val urlEncoder = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    private val urlDecoder = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

    fun isVaultMetadata(description: String?): Boolean =
        description != null && description.trimStart().startsWith(META_PREFIX)

    fun isVaultCiphertext(value: String?): Boolean =
        value != null && value.startsWith(FIELD_PREFIX)

    fun parseMetadata(description: String?): VaultMetadataPayload? {
        if (!isVaultMetadata(description)) return null
        val encoded = description!!.trim().removePrefix(META_PREFIX)
        val rawBytes = runCatching { urlDecoder.decode(encoded) }.getOrNull() ?: return null
        val payload = runCatching {
            json.decodeFromString<VaultMetadataPayload>(rawBytes.decodeToString())
        }.getOrNull() ?: return null
        if (payload.v != 1 || payload.kdf != "pbkdf2-sha256") return null
        if (payload.iter !in MIN_ITERATIONS..MAX_ITERATIONS) return null
        return payload
    }

    fun createVault(
        projectId: String,
        password: String,
        iterations: Int = DEFAULT_ITERATIONS
    ): CreatedVault {
        val normalized = PlatformE2eeCrypto.normalizeNfc(password)
        require(normalized.length >= MIN_PASSWORD_LENGTH) { "Vault password must be at least $MIN_PASSWORD_LENGTH characters." }
        val safeIter = iterations.coerceIn(MIN_ITERATIONS, MAX_ITERATIONS)
        val salt = PlatformE2eeCrypto.secureRandomBytes(SALT_BYTES)
        val key = PlatformE2eeCrypto.pbkdf2Sha256(normalized, salt, safeIter, KEY_BYTES)
        val checkToken = sealField(key, "vault", projectId, "check", CHECK_MARKER)
        val meta = VaultMetadataPayload(
            v = 1,
            kdf = "pbkdf2-sha256",
            iter = safeIter,
            salt = urlEncoder.encode(salt),
            check = checkToken
        )
        val metaString = META_PREFIX + urlEncoder.encode(json.encodeToString(meta).encodeToByteArray())
        return CreatedVault(metadataString = metaString, key = key)
    }

    fun unlockVault(projectId: String, metadataString: String?, password: String): ByteArray? {
        val meta = parseMetadata(metadataString) ?: return null
        val salt = runCatching { urlDecoder.decode(meta.salt) }.getOrNull() ?: return null
        val normalized = PlatformE2eeCrypto.normalizeNfc(password)
        val key = runCatching {
            PlatformE2eeCrypto.pbkdf2Sha256(normalized, salt, meta.iter, KEY_BYTES)
        }.getOrNull() ?: return null
        val marker = openField(key, "vault", projectId, "check", meta.check)
        if (marker != CHECK_MARKER) {
            key.fill(0)
            return null
        }
        return key
    }

    fun sealField(
        key: ByteArray,
        entity: String,
        entityId: String,
        field: String,
        plaintext: String
    ): String {
        require(key.size == KEY_BYTES) { "Vault key must be 32 bytes." }
        if (isVaultCiphertext(plaintext)) return plaintext
        val nonce = PlatformE2eeCrypto.secureRandomBytes(NONCE_BYTES)
        val aad = aadBytes(entity, entityId, field)
        val encrypted = PlatformE2eeCrypto.aesGcmEncrypt(key, nonce, plaintext.encodeToByteArray(), aad)
        val combined = ByteArray(nonce.size + encrypted.size)
        nonce.copyInto(combined, 0)
        encrypted.copyInto(combined, nonce.size)
        return FIELD_PREFIX + urlEncoder.encode(combined)
    }

    fun openField(
        key: ByteArray,
        entity: String,
        entityId: String,
        field: String,
        value: String
    ): String? {
        if (key.size != KEY_BYTES || !isVaultCiphertext(value)) return null
        val body = runCatching { urlDecoder.decode(value.removePrefix(FIELD_PREFIX)) }.getOrNull() ?: return null
        if (body.size <= NONCE_BYTES + 16) return null
        val nonce = body.copyOfRange(0, NONCE_BYTES)
        val cipherAndTag = body.copyOfRange(NONCE_BYTES, body.size)
        return runCatching {
            PlatformE2eeCrypto.aesGcmDecrypt(key, nonce, cipherAndTag, aadBytes(entity, entityId, field))
                .decodeToString()
        }.getOrNull()
    }

    fun encodeKeyBase64(key: ByteArray): String = urlEncoder.encode(key)

    fun decodeKeyBase64(encoded: String?): ByteArray? {
        if (encoded.isNullOrBlank()) return null
        return runCatching { urlDecoder.decode(encoded) }.getOrNull()?.takeIf { it.size == KEY_BYTES }
    }

    private fun aadBytes(entity: String, entityId: String, field: String): ByteArray =
        "$entity\u0000$entityId\u0000$field".encodeToByteArray()
}
