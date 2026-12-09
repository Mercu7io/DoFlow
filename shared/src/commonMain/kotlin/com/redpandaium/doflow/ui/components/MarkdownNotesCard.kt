package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.markdown.MarkdownBlock
import com.redpandaium.doflow.domain.markdown.MarkdownLineParser
import com.redpandaium.doflow.domain.markdown.MarkdownSpan
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.detail_notes_label
import com.redpandaium.doflow.resources.detail_notes_placeholder
import com.redpandaium.doflow.resources.detail_notes_edit
import com.redpandaium.doflow.resources.detail_notes_preview
import org.jetbrains.compose.resources.stringResource

@Composable
fun MarkdownNotesCard(
    notesDraft: String,
    onNotesChange: (String) -> Unit,
    onNotesSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    var previewMode by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.detail_notes_label),
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(
                    onClick = {
                        if (!previewMode) onNotesSave()
                        previewMode = !previewMode
                    }
                ) {
                    Text(
                        text = stringResource(
                            if (previewMode) Res.string.detail_notes_edit else Res.string.detail_notes_preview
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (!previewMode) {
                OutlinedTextField(
                    value = notesDraft,
                    onValueChange = onNotesChange,
                    placeholder = { Text(stringResource(Res.string.detail_notes_placeholder)) },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (notesDraft.isBlank()) {
                Text(
                    text = stringResource(Res.string.detail_notes_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                val blocks = remember(notesDraft) { MarkdownLineParser.parseBlocks(notesDraft) }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    blocks.forEach { block ->
                        when (block) {
                            MarkdownBlock.Blank -> Spacer(modifier = Modifier.height(4.dp))
                            is MarkdownBlock.Heading -> Text(
                                text = renderInlineMarkdown(block.text, MaterialTheme.colorScheme.primary),
                                style = when (block.level) {
                                    1 -> MaterialTheme.typography.titleLarge
                                    2 -> MaterialTheme.typography.titleMedium
                                    else -> MaterialTheme.typography.titleSmall
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                            is MarkdownBlock.Checklist -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (block.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                    contentDescription = null,
                                    tint = if (block.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = renderInlineMarkdown(block.text, MaterialTheme.colorScheme.primary),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                )
                            }
                            is MarkdownBlock.Bullet -> Row(verticalAlignment = Alignment.Top) {
                                Text("• ", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = renderInlineMarkdown(block.text, MaterialTheme.colorScheme.primary),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            is MarkdownBlock.Quote -> Text(
                                text = renderInlineMarkdown(block.text, MaterialTheme.colorScheme.primary),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            is MarkdownBlock.CodeLine -> Text(
                                text = block.text,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            is MarkdownBlock.Paragraph -> Text(
                                text = renderInlineMarkdown(block.text, MaterialTheme.colorScheme.primary),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun renderInlineMarkdown(text: String, linkColor: Color): AnnotatedString {
    val spans = MarkdownLineParser.parseInlineSpans(text)
    return buildAnnotatedString {
        for (span in spans) {
            when (span) {
                is MarkdownSpan.Plain -> append(span.text)
                is MarkdownSpan.Bold -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(span.text)
                    pop()
                }
                is MarkdownSpan.Italic -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(span.text)
                    pop()
                }
                is MarkdownSpan.Code -> {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x22888888)))
                    append(span.text)
                    pop()
                }
                is MarkdownSpan.Link -> {
                    pushLink(
                        LinkAnnotation.Url(
                            url = span.url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline
                                )
                            )
                        )
                    )
                    append(span.label)
                    pop()
                }
            }
        }
    }
}
