package com.tradelogfa.presentation.calendar

import java.time.Year
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarMonthYearPickerTest {
    @Test
    fun `picker draft initializes from displayed month and exposes all months`() {
        val displayedMonth = YearMonth.of(2025, 7)
        val draft = MonthYearPickerDraft(displayedMonth)

        assertEquals(displayedMonth, draft.initialMonth)
        assertEquals(7, draft.monthValue)
        assertEquals("2025", draft.yearInput)
        assertEquals(12, persianGregorianMonthNames.size)
        assertEquals(12, persianGregorianMonthNames.distinct().size)
    }

    @Test
    fun `cancel discards edited draft while confirm returns selected month`() {
        val draft = MonthYearPickerDraft(
            initialMonth = YearMonth.of(2024, 3),
            monthValue = 11,
            yearInput = "2026",
        )

        assertNull(draft.result(MonthYearPickerAction.CANCEL))
        assertEquals(
            YearMonth.of(2026, 11),
            draft.result(MonthYearPickerAction.CONFIRM),
        )
        assertEquals(YearMonth.of(2024, 3), draft.initialMonth)
    }

    @Test
    fun `year entry accepts Persian digits and valid YearMonth boundaries`() {
        assertEquals(
            YearMonth.of(2026, 11),
            MonthYearPickerDraft(
                initialMonth = YearMonth.of(2024, 1),
                monthValue = 11,
                yearInput = "۲۰۲۶",
            ).confirmedMonthOrNull(),
        )
        assertEquals(
            YearMonth.of(Year.MIN_VALUE, 1),
            MonthYearPickerDraft(
                initialMonth = YearMonth.of(2024, 1),
                monthValue = 1,
                yearInput = Year.MIN_VALUE.toString(),
            ).confirmedMonthOrNull(),
        )
        assertEquals(
            YearMonth.of(Year.MAX_VALUE, 12),
            MonthYearPickerDraft(
                initialMonth = YearMonth.of(2024, 1),
                monthValue = 12,
                yearInput = Year.MAX_VALUE.toString(),
            ).confirmedMonthOrNull(),
        )
    }

    @Test
    fun `invalid and out of range year entries cannot be confirmed`() {
        val initialMonth = YearMonth.of(2024, 1)
        val invalidInputs = listOf("", "year", "1000000000", "-1000000000")

        assertTrue(
            invalidInputs.all { input ->
                MonthYearPickerDraft(
                    initialMonth = initialMonth,
                    yearInput = input,
                ).confirmedMonthOrNull() == null
            },
        )
    }
}
