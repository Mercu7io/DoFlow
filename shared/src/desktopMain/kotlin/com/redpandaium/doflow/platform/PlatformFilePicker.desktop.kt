package com.redpandaium.doflow.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URLConnection
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage

private const val MAX_ATTACHMENT_BYTES = 25 * 1024 * 1024

actual fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap? = runCatching {
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

@Composable
actual fun rememberAttachmentFileActions(
    onFilePicked: (PickedFilePayload) -> Unit,
    onFileSaved: (Boolean) -> Unit,
    onError: (String) -> Unit
): AttachmentFileActions {
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onFilePicked)
    val currentOnSaved by rememberUpdatedState(onFileSaved)
    val currentOnError by rememberUpdatedState(onError)

    return remember {
        object : AttachmentFileActions {
            override fun pickFileToUpload() {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val dialog = FileDialog(null as Frame?, "Select file", FileDialog.LOAD)
                            dialog.isVisible = true
                            val dir = dialog.directory
                            val fileName = dialog.file
                            if (dir == null || fileName == null) {
                                null
                            } else {
                                val file = File(dir, fileName)
                                val size = file.length()
                                if (size > MAX_ATTACHMENT_BYTES) {
                                    error("File exceeds 25 MB limit")
                                }
                                val bytes = Files.readAllBytes(file.toPath())
                                val mime = URLConnection.guessContentTypeFromName(file.name)
                                    ?: "application/octet-stream"
                                PickedFilePayload(
                                    fileName = file.name,
                                    mimeType = mime,
                                    bytes = bytes
                                )
                            }
                        }
                    }
                    result.onSuccess { payload ->
                        if (payload != null) currentOnPicked(payload)
                    }.onFailure { err ->
                        currentOnError(err.message ?: "Failed to read file")
                    }
                }
            }

            override fun saveBytesToDisk(suggestedName: String, mimeType: String, bytes: ByteArray) {
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            val dialog = FileDialog(null as Frame?, "Save attachment", FileDialog.SAVE).apply {
                                file = suggestedName.ifBlank { "attachment" }
                            }
                            dialog.isVisible = true
                            val dir = dialog.directory
                            val fileName = dialog.file
                            if (dir == null || fileName == null) {
                                false
                            } else {
                                Files.write(File(dir, fileName).toPath(), bytes)
                                true
                            }
                        }.getOrDefault(false)
                    }
                    currentOnSaved(saved)
                }
            }

            override fun openAttachmentExternally(fileName: String, mimeType: String, bytes: ByteArray) {
                scope.launch {
                    val opened = withContext(Dispatchers.IO) {
                        runCatching {
                            val dir = Files.createTempDirectory("doflow-att").toFile()
                            val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "attachment" }
                            val file = File(dir, safeName).apply { deleteOnExit() }
                            file.writeBytes(bytes)
                            if (Desktop.isDesktopSupported()) {
                                Desktop.getDesktop().open(file)
                                true
                            } else false
                        }.getOrDefault(false)
                    }
                    if (!opened) {
                        currentOnError("Unable to open file externally")
                    }
                }
            }
        }
    }
}
