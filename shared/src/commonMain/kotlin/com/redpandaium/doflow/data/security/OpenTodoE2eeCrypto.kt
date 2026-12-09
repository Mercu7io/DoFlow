package com.redpandaium.doflow.data.security

import com.redpandaium.doflow.domain.model.E2eeKeyRecord
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Pure Kotlin implementation of OpenTodo's End-to-End Encryption (E2EE) protocol:
 * - Passphrase KDF: PBKDF2-HMAC-SHA-256 on NFC-normalized passphrase (600k..10M iterations)
 * - Recovery key KDF: 56-char Base32 recovery key with 4-char SHA-256 checksum -> HKDF-SHA-256
 * - Key wrapping: RFC 3394 AES Key Wrap / Unwrap
 * - Field envelopes:
 *   - "enc:v1:" + base64url(nonce[12] || AES-256-GCM(plaintext, aad = "$entity\0$id\0$field"))
 *   - "enc:v2:" + base64url(stamp[8 BE] || nonce[12] || AES-256-GCM(plaintext, aadV2))
 */
@OptIn(ExperimentalEncodingApi::class)
object OpenTodoE2eeCrypto {
    const val KEY_BYTES = 32
    private const val NONCE_BYTES = 12
    private const val TAG_BYTES = 16
    private const val V2_HEADER_BYTES = 8
    private const val MIN_V2_BODY = V2_HEADER_BYTES + NONCE_BYTES + TAG_BYTES

    const val PREFIX = "enc:"
    const val PREFIX_V1 = "enc:v1:"
    const val PREFIX_V2 = "enc:v2:"
    const val PLACEHOLDER = "Encrypted item"
    const val KDF_PBKDF2_SHA256 = 1
    const val MIN_ITERATIONS = 600_000
    const val MAX_ITERATIONS = 10_000_000
    const val MAX_STAMP = (1L shl 53) - 1L
    private const val RECOVERY_INFO = "opentodo/e2ee/recovery-kek/v1"

    private val defaultWrapIv = byteArrayOf(
        0xA6.toByte(), 0xA6.toByte(), 0xA6.toByte(), 0xA6.toByte(),
        0xA6.toByte(), 0xA6.toByte(), 0xA6.toByte(), 0xA6.toByte()
    )

    private val urlEncoder = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    private val urlDecoder = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    private val contentFields: Map<String, Set<String>> = mapOf(
        "project" to setOf("name", "description", "notes_doc"),
        "task" to setOf(
            "title", "description", "ical_extra", "notes_doc",
            "habit_tiny", "habit_anchor", "habit_unit",
            "origin", "location", "billing_text", "requester"
        ),
        "section" to setOf("name"),
        "field" to setOf("name", "options"),
        "form" to setOf("name", "fields", "confirmation"),
        "note" to setOf("title", "notes_doc", "description"),
        "label" to setOf("name"),
        "view" to setOf("name", "query"),
        "comment" to setOf("body", "guest_name"),
        "attachment" to setOf("name", "mime", "url"),
        "time_entry" to setOf("note"),
        "rule" to setOf("name"),
        "frame" to setOf("title"),
        "slot" to setOf("title"),
        "place" to setOf("name", "address", "geo"),
        "objective" to setOf("title"),
        "goal" to setOf("title", "metric_unit"),
        "goal_metric_entry" to setOf("note"),
        "memory" to setOf("text"),
        "review" to setOf("tomorrow_note")
    )

    private val contentPrefixes: Map<String, List<String>> = mapOf(
        "task" to listOf("fields.", "appends."),
        "note" to listOf("appends.")
    )

    fun isContentField(entity: String, field: String): Boolean {
        if (contentFields[entity]?.contains(field) == true) return true
        val prefixes = contentPrefixes[entity].orEmpty()
        return prefixes.any { prefix -> field.startsWith(prefix) && field.length > prefix.length }
    }

    fun isCiphertext(value: String?): Boolean = value != null && value.startsWith(PREFIX)

    fun isV2(value: String): Boolean = value.startsWith(PREFIX_V2)

