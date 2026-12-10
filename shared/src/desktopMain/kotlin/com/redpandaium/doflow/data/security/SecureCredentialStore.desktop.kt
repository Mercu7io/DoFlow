package com.redpandaium.doflow.data.security

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.StandardCharsets

private interface Advapi32Cred : StdCallLibrary {
    fun CredWriteW(credential: CREDENTIAL, flags: Int): Boolean
    fun CredReadW(targetName: WString, type: Int, flags: Int, pCredential: PointerByReference): Boolean
    fun CredDeleteW(targetName: WString, type: Int, flags: Int): Boolean
    fun CredFree(buffer: Pointer)

    @Structure.FieldOrder(
        "Flags",
        "Type",
        "TargetName",
        "Comment",
        "LastWritten",
        "CredentialBlobSize",
        "CredentialBlob",
        "Persist",
        "AttributeCount",
        "Attributes",
        "TargetAlias",
        "UserName"
    )
    open class CREDENTIAL : Structure {
        @JvmField var Flags: Int = 0
        @JvmField var Type: Int = 1 // CRED_TYPE_GENERIC
        @JvmField var TargetName: WString? = null
        @JvmField var Comment: WString? = null
        @JvmField var LastWritten: Long = 0L // FILETIME is 64-bit
        @JvmField var CredentialBlobSize: Int = 0
        @JvmField var CredentialBlob: Pointer? = null
        @JvmField var Persist: Int = 2 // CRED_PERSIST_LOCAL_MACHINE
        @JvmField var AttributeCount: Int = 0
        @JvmField var Attributes: Pointer? = null
        @JvmField var TargetAlias: WString? = null
        @JvmField var UserName: WString? = null

        constructor() : super()
        constructor(p: Pointer) : super(p) {
            read()
        }
    }

    companion object {
        val INSTANCE: Advapi32Cred? by lazy {
            runCatching {
                Native.load("advapi32", Advapi32Cred::class.java, W32APIOptions.DEFAULT_OPTIONS)
            }.getOrNull()
        }
    }
}

actual class PlatformSecureCredentialStore(
    private val customDir: File? = null,
    private val targetName: String = TARGET_NAME
) : SecureCredentialStore {

    private val json = Json { ignoreUnknownKeys = true }

    private val fallbackFile: File by lazy {
        val dir = customDir ?: File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "DoFlow")
        dir.mkdirs()
        File(dir, "credentials.dpapi.bin")
    }

    actual override suspend fun saveCredentials(payload: StoredCredentialsPayload) =
        withContext(Dispatchers.IO) {
            val rawBytes = json.encodeToString(payload).toByteArray(StandardCharsets.UTF_8)
            val credApi = Advapi32Cred.INSTANCE
            val wroteToCredMan = if (credApi != null && isWindows()) {
                runCatching {
                    val blob = Memory(rawBytes.size.toLong().coerceAtLeast(1L))
                    blob.write(0, rawBytes, 0, rawBytes.size)
                    val cred = Advapi32Cred.CREDENTIAL().apply {
                        Flags = 0
                        Type = 1
                        TargetName = WString(targetName)
                        Comment = WString("DoFlow OpenTodo Credentials")
                        CredentialBlobSize = rawBytes.size
                        CredentialBlob = blob
                        Persist = 2
                        UserName = WString(payload.usernameOrEmail ?: "DoFlowToken")
                    }
                    credApi.CredWriteW(cred, 0)
                }.getOrDefault(false)
            } else {
                false
            }

            if (!wroteToCredMan) {
                val protected = if (isWindows()) {
                    Crypt32Util.cryptProtectData(rawBytes)
                } else {
                    rawBytes
                }
                fallbackFile.writeBytes(protected)
                runCatching {
                    fallbackFile.setReadable(false, false)
                    fallbackFile.setReadable(true, true)
                    fallbackFile.setWritable(false, false)
                    fallbackFile.setWritable(true, true)
                }
            } else if (fallbackFile.exists()) {
                fallbackFile.delete()
            }
            Unit
        }

    actual override suspend fun loadCredentials(): StoredCredentialsPayload? =
        withContext(Dispatchers.IO) {
            val credApi = Advapi32Cred.INSTANCE
            if (credApi != null && isWindows()) {
                val fromCredMan = runCatching {
                    val ptrRef = PointerByReference()
                    val ok = credApi.CredReadW(WString(targetName), 1, 0, ptrRef)
                    if (!ok) return@runCatching null
                    val ptr = ptrRef.value ?: return@runCatching null
                    try {
                        val cred = Advapi32Cred.CREDENTIAL(ptr)
                        val size = cred.CredentialBlobSize
                        val blobPtr = cred.CredentialBlob ?: return@runCatching null
                        if (size <= 0) return@runCatching null
                        val bytes = blobPtr.getByteArray(0, size)
                        json.decodeFromString<StoredCredentialsPayload>(String(bytes, StandardCharsets.UTF_8))
                    } finally {
                        credApi.CredFree(ptr)
                    }
                }.getOrNull()
                if (fromCredMan != null) return@withContext fromCredMan
            }

            if (!fallbackFile.exists()) return@withContext null
            runCatching {
                val stored = fallbackFile.readBytes()
                val decrypted = if (isWindows()) {
                    runCatching { Crypt32Util.cryptUnprotectData(stored) }.getOrDefault(stored)
                } else {
                    stored
                }
                json.decodeFromString<StoredCredentialsPayload>(String(decrypted, StandardCharsets.UTF_8))
            }.getOrNull()
        }

    actual override suspend fun clearCredentials() = withContext(Dispatchers.IO) {
        val credApi = Advapi32Cred.INSTANCE
        if (credApi != null && isWindows()) {
            runCatching { credApi.CredDeleteW(WString(targetName), 1, 0) }
        }
        if (fallbackFile.exists()) {
            fallbackFile.delete()
        }
        Unit
    }

    private fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)

    companion object {
        private const val TARGET_NAME = "DoFlow/OpenTodo/Credentials"
    }
}
