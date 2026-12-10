package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.dialog_delete
import com.redpandaium.doflow.resources.dialog_edit_list_title
import com.redpandaium.doflow.resources.dialog_list_color
import com.redpandaium.doflow.resources.dialog_list_icon
import com.redpandaium.doflow.resources.dialog_list_name_hint
import com.redpandaium.doflow.resources.dialog_new_list_title
import com.redpandaium.doflow.resources.dialog_save
import com.redpandaium.doflow.resources.project_no_parent
import com.redpandaium.doflow.resources.project_parent_label
import com.redpandaium.doflow.ui.i18n.toStringResource
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.theme.parseColorHex
import com.redpandaium.doflow.ui.theme.resolveListIconOrNull
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectEditorDialog(
    existingProject: ProjectItem?,
    error: ValidationError?,
    onDismiss: () -> Unit,
    onSave: (name: String, colorHex: String, iconName: String, parentId: String?) -> Unit,
    allProjects: List<ProjectItem> = emptyList(),
    initialParentId: String? = existingProject?.parentId,
    onDelete: (() -> Unit)? = null
) {
    var name by remember(existingProject?.id) { mutableStateOf(existingProject?.name.orEmpty()) }
    var colorHex by remember(existingProject?.id) { mutableStateOf(existingProject?.colorHex ?: DoFlowColors.PresetListSwatches.first()) }
    var iconName by remember(existingProject?.id) { mutableStateOf(existingProject?.iconName ?: "dot") }
    var selectedParentId by remember(existingProject?.id, initialParentId) {
        mutableStateOf(existingProject?.parentId ?: initialParentId)
    }
    var parentMenuOpen by remember { mutableStateOf(false) }

    val availableParents = remember(allProjects, existingProject?.id) {
        val blockedIds = mutableSetOf<String>()
        if (existingProject != null) {
            blockedIds += existingProject.id
            var added = true
            while (added) {
                added = false
                for (p in allProjects) {
                    if (p.parentId in blockedIds && p.id !in blockedIds) {
                        blockedIds += p.id
                        added = true
                    }
                }
            }
        }
        allProjects.filter { it.id !in blockedIds }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingProject == null) {
                    stringResource(Res.string.dialog_new_list_title)
                } else {
                    stringResource(Res.string.dialog_edit_list_title)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(Res.string.dialog_list_name_hint)) },
                    singleLine = true,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(
                        text = stringResource(error.toStringResource()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (availableParents.isNotEmpty()) {
                    Text(stringResource(Res.string.project_parent_label), style = MaterialTheme.typography.labelMedium)
                    Box {
                        val selectedParentName = availableParents.firstOrNull { it.id == selectedParentId }?.name
                            ?: stringResource(Res.string.project_no_parent)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().clickable { parentMenuOpen = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SubdirectoryArrowRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = selectedParentName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                            }
                        }
                        DropdownMenu(
                            expanded = parentMenuOpen,
                            onDismissRequest = { parentMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.project_no_parent)) },
                                onClick = {
                                    selectedParentId = null
                                    parentMenuOpen = false
                                }
                            )
                            availableParents.forEach { cand ->
                                DropdownMenuItem(
                                    text = { Text(cand.name) },
                                    onClick = {
                                        selectedParentId = cand.id
                                        parentMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                Text(stringResource(Res.string.dialog_list_color), style = MaterialTheme.typography.labelMedium)
                val swatches = remember(existingProject?.colorHex) {
                    val cur = existingProject?.colorHex?.uppercase()
                    if (cur != null && DoFlowColors.PresetListSwatches.none { it.equals(cur, ignoreCase = true) }) {
                        listOf(cur) + DoFlowColors.PresetListSwatches
                    } else {
                        DoFlowColors.PresetListSwatches
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    swatches.forEach { hex ->
                        val c = parseColorHex(hex)
                        val selected = hex.equals(colorHex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Text(stringResource(Res.string.dialog_list_icon), style = MaterialTheme.typography.labelMedium)
                val iconChoices = remember(existingProject?.iconName) {
                    val cur = existingProject?.iconName?.takeIf { it.isNotBlank() }
                    if (cur != null && DoFlowColors.PresetListIcons.none { it.equals(cur, ignoreCase = true) }) {
                        listOf(cur) + DoFlowColors.PresetListIcons
                    } else {
                        DoFlowColors.PresetListIcons
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    iconChoices.forEach { iconKey ->
                        val selected = iconKey.equals(iconName, ignoreCase = true)
                        val iconVec = resolveListIconOrNull(iconKey)
                        val tint = if (selected) parseColorHex(colorHex) else MaterialTheme.colorScheme.onSurfaceVariant
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { iconName = iconKey }
                        ) {
                            if (iconVec != null) {
                                Icon(
                                    imageVector = iconVec,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.padding(8.dp).size(20.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier.padding(8.dp).size(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(parseColorHex(colorHex))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existingProject != null && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(Res.string.dialog_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                Button(onClick = { onSave(name, colorHex, iconName, selectedParentId) }) {
                    Text(stringResource(Res.string.dialog_save))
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
