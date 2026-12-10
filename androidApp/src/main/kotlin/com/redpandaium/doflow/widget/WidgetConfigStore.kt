package com.redpandaium.doflow.widget

import android.content.Context
import com.redpandaium.doflow.domain.model.SmartListType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object WidgetConfigStore {
    private const val PREFS_NAME = "doflow_widget_config"

    private val _changeVersion = MutableStateFlow(0)
    val changeVersion: StateFlow<Int> = _changeVersion.asStateFlow()

    fun notifyChanged() {
        _changeVersion.value += 1
    }

    fun saveSelection(
        context: Context,
        appWidgetId: Int,
        listId: String,
        listTitle: String,
        overdueOnly: Boolean = false
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(keyId(appWidgetId), listId)
            .putString(keyTitle(appWidgetId), listTitle)
            .putBoolean(keyOverdue(appWidgetId), overdueOnly)
            .commit()
        notifyChanged()
    }

    fun isOverdueOnly(context: Context, appWidgetId: Int): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(keyOverdue(appWidgetId), false)
    }

    fun getSelectedListId(context: Context, appWidgetId: Int): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(keyId(appWidgetId), SmartListType.MY_DAY.stableId)
            ?: SmartListType.MY_DAY.stableId
    }

    fun getSelectedListTitle(context: Context, appWidgetId: Int): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(keyTitle(appWidgetId), null)
    }

    fun removeSelection(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(keyId(appWidgetId))
            .remove(keyTitle(appWidgetId))
            .remove(keyOverdue(appWidgetId))
            .commit()
        notifyChanged()
    }

    private fun keyId(appWidgetId: Int) = "widget_list_id_$appWidgetId"
    private fun keyTitle(appWidgetId: Int) = "widget_list_title_$appWidgetId"
    private fun keyOverdue(appWidgetId: Int) = "widget_overdue_only_$appWidgetId"
}
