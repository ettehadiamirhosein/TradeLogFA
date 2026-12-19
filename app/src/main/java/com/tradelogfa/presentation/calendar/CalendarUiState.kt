package com.tradelogfa.presentation.calendar

import java.time.LocalDate
import java.time.YearMonth

data class CalendarDaySummary(
    val tradeCount: Int,
    val score: Long,
    val takeProfitCount: Long = 0L,
    val stopLossCount: Long = 0L,
)

data class CalendarOutcomeCounts(
    val takeProfitCount: Long,
    val stopLossCount: Long,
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

    val monthlyOutcomeCounts: CalendarOutcomeCounts
        get() = daySummaries.values.fold(CalendarOutcomeCounts(0L, 0L)) { total, day ->
            CalendarOutcomeCounts(
                takeProfitCount = Math.addExact(total.takeProfitCount, day.takeProfitCount),
                stopLossCount = Math.addExact(total.stopLossCount, day.stopLossCount),
            )
        }
}

internal fun CalendarUiState.outcomeCountsForWeek(week: List<LocalDate?>): CalendarOutcomeCounts =
    week.fold(CalendarOutcomeCounts(0L, 0L)) { total, date ->
        val day = date?.let(daySummaries::get) ?: return@fold total
        CalendarOutcomeCounts(
            takeProfitCount = Math.addExact(total.takeProfitCount, day.takeProfitCount),
            stopLossCount = Math.addExact(total.stopLossCount, day.stopLossCount),
        )
    }
