package com.redpandaium.doflow.widget

import android.content.Context
import com.redpandaium.doflow.domain.model.SmartListType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

enum class WidgetFontSize(val wireValue: String, val titleSp: Int, val detailSp: Int) {
    SMALL("small", 14, 11),
    MEDIUM("medium", 16, 12),
    LARGE("large", 18, 13);

    companion object {
        fun fromWire(value: String?): WidgetFontSize =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: SMALL
    }
}

data class WidgetConfig(
    val listId: String = SmartListType.MY_DAY.stableId,
    val listTitle: String? = null,
    val opacityPercent: Int = 78,
    val fontSize: WidgetFontSize = WidgetFontSize.SMALL,
    val showCompleted: Boolean = false,
    val showTaskDetails: Boolean = true,
    val overdueOnly: Boolean = false
)

object WidgetConfigStore {
    private const val PREFS_NAME = "doflow_widget_config"

    private val configCache = ConcurrentHashMap<Int, WidgetConfig>()
    private val calendarOffsetCache = ConcurrentHashMap<Int, Int>()

    private val _changeVersion = MutableStateFlow(0)
    val changeVersion: StateFlow<Int> = _changeVersion.asStateFlow()

    private val _calendarChangeVersion = MutableStateFlow(0)
    val calendarChangeVersion: StateFlow<Int> = _calendarChangeVersion.asStateFlow()

    fun notifyChanged() {
        _changeVersion.value += 1
    }

    fun notifyCalendarChanged() {
        _calendarChangeVersion.value += 1
    }

    fun getConfig(context: Context, appWidgetId: Int): WidgetConfig {
        if (appWidgetId >= 0) {
            configCache[appWidgetId]?.let { return it }
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val loaded = WidgetConfig(
            listId = prefs.getString(keyId(appWidgetId), SmartListType.MY_DAY.stableId)
                ?: SmartListType.MY_DAY.stableId,
            listTitle = prefs.getString(keyTitle(appWidgetId), null),
            opacityPercent = prefs.getInt(keyOpacity(appWidgetId), 78).coerceIn(15, 100),
            fontSize = WidgetFontSize.fromWire(prefs.getString(keyFontSize(appWidgetId), null)),
            showCompleted = prefs.getBoolean(keyShowCompleted(appWidgetId), false),
            showTaskDetails = prefs.getBoolean(keyShowDetails(appWidgetId), true),
            overdueOnly = prefs.getBoolean(keyOverdue(appWidgetId), false)
        )
        if (appWidgetId >= 0) {
            configCache[appWidgetId] = loaded
        }
        return loaded
    }

    fun saveConfig(context: Context, appWidgetId: Int, config: WidgetConfig) {
        val sanitized = config.copy(opacityPercent = config.opacityPercent.coerceIn(15, 100))
        if (appWidgetId >= 0) {
            configCache[appWidgetId] = sanitized
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(keyId(appWidgetId), sanitized.listId)
            .putString(keyTitle(appWidgetId), sanitized.listTitle)
            .putInt(keyOpacity(appWidgetId), sanitized.opacityPercent)
            .putString(keyFontSize(appWidgetId), sanitized.fontSize.wireValue)
            .putBoolean(keyShowCompleted(appWidgetId), sanitized.showCompleted)
            .putBoolean(keyShowDetails(appWidgetId), sanitized.showTaskDetails)
            .putBoolean(keyOverdue(appWidgetId), sanitized.overdueOnly)
            .apply()
        notifyChanged()
    }

    fun getCalendarMonthOffset(context: Context, appWidgetId: Int): Int {
        if (appWidgetId >= 0) {
            calendarOffsetCache[appWidgetId]?.let { return it }
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val offset = prefs.getInt(keyCalOffset(appWidgetId), 0)
        if (appWidgetId >= 0) {
            calendarOffsetCache[appWidgetId] = offset
        }
        return offset
    }

    fun stepCalendarMonthOffset(context: Context, appWidgetId: Int, delta: Int): Int {
        val next = (getCalendarMonthOffset(context, appWidgetId) + delta).coerceIn(-60, 60)
        if (appWidgetId >= 0) {
            calendarOffsetCache[appWidgetId] = next
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(keyCalOffset(appWidgetId), next)
            .apply()
        notifyCalendarChanged()
        return next
    }

    fun resetCalendarMonthOffset(context: Context, appWidgetId: Int) {
        if (appWidgetId >= 0) {
            calendarOffsetCache[appWidgetId] = 0
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(keyCalOffset(appWidgetId), 0)
            .apply()
        notifyCalendarChanged()
    }

    fun saveSelection(
        context: Context,
        appWidgetId: Int,
        listId: String,
        listTitle: String,
        overdueOnly: Boolean = getConfig(context, appWidgetId).overdueOnly
    ) {
        val existing = getConfig(context, appWidgetId)
        saveConfig(
            context,
            appWidgetId,
            existing.copy(listId = listId, listTitle = listTitle, overdueOnly = overdueOnly)
        )
    }

    fun removeSelection(context: Context, appWidgetId: Int) {
        configCache.remove(appWidgetId)
        calendarOffsetCache.remove(appWidgetId)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(keyId(appWidgetId))
            .remove(keyTitle(appWidgetId))
            .remove(keyOpacity(appWidgetId))
            .remove(keyFontSize(appWidgetId))
            .remove(keyShowCompleted(appWidgetId))
            .remove(keyShowDetails(appWidgetId))
            .remove(keyOverdue(appWidgetId))
            .remove(keyCalOffset(appWidgetId))
            .apply()
        notifyChanged()
    }

    private fun keyId(appWidgetId: Int) = "widget_list_id_$appWidgetId"
    private fun keyTitle(appWidgetId: Int) = "widget_list_title_$appWidgetId"
    private fun keyOpacity(appWidgetId: Int) = "widget_opacity_$appWidgetId"
    private fun keyFontSize(appWidgetId: Int) = "widget_font_size_$appWidgetId"
    private fun keyShowCompleted(appWidgetId: Int) = "widget_show_completed_$appWidgetId"
    private fun keyShowDetails(appWidgetId: Int) = "widget_show_details_$appWidgetId"
    private fun keyOverdue(appWidgetId: Int) = "widget_overdue_only_$appWidgetId"
    private fun keyCalOffset(appWidgetId: Int) = "widget_cal_month_offset_$appWidgetId"
}
