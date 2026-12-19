package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.SavedTrade
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class DashboardComparisonAvailability {
    BOTH_EMPTY,
    CURRENT_EMPTY,
    PREVIOUS_EMPTY,
    BOTH_HAVE_TRADES,
}

data class DashboardPeriodComparison(
    val currentRange: DashboardDateRange,
    val previousRange: DashboardDateRange,
    val currentSummary: DashboardPeriodSummary,
    val previousSummary: DashboardPeriodSummary,
) {
    val availability: DashboardComparisonAvailability
        get() = when {
            currentSummary.tradeCount == 0L && previousSummary.tradeCount == 0L ->
                DashboardComparisonAvailability.BOTH_EMPTY
            currentSummary.tradeCount == 0L -> DashboardComparisonAvailability.CURRENT_EMPTY
            previousSummary.tradeCount == 0L -> DashboardComparisonAvailability.PREVIOUS_EMPTY
            else -> DashboardComparisonAvailability.BOTH_HAVE_TRADES
        }

    val deltaTradeCount: Long?
        get() = if (availability == DashboardComparisonAvailability.BOTH_EMPTY) null
        else Math.subtractExact(currentSummary.tradeCount, previousSummary.tradeCount)

    val deltaScore: Long?
        get() = if (availability == DashboardComparisonAvailability.BOTH_HAVE_TRADES) {
            Math.subtractExact(currentSummary.score, previousSummary.score)
        } else null

    val deltaWinRatePercentagePoints: Double?
        get() {
            val current = currentSummary.winRate ?: return null
            val previous = previousSummary.winRate ?: return null
            return current - previous
        }

    val deltaAverageScorePerTrade: Double?
        get() {
            val current = currentSummary.averageScorePerTrade ?: return null
            val previous = previousSummary.averageScorePerTrade ?: return null
            return current - previous
        }
}

object DashboardPeriodComparisonCalculator {
    fun calculate(
        trades: List<SavedTrade>,
        period: DashboardPeriod,
        filters: DashboardFilters,
        today: LocalDate,
        historicalAnchor: LocalDate? = null,
    ): DashboardPeriodComparison {
        val selectedRange = period.resolveRange(today, historicalAnchor)
        val currentStart = selectedRange.start
        val previousStart = when (period) {
            DashboardPeriod.DAILY -> currentStart.minusDays(1)
            DashboardPeriod.WEEKLY -> currentStart.minusWeeks(1)
            DashboardPeriod.MONTHLY -> currentStart.minusMonths(1)
            DashboardPeriod.THREE_MONTH -> currentStart.minusMonths(3)
        }
        val previousEnd = if (period == DashboardPeriod.WEEKLY) {
            tradingWeekContaining(previousStart).endInclusive
        } else {
            currentStart.minusDays(1)
        }
        val elapsedEnd = minOf(today, selectedRange.endInclusive)
        val currentElapsedDays = ChronoUnit.DAYS.between(currentStart, elapsedEnd) + 1
        val previousWindowLength = ChronoUnit.DAYS.between(previousStart, previousEnd) + 1
        val lastOffset = minOf(currentElapsedDays, previousWindowLength) - 1
        val currentRange = DashboardDateRange(currentStart, currentStart.plusDays(lastOffset))
        val previousRange = DashboardDateRange(previousStart, previousStart.plusDays(lastOffset))

        val candidates = trades.filter {
            val date = it.trade.journalDate.value
            date in currentRange || date in previousRange
        }
        val current = DashboardSummaryAccumulator()
        val previous = DashboardSummaryAccumulator()
        for (saved in filters.applyTo(candidates)) {
            val trade = saved.trade
            val totals = if (trade.journalDate.value in currentRange) current else previous
            totals.record(trade.finalResult)
        }
        return DashboardPeriodComparison(currentRange, previousRange, current.toSummary(), previous.toSummary())
    }
}
