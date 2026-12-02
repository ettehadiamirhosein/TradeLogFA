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

    @Test
    fun `year stepper changes only the draft year and respects bounds`() {
        val initial = YearMonth.of(2024, 2)
        val draft = MonthYearPickerDraft(initial, yearInput = "۲۰۲۴")

        assertEquals(2023, draft.steppedYear(-1))
        assertEquals(2025, draft.steppedYear(1))
        val next = draft.copy(yearInput = checkNotNull(draft.steppedYear(1)).toString())
        assertEquals(YearMonth.of(2025, 2), next.result(MonthYearPickerAction.CONFIRM))
        assertNull(next.result(MonthYearPickerAction.CANCEL))
        assertNull(draft.copy(yearInput = "").steppedYear(1))
        assertNull(draft.copy(yearInput = Year.MAX_VALUE.toString()).steppedYear(1))
        assertNull(draft.copy(yearInput = Year.MIN_VALUE.toString()).steppedYear(-1))
    }

    @Test
    fun `current month shortcut replaces an invalid draft without committing it`() {
        val original = YearMonth.of(2024, 2)
        val current = YearMonth.of(2026, 12)
        val invalid = MonthYearPickerDraft(original, monthValue = 5, yearInput = "")
        val preview = invalid.withMonth(current)

        assertNull(invalid.confirmedMonthOrNull())
        assertEquals(original, preview.initialMonth)
        assertEquals(current, preview.result(MonthYearPickerAction.CONFIRM))
        assertNull(preview.result(MonthYearPickerAction.CANCEL))
    }

    @Test
    fun `pasted Persian year accepts the display minus sign`() {
        val month = MonthYearPickerDraft(YearMonth.of(2024, 1), yearInput = "−۱۲")

        assertEquals(YearMonth.of(-12, 1), month.confirmedMonthOrNull())
    }
}