    fun extractV2Stamp(value: String): Long? {
        if (!isV2(value)) return null
        val body = decodeBase64UrlStrict(value.removePrefix(PREFIX_V2)) ?: return null
        if (body.size < MIN_V2_BODY) return null
        val stamp = readBigEndianLong(body, 0)
        return if (stamp in 1L..MAX_STAMP) stamp else null
    }

    fun sealV1(accountKey: ByteArray, entity: String, entityId: String, field: String, plaintext: String): String {
        val nonce = PlatformE2eeCrypto.secureRandomBytes(NONCE_BYTES)
        return sealV1WithNonce(accountKey, nonce, entity, entityId, field, plaintext)
    }

    fun sealV1WithNonce(
        accountKey: ByteArray,
        nonce12: ByteArray,
        entity: String,
        entityId: String,
        field: String,
        plaintext: String
    ): String {
        require(accountKey.size == KEY_BYTES) { "Account key must be 32 bytes." }
        require(nonce12.size == NONCE_BYTES) { "Nonce must be 12 bytes." }
        val aad = aadV1(entity, entityId, field)
        val encrypted = PlatformE2eeCrypto.aesGcmEncrypt(accountKey, nonce12, plaintext.encodeToByteArray(), aad)
        val combined = ByteArray(nonce12.size + encrypted.size)
        nonce12.copyInto(combined, 0)
        encrypted.copyInto(combined, nonce12.size)
        return PREFIX_V1 + urlEncoder.encode(combined)
    }

    fun sealV2WithNonce(
        accountKey: ByteArray,
        nonce12: ByteArray,
        stamp: Long,
        entity: String,
        entityId: String,
        field: String,
        plaintext: String
    ): String {
        require(accountKey.size == KEY_BYTES) { "Account key must be 32 bytes." }
        require(nonce12.size == NONCE_BYTES) { "Nonce must be 12 bytes." }
        require(stamp in 1L..MAX_STAMP) { "Stamp out of valid range." }
        val aad = aadV2(entity, entityId, field, stamp)
        val encrypted = PlatformE2eeCrypto.aesGcmEncrypt(accountKey, nonce12, plaintext.encodeToByteArray(), aad)
        val combined = ByteArray(V2_HEADER_BYTES + nonce12.size + encrypted.size)
        writeBigEndianLong(combined, 0, stamp)
        nonce12.copyInto(combined, V2_HEADER_BYTES)
        encrypted.copyInto(combined, V2_HEADER_BYTES + nonce12.size)
        return PREFIX_V2 + urlEncoder.encode(combined)
    }

    fun open(accountKey: ByteArray, entity: String, entityId: String, field: String, value: String): String? {
        if (accountKey.size != KEY_BYTES) return null
        return if (isV2(value)) {
            val stamp = extractV2Stamp(value) ?: return null
            val body = decodeBase64UrlStrict(value.removePrefix(PREFIX_V2)) ?: return null
            val nonce = body.copyOfRange(V2_HEADER_BYTES, V2_HEADER_BYTES + NONCE_BYTES)
            val cipherAndTag = body.copyOfRange(V2_HEADER_BYTES + NONCE_BYTES, body.size)
            runCatching {
                PlatformE2eeCrypto.aesGcmDecrypt(accountKey, nonce, cipherAndTag, aadV2(entity, entityId, field, stamp))
                    .decodeToString()
            }.getOrNull()
        } else if (value.startsWith(PREFIX_V1)) {
            val body = decodeBase64UrlStrict(value.removePrefix(PREFIX_V1)) ?: return null
            if (body.size < NONCE_BYTES + TAG_BYTES) return null
            val nonce = body.copyOfRange(0, NONCE_BYTES)
            val cipherAndTag = body.copyOfRange(NONCE_BYTES, body.size)
            runCatching {
                PlatformE2eeCrypto.aesGcmDecrypt(accountKey, nonce, cipherAndTag, aadV1(entity, entityId, field))
                    .decodeToString()
            }.getOrNull()
        } else {
            null
        }
    }

    fun openAt(
        accountKey: ByteArray,
        entity: String,
        entityId: String,
        field: String,
        value: String,
        opTimestamp: Long
    ): String? {
        if (isV2(value)) {
            val stamp = extractV2Stamp(value) ?: return null
            if (stamp != opTimestamp) return null
        }
        return open(accountKey, entity, entityId, field, value)
    }

