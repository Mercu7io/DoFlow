package com.redpandaium.doflow.data.local

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.db.SqlDriver
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.db.PomodoroSessions
import com.redpandaium.doflow.db.SyncQueue
import com.redpandaium.doflow.db.Tasks

expect class DatabaseDriverFactory {
    fun createDriver(): SqlDriver
}

object DoFlowDatabaseFactory {
    private val intAdapter = object : ColumnAdapter<Int, Long> {
        override fun decode(databaseValue: Long): Int = databaseValue.toInt()
        override fun encode(value: Int): Long = value.toLong()
    }

    fun createDatabase(driver: SqlDriver): DoFlowDatabase {
        return DoFlowDatabase(
            driver = driver,
            PomodoroSessionsAdapter = PomodoroSessions.Adapter(
                planned_minutesAdapter = intAdapter,
                actual_secondsAdapter = intAdapter
            ),
            SyncQueueAdapter = SyncQueue.Adapter(
                retry_countAdapter = intAdapter,
                max_retriesAdapter = intAdapter
            ),
            TasksAdapter = Tasks.Adapter(
                priorityAdapter = intAdapter,
                estimate_minutesAdapter = intAdapter
            )
        )
    }
}
