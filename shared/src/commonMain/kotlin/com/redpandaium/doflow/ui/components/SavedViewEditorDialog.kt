package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.dialog_save
import com.redpandaium.doflow.resources.view_name_label
import com.redpandaium.doflow.resources.view_new_title
import com.redpandaium.doflow.resources.view_query_hint
import com.redpandaium.doflow.resources.view_query_label
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedViewEditorDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, query: String, colorHex: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("due:today") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.view_new_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(Res.string.view_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(Res.string.view_query_label)) },
                    placeholder = { Text(stringResource(Res.string.view_query_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("due:today", "due:overdue", "priority:1", "important", "has:due").forEach { token ->
                        FilterChip(
                            selected = token in query,
                            onClick = {
                                query = if (query.isBlank()) token else "$query $token".trim()
                            },
                            label = { Text(token, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onCreate(name, query, "#2564CF")
                    onDismiss()
                }
            ) {
                Text(stringResource(Res.string.dialog_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.dialog_cancel))
            }
        }
    )
}
