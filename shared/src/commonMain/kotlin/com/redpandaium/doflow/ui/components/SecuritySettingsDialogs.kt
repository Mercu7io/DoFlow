package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.data.security.AppLockManager
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.action_cancel
import com.redpandaium.doflow.resources.app_lock_confirm_password_label
import com.redpandaium.doflow.resources.app_lock_disable_title
import com.redpandaium.doflow.resources.app_lock_password_label
import com.redpandaium.doflow.resources.app_lock_password_min_error
import com.redpandaium.doflow.resources.app_lock_password_mismatch
import com.redpandaium.doflow.resources.app_lock_setup_title
import com.redpandaium.doflow.resources.app_lock_wrong_password
import com.redpandaium.doflow.resources.dialog_save
import org.jetbrains.compose.resources.stringResource

@Composable
fun AppLockSetupDialog(
    onDismiss: () -> Unit,
    onSavePassword: suspend (String) -> Boolean
) {
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var errorKey by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var trigger by remember { mutableStateOf(false) }

    LaunchedEffect(trigger) {
        if (!trigger) return@LaunchedEffect
        trigger = false
        when {
            pw.length < AppLockManager.MIN_PASSWORD_LENGTH -> errorKey = "min"
            pw != confirm -> errorKey = "mismatch"
            else -> {
                busy = true
                val ok = onSavePassword(pw)
                busy = false
                if (ok) onDismiss() else errorKey = "min"
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.app_lock_setup_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it; errorKey = null },
                    label = { Text(stringResource(Res.string.app_lock_password_label)) },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it; errorKey = null },
                    label = { Text(stringResource(Res.string.app_lock_confirm_password_label)) },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                errorKey?.let { key ->
                    Text(
                        text = stringResource(
                            if (key == "mismatch") Res.string.app_lock_password_mismatch
                            else Res.string.app_lock_password_min_error
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { trigger = true }, enabled = !busy && pw.isNotBlank()) {
                Text(stringResource(Res.string.dialog_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    )
}

@Composable
fun AppLockVerifyDisableDialog(
    onDismiss: () -> Unit,
    onVerifyAndDisable: suspend (String) -> Boolean
) {
    var pw by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var trigger by remember { mutableStateOf(false) }

    LaunchedEffect(trigger) {
        if (!trigger) return@LaunchedEffect
        trigger = false
        busy = true
        val ok = onVerifyAndDisable(pw)
        busy = false
        if (ok) onDismiss() else {
            wrong = true
            pw = ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.app_lock_disable_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it; wrong = false },
                    label = { Text(stringResource(Res.string.app_lock_password_label)) },
                    singleLine = true,
                    enabled = !busy,
                    isError = wrong,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                if (wrong) {
                    Text(
                        text = stringResource(Res.string.app_lock_wrong_password),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { trigger = true }, enabled = !busy && pw.isNotBlank()) {
                Text(stringResource(Res.string.dialog_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    )
}
