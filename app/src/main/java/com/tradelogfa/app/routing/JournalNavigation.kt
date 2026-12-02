package com.tradelogfa.app.routing

import java.time.DateTimeException
import java.time.LocalDate

internal enum class JournalTab { DASHBOARD, CALENDAR, JOURNAL }

/** A day keeps its origin so Back returns to either the calendar or the dashboard. */
internal data class JournalNavigation(
    val calendarOpen: Boolean = false,
    val journalDate: LocalDate? = null,
    val launchEditor: Boolean = false,
) {
    val tab: JournalTab get() = when {
        journalDate != null -> JournalTab.JOURNAL
        calendarOpen -> JournalTab.CALENDAR
        else -> JournalTab.DASHBOARD
    }

    /** The Journal tab opens today independently of any browsed calendar month. */
    fun selectTab(tab: JournalTab, today: LocalDate): JournalNavigation = when {
        this.tab == tab -> this
        tab == JournalTab.CALENDAR -> JournalNavigation(calendarOpen = true)
        tab == JournalTab.JOURNAL -> JournalNavigation(journalDate = today)
        else -> JournalNavigation()
    }

    fun openDay(date: LocalDate, launchEditor: Boolean = false): JournalNavigation =
        copy(journalDate = date, launchEditor = launchEditor)

    fun moveDay(days: Long): JournalNavigation? {
        val date = journalDate ?: return null
        val movedDate = try {
            date.plusDays(days)
        } catch (_: DateTimeException) {
            return null
        }
        return openDay(movedDate)
    }

    fun back(): JournalNavigation = JournalNavigation(calendarOpen = journalDate != null && calendarOpen)
}
