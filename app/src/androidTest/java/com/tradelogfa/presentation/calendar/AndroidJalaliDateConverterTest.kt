package com.tradelogfa.presentation.calendar

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidJalaliDateConverterTest {
    private val converter = AndroidJalaliDateConverter()

    // Reference: official Iranian calendars 1402-1405, Calendar Center,
    // Institute of Geophysics, University of Tehran: https://calendar.ut.ac.ir/
    @Test
    fun matchesOfficialIranianCalendarReferenceDates() {
        val referenceDates = listOf(
            LocalDate.of(2023, 3, 21) to JalaliDate(1402, 1, 1),
            LocalDate.of(2024, 3, 20) to JalaliDate(1403, 1, 1),
            LocalDate.of(2024, 2, 29) to JalaliDate(1402, 12, 10),
            LocalDate.of(2025, 3, 20) to JalaliDate(1403, 12, 30),
            LocalDate.of(2025, 3, 21) to JalaliDate(1404, 1, 1),
            LocalDate.of(2026, 3, 20) to JalaliDate(1404, 12, 29),
            LocalDate.of(2026, 3, 21) to JalaliDate(1405, 1, 1),
        )

        referenceDates.forEach { (gregorianDate, expectedJalaliDate) ->
            assertEquals(
                "Gregorian date $gregorianDate",
                expectedJalaliDate,
                converter.convert(gregorianDate),
            )
        }
    }
}