    /**
     * Decrypts a remote string if encrypted and [accountKey] is unlocked; otherwise returns either the original
     * plaintext or [PLACEHOLDER] when locked so raw "enc:v1:..." tokens never leak into UI lists.
     */
    fun openOrPlaceholder(
        accountKey: ByteArray?,
        entity: String,
        entityId: String,
        field: String,
        value: String,
        opTimestamp: Long? = null
    ): String {
        if (!isCiphertext(value)) return value
        if (accountKey == null) return PLACEHOLDER
        val decrypted = if (opTimestamp != null) {
            openAt(accountKey, entity, entityId, field, value, opTimestamp)
        } else {
            open(accountKey, entity, entityId, field, value)
        }
        return decrypted ?: PLACEHOLDER
    }

    fun unwrapAccountKeyWithPassphrase(
        record: E2eeKeyRecord,
        passphrase: String,
        enforceMinIterations: Boolean = true
    ): ByteArray? {
        if (record.kdf != KDF_PBKDF2_SHA256) return null
        if (enforceMinIterations && (record.iterations < MIN_ITERATIONS || record.iterations > MAX_ITERATIONS)) {
            return null
        }
        val salt = decodeBase64UrlStrict(record.salt) ?: return null
        val wrapped = decodeBase64UrlStrict(record.wrappedByPassphrase) ?: return null
        val normalized = PlatformE2eeCrypto.normalizeNfc(passphrase)
        val kek = PlatformE2eeCrypto.pbkdf2Sha256(normalized, salt, record.iterations, KEY_BYTES)
        return aesKeyUnwrap(kek, wrapped)
    }

    fun unwrapAccountKeyWithRecoveryKey(
        record: E2eeKeyRecord,
        recoveryKeyText: String
    ): ByteArray? {
        if (record.kdf != KDF_PBKDF2_SHA256) return null
        val raw = parseRecoveryKey(recoveryKeyText) ?: return null
        val wrapped = decodeBase64UrlStrict(record.wrappedByRecovery) ?: return null
        val kek = hkdfSha256(raw, ByteArray(32), RECOVERY_INFO.encodeToByteArray(), KEY_BYTES)
        return aesKeyUnwrap(kek, wrapped)
    }

    fun parseRecoveryKey(text: String): ByteArray? {
        val cleaned = buildString(text.length) {
            for (ch in text.uppercase()) {
                when (ch) {
                    ' ', '\t', '\n', '\r', '-' -> Unit
                    '0' -> append('O')
                    '1' -> append('I')
                    '8' -> append('B')
                    else -> append(ch)
                }
            }
        }
        if (cleaned.length != 56) return null
        val keyPart = cleaned.substring(0, 52)
        val checksumPart = cleaned.substring(52, 56)
        val raw = base32DecodeNoPadding(keyPart) ?: return null
        if (raw.size < KEY_BYTES) return null
        val raw32 = raw.copyOf(KEY_BYTES)
        if (base32EncodeNoPadding(raw32) != keyPart) return null
        val digest = PlatformE2eeCrypto.sha256(raw32)
        val wantChecksum = base32EncodeNoPadding(digest.copyOfRange(0, 3)).take(4)
        return if (wantChecksum == checksumPart) raw32 else null
    }

    fun aesKeyWrap(kek: ByteArray, key: ByteArray): ByteArray {
        require(key.size >= 16 && key.size % 8 == 0) { "Wrapped key must be a multiple of 8 bytes" }
        val n = key.size / 8
        var a = defaultWrapIv.copyOf()
        val r = key.copyOf()
        val buf = ByteArray(16)
        for (j in 0 until 6) {
            for (i in 0 until n) {
                a.copyInto(buf, 0)
                r.copyInto(buf, 8, i * 8, (i + 1) * 8)
                val enc = PlatformE2eeCrypto.aesEcbEncryptBlock(kek, buf)
                val t = (n * j + i + 1).toLong()
                val nextA = readBigEndianLong(enc, 0) xor t
                writeBigEndianLong(a, 0, nextA)
                enc.copyInto(r, i * 8, 8, 16)
            }
        }
        return a + r
    }

