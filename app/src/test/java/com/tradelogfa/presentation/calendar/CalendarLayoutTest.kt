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
    fun `Gregorian labels and score signs are explicit`() {
        assertEquals("نوامبر 2026 میلادی", formatGregorianMonth(YearMonth.of(2026, 11)))
        assertEquals("+3", formatScore(3L))
        assertEquals("0", formatScore(0L))
        assertEquals("-2", formatScore(-2L))
    }

    @Test
    fun `Jalali labels use Persian digits and explicit calendar name`() {
        val date = JalaliDate(year = 1403, month = 1, dayOfMonth = 1)

        assertEquals("۱ فرو", formatCompactJalaliDate(date))
        assertEquals("۱ فروردین ۱۴۰۳ هجری شمسی", formatJalaliDate(date))
    }
}
