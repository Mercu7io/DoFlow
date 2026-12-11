package com.redpandaium.doflow.domain.parser

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuickAddParserTest {
    private val fixedToday = LocalDate(2026, 12, 10)

    @Test
    fun parse_extractsDatePriorityImportantAndLabels() {
        val result = QuickAddParser.parse(
            rawInput = "Pay electricity bill tomorrow !1 #Finance #Bills *",
            today = fixedToday
        )
        assertEquals("Pay electricity bill", result.title)
        assertEquals("2026-12-11", result.dueDate)
        assertEquals(1, result.priority)
        assertTrue(result.isImportant)
        assertEquals(listOf("Finance", "Bills"), result.labelNames)
    }

    @Test
    fun parse_supportsTodayExplicitDateAndPriorityAliases() {
        val todayRes = QuickAddParser.parse("Call doctor today !high", fixedToday)
        assertEquals("Call doctor", todayRes.title)
        assertEquals("2026-12-10", todayRes.dueDate)
        assertEquals(2, todayRes.priority)
        assertFalse(todayRes.isImportant)

        val dateRes = QuickAddParser.parse("Quarterly review 2027-01-15 !medium #work", fixedToday)
        assertEquals("Quarterly review", dateRes.title)
        assertEquals("2027-01-15", dateRes.dueDate)
        assertEquals(3, dateRes.priority)
        assertEquals(listOf("work"), dateRes.labelNames)
    }

    @Test
    fun parse_handlesBlankInvalidDateAndModifierOnlyEdgeCases() {
        val blank = QuickAddParser.parse("   ", fixedToday)
        assertEquals("", blank.title)
        assertNull(blank.dueDate)

        val invalidDate = QuickAddParser.parse("Fix bug 2026-99-99 !4", fixedToday)
        assertEquals("Fix bug 2026-99-99", invalidDate.title)
        assertNull(invalidDate.dueDate)
        assertEquals(4, invalidDate.priority)

        val modifierOnly = QuickAddParser.parse("today *", fixedToday)
        assertEquals("today *", modifierOnly.title)
        assertEquals("2026-12-10", modifierOnly.dueDate)
        assertTrue(modifierOnly.isImportant)
    }

    @Test
    fun detectDateSuggestion_recognizesMultilingualDatesAndTimes() {
        val frTomorrow = QuickAddParser.detectDateSuggestion("Appeler le plombier demain 14h30", fixedToday)
        assertEquals("2026-12-11", frTomorrow?.dateIso)
        assertEquals("14:30", frTomorrow?.timeHhMm)
        assertEquals("Appeler le plombier", frTomorrow?.cleanedTitle)

        // 2026-12-10 is Thursday -> next Monday is 2026-12-14
        val weekday = QuickAddParser.detectDateSuggestion("Dentist monday 9:30am", fixedToday)
        assertEquals("2026-12-14", weekday?.dateIso)
        assertEquals("09:30", weekday?.timeHhMm)
        assertEquals("Dentist", weekday?.cleanedTitle)

        val slash = QuickAddParser.detectDateSuggestion("Tax filing 15/12", fixedToday)
        assertEquals("2026-12-15", slash?.dateIso)
        assertNull(slash?.timeHhMm)

        val none = QuickAddParser.detectDateSuggestion("Fix error 2026 in code", fixedToday)
        assertNull(none)
    }
}
