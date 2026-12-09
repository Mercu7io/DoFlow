package com.redpandaium.doflow.data.local

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.redpandaium.doflow.db.DoFlowDatabase

actual class DatabaseDriverFactory(private val context: Context) {
    actual fun createDriver(): SqlDriver {
        return AndroidSqliteDriver(
            schema = DoFlowDatabase.Schema,
            context = context,
            name = "doflow.db"
        )
    }
}
