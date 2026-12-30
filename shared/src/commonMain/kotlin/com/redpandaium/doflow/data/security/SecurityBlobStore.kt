package com.redpandaium.doflow.data.security

/**
 * Hardware-backed (Android Keystore) / OS-protected (Windows DPAPI) key-value blob store
 * for local App Lock hashes and per-list hidden-vault derived keys.
 * Kept separate from OpenTodo auth credentials so signing out does not wipe App Lock.
 */
interface SecurityBlobStore {
    suspend fun saveBlob(key: String, value: String)
    suspend fun loadBlob(key: String): String?
    suspend fun removeBlob(key: String)
}

expect class PlatformSecurityBlobStore : SecurityBlobStore {
    override suspend fun saveBlob(key: String, value: String)
    override suspend fun loadBlob(key: String): String?
    override suspend fun removeBlob(key: String)
}
