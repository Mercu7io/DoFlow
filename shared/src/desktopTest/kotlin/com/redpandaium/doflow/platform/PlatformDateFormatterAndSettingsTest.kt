package com.redpandaium.doflow.platform

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.redpandaium.doflow.data.local.DoFlowDatabaseFactory
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.db.DoFlowDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlatformDateFormatterAndSettingsTest {

    @Test
    fun formatShortDate_respectsDeviceLocaleDateOrder() {
        val prev = Locale.getDefault()
        try {
            val sample = LocalDate(2026, 12, 25)
            Locale.setDefault(Locale.FRANCE)
            assertEquals("25/12/2026", PlatformDateFormatter.formatShortDate(sample))

            Locale.setDefault(Locale.US)
            assertEquals("12/25/2026", PlatformDateFormatter.formatShortDate(sample))
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun settingsRepository_persistsWearStartOnListsOption() = runBlocking {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        DoFlowDatabase.Schema.create(driver)
        val db = DoFlowDatabaseFactory.createDatabase(driver)
        val repo = SettingsRepository(db)

        assertFalse(repo.getSettings().wearStartOnLists)
        repo.updateWearStartOnLists(true)
        assertTrue(repo.observeSettings().first { it.wearStartOnLists }.wearStartOnLists)
        repo.updateWearStartOnLists(false)
        assertFalse(repo.getSettings().wearStartOnLists)
    }
}
