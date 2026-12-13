package com.redpandaium.doflow.wear.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme

object WearPalette {
    val Cobalt = Color(0xFF2564CF)
    val CobaltDark = Color(0xFF1A438A)
    val SurfaceCard = Color(0xFF1A1D24)
    val SurfaceElevated = Color(0xFF242934)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Crimson = Color(0xFFEF4444)
    val Teal = Color(0xFF14B8A6)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
}

private val WearDarkColors = Colors(
    primary = WearPalette.Cobalt,
    primaryVariant = WearPalette.CobaltDark,
    secondary = WearPalette.Emerald,
    secondaryVariant = WearPalette.Teal,
    background = Color.Black,
    surface = WearPalette.SurfaceCard,
    error = WearPalette.Crimson,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = WearPalette.TextPrimary,
    onSurface = WearPalette.TextPrimary,
    onSurfaceVariant = WearPalette.TextSecondary,
    onError = Color.White
)

@Composable
fun DoFlowWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = WearDarkColors,
        content = content
    )
}
