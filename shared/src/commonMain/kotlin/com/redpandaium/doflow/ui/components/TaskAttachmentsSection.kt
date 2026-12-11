package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.TaskAttachmentItem
import com.redpandaium.doflow.platform.decodeImageBitmapOrNull
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.add_task_button
import com.redpandaium.doflow.resources.attachment_download
import com.redpandaium.doflow.resources.attachment_open_external
import com.redpandaium.doflow.resources.attachment_preview
import com.redpandaium.doflow.resources.detail_add_link
import com.redpandaium.doflow.resources.detail_attachments
import com.redpandaium.doflow.resources.detail_link_title_label
import com.redpandaium.doflow.resources.detail_link_url_label
import com.redpandaium.doflow.resources.detail_upload_file
import com.redpandaium.doflow.resources.dialog_cancel
import org.jetbrains.compose.resources.stringResource

@Composable
fun TaskAttachmentsSection(
    attachments: List<TaskAttachmentItem>,
    onAddLink: (name: String, url: String) -> Unit,
    onDeleteAttachment: (String) -> Unit,
    onUploadFile: (() -> Unit)? = null,
    onPreviewAttachment: ((TaskAttachmentItem) -> Unit)? = null,
    onDownloadAttachment: ((TaskAttachmentItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    var showAddDialog by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${stringResource(Res.string.detail_attachments)} (${attachments.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onUploadFile != null) {
                        TextButton(onClick = onUploadFile) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(Res.string.detail_upload_file), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    TextButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(Res.string.detail_add_link), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            attachments.forEach { att ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (att.isLink) {
                                if (att.url.startsWith("http://") || att.url.startsWith("https://")) {
                                    runCatching { uriHandler.openUri(att.url) }
                                }
                            } else {
                                onPreviewAttachment?.invoke(att) ?: onDownloadAttachment?.invoke(att)
                            }
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (att.isLink) Icons.Rounded.Link else Icons.Rounded.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = att.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (att.size > 0L) {
                            Text(
                                text = formatBytes(att.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (att.url.isNotBlank()) {
                            Text(
                                text = att.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!att.isLink && onPreviewAttachment != null) {
                        IconButton(
                            onClick = { onPreviewAttachment(att) },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = stringResource(Res.string.attachment_preview),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (!att.isLink && onDownloadAttachment != null) {
                        IconButton(
                            onClick = { onDownloadAttachment(att) },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = stringResource(Res.string.attachment_download),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onDeleteAttachment(att.id) },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var linkName by remember { mutableStateOf("") }
        var linkUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(stringResource(Res.string.detail_add_link)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = linkUrl,
                        onValueChange = { linkUrl = it },
                        label = { Text(stringResource(Res.string.detail_link_url_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = linkName,
                        onValueChange = { linkName = it },
                        label = { Text(stringResource(Res.string.detail_link_title_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddLink(linkName, linkUrl)
                        showAddDialog = false
                    }
                ) {
                    Text(stringResource(Res.string.add_task_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(stringResource(Res.string.dialog_cancel))
                }
            }
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> "${(bytes * 10L / 1_048_576L) / 10.0} MB"
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}

@Composable
fun AttachmentPreviewDialog(
    attachment: TaskAttachmentItem,
    bytes: ByteArray,
    onSaveToDisk: () -> Unit,
    onOpenExternally: () -> Unit,
    onDismiss: () -> Unit
) {
    val imageBitmap = remember(attachment.id, bytes.size) {
        val lowerMime = attachment.mime.lowercase()
        val lowerName = attachment.name.lowercase()
        val isLikelyImage = lowerMime.startsWith("image/") ||
            lowerName.endsWith(".png") || lowerName.endsWith(".jpg") ||
            lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp") ||
            lowerName.endsWith(".gif") || lowerName.endsWith(".bmp")
        if (isLikelyImage || lowerMime.isBlank() || lowerMime == "application/octet-stream") {
            decodeImageBitmapOrNull(bytes)
        } else {
            null
        }
    }
    val textPreview = remember(attachment.id, bytes.size, imageBitmap) {
        if (imageBitmap != null) {
            null
        } else {
            val lowerMime = attachment.mime.lowercase()
            val lowerName = attachment.name.lowercase()
            val isText = lowerMime.startsWith("text/") ||
                lowerMime.contains("json") || lowerMime.contains("xml") ||
                lowerName.endsWith(".txt") || lowerName.endsWith(".md") ||
                lowerName.endsWith(".json") || lowerName.endsWith(".csv") ||
                lowerName.endsWith(".log")
            if (isText) bytes.take(65_536).toByteArray().decodeToString() else null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = attachment.name.ifBlank { stringResource(Res.string.attachment_preview) },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = listOfNotNull(
                        attachment.mime.takeIf { it.isNotBlank() },
                        attachment.size.takeIf { it > 0L }?.let(::formatBytes)
                    ).joinToString(" • ").ifBlank { formatBytes(bytes.size.toLong()) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                when {
                    imageBitmap != null -> {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = attachment.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    textPreview != null -> {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = textPreview,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = formatBytes(bytes.size.toLong()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSaveToDisk) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(Res.string.attachment_download))
                }
                Button(onClick = onOpenExternally) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(Res.string.attachment_open_external))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.dialog_cancel))
            }
        }
    )
}
