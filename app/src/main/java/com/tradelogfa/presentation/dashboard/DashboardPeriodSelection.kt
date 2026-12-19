package com.tradelogfa.presentation.dashboard

import com.tradelogfa.domain.scoring.DashboardDateRange
import com.tradelogfa.domain.scoring.DashboardPeriod
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate

enum class DashboardPeriodStep { PREVIOUS, NEXT }

data class DashboardPeriodNavigation(
    val range: DashboardDateRange,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
)

internal enum class DashboardPeriodDateIssue { INVALID, WEEKEND, FUTURE }

internal data class DashboardPeriodSelection(
    val period: DashboardPeriod = DashboardPeriod.DAILY,
    val historicalAnchor: LocalDate? = null,
) {
    fun navigation(today: LocalDate): DashboardPeriodNavigation = DashboardPeriodNavigation(
        range = period.resolveRange(today, historicalAnchor),
        hasPrevious = step(today, DashboardPeriodStep.PREVIOUS) != null,
        hasNext = step(today, DashboardPeriodStep.NEXT) != null,
    )

    fun step(today: LocalDate, direction: DashboardPeriodStep): DashboardPeriodSelection? {
        if (!period.supportsHistory || (historicalAnchor == null && direction == DashboardPeriodStep.NEXT)) return null
        val offset = if (direction == DashboardPeriodStep.PREVIOUS) -1L else 1L
        val start = period.resolveRange(today, historicalAnchor).start
        val candidate = try {
            if (period == DashboardPeriod.WEEKLY) start.plusWeeks(offset) else start.plusMonths(offset)
        } catch (_: DateTimeException) {
            return null
        }
        return period.selectDate(today, candidate)
    }

    fun switchTo(period: DashboardPeriod, today: LocalDate): DashboardPeriodSelection =
        if (period == this.period) DashboardPeriodSelection(period)
        else historicalAnchor?.let { period.selectDate(today, it) } ?: DashboardPeriodSelection(period)

    fun atReferenceDate(today: LocalDate): DashboardPeriodSelection =
        historicalAnchor?.let { period.selectDate(today, it) } ?: DashboardPeriodSelection(period)
}

private val DashboardPeriod.supportsHistory: Boolean
    get() = this == DashboardPeriod.WEEKLY || this == DashboardPeriod.MONTHLY

internal fun DashboardPeriod.selectDate(today: LocalDate, date: LocalDate): DashboardPeriodSelection? {
    if (dateIssue(today, date) != null) return null
    val anchor = if (date in resolveRange(today)) null else date
    return DashboardPeriodSelection(this, anchor)
}

internal fun DashboardPeriod.dateIssue(today: LocalDate, date: LocalDate): DashboardPeriodDateIssue? {
    if (!supportsHistory) return DashboardPeriodDateIssue.INVALID
    if (this == DashboardPeriod.WEEKLY &&
        (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY)
    ) return DashboardPeriodDateIssue.WEEKEND
    val current = resolveRange(today)
    if (date > current.endInclusive) return DashboardPeriodDateIssue.FUTURE
    if (date in current) return null
    return try {
        resolveRange(today, date)
        null
    } catch (_: IllegalArgumentException) {
        DashboardPeriodDateIssue.INVALID
    } catch (_: DateTimeException) {
        DashboardPeriodDateIssue.INVALID
    }
}
