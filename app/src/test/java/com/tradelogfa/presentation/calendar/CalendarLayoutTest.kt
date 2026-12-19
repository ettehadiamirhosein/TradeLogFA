package com.tradelogfa.presentation.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarLayoutTest {
    @Test
    fun `week order is Saturday through Friday`() {
        assertEquals(
            listOf(
                DayOfWeek.SATURDAY,
                DayOfWeek.SUNDAY,
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
            ),
            saturdayFirstWeekDays,
        )
    }

    @Test
    fun `November 2026 starts in Sunday column`() {
        val firstWeek = calendarWeeks(YearMonth.of(2026, 11)).first()

        assertNull(firstWeek[0])
        assertEquals(LocalDate.of(2026, 11, 1), firstWeek[1])
        assertEquals(LocalDate.of(2026, 11, 6), firstWeek[6])
    }

    @Test
    fun `leap year February contains all twenty nine days`() {
        val dates = calendarWeeks(YearMonth.of(2024, 2)).flatten().filterNotNull()

        assertEquals(29, dates.size)
        assertEquals(LocalDate.of(2024, 2, 1), dates.first())
        assertEquals(LocalDate.of(2024, 2, 29), dates.last())
    }

    @Test
    fun `every Gregorian month has seven column complete weeks`() {
        (1..12).forEach { monthNumber ->
            val month = YearMonth.of(2025, monthNumber)
            val weeks = calendarWeeks(month)
            val dates = weeks.flatten().filterNotNull()

            assertTrue(weeks.all { it.size == 7 })
            assertEquals(month.lengthOfMonth(), dates.size)
            assertTrue(dates.all { YearMonth.from(it) == month })
        }
    }

    @Test
    fun `Gregorian date parts and score signs are preserved without a calendar suffix`() {
        assertEquals("نوامبر 2026", formatGregorianMonth(YearMonth.of(2026, 11)))
        assertEquals("2 نوامبر 2026", formatGregorianDate(LocalDate.of(2026, 11, 2)))
        assertEquals("+3", formatScore(3L))
        assertEquals("0", formatScore(0L))
        assertEquals("−2", formatScore(-2L))
        assertEquals("−9223372036854775808", formatScore(Long.MIN_VALUE))
    }

    @Test
    fun `weekly and monthly TP SL counts include only their own calendar days`() {
        val month = YearMonth.of(2026, 11)
        val weeks = calendarWeeks(month)
        val state = CalendarUiState(
            selectedMonth = month,
            daySummaries = mapOf(
                LocalDate.of(2026, 11, 1) to CalendarDaySummary(3, 5, takeProfitCount = 2, stopLossCount = 1),
                LocalDate.of(2026, 11, 2) to CalendarDaySummary(2, 0),
                LocalDate.of(2026, 11, 7) to CalendarDaySummary(1, -4, takeProfitCount = 0, stopLossCount = 2),
            ),
        )

        assertEquals(CalendarOutcomeCounts(2L, 1L), state.outcomeCountsForWeek(weeks.first()))
        assertEquals(CalendarOutcomeCounts(0L, 2L), state.outcomeCountsForWeek(weeks[1]))
        assertEquals(CalendarOutcomeCounts(2L, 3L), state.monthlyOutcomeCounts)
    }

    @Test
    fun `Jalali labels preserve month and Persian digits without the requested word`() {
        val date = JalaliDate(year = 1403, month = 1, dayOfMonth = 1)

        assertEquals("۱ فرو", formatCompactJalaliDate(date))
        assertEquals("۱ فروردین ۱۴۰۳ هجری", formatJalaliDate(date))
    }

    @Test
    fun `unrepresentable Jalali label does not block the Gregorian day`() {
        val converter = JalaliDateConverter { throw ArithmeticException("Date out of range") }

        assertNull(converter.convertForDisplay(LocalDate.MAX))
        assertEquals(LocalDate.MAX, calendarWeeks(YearMonth.from(LocalDate.MAX)).flatten().filterNotNull().last())
    }
}
