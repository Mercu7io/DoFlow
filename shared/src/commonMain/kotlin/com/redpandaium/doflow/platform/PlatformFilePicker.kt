package com.redpandaium.doflow.platform

import androidx.compose.runtime.Composable

data class PickedFilePayload(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

interface AttachmentFileActions {
    fun pickFileToUpload()
    fun saveBytesToDisk(suggestedName: String, mimeType: String, bytes: ByteArray)
}

@Composable
expect fun rememberAttachmentFileActions(
    onFilePicked: (PickedFilePayload) -> Unit,
    onFileSaved: (Boolean) -> Unit = {},
    onError: (String) -> Unit = {}
): AttachmentFileActions
