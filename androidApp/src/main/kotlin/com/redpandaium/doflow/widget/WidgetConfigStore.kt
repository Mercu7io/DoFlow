package com.redpandaium.doflow.widget

import android.content.Context
import com.redpandaium.doflow.domain.model.SmartListType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    private val _changeVersion = MutableStateFlow(0)
    val changeVersion: StateFlow<Int> = _changeVersion.asStateFlow()

    fun notifyChanged() {
        _changeVersion.value += 1
    }

    fun getConfig(context: Context, appWidgetId: Int): WidgetConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WidgetConfig(
            listId = prefs.getString(keyId(appWidgetId), SmartListType.MY_DAY.stableId)
                ?: SmartListType.MY_DAY.stableId,
            listTitle = prefs.getString(keyTitle(appWidgetId), null),
            opacityPercent = prefs.getInt(keyOpacity(appWidgetId), 78).coerceIn(15, 100),
            fontSize = WidgetFontSize.fromWire(prefs.getString(keyFontSize(appWidgetId), null)),
            showCompleted = prefs.getBoolean(keyShowCompleted(appWidgetId), false),
            showTaskDetails = prefs.getBoolean(keyShowDetails(appWidgetId), true),
            overdueOnly = prefs.getBoolean(keyOverdue(appWidgetId), false)
        )
    }

    fun saveConfig(context: Context, appWidgetId: Int, config: WidgetConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(keyId(appWidgetId), config.listId)
            .putString(keyTitle(appWidgetId), config.listTitle)
            .putInt(keyOpacity(appWidgetId), config.opacityPercent.coerceIn(15, 100))
            .putString(keyFontSize(appWidgetId), config.fontSize.wireValue)
            .putBoolean(keyShowCompleted(appWidgetId), config.showCompleted)
            .putBoolean(keyShowDetails(appWidgetId), config.showTaskDetails)
            .putBoolean(keyOverdue(appWidgetId), config.overdueOnly)
            .commit()
        notifyChanged()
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

    fun isOverdueOnly(context: Context, appWidgetId: Int): Boolean =
        getConfig(context, appWidgetId).overdueOnly

    fun getSelectedListId(context: Context, appWidgetId: Int): String =
        getConfig(context, appWidgetId).listId

    fun getSelectedListTitle(context: Context, appWidgetId: Int): String? =
        getConfig(context, appWidgetId).listTitle

    fun removeSelection(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(keyId(appWidgetId))
            .remove(keyTitle(appWidgetId))
            .remove(keyOpacity(appWidgetId))
            .remove(keyFontSize(appWidgetId))
            .remove(keyShowCompleted(appWidgetId))
            .remove(keyShowDetails(appWidgetId))
            .remove(keyOverdue(appWidgetId))
            .commit()
        notifyChanged()
    }

    private fun keyId(appWidgetId: Int) = "widget_list_id_$appWidgetId"
    private fun keyTitle(appWidgetId: Int) = "widget_list_title_$appWidgetId"
    private fun keyOpacity(appWidgetId: Int) = "widget_opacity_$appWidgetId"
    private fun keyFontSize(appWidgetId: Int) = "widget_font_size_$appWidgetId"
    private fun keyShowCompleted(appWidgetId: Int) = "widget_show_completed_$appWidgetId"
    private fun keyShowDetails(appWidgetId: Int) = "widget_show_details_$appWidgetId"
    private fun keyOverdue(appWidgetId: Int) = "widget_overdue_only_$appWidgetId"
}
