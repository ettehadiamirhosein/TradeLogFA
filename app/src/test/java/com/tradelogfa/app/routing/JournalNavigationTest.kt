package com.tradelogfa.app.routing

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalNavigationTest {
    @Test
    fun `psychology tab is independent of the open trade day and can return to journal today`() {
        val today = LocalDate.of(2026, 12, 1)
        val tradeDay = JournalNavigation(calendarOpen = true).openDay(today.minusDays(3), launchEditor = true)
        val psychology = tradeDay.selectTab(JournalTab.PSYCHOLOGY, today)

        assertEquals(JournalTab.PSYCHOLOGY, psychology.tab)
        assertNull(psychology.journalDate)
        assertFalse(psychology.launchEditor)
        assertEquals(psychology, psychology.selectTab(JournalTab.PSYCHOLOGY, today))
        assertEquals(JournalNavigation(), psychology.back())
        assertEquals(today, psychology.selectTab(JournalTab.JOURNAL, today).journalDate)
        assertEquals(JournalTab.CALENDAR, psychology.selectTab(JournalTab.CALENDAR, today).tab)
    }

    @Test
    fun `quick add opens the editor and returns to dashboard`() {
        val dashboard = JournalNavigation()
        val today = LocalDate.of(2026, 12, 1)
        val quickAdd = dashboard.openDay(today, launchEditor = true)

        assertEquals(today, quickAdd.journalDate)
        assertTrue(quickAdd.launchEditor)
        assertFalse(dashboard.openDay(today).launchEditor)
        assertEquals(dashboard, quickAdd.back())
    }

    @Test
    fun `day stepping crosses Gregorian month boundary and retains calendar as origin`() {
        val calendar = JournalNavigation(calendarOpen = true)
        val lastDay = calendar.openDay(LocalDate.of(2024, 2, 29))
        val nextDay = checkNotNull(lastDay.moveDay(1))

        assertEquals(LocalDate.of(2024, 3, 1), nextDay.journalDate)
        assertFalse(nextDay.launchEditor)
        assertEquals(calendar, nextDay.back())
        assertEquals(JournalNavigation(), nextDay.back().back())
    }

    @Test
    fun `cannot step beyond supported Gregorian dates`() {
        assertNull(JournalNavigation().openDay(LocalDate.MIN).moveDay(-1))
        assertNull(JournalNavigation().openDay(LocalDate.MAX).moveDay(1))
    }

    @Test
    fun `journal tab opens today without using the browsed calendar as its origin`() {
        val dashboard = JournalNavigation()
        val today = LocalDate.of(2026, 12, 1)
        val calendar = dashboard.selectTab(JournalTab.CALENDAR, today)
        val journal = calendar.selectTab(JournalTab.JOURNAL, today)

        assertEquals(JournalTab.CALENDAR, calendar.tab)
        assertEquals(JournalTab.JOURNAL, journal.tab)
        assertEquals(today, journal.journalDate)
        assertEquals(dashboard, journal.back())
        assertEquals(calendar, journal.selectTab(JournalTab.CALENDAR, today))
    }

    @Test
    fun `reselecting journal tab keeps the exact day and add intent`() {
        val today = LocalDate.of(2026, 12, 1)
        val calendar = JournalNavigation(calendarOpen = true)
        val journal = calendar.openDay(today.minusMonths(1), launchEditor = true)

        assertEquals(journal, journal.selectTab(JournalTab.JOURNAL, today))
        assertEquals(calendar, journal.back())
        assertEquals(JournalNavigation(), journal.selectTab(JournalTab.DASHBOARD, today))
    }
}
