package com.redpandaium.doflow.platform

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit
) {
    // Desktop Esc key is handled directly via onPreviewKeyEvent in DoFlowApp.
}
