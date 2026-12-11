package com.redpandaium.doflow.platform

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

private const val MAX_ATTACHMENT_BYTES = 25 * 1024 * 1024

actual fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap? = runCatching {
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()

@Composable
actual fun rememberAttachmentFileActions(
    onFilePicked: (PickedFilePayload) -> Unit,
    onFileSaved: (Boolean) -> Unit,
    onError: (String) -> Unit
): AttachmentFileActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onFilePicked)
    val currentOnSaved by rememberUpdatedState(onFileSaved)
    val currentOnError by rememberUpdatedState(onError)
    var pendingSaveBytes by remember { mutableStateOf<ByteArray?>(null) }

    if (LocalActivityResultRegistryOwner.current == null) {
        return remember {
            object : AttachmentFileActions {
                override fun pickFileToUpload() {
                    currentOnError("File picker unavailable in this context")
                }

                override fun saveBytesToDisk(suggestedName: String, mimeType: String, bytes: ByteArray) {
                    currentOnSaved(false)
                }

                override fun openAttachmentExternally(fileName: String, mimeType: String, bytes: ByteArray) {
                    currentOnError("File preview unavailable in this context")
                }
            }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val mime = resolver.getType(uri) ?: "application/octet-stream"
                    var name: String? = null
                    var declaredSize = -1L
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) name = cursor.getString(nameIdx)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) declaredSize = cursor.getLong(sizeIdx)
                        }
                    }
                    if (declaredSize > MAX_ATTACHMENT_BYTES) {
                        error("File exceeds 25 MB limit")
                    }
                    val bytes = resolver.openInputStream(uri)?.use { stream ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_ATTACHMENT_BYTES) {
                                error("File exceeds 25 MB limit")
                            }
                            out.write(buf, 0, read)
                        }
                        out.toByteArray()
                    } ?: error("Unable to open selected file")
                    PickedFilePayload(
                        fileName = (name ?: uri.lastPathSegment ?: "attachment").ifBlank { "attachment" },
                        mimeType = mime,
                        bytes = bytes
                    )
                }
            }
            result.onSuccess { currentOnPicked(it) }
                .onFailure { currentOnError(it.message ?: "Failed to read file") }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        val bytes = pendingSaveBytes
        pendingSaveBytes = null
        if (uri == null || bytes == null) {
            currentOnSaved(false)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: error("Unable to open destination file")
                    true
                }.getOrDefault(false)
            }
            currentOnSaved(saved)
        }
    }

    return remember(openLauncher, saveLauncher) {
        object : AttachmentFileActions {
            override fun pickFileToUpload() {
                openLauncher.launch(arrayOf("*/*"))
            }

            override fun saveBytesToDisk(suggestedName: String, mimeType: String, bytes: ByteArray) {
                pendingSaveBytes = bytes
                saveLauncher.launch(suggestedName.ifBlank { "attachment" })
            }

            override fun openAttachmentExternally(fileName: String, mimeType: String, bytes: ByteArray) {
                scope.launch {
                    val launched = withContext(Dispatchers.IO) {
                        runCatching {
                            val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
                            val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "attachment" }
                            val file = File(dir, safeName)
                            file.writeBytes(bytes)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(Intent.createChooser(intent, safeName))
                            true
                        }.getOrElse { false }
                    }
                    if (!launched) {
                        currentOnError("No viewer found for this file")
                    }
                }
            }
        }
    }
}
