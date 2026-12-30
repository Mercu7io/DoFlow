package com.redpandaium.doflow.data.security

import com.redpandaium.doflow.domain.model.E2eeKeyRecord
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class OpenTodoE2eeCryptoTest {

    private val vectorKey = hex("000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f")

    @Test
    fun officialOpenTodoV1Vectors_sealAndOpenByteForByte() {
        val v1Value = OpenTodoE2eeCrypto.sealV1WithNonce(
            accountKey = vectorKey,
            nonce12 = hex("a0a1a2a3a4a5a6a7a8a9aaab"),
            entity = "task",
            entityId = "t1",
            field = "title",
            plaintext = "Dentist"
        )
        assertEquals("enc:v1:oKGio6Slpqeoqaqron0SWSy4dh8xioWkMvJuPN5GjNypnM8", v1Value)
        assertEquals("Dentist", OpenTodoE2eeCrypto.open(vectorKey, "task", "t1", "title", v1Value))

        // UTF-8 + emoji vector
        val descVector = "enc:v1:sLGys7S1tre4ubq72CYxi42v1Coz2OPKqH3rsOtLJ_L3rhsVPa_kMvWu0uaa7ZREpBoJLdRcqUDYxZ_ZmHSJ"
        assertEquals(
            "Ask about the crown — café, 🦷",
            OpenTodoE2eeCrypto.open(vectorKey, "task", "6b9f2c1e-3d4a-4f8b-9c2d-1e3f4a5b6c7d", "description", descVector)
        )

        // Empty plaintext vector + custom prefix field
        val emptyLabel = "enc:v1:wMHCw8TFxsfIycrLd6Fz1u8Lz0wn5RpDcBwXKA"
        assertEquals("", OpenTodoE2eeCrypto.open(vectorKey, "label", "l1", "name", emptyLabel))
        assertTrue(OpenTodoE2eeCrypto.isContentField("task", "fields.f1"))
        assertFalse(OpenTodoE2eeCrypto.isContentField("task", "priority"))

        // Cross-entity / cross-field tampering fails AAD binding
        assertNull(OpenTodoE2eeCrypto.open(vectorKey, "task", "t2", "title", v1Value))
        assertNull(OpenTodoE2eeCrypto.open(vectorKey, "task", "t1", "description", v1Value))
    }

    @Test
    fun officialOpenTodoV2Vectors_verifyStampAndRejectRollbackReplay() {
        // Vector 1: basic title with stamp = 1
        val v2Title = OpenTodoE2eeCrypto.sealV2WithNonce(
            accountKey = vectorKey,
            nonce12 = hex("505152535455565758595a5b"),
            stamp = 1L,
            entity = "task",
            entityId = "t1",
            field = "title",
            plaintext = "Dentist"
        )
        assertEquals("enc:v2:AAAAAAAAAAFQUVJTVFVWV1hZWlvWQlgAjSPN8whbK2EYCCxE-T_OwyJZYA", v2Title)
        assertEquals(1L, OpenTodoE2eeCrypto.extractV2Stamp(v2Title))
        assertEquals("Dentist", OpenTodoE2eeCrypto.openAt(vectorKey, "task", "t1", "title", v2Title, 1L))

        // Vector 2: UTF-8 + emoji description
        val v2Value = OpenTodoE2eeCrypto.sealV2WithNonce(
            accountKey = vectorKey,
            nonce12 = hex("606162636465666768696a6b"),
            stamp = 1764000000000L,
            entity = "task",
            entityId = "6b9f2c1e-3d4a-4f8b-9c2d-1e3f4a5b6c7d",
            field = "description",
            plaintext = "Ask about the crown — café, 🦷"
        )
        assertEquals(
            "enc:v2:AAABmraX6ABgYWJjZGVmZ2hpamurqPB12iLsGgg2jUMXraIxSQLnqWbkpvnAwOav1d7X-C0_j68e8X_xgxLD86Qg3c5O2w8",
            v2Value
        )
        assertEquals(1764000000000L, OpenTodoE2eeCrypto.extractV2Stamp(v2Value))
        assertEquals(
            "Ask about the crown — café, 🦷",
            OpenTodoE2eeCrypto.openAt(
                vectorKey,
                "task",
                "6b9f2c1e-3d4a-4f8b-9c2d-1e3f4a5b6c7d",
                "description",
                v2Value,
                1764000000000L
            )
        )

        // Vector 3: empty plaintext at MAX_STAMP (2^53 - 1)
        val v2Empty = OpenTodoE2eeCrypto.sealV2WithNonce(
            accountKey = vectorKey,
            nonce12 = hex("707172737475767778797a7b"),
            stamp = OpenTodoE2eeCrypto.MAX_STAMP,
            entity = "label",
            entityId = "l1",
            field = "name",
            plaintext = ""
        )
        assertEquals("enc:v2:AB________9wcXJzdHV2d3h5envCqFs_GdnXLLSI0wIm9l-R", v2Empty)
        assertEquals(OpenTodoE2eeCrypto.MAX_STAMP, OpenTodoE2eeCrypto.extractV2Stamp(v2Empty))
        assertEquals("", OpenTodoE2eeCrypto.openAt(vectorKey, "label", "l1", "name", v2Empty, OpenTodoE2eeCrypto.MAX_STAMP))

        // Vector 4: custom field prefix
        val v2CustomField = OpenTodoE2eeCrypto.sealV2WithNonce(
            accountKey = vectorKey,
            nonce12 = hex("909192939495969798999a9b"),
            stamp = 1764000000123L,
            entity = "task",
            entityId = "t1",
            field = "fields.f1",
            plaintext = "Acme"
        )
        assertEquals("enc:v2:AAABmraX6HuQkZKTlJWWl5iZmpu3qZhaouPHhDsjlsHCBIdJS6GYoQ", v2CustomField)
        assertEquals("Acme", OpenTodoE2eeCrypto.openAt(vectorKey, "task", "t1", "fields.f1", v2CustomField, 1764000000123L))

        // Convenience sealV2 uses random nonce and binds exact stamp; out-of-range stamps are rejected
        val randomSealed = OpenTodoE2eeCrypto.sealV2(vectorKey, 1764000000500L, "task", "t1", "title", "Rotate keys")
        assertTrue(randomSealed.startsWith(OpenTodoE2eeCrypto.PREFIX_V2))
        assertEquals(1764000000500L, OpenTodoE2eeCrypto.extractV2Stamp(randomSealed))
        assertEquals("Rotate keys", OpenTodoE2eeCrypto.openAt(vectorKey, "task", "t1", "title", randomSealed, 1764000000500L))
        assertNull(OpenTodoE2eeCrypto.openAt(vectorKey, "task", "t1", "title", randomSealed, 1764000000501L))
        assertTrue(runCatching { OpenTodoE2eeCrypto.sealV2(vectorKey, 0L, "task", "t1", "title", "bad") }.isFailure)
        assertTrue(runCatching { OpenTodoE2eeCrypto.sealV2(vectorKey, OpenTodoE2eeCrypto.MAX_STAMP + 1L, "task", "t1", "title", "bad") }.isFailure)

        // Official refusedV2 rollback replay vectors
        val replayed = "enc:v2:AAABmraX6AAwMTIzNDU2Nzg5Ojv_VEK0yQIlbV5bqZ8y7Vcc8EI_TlHn6DeJupr9EetYV-0Z"
        assertNull(OpenTodoE2eeCrypto.openAt(vectorKey, "task", "t1", "title", replayed, 1764086400000L))
        assertNull(OpenTodoE2eeCrypto.openAt(vectorKey, "task", "t1", "title", replayed, 1763999999999L))
        assertNull(OpenTodoE2eeCrypto.open(vectorKey, "task", "t1", "title", "$v2Value="))
    }

    @Test
    fun officialOpenTodoKeyUnwrap_passphraseRecoveryAndBounds() {
        // RFC 3394 Section 4.6 vector
        val rfcKek = hex("000102030405060708090A0B0C0D0E0F101112131415161718191A1B1C1D1E1F")
        val rfcKey = hex("00112233445566778899AABBCCDDEEFF000102030405060708090A0B0C0D0E0F")
        val wrapped = OpenTodoE2eeCrypto.aesKeyWrap(rfcKek, rfcKey)
        assertContentEquals(hex("28C9F404C4B810F4CBCCB35CFB87F8263F5786E2D80ED326CBC7F0E71A99F43BFB988B9B7A02DD21"), wrapped)
        assertContentEquals(rfcKey, OpenTodoE2eeCrypto.aesKeyUnwrap(rfcKek, wrapped))

        // Wrong-KEK and tampered RFC 3394 unwrap must return null; 128-bit KEK vector round-trips cleanly
        val wrongKek = rfcKek.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        assertNull(OpenTodoE2eeCrypto.aesKeyUnwrap(wrongKek, wrapped))
        val tamperedWrapped = wrapped.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x01).toByte() }
        assertNull(OpenTodoE2eeCrypto.aesKeyUnwrap(rfcKek, tamperedWrapped))
        val kek128 = hex("000102030405060708090a0b0c0d0e0f")
        val key128 = hex("00112233445566778899aabbccddeeff")
        val wrapped128 = OpenTodoE2eeCrypto.aesKeyWrap(kek128, key128)
        assertContentEquals(hex("1FA68B0A8112B447AEF34BD8FB5A7B829D3E862371D2CFE5"), wrapped128)
        assertContentEquals(key128, OpenTodoE2eeCrypto.aesKeyUnwrap(kek128, wrapped128))

        // Official OpenTodo passphrase + recovery vector
        val b64Url = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val wantDek = hex("404142434445464748494a4b4c4d4e4f505152535455565758595a5b5c5d5e5f")
        val record = E2eeKeyRecord(
            version = 1,
            kdf = 1,
            iterations = 1000,
            salt = b64Url.encode(hex("101112131415161718191a1b1c1d1e1f")),
            wrappedByPassphrase = "IhPkjEwMwQjIq6ZCtz4_Qy82U3YOqmvFEdWDSV6W3c8-ToyYBwgXbA",
            wrappedByRecovery = "LCFihcp0aqAZBq7Cl9C3ZQbzk03iDPjbEPS6-nUmlKdywd1DzgriFw"
        )

        // Strict production iteration floor rejects 1000 (< 600,000)
        assertNull(OpenTodoE2eeCrypto.unwrapAccountKeyWithPassphrase(record, "correct horse battery staple", enforceMinIterations = true))
        val unlockedPass = OpenTodoE2eeCrypto.unwrapAccountKeyWithPassphrase(record, "correct horse battery staple", enforceMinIterations = false)
        assertNotNull(unlockedPass)
        assertContentEquals(wantDek, unlockedPass)
        assertNull(OpenTodoE2eeCrypto.unwrapAccountKeyWithPassphrase(record, "wrong passphrase", enforceMinIterations = false))

        // Recovery key (including lowercase + space/0/1/8 normalization + bad checksum edge case)
        val recoveryText = "QCAY-FA4E-QWDI-PCEJ-RKFY-ZDMO-R6IJ-DEUT-SSKZ-NF4Y-TGNJ-XHE5-T2PQ-QLMG"
        val unlockedRecovery = OpenTodoE2eeCrypto.unwrapAccountKeyWithRecoveryKey(record, recoveryText.lowercase())
        assertNotNull(unlockedRecovery)
        assertContentEquals(wantDek, unlockedRecovery)
        assertNull(OpenTodoE2eeCrypto.parseRecoveryKey(recoveryText.dropLast(1) + "Z"))
    }

    private fun hex(s: String): ByteArray = ByteArray(s.length / 2) { i ->
        s.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
}
