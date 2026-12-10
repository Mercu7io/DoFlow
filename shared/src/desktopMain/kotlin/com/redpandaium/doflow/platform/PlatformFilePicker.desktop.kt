package com.redpandaium.doflow.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URLConnection
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_ATTACHMENT_BYTES = 25 * 1024 * 1024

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
        }
    }
}
