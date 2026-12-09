package com.redpandaium.doflow.domain.recurrence

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecurrenceEngineTest {

    @Test
    fun nextOccurrence_handlesDailyAndWeekdaySkippingWeekend() {
        assertTrue(RecurrenceEngine.isValidRule("every weekday"))
        // 2026-12-11 is a Friday -> next weekday must be Monday 2026-12-14
        val next = RecurrenceEngine.nextOccurrence(
            rule = "every weekday",
            currentDueIso = "2026-12-11",
            completionDate = LocalDate(2026, 12, 11)
        )
        assertEquals("2026-12-14", next)

        val afterCompletion = RecurrenceEngine.nextOccurrence(
            rule = "every 3 days after completion",
            currentDueIso = "2026-12-01",
            completionDate = LocalDate(2026, 12, 9)
        )
        assertEquals("2026-12-12", afterCompletion)
    }

    @Test
    fun nextOccurrence_clampsMonthEndAndLeapYearAndRespectsUntil() {
        val febClamped = RecurrenceEngine.nextOccurrence(
            rule = "every month",
            currentDueIso = "2026-01-31"
        )
        assertEquals("2026-02-28", febClamped)

        val leapYearClamped = RecurrenceEngine.nextOccurrence(
            rule = "every year",
            currentDueIso = "2024-02-29"
        )
        assertEquals("2025-02-28", leapYearClamped)

        val expired = RecurrenceEngine.nextOccurrence(
            rule = "every day until 2026-12-09",
            currentDueIso = "2026-12-09"
        )
        assertNull(expired)
        assertFalse(RecurrenceEngine.isValidRule("nonsense rule"))
    }
}
