package com.redpandaium.doflow.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

actual class PlatformSecureCredentialStore(
    private val context: Context
) : SecureCredentialStore {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val json = Json { ignoreUnknownKeys = true }

    actual override suspend fun saveCredentials(payload: StoredCredentialsPayload) =
        withContext(Dispatchers.IO) {
            val plaintext = json.encodeToString(payload).encodeToByteArray()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plaintext)

            prefs.edit()
                .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .putString(KEY_CIPHERTEXT, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .apply()
        }

    actual override suspend fun loadCredentials(): StoredCredentialsPayload? =
        withContext(Dispatchers.IO) {
            val ivB64 = prefs.getString(KEY_IV, null) ?: return@withContext null
            val ctB64 = prefs.getString(KEY_CIPHERTEXT, null) ?: return@withContext null
            try {
                val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                val ct = Base64.decode(ctB64, Base64.NO_WRAP)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
                val plaintext = cipher.doFinal(ct).decodeToString()
                json.decodeFromString<StoredCredentialsPayload>(plaintext)
            } catch (e: KeyPermanentlyInvalidatedException) {
                resetCorruptedKeyAndPrefs()
                null
            } catch (e: GeneralSecurityException) {
                resetCorruptedKeyAndPrefs()
                null
            } catch (_: Exception) {
                null
            }
        }

    private fun resetCorruptedKeyAndPrefs() {
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) {
                ks.deleteEntry(KEY_ALIAS)
            }
        }
        prefs.edit().clear().apply()
    }

    actual override suspend fun clearCredentials() = withContext(Dispatchers.IO) {
        prefs.edit().clear().apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "com.redpandaium.doflow.auth.aes"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "doflow_secure_credentials"
        private const val KEY_IV = "cred_iv"
        private const val KEY_CIPHERTEXT = "cred_ct"
    }
}
