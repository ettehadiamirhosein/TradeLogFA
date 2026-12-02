package com.tradelogfa.data.repository

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthEpochDayRangeTest {
    @Test
    fun `range includes month start and excludes next month start`() {
        val range = YearMonth.of(2026, 11).toEpochDayRange()

        assertEquals(LocalDate.of(2026, 11, 1).toEpochDay(), range.startInclusive)
        assertEquals(LocalDate.of(2026, 12, 1).toEpochDay(), range.endExclusive)
    }

    @Test
    fun `December range ends at January of next year`() {
        val range = YearMonth.of(2026, 12).toEpochDayRange()

        assertEquals(LocalDate.of(2026, 12, 1).toEpochDay(), range.startInclusive)
        assertEquals(LocalDate.of(2027, 1, 1).toEpochDay(), range.endExclusive)
    }

    @Test
    fun `leap year February contains twenty nine epoch days`() {
        val range = YearMonth.of(2024, 2).toEpochDayRange()

        assertEquals(LocalDate.of(2024, 2, 1).toEpochDay(), range.startInclusive)
        assertEquals(LocalDate.of(2024, 3, 1).toEpochDay(), range.endExclusive)
        assertEquals(29L, range.endExclusive - range.startInclusive)
    }

    @Test
    fun `pre 1970 December has negative start and zero exclusive end`() {
        val range = YearMonth.of(1969, 12).toEpochDayRange()

        assertTrue(range.startInclusive < 0L)
        assertEquals(LocalDate.of(1969, 12, 1).toEpochDay(), range.startInclusive)
        assertEquals(0L, range.endExclusive)
    }

    @Test
    fun `last Gregorian month can still be queried by its exclusive epoch boundary`() {
        val month = YearMonth.from(LocalDate.MAX)
        val range = month.toEpochDayRange()

        assertEquals(month.atDay(1).toEpochDay(), range.startInclusive)
        assertEquals(LocalDate.MAX.toEpochDay() + 1L, range.endExclusive)
    }
}
