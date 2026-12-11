package com.redpandaium.doflow.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

data class PickedFilePayload(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

interface AttachmentFileActions {
    fun pickFileToUpload()
    fun saveBytesToDisk(suggestedName: String, mimeType: String, bytes: ByteArray)
    fun openAttachmentExternally(fileName: String, mimeType: String, bytes: ByteArray)
}

expect fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap?

@Composable
expect fun rememberAttachmentFileActions(
    onFilePicked: (PickedFilePayload) -> Unit,
    onFileSaved: (Boolean) -> Unit = {},
    onError: (String) -> Unit = {}
): AttachmentFileActions
