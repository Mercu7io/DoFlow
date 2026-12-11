package com.redpandaium.doflow.data.security

expect object PlatformE2eeCrypto {
    fun normalizeNfc(input: String): String
    fun pbkdf2Sha256(passphraseNfc: String, salt: ByteArray, iterations: Int, lengthBytes: Int = 32): ByteArray
    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray
    fun sha256(data: ByteArray): ByteArray
    fun aesKeyWrap(kek: ByteArray, key: ByteArray): ByteArray
    fun aesKeyUnwrap(kek: ByteArray, wrapped: ByteArray): ByteArray?
    fun aesGcmEncrypt(key: ByteArray, nonce12: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray
    fun aesGcmDecrypt(key: ByteArray, nonce12: ByteArray, ciphertextWithTag: ByteArray, aad: ByteArray): ByteArray
    fun secureRandomBytes(count: Int): ByteArray
}