    fun aesKeyUnwrap(kek: ByteArray, wrapped: ByteArray): ByteArray? {
        if (wrapped.size < 24 || wrapped.size % 8 != 0) return null
        val n = wrapped.size / 8 - 1
        var a = wrapped.copyOfRange(0, 8)
        val r = wrapped.copyOfRange(8, wrapped.size)
        val buf = ByteArray(16)
        for (j in 5 downTo 0) {
            for (i in n - 1 downTo 0) {
                val t = (n * j + i + 1).toLong()
                writeBigEndianLong(buf, 0, readBigEndianLong(a, 0) xor t)
                r.copyInto(buf, 8, i * 8, (i + 1) * 8)
                val dec = PlatformE2eeCrypto.aesEcbDecryptBlock(kek, buf)
                a = dec.copyOfRange(0, 8)
                dec.copyInto(r, i * 8, 8, 16)
            }
        }
        return if (constantTimeEquals(a, defaultWrapIv)) r else null
    }

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, lengthBytes: Int): ByteArray {
        val prk = PlatformE2eeCrypto.hmacSha256(salt, ikm)
        val out = ByteArray(lengthBytes)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < lengthBytes) {
            val input = ByteArray(t.size + info.size + 1)
            t.copyInto(input, 0)
            info.copyInto(input, t.size)
            input[input.lastIndex] = counter.toByte()
            t = PlatformE2eeCrypto.hmacSha256(prk, input)
            val copyLen = minOf(t.size, lengthBytes - offset)
            t.copyInto(out, offset, 0, copyLen)
            offset += copyLen
            counter++
        }
        return out
    }

    fun encodeKeyBase64(key: ByteArray): String = urlEncoder.encode(key)

    fun decodeKeyBase64(b64: String?): ByteArray? =
        b64?.let(::decodeBase64UrlStrict)?.takeIf { it.size == KEY_BYTES }

    private fun decodeBase64UrlStrict(input: String): ByteArray? {
        if (input.isEmpty() || '=' in input) return null
        val decoded = runCatching { urlDecoder.decode(input) }.getOrNull() ?: return null
        return if (urlEncoder.encode(decoded) == input) decoded else null
    }

    private fun aadV1(entity: String, entityId: String, field: String): ByteArray =
        "$entity\u0000$entityId\u0000$field".encodeToByteArray()

    private fun aadV2(entity: String, entityId: String, field: String, stamp: Long): ByteArray {
        val prefix = "opentodo/e2ee/v2\u0000$entity\u0000$entityId\u0000$field\u0000".encodeToByteArray()
        val out = ByteArray(prefix.size + 8)
        prefix.copyInto(out, 0)
        writeBigEndianLong(out, prefix.size, stamp)
        return out
    }

    private fun readBigEndianLong(bytes: ByteArray, offset: Int): Long {
        var v = 0L
        for (i in 0 until 8) {
            v = (v shl 8) or (bytes[offset + i].toLong() and 0xFFL)
        }
        return v
    }

    private fun writeBigEndianLong(bytes: ByteArray, offset: Int, value: Long) {
        for (i in 0 until 8) {
            bytes[offset + i] = ((value ushr ((7 - i) * 8)) and 0xFFL).toByte()
        }
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].toInt() xor b[i].toInt())
        }
        return diff == 0
    }

    private fun base32DecodeNoPadding(s: String): ByteArray? {
        var buffer = 0
        var bitsLeft = 0
        val out = ArrayList<Byte>(s.length * 5 / 8)
        for (ch in s) {
            val value = BASE32_ALPHABET.indexOf(ch)
            if (value < 0) return null
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.add(((buffer ushr bitsLeft) and 0xFF).toByte())
            }
        }
        return ByteArray(out.size) { out[it] }
    }

    private fun base32EncodeNoPadding(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                bitsLeft -= 5
                out.append(BASE32_ALPHABET[(buffer ushr bitsLeft) and 0x1F])
            }
        }
        if (bitsLeft > 0) {
            out.append(BASE32_ALPHABET[(buffer shl (5 - bitsLeft)) and 0x1F])
        }
        return out.toString()
    }
}
