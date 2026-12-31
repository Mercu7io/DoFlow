package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.data.security.VaultCrypto
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.action_cancel
import com.redpandaium.doflow.resources.app_lock_confirm_password_label
import com.redpandaium.doflow.resources.app_lock_password_label
import com.redpandaium.doflow.resources.app_lock_password_mismatch
import com.redpandaium.doflow.resources.app_lock_unlock_btn
import com.redpandaium.doflow.resources.app_lock_wrong_password
import com.redpandaium.doflow.resources.vault_create_btn
import com.redpandaium.doflow.resources.vault_create_title
import com.redpandaium.doflow.resources.vault_create_warning
import com.redpandaium.doflow.resources.vault_keep_unlocked
import com.redpandaium.doflow.resources.vault_name_label
import com.redpandaium.doflow.resources.vault_password_min_error
import com.redpandaium.doflow.resources.vault_unlock_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun CreateHiddenListDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, password: String, keepUnlocked: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var keepUnlocked by remember { mutableStateOf(true) }
    var errorKey by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.vault_create_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.vault_create_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorKey = null },
                    label = { Text(stringResource(Res.string.vault_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; errorKey = null },
                    label = { Text(stringResource(Res.string.app_lock_password_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it; errorKey = null },
                    label = { Text(stringResource(Res.string.app_lock_confirm_password_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { keepUnlocked = !keepUnlocked }
                        .padding(vertical = 2.dp)
                ) {
                    Checkbox(checked = keepUnlocked, onCheckedChange = { keepUnlocked = it })
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(Res.string.vault_keep_unlocked), style = MaterialTheme.typography.bodySmall)
                }
                errorKey?.let { key ->
                    Text(
                        text = when (key) {
                            "min" -> stringResource(Res.string.vault_password_min_error, VaultCrypto.MIN_PASSWORD_LENGTH)
                            "mismatch" -> stringResource(Res.string.app_lock_password_mismatch)
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        name.isBlank() -> Unit
                        password.length < VaultCrypto.MIN_PASSWORD_LENGTH -> errorKey = "min"
                        password != confirm -> errorKey = "mismatch"
                        else -> onCreate(name.trim(), password, keepUnlocked)
                    }
                },
                enabled = name.isNotBlank() && password.isNotBlank()
            ) {
                Text(stringResource(Res.string.vault_create_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        }
    )
}

@Composable
fun UnlockHiddenListDialog(
    onDismiss: () -> Unit,
    onUnlock: suspend (password: String, keepUnlocked: Boolean) -> Boolean
) {
    var password by remember { mutableStateOf("") }
    var keepUnlocked by remember { mutableStateOf(true) }
    var wrongPassword by remember { mutableStateOf(false) }
    var isUnlocking by remember { mutableStateOf(false) }
    var trigger by remember { mutableStateOf(false) }

    LaunchedEffect(trigger) {
        if (!trigger) return@LaunchedEffect
        trigger = false
        if (password.isBlank() || isUnlocking) return@LaunchedEffect
        isUnlocking = true
        wrongPassword = false
        val ok = onUnlock(password, keepUnlocked)
        isUnlocking = false
        if (ok) {
            onDismiss()
        } else {
            wrongPassword = true
            password = ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.vault_unlock_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; wrongPassword = false },
                    label = { Text(stringResource(Res.string.app_lock_password_label)) },
                    singleLine = true,
                    enabled = !isUnlocking,
                    isError = wrongPassword,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { keepUnlocked = !keepUnlocked }
                ) {
                    Checkbox(checked = keepUnlocked, onCheckedChange = { keepUnlocked = it })
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(Res.string.vault_keep_unlocked), style = MaterialTheme.typography.bodySmall)
                }
                if (wrongPassword) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(Res.string.app_lock_wrong_password),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { trigger = true },
                enabled = password.isNotBlank() && !isUnlocking
            ) {
                Text(stringResource(Res.string.app_lock_unlock_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        }
    )
}
