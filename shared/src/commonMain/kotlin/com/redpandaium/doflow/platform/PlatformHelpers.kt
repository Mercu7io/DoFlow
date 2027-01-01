package com.redpandaium.doflow.platform

import androidx.compose.runtime.Composable

expect class SoundEffects {
    fun playCompletionChime()
}

expect class ExternalBrowserLauncher {
    fun openUrl(url: String): Boolean
    fun openFeedbackForm(baseUrl: String): Boolean
}

@Composable
expect fun rememberCopyToClipboard(): (text: String) -> Unit
