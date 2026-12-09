package com.redpandaium.doflow.ui.components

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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.E2eeState
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.e2ee_disabled_status
import com.redpandaium.doflow.resources.e2ee_lock_button
import com.redpandaium.doflow.resources.e2ee_locked_banner
import com.redpandaium.doflow.resources.e2ee_passphrase_label
import com.redpandaium.doflow.resources.e2ee_passphrase_tab
import com.redpandaium.doflow.resources.e2ee_recovery_label
import com.redpandaium.doflow.resources.e2ee_recovery_tab
import com.redpandaium.doflow.resources.e2ee_title
import com.redpandaium.doflow.resources.e2ee_unlock_button
import com.redpandaium.doflow.resources.e2ee_unlocked_status
import org.jetbrains.compose.resources.stringResource

@Composable
fun E2eeBannerIfLocked(
    e2eeState: E2eeState,
    onUnlockPassphrase: (String, (Boolean) -> Unit) -> Unit,
    onUnlockRecoveryKey: (String, (Boolean) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!e2eeState.isEnabledOnServer || e2eeState.isUnlocked) return
    var showDialog by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(Res.string.e2ee_locked_banner),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = { showDialog = true }) {
                Text(stringResource(Res.string.e2ee_unlock_button))
            }
        }
    }

    if (showDialog) {
        E2eeUnlockDialog(
            e2eeState = e2eeState,
            onDismiss = { showDialog = false },
            onUnlockPassphrase = { pass ->
                onUnlockPassphrase(pass) { ok -> if (ok) showDialog = false }
            },
            onUnlockRecoveryKey = { key ->
                onUnlockRecoveryKey(key) { ok -> if (ok) showDialog = false }
            }
        )
    }
}

@Composable
fun E2eeSettingsCard(
    e2eeState: E2eeState,
    onUnlockPassphrase: (String, (Boolean) -> Unit) -> Unit,
    onUnlockRecoveryKey: (String, (Boolean) -> Unit) -> Unit,
    onLock: () -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (e2eeState.isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(stringResource(Res.string.e2ee_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            val statusText = when {
                !e2eeState.isEnabledOnServer -> stringResource(Res.string.e2ee_disabled_status)
                e2eeState.isUnlocked -> stringResource(Res.string.e2ee_unlocked_status)
                else -> stringResource(Res.string.e2ee_locked_banner)
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (e2eeState.isEnabledOnServer) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!e2eeState.isUnlocked) {
                        Button(onClick = { showDialog = true }) {
                            Text(stringResource(Res.string.e2ee_unlock_button))
                        }
                    } else {
                        OutlinedButton(onClick = onLock) {
                            Text(stringResource(Res.string.e2ee_lock_button))
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        E2eeUnlockDialog(
            e2eeState = e2eeState,
            onDismiss = { showDialog = false },
            onUnlockPassphrase = { pass ->
                onUnlockPassphrase(pass) { ok -> if (ok) showDialog = false }
            },
            onUnlockRecoveryKey = { key ->
                onUnlockRecoveryKey(key) { ok -> if (ok) showDialog = false }
            }
        )
    }
}

@Composable
fun E2eeUnlockDialog(
    e2eeState: E2eeState,
    onDismiss: () -> Unit,
    onUnlockPassphrase: (String) -> Unit,
    onUnlockRecoveryKey: (String) -> Unit
) {
    var mode by remember { mutableIntStateOf(0) }
    var secretInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.e2ee_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == 0,
                        onClick = { mode = 0; secretInput = "" },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) {
                        Text(stringResource(Res.string.e2ee_passphrase_tab), maxLines = 1)
                    }
                    SegmentedButton(
                        selected = mode == 1,
                        onClick = { mode = 1; secretInput = "" },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) {
                        Text(stringResource(Res.string.e2ee_recovery_tab), maxLines = 1)
                    }
                }

                if (mode == 0) {
                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = { secretInput = it },
                        label = { Text(stringResource(Res.string.e2ee_passphrase_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = { secretInput = it },
                        label = { Text(stringResource(Res.string.e2ee_recovery_label)) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                e2eeState.errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !e2eeState.isUnlocking && secretInput.isNotBlank(),
                onClick = {
                    if (mode == 0) onUnlockPassphrase(secretInput) else onUnlockRecoveryKey(secretInput)
                }
            ) {
                if (e2eeState.isUnlocking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(Res.string.e2ee_unlock_button))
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
