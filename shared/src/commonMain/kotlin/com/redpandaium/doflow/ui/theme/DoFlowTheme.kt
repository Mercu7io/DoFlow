package com.redpandaium.doflow.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bed
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.redpandaium.doflow.domain.model.AppThemeMode

object DoFlowColors {
    val Cobalt = Color(0xFF2564CF)
    val CobaltDark = Color(0xFF6BA5FF)
    val Teal = Color(0xFF038387)
    val Crimson = Color(0xFFC50F1F)
    val Emerald = Color(0xFF107C10)
    val Violet = Color(0xFF5C2D91)
    val Amber = Color(0xFFD97706)
    val Slate = Color(0xFF64748B)

    val PresetListSwatches = listOf(
        "#2564CF",
        "#3B82F6",
        "#EC4899",
        "#EF4444",
        "#F97316",
        "#EAB308",
        "#22C55E",
        "#14B8A6",
        "#8B5CF6",
        "#64748B"
    )

    val PresetListIcons = listOf(
        "dot",
        "list",
        "coins",
        "utensils-crossed",
        "calendar-days",
        "hotel",
        "badge-check",
        "library-big",
        "users-round",
        "book-open",
        "monitor",
        "briefcase",
        "home",
        "shopping-cart",
        "code",
        "plane",
        "heart",
        "star"
    )
}

private val LightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF2564CF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FA),
    onPrimaryContainer = Color(0xFF0A2A66),
    secondary = Color(0xFF038387),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F1F2),
    onSecondaryContainer = Color(0xFF003638),
    background = Color(0xFFF6F6F4),
    onBackground = Color(0xFF1B1C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1C1E),
    surfaceVariant = Color(0xFFEDEDEB),
    onSurfaceVariant = Color(0xFF5A5E66),
    surfaceContainerLow = Color(0xFFFAF9F8),
    surfaceContainer = Color(0xFFF3F2F1),
    surfaceContainerHigh = Color(0xFFEBEAE8),
    outline = Color(0xFFD1D3D6),
    outlineVariant = Color(0xFFE5E6E8),
    error = Color(0xFFC50F1F),
    onError = Color.White
)

private val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF70A8FF),
    onPrimary = Color(0xFF00275B),
    primaryContainer = Color(0xFF183C78),
    onPrimaryContainer = Color(0xFFDCE8FA),
    secondary = Color(0xFF4CC9CE),
    onSecondary = Color(0xFF003739),
    secondaryContainer = Color(0xFF0D4A4D),
    onSecondaryContainer = Color(0xFFD5F1F2),
    background = Color(0xFF141518),
    onBackground = Color(0xFFECEEF2),
    surface = Color(0xFF1D1F24),
    onSurface = Color(0xFFECEEF2),
    surfaceVariant = Color(0xFF282B31),
    onSurfaceVariant = Color(0xFFA2A8B4),
    surfaceContainerLow = Color(0xFF181A1E),
    surfaceContainer = Color(0xFF212429),
    surfaceContainerHigh = Color(0xFF2B2E35),
    outline = Color(0xFF3E424B),
    outlineVariant = Color(0xFF2C3038),
    error = Color(0xFFFF6B73),
    onError = Color(0xFF4A0007)
)

private val DoFlowTypography = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun DoFlowTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
        typography = DoFlowTypography,
        content = content
    )
}

fun parseColorHex(hex: String?, fallback: Color = DoFlowColors.Cobalt): Color {
    if (hex.isNullOrBlank()) return fallback
    val cleaned = hex.trim().removePrefix("#")
    return runCatching {
        when (cleaned.length) {
            6 -> Color((0xFF000000L or cleaned.toLong(16)).toInt())
            8 -> Color(cleaned.toLong(16).toInt())
            else -> fallback
        }
    }.getOrDefault(fallback)
}

fun isColorLight(color: Color): Boolean = color.luminance() > 0.58f

/**
 * Maps OpenTodo's Lucide icon catalogue names and DoFlow keys to Material Icons.
 * Returns null for "dot" / blank so callers render OpenTodo's signature colored circle dot.
 */
