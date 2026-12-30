package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.app_lock_biometric_btn
import com.redpandaium.doflow.resources.app_lock_cooldown_fmt
import com.redpandaium.doflow.resources.app_lock_password_label
import com.redpandaium.doflow.resources.app_lock_screen_subtitle
import com.redpandaium.doflow.resources.app_lock_screen_title
import com.redpandaium.doflow.resources.app_lock_unlock_btn
import com.redpandaium.doflow.resources.app_lock_wrong_password
import com.redpandaium.doflow.resources.app_name
import com.redpandaium.doflow.resources.doflow_logo
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil

@Composable
fun AppLockScreen(
    biometricsAvailable: Boolean,
    cooldownUntilMs: Long,
    onUnlockWithPassword: suspend (String) -> Boolean,
    onPromptBiometrics: ((Boolean) -> Unit) -> Unit,
    onBiometricsSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    var password by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(currentEpochMillis()) }

    LaunchedEffect(cooldownUntilMs) {
        while (cooldownUntilMs > currentEpochMillis()) {
            nowMs = currentEpochMillis()
            delay(500L)
        }
        nowMs = currentEpochMillis()
    }

    LaunchedEffect(biometricsAvailable) {
        if (biometricsAvailable) {
            onPromptBiometrics { ok ->
                if (ok) onBiometricsSuccess()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { password = "" }
    }

    val remainingSec = ((cooldownUntilMs - nowMs).coerceAtLeast(0L) / 1000.0).let { ceil(it).toInt() }
    val inCooldown = remainingSec > 0

    var submitRequested by remember { mutableStateOf(false) }
    LaunchedEffect(submitRequested) {
        if (!submitRequested) return@LaunchedEffect
        submitRequested = false
        if (password.isBlank() || inCooldown || isVerifying) return@LaunchedEffect
        isVerifying = true
        showError = false
        val ok = onUnlockWithPassword(password)
        isVerifying = false
        if (!ok) {
            showError = true
            password = ""
            nowMs = currentEpochMillis()
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(Res.drawable.doflow_logo),
                contentDescription = stringResource(Res.string.app_name),
                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(Res.string.app_lock_screen_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.app_lock_screen_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))

            Column(modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth()) {
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        showError = false
                    },
                    label = { Text(stringResource(Res.string.app_lock_password_label)) },
                    singleLine = true,
                    enabled = !isVerifying && !inCooldown,
                    isError = showError,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitRequested = true }),
                    modifier = Modifier.fillMaxWidth()
                )
                if (inCooldown) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(Res.string.app_lock_cooldown_fmt, remainingSec),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (showError) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(Res.string.app_lock_wrong_password),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { submitRequested = true },
                    enabled = password.isNotBlank() && !isVerifying && !inCooldown,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(Res.string.app_lock_unlock_btn))
                }
                if (biometricsAvailable) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onPromptBiometrics { ok ->
                                if (ok) onBiometricsSuccess()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(stringResource(Res.string.app_lock_biometric_btn))
                    }
                }
            }
        }
    }
}
