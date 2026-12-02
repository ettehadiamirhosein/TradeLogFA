package com.tradelogfa.presentation.calendar

import java.time.LocalDate
import java.time.YearMonth

data class CalendarDaySummary(
    val tradeCount: Int,
    val score: Long,
)

data class CalendarUiState(
    val selectedMonth: YearMonth,
    val selectedDate: LocalDate? = null,
    /** An absent date has no trades; a present summary may legitimately have a zero score. */
    val daySummaries: Map<LocalDate, CalendarDaySummary> = emptyMap(),
    val monthlyScore: Long = 0L,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
) {
    val monthlyTradeCount: Long
        get() = daySummaries.values.fold(0L) { count, day -> Math.addExact(count, day.tradeCount.toLong()) }
}