fun resolveListIconOrNull(iconName: String?): ImageVector? {
    val key = iconName?.trim()?.lowercase().orEmpty()
    if (key.isEmpty() || key == "dot") return null
    return when (key) {
        "work", "briefcase", "briefcase-business" -> Icons.Rounded.Work
        "home", "house", "house-plus" -> Icons.Rounded.Home
        "cart", "shopping-cart", "shopping-basket" -> Icons.Rounded.ShoppingCart
        "shopping-bag", "store" -> Icons.Rounded.ShoppingBag
        "code", "terminal", "git-branch" -> Icons.Rounded.Code
        "monitor", "tv" -> Icons.Rounded.DesktopWindows
        "laptop" -> Icons.Rounded.Laptop
        "smartphone", "tablet", "tablet-smartphone" -> Icons.Rounded.PhoneAndroid
        "travel", "plane", "plane-takeoff", "plane-landing", "luggage" -> Icons.Rounded.Flight
        "car", "car-front", "bus" -> Icons.Rounded.DirectionsCar
        "hotel" -> Icons.Rounded.Hotel
        "bed", "bed-double" -> Icons.Rounded.Bed
        "coins", "hand-coins", "dollar-sign", "badge-dollar-sign", "euro" -> Icons.Rounded.MonetizationOn
        "wallet", "wallet-cards" -> Icons.Rounded.AccountBalanceWallet
        "credit-card", "banknote" -> Icons.Rounded.CreditCard
        "piggy-bank" -> Icons.Rounded.Savings
        "receipt", "receipt-text" -> Icons.AutoMirrored.Rounded.ReceiptLong
        "utensils", "utensils-crossed", "chef-hat", "cooking-pot" -> Icons.Rounded.Restaurant
        "coffee", "cup-soda" -> Icons.Rounded.Coffee
        "calendar", "calendar-days", "calendar-range", "calendar-clock", "calendar-heart" -> Icons.Rounded.CalendarMonth
        "calendar-check", "calendar-sync" -> Icons.Rounded.EventAvailable
        "library", "library-big" -> Icons.Rounded.LocalLibrary
        "book-open", "book-open-text" -> Icons.AutoMirrored.Rounded.MenuBook
        "book", "notebook", "notebook-pen", "notebook-text" -> Icons.Rounded.Book
        "graduation-cap", "school" -> Icons.Rounded.School
        "users", "users-round", "heart-handshake", "handshake" -> Icons.Rounded.Groups
        "user", "user-round", "user-plus" -> Icons.Rounded.Person
        "badge-check" -> Icons.Rounded.Verified
        "award", "crown" -> Icons.Rounded.Verified
        "bookmark" -> Icons.Rounded.Bookmark
        "star" -> Icons.Rounded.Star
        "sun", "sun-medium" -> Icons.Rounded.WbSunny
        "moon" -> Icons.Rounded.NightsStay
        "heart", "heart-pulse", "hand-heart" -> Icons.Rounded.Favorite
        "dumbbell", "weight" -> Icons.Rounded.FitnessCenter
        "music" -> Icons.Rounded.MusicNote
        "gift", "cake", "party-popper" -> Icons.Rounded.CardGiftcard
        "leaf", "sprout", "flower", "flower-2", "trees", "tree-pine", "tree-deciduous" -> Icons.Rounded.Eco
        "wrench", "hammer", "drill", "toolbox", "cog", "settings" -> Icons.Rounded.Build
        "folder", "folder-open", "folders" -> Icons.Rounded.Folder
        "inbox" -> Icons.Rounded.Inbox
        "archive" -> Icons.Rounded.Archive
        "flag", "milestone" -> Icons.Rounded.Flag
        "target" -> Icons.Rounded.TrackChanges
        "bell" -> Icons.Rounded.Notifications
        "clock", "clock-3", "alarm-clock" -> Icons.Rounded.Alarm
        "timer", "hourglass" -> Icons.Rounded.Timer
        "list-checks", "clipboard-check" -> Icons.Rounded.CheckCircle
        else -> Icons.AutoMirrored.Rounded.FormatListBulleted
    }
}

fun resolveListIcon(iconName: String?): ImageVector =
    resolveListIconOrNull(iconName) ?: Icons.AutoMirrored.Rounded.FormatListBulleted
