package com.redpandaium.doflow.data.security

import com.sun.jna.platform.win32.Crypt32Util
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.StandardCharsets

actual class PlatformSecurityBlobStore(
    private val customDir: File? = null
) : SecurityBlobStore {

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    private val storeFile: File by lazy {
        val dir = customDir ?: File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "DoFlow")
        dir.mkdirs()
        File(dir, "security.dpapi.bin")
    }

    actual override suspend fun saveBlob(key: String, value: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val map = readMapLocked().toMutableMap()
            map[key] = value
            writeMapLocked(map)
        }
    }

    actual override suspend fun loadBlob(key: String): String? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            readMapLocked()[key]
        }
    }

    actual override suspend fun removeBlob(key: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val map = readMapLocked().toMutableMap()
            if (map.remove(key) != null) {
                if (map.isEmpty() && storeFile.exists()) {
                    storeFile.delete()
                } else {
                    writeMapLocked(map)
                }
            }
        }
    }

    private fun readMapLocked(): Map<String, String> {
        if (!storeFile.exists()) return emptyMap()
        return runCatching {
            val raw = storeFile.readBytes()
            val plain = if (isWindows()) Crypt32Util.cryptUnprotectData(raw) else raw
            json.decodeFromString<Map<String, String>>(String(plain, StandardCharsets.UTF_8))
        }.getOrDefault(emptyMap())
    }

    private fun writeMapLocked(map: Map<String, String>) {
        val bytes = json.encodeToString(map).toByteArray(StandardCharsets.UTF_8)
        val out = if (isWindows()) Crypt32Util.cryptProtectData(bytes) else bytes
        storeFile.writeBytes(out)
        runCatching {
            storeFile.setReadable(false, false)
            storeFile.setReadable(true, true)
            storeFile.setWritable(false, false)
            storeFile.setWritable(true, true)
        }
    }

    private fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("win")
}
