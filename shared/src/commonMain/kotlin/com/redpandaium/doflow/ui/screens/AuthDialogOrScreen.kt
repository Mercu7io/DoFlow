package com.redpandaium.doflow.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.AuthMode
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.app_name
import com.redpandaium.doflow.resources.auth_continue_offline
import com.redpandaium.doflow.resources.auth_email
import com.redpandaium.doflow.resources.auth_health_fail
import com.redpandaium.doflow.resources.auth_health_ok
import com.redpandaium.doflow.resources.auth_http_warning
import com.redpandaium.doflow.resources.auth_mode_credentials
import com.redpandaium.doflow.resources.auth_mode_pat
import com.redpandaium.doflow.resources.auth_password
import com.redpandaium.doflow.resources.auth_pat_token
import com.redpandaium.doflow.resources.auth_server_url
import com.redpandaium.doflow.resources.auth_sign_in_btn
import com.redpandaium.doflow.resources.auth_sign_out_btn
import com.redpandaium.doflow.resources.auth_sign_out_confirm_desc
import com.redpandaium.doflow.resources.auth_sign_out_confirm_title
import com.redpandaium.doflow.resources.auth_sign_out_remove_data_hint
import com.redpandaium.doflow.resources.auth_sign_out_remove_data_label
import com.redpandaium.doflow.resources.auth_subtitle
import com.redpandaium.doflow.resources.auth_test_connection
import com.redpandaium.doflow.resources.auth_title
import com.redpandaium.doflow.resources.dialog_cancel
import com.redpandaium.doflow.resources.doflow_logo
import com.redpandaium.doflow.ui.i18n.toStringResource
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun AuthDialog(
    viewModel: AuthViewModel,
    onDismiss: () -> Unit,
    onSignedOut: (clearedLocalData: Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val session by viewModel.session.collectAsState()
    var showSignOutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(session) {
        viewModel.syncFromCurrentSession()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(Res.drawable.doflow_logo),
                    contentDescription = stringResource(Res.string.app_name),
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(stringResource(Res.string.auth_title))
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.auth_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = uiState.authMode == AuthMode.CREDENTIALS,
                        onClick = { viewModel.setAuthMode(AuthMode.CREDENTIALS) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) {
                        Text(stringResource(Res.string.auth_mode_credentials), maxLines = 1)
                    }
                    SegmentedButton(
                        selected = uiState.authMode == AuthMode.PERSONAL_ACCESS_TOKEN,
                        onClick = { viewModel.setAuthMode(AuthMode.PERSONAL_ACCESS_TOKEN) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) {
                        Text(stringResource(Res.string.auth_mode_pat), maxLines = 1)
                    }
                }

                OutlinedTextField(
                    value = uiState.serverUrl,
                    onValueChange = viewModel::updateServerUrl,
                    label = { Text(stringResource(Res.string.auth_server_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val trimmedUrl = uiState.serverUrl.trim().lowercase()
                if (trimmedUrl.startsWith("http://") &&
                    !trimmedUrl.startsWith("http://localhost") &&
                    !trimmedUrl.startsWith("http://127.0.0.1")
                ) {
                    Text(
                        text = stringResource(Res.string.auth_http_warning),
                        style = MaterialTheme.typography.labelSmall,
                        color = DoFlowColors.Amber
                    )
                }

                if (uiState.authMode == AuthMode.CREDENTIALS) {
                    OutlinedTextField(
                        value = uiState.emailOrUsername,
                        onValueChange = viewModel::updateEmail,
                        label = { Text(stringResource(Res.string.auth_email)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uiState.password,
                        onValueChange = viewModel::updatePassword,
                        label = { Text(stringResource(Res.string.auth_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = uiState.patToken,
                        onValueChange = viewModel::updatePatToken,
                        label = { Text(stringResource(Res.string.auth_pat_token)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                uiState.validationError?.let { err ->
                    Text(
                        text = stringResource(err.toStringResource()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                uiState.remoteError?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                uiState.healthResult?.let { health ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (health.healthy) {
                            DoFlowColors.Emerald.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        }
                    ) {
                        Text(
                            text = if (health.healthy) {
                                stringResource(Res.string.auth_health_ok, health.serverVersion.orEmpty())
                            } else {
                                stringResource(Res.string.auth_health_fail, health.message)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (health.healthy) DoFlowColors.Emerald else MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth().padding(8.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = viewModel::testConnection,
                        enabled = !uiState.isLoading
                    ) {
                        Text(stringResource(Res.string.auth_test_connection))
                    }
                    if (session != null) {
                        TextButton(
                            onClick = { showSignOutConfirm = true },
                            enabled = !uiState.isLoading
                        ) {
                            Text(
                                stringResource(Res.string.auth_sign_out_btn),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.signIn(onSuccess = onDismiss) },
                enabled = !uiState.isLoading
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(stringResource(Res.string.auth_sign_in_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.auth_continue_offline))
            }
        }
    )

    if (showSignOutConfirm) {
        SignOutConfirmDialog(
            isLoading = uiState.isLoading,
            onDismiss = { showSignOutConfirm = false },
            onConfirm = { clearLocalData ->
                viewModel.signOut(clearLocalData = clearLocalData) {
                    showSignOutConfirm = false
                    onSignedOut(clearLocalData)
                }
            }
        )
    }
}

@Composable
fun SignOutConfirmDialog(
    isLoading: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (clearLocalData: Boolean) -> Unit
) {
    var removeLocalData by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.auth_sign_out_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(Res.string.auth_sign_out_confirm_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isLoading) { removeLocalData = !removeLocalData }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Checkbox(
                        checked = removeLocalData,
                        onCheckedChange = { if (!isLoading) removeLocalData = it },
                        enabled = !isLoading
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(Res.string.auth_sign_out_remove_data_label),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = stringResource(Res.string.auth_sign_out_remove_data_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(removeLocalData) },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(stringResource(Res.string.auth_sign_out_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) {
                Text(stringResource(Res.string.dialog_cancel))
            }
        }
    )
}
