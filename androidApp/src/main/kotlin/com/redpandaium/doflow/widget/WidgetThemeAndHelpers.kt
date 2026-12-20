package com.redpandaium.doflow.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.ui.graphics.Color
import com.redpandaium.doflow.MainActivity
import com.redpandaium.doflow.domain.model.AppThemeMode
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.util.DateHelpers

internal data class WidgetThemePalette(
    val isDark: Boolean,
    val cardBg: Color,
    val headerBg: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val dividerColor: Color,
    val accentColor: Color,
    val starActiveColor: Color,
    val urgentColor: Color,
    val highColor: Color,
    val eventColor: Color
)

internal object WidgetThemeAndHelpers {

    fun resolveIsDark(context: Context, themeMode: AppThemeMode): Boolean = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM ->
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    fun buildPalette(isDark: Boolean, opacityPercent: Int = 88): WidgetThemePalette {
        val bodyAlpha = (opacityPercent.coerceIn(15, 100)) / 100f
        val headerAlpha = (bodyAlpha + 0.14f).coerceIn(0.35f, 0.98f)
        return WidgetThemePalette(
            isDark = isDark,
            cardBg = if (isDark) Color(0xFF1A1C20).copy(alpha = bodyAlpha) else Color(0xFFFFFFFF).copy(alpha = bodyAlpha),
            headerBg = if (isDark) Color(0xFF282B30).copy(alpha = headerAlpha) else Color(0xFFEEF2F7).copy(alpha = headerAlpha),
            primaryText = if (isDark) Color(0xFFF3F4F6) else Color(0xFF181A1E),
            secondaryText = if (isDark) Color(0xFFA1A6B0) else Color(0xFF5F6368),
            dividerColor = if (isDark) Color(0x36FFFFFF) else Color(0x22000000),
            accentColor = if (isDark) Color(0xFF6BA5FF) else Color(0xFF2564CF),
            starActiveColor = Color(0xFFEC4899),
            urgentColor = Color(0xFFEF4444),
            highColor = Color(0xFFF59E0B),
            eventColor = Color(0xFF10B981)
        )
    }

    /**
     * Pure CPU formatting without suspend resource I/O inside loops so Glance updates stay sub-50ms.
     */
    fun formatTaskDetailsFast(
        task: TaskItem,
        showProjectBadge: Boolean,
        todayLabel: String,
        tomorrowLabel: String
    ): String {
        val parts = ArrayList<String>(3)
        val projectName = task.projectName
        if (showProjectBadge && !projectName.isNullOrBlank()) {
            parts.add(projectName)
        }
        if (task.totalSteps > 0) {
            parts.add("${task.completedSteps}/${task.totalSteps}")
        }
        val dueDate = task.dueDate
        if (!dueDate.isNullOrBlank()) {
            val dueText = when {
                DateHelpers.isToday(dueDate) -> todayLabel
                DateHelpers.isTomorrow(dueDate) -> tomorrowLabel
                else -> DateHelpers.formatShortIsoDate(dueDate)
            }
            parts.add(if (task.dueTime != null) "$dueText ${task.dueTime}" else dueText)
        }
        return parts.joinToString(" • ")
    }

    fun openCalendarIntent(context: Context, dateIso: String? = null): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_CALENDAR, true)
            if (!dateIso.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_CALENDAR_DATE, dateIso)
            }
            data = Uri.parse("doflow://widget/calendar/${dateIso ?: "today"}")
        }
}
