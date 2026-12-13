package com.redpandaium.doflow.wear.ui

import android.app.RemoteInput
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.wear.input.RemoteInputIntentHelper

private const val KEY_TEXT_INPUT = "doflow_wear_text_input"

/**
 * Reusable Wear OS RemoteInput launcher (voice dictation + on-watch keyboard).
 */
@Composable
fun rememberWearTextInputLauncher(
    promptLabel: String,
    onTextSubmitted: (String) -> Unit
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data ?: return@rememberLauncherForActivityResult
        val bundle = RemoteInput.getResultsFromIntent(data) ?: return@rememberLauncherForActivityResult
        val submitted = bundle.getCharSequence(KEY_TEXT_INPUT)?.toString()?.trim().orEmpty()
        if (submitted.isNotEmpty()) {
            onTextSubmitted(submitted)
        }
    }

    return {
        val remoteInput = RemoteInput.Builder(KEY_TEXT_INPUT)
            .setLabel(promptLabel)
            .build()
        val intent: Intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
        runCatching { launcher.launch(intent) }
    }
}
