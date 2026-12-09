package com.redpandaium.doflow.widget

import android.content.Context
import com.redpandaium.doflow.domain.model.SmartListType

object WidgetConfigStore {
    private const val PREFS_NAME = "doflow_widget_config"

    fun saveSelection(context: Context, appWidgetId: Int, listId: String, listTitle: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(keyId(appWidgetId), listId)
            .putString(keyTitle(appWidgetId), listTitle)
            .apply()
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
            .apply()
    }

    private fun keyId(appWidgetId: Int) = "widget_list_id_$appWidgetId"
    private fun keyTitle(appWidgetId: Int) = "widget_list_title_$appWidgetId"
}
