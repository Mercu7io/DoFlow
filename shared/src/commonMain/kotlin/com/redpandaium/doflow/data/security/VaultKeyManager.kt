package com.redpandaium.doflow.data.security

import com.redpandaium.doflow.domain.model.ProjectItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class PersistedVaultEntry(
    val keyB64: String,
    val keepUnlocked: Boolean = true
)

/**
 * Holds unlocked per-list vault keys in memory and persists opted-in keys inside
 * [SecurityBlobStore] (Android Keystore / Windows DPAPI) so synced DoFlow devices
 * only need to enter a hidden list's password once.
 */
class VaultKeyManager(
    private val blobStore: SecurityBlobStore
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val inMemoryKeys = LinkedHashMap<String, ByteArray>()
    private val keepUnlockedFlags = LinkedHashMap<String, Boolean>()

    private val _unlockedProjectIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedProjectIds: StateFlow<Set<String>> = _unlockedProjectIds.asStateFlow()

    private val _stateVersion = MutableStateFlow(0)
    val stateVersion: StateFlow<Int> = _stateVersion.asStateFlow()

    suspend fun initializeFromStore() {
        val raw = blobStore.loadBlob(BLOB_KEY_VAULT_KEYS) ?: return
        val entries = runCatching { json.decodeFromString<Map<String, PersistedVaultEntry>>(raw) }.getOrNull() ?: return
        synchronized(lock) {
            for ((projectId, entry) in entries) {
                val decoded = VaultCrypto.decodeKeyBase64(entry.keyB64) ?: continue
                if (entry.keepUnlocked) {
                    inMemoryKeys[projectId] = decoded
                    keepUnlockedFlags[projectId] = true
                }
            }
            publishLocked()
        }
    }

    fun isUnlocked(projectId: String?): Boolean {
        if (projectId.isNullOrBlank()) return false
        return synchronized(lock) { projectId in inMemoryKeys }
    }

    fun isKeepUnlocked(projectId: String): Boolean =
        synchronized(lock) { keepUnlockedFlags[projectId] ?: true }

    fun getKeyCopy(projectId: String?): ByteArray? {
        if (projectId.isNullOrBlank()) return null
        return synchronized(lock) { inMemoryKeys[projectId]?.copyOf() }
    }

    suspend fun registerUnlockedKey(projectId: String, key: ByteArray, keepUnlocked: Boolean) {
        synchronized(lock) {
            inMemoryKeys[projectId]?.fill(0)
            inMemoryKeys[projectId] = key.copyOf()
            keepUnlockedFlags[projectId] = keepUnlocked
            publishLocked()
        }
        persistCurrentKeys()
    }

    suspend fun setKeepUnlocked(projectId: String, keepUnlocked: Boolean) {
        synchronized(lock) {
            if (projectId !in inMemoryKeys) return
            keepUnlockedFlags[projectId] = keepUnlocked
            publishLocked()
        }
        persistCurrentKeys()
    }

    suspend fun lockProject(projectId: String, forgetPersistedKey: Boolean = true) {
        synchronized(lock) {
            inMemoryKeys.remove(projectId)?.fill(0)
            if (forgetPersistedKey) {
                keepUnlockedFlags.remove(projectId)
            }
            publishLocked()
        }
        if (forgetPersistedKey) {
            persistCurrentKeys()
        }
    }

    suspend fun lockAll(forgetPersistedKeys: Boolean = false) {
        synchronized(lock) {
            inMemoryKeys.values.forEach { it.fill(0) }
            inMemoryKeys.clear()
            if (forgetPersistedKeys) {
                keepUnlockedFlags.clear()
            }
            publishLocked()
        }
        if (forgetPersistedKeys) {
            blobStore.removeBlob(BLOB_KEY_VAULT_KEYS)
        }
    }

    suspend fun clearAllPersistedKeys() {
        lockAll(forgetPersistedKeys = true)
    }

    /**
     * Attempts to unlock any locked hidden vault project in [projects] whose metadata check
     * matches [password]. Returns the IDs of all newly unlocked projects.
     */
    suspend fun unlockMatchingProjects(
        projects: List<ProjectItem>,
        password: String,
        keepUnlocked: Boolean
    ): List<String> {
        val candidates = projects.filter { VaultCrypto.isVaultMetadata(it.description) && !isUnlocked(it.id) }
        if (candidates.isEmpty() || password.isBlank()) return emptyList()
        val matched = withContext(Dispatchers.Default) {
            candidates.mapNotNull { proj ->
                val key = VaultCrypto.unlockVault(proj.id, proj.description, password) ?: return@mapNotNull null
                proj.id to key
            }
        }
        if (matched.isNotEmpty()) {
            synchronized(lock) {
                for ((pid, key) in matched) {
                    inMemoryKeys[pid]?.fill(0)
                    inMemoryKeys[pid] = key
                    keepUnlockedFlags[pid] = keepUnlocked
                }
                publishLocked()
            }
            persistCurrentKeys()
        }
        return matched.map { it.first }
    }

    fun encryptIfVault(projectId: String?, entity: String, entityId: String, field: String, plaintext: String): String {
        if (plaintext.isEmpty() || VaultCrypto.isVaultCiphertext(plaintext)) return plaintext
        val key = getKeyCopy(projectId) ?: return plaintext
        return try {
            VaultCrypto.sealField(key, entity, entityId, field, plaintext)
        } finally {
            key.fill(0)
        }
    }

    fun decryptIfVault(projectId: String?, entity: String, entityId: String, field: String, value: String): String {
        if (!VaultCrypto.isVaultCiphertext(value)) return value
        val key = getKeyCopy(projectId) ?: return VaultCrypto.PLACEHOLDER
        return try {
            VaultCrypto.openField(key, entity, entityId, field, value) ?: VaultCrypto.PLACEHOLDER
        } finally {
            key.fill(0)
        }
    }

    private fun publishLocked() {
        _unlockedProjectIds.value = inMemoryKeys.keys.toSet()
        _stateVersion.value = _stateVersion.value + 1
    }

    private suspend fun persistCurrentKeys() {
        val payload = synchronized(lock) {
            val out = LinkedHashMap<String, PersistedVaultEntry>()
            for ((pid, key) in inMemoryKeys) {
                if (keepUnlockedFlags[pid] == true) {
                    out[pid] = PersistedVaultEntry(
                        keyB64 = VaultCrypto.encodeKeyBase64(key),
                        keepUnlocked = true
                    )
                }
            }
            out
        }
        if (payload.isEmpty()) {
            blobStore.removeBlob(BLOB_KEY_VAULT_KEYS)
        } else {
            blobStore.saveBlob(BLOB_KEY_VAULT_KEYS, json.encodeToString(payload))
        }
    }

    companion object {
        const val BLOB_KEY_VAULT_KEYS = "vault_keys_v1"
    }
}
