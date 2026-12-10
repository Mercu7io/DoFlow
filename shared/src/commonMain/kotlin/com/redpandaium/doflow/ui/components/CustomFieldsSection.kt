package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.CustomFieldDefinitionItem
import com.redpandaium.doflow.domain.model.CustomFieldType
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.custom_field_add
import com.redpandaium.doflow.resources.custom_field_create_title
import com.redpandaium.doflow.resources.custom_field_name_label
import com.redpandaium.doflow.resources.custom_field_none
import com.redpandaium.doflow.resources.custom_field_options_label
import com.redpandaium.doflow.resources.custom_field_type_checkbox
import com.redpandaium.doflow.resources.custom_field_type_date
import com.redpandaium.doflow.resources.custom_field_type_label
import com.redpandaium.doflow.resources.custom_field_type_number
import com.redpandaium.doflow.resources.custom_field_type_select
import com.redpandaium.doflow.resources.custom_field_type_text
import com.redpandaium.doflow.resources.detail_custom_fields
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.dialog_save
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomFieldsSection(
    fields: List<CustomFieldDefinitionItem>,
    values: Map<String, String>,
    onSetValue: (CustomFieldDefinitionItem, String) -> Unit,
    onCreateField: (name: String, type: CustomFieldType, optionsText: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(Res.string.detail_custom_fields),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                TextButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(Res.string.custom_field_add), style = MaterialTheme.typography.labelMedium)
                }
            }

            if (fields.isEmpty()) {
                Text(
                    text = stringResource(Res.string.custom_field_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                fields.forEach { field ->
                    val stored = values[field.id].orEmpty()
                    when (field.type) {
                        CustomFieldType.CHECKBOX -> {
                            val checked = stored.equals("true", ignoreCase = true) || stored == "1"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = field.name, style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = checked,
                                    onCheckedChange = { next ->
                                        onSetValue(field, if (next) "true" else "")
                                    }
                                )
                            }
                        }

                        CustomFieldType.CHOICE -> {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = field.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    field.optionsList.forEach { option ->
                                        val selected = stored == option
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                onSetValue(field, if (selected) "" else option)
                                            },
                                            label = { Text(option, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }

                        CustomFieldType.TEXT,
                        CustomFieldType.NUMBER,
                        CustomFieldType.DATE,
                        CustomFieldType.LINK -> {
                            var draft by remember(field.id, stored) { mutableStateOf(stored) }
                            val dirty = draft != stored
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    label = { Text(field.name) },
                                    placeholder = when (field.type) {
                                        CustomFieldType.DATE -> ({ Text("YYYY-MM-DD") })
                                        CustomFieldType.LINK -> ({ Text("https://...") })
                                        else -> null
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = when (field.type) {
                                            CustomFieldType.NUMBER -> KeyboardType.Decimal
                                            CustomFieldType.LINK -> KeyboardType.Uri
                                            else -> KeyboardType.Text
                                        },
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { onSetValue(field, draft) }
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                if (dirty) {
                                    IconButton(onClick = { onSetValue(field, draft) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = stringResource(Res.string.dialog_save),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var fieldName by remember { mutableStateOf("") }
        var fieldType by remember { mutableStateOf(CustomFieldType.TEXT) }
        var optionsText by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(Res.string.custom_field_create_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fieldName,
                        onValueChange = { fieldName = it },
                        label = { Text(stringResource(Res.string.custom_field_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(Res.string.custom_field_type_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val choices = listOf(
                            CustomFieldType.TEXT to stringResource(Res.string.custom_field_type_text),
                            CustomFieldType.NUMBER to stringResource(Res.string.custom_field_type_number),
                            CustomFieldType.CHECKBOX to stringResource(Res.string.custom_field_type_checkbox),
                            CustomFieldType.CHOICE to stringResource(Res.string.custom_field_type_select),
                            CustomFieldType.DATE to stringResource(Res.string.custom_field_type_date)
                        )
                        choices.forEach { (type, label) ->
                            FilterChip(
                                selected = fieldType == type,
                                onClick = { fieldType = type },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    if (fieldType == CustomFieldType.CHOICE) {
                        OutlinedTextField(
                            value = optionsText,
                            onValueChange = { optionsText = it },
                            label = { Text(stringResource(Res.string.custom_field_options_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = fieldName.isNotBlank(),
                    onClick = {
                        onCreateField(fieldName, fieldType, optionsText)
                        showCreateDialog = false
                    }
                ) {
                    Text(stringResource(Res.string.dialog_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(Res.string.dialog_cancel))
                }
            }
        )
    }
}
