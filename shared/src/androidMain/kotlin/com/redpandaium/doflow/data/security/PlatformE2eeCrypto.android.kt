package com.redpandaium.doflow.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

actual object PlatformE2eeCrypto {
    private val random = SecureRandom()

    actual fun normalizeNfc(input: String): String =
        Normalizer.normalize(input, Normalizer.Form.NFC)

    actual fun pbkdf2Sha256(passphraseNfc: String, salt: ByteArray, iterations: Int, lengthBytes: Int): ByteArray {
        val spec = PBEKeySpec(passphraseNfc.toCharArray(), salt, iterations, lengthBytes * 8)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    actual fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    actual fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    actual fun aesKeyWrap(kek: ByteArray, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AESWrap")
        cipher.init(Cipher.WRAP_MODE, SecretKeySpec(kek, "AES"))
        return cipher.wrap(SecretKeySpec(key, "AES"))
    }

    actual fun aesKeyUnwrap(kek: ByteArray, wrapped: ByteArray): ByteArray? = runCatching {
        val cipher = Cipher.getInstance("AESWrap")
        cipher.init(Cipher.UNWRAP_MODE, SecretKeySpec(kek, "AES"))
        cipher.unwrap(wrapped, "AES", Cipher.SECRET_KEY).encoded
    }.getOrNull()

    actual fun aesGcmEncrypt(key: ByteArray, nonce12: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce12))
        cipher.updateAAD(aad)
        return cipher.doFinal(plaintext)
    }

    actual fun aesGcmDecrypt(key: ByteArray, nonce12: ByteArray, ciphertextWithTag: ByteArray, aad: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce12))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertextWithTag)
    }

    actual fun secureRandomBytes(count: Int): ByteArray =
        ByteArray(count).also { random.nextBytes(it) }
}
