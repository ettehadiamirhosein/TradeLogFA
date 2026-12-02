package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeSetup
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class DashboardPeriod {
    DAILY, WEEKLY, MONTHLY, THREE_MONTH;

    fun rangeContaining(today: LocalDate): DashboardDateRange = when (this) {
        DAILY -> DashboardDateRange(today, today)
        WEEKLY -> DashboardDateRange(
            today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY)),
            today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY)),
        )
        MONTHLY, THREE_MONTH -> {
            val currentMonth = YearMonth.from(today)
            val firstMonth = if (this == THREE_MONTH) currentMonth.minusMonths(2) else currentMonth
            DashboardDateRange(firstMonth.atDay(1), currentMonth.atEndOfMonth())
        }
    }
}

data class DashboardDateRange(val start: LocalDate, val endInclusive: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = date >= start && date <= endInclusive
}

/** A saved trade in the daily view, or the close of a Gregorian day/month in longer views. */
data class DashboardPerformancePoint(
    val date: LocalDate,
    val tradeId: TradeId?,
    val tradeCount: Long,
    val cumulativeScore: Long,
)

data class DashboardSetupPerformance(val setup: TradeSetup, val tradeCount: Long, val score: Long)

data class DashboardPeriodSummary(
    val tradeCount: Long,
    val takeProfitCount: Long,
    val stopLossCount: Long,
    val breakEvenCount: Long,
    val manualCloseCount: Long,
    val score: Long,
) {
    val winRate: Double? get() {
        val decisiveCount = Math.addExact(takeProfitCount, stopLossCount)
        return if (decisiveCount == 0L) null else takeProfitCount * 100.0 / decisiveCount
    }
}

data class DashboardAnalytics(
    val range: DashboardDateRange,
    val performance: List<DashboardPerformancePoint>,
    val setups: List<DashboardSetupPerformance>,
    val summary: DashboardPeriodSummary,
)

/** One source of truth for all figures in the selected period; no aggregates are persisted. */
object DashboardAnalyticsCalculator {
    fun calculate(trades: List<SavedTrade>, period: DashboardPeriod, today: LocalDate): DashboardAnalytics {
        val range = period.rangeContaining(today)
        val selected = trades.filter { it.trade.journalDate.value in range }
        val counts = LongArray(FinalResultType.entries.size)
        val setups = TradeSetup.entries.associateWith { SetupTotals() }
        var cumulativeScore = 0L

        fun record(trade: SavedTrade) {
            val result = trade.trade.finalResult
            val score = result.score
            cumulativeScore = Math.addExact(cumulativeScore, score)
            counts[result.type.ordinal] = Math.incrementExact(counts[result.type.ordinal])
            // Setups overlap, but the trade and its result above are only counted once globally.
            trade.trade.details.setups.forEach { setups.getValue(it).record(score) }
        }

        val performance = if (period == DashboardPeriod.DAILY) {
            selected.sortedBy { it.id.value }.map { trade ->
                record(trade)
                DashboardPerformancePoint(range.start, trade.id, 1L, cumulativeScore)
            }
        } else {
            val byMonth = period == DashboardPeriod.THREE_MONTH
            val tradesByBucket = selected.groupBy {
                val date = it.trade.journalDate.value
                if (byMonth) date.withDayOfMonth(1) else date
            }
            val unit = if (byMonth) ChronoUnit.MONTHS else ChronoUnit.DAYS
            val lastBucket = if (byMonth) range.endInclusive.withDayOfMonth(1) else range.endInclusive
            (0L..unit.between(range.start, lastBucket)).map { offset ->
                val start = range.start.plus(offset, unit)
                val bucket = tradesByBucket[start].orEmpty()
                bucket.forEach(::record)
                DashboardPerformancePoint(start, null, bucket.size.toLong(), cumulativeScore)
            }
        }

        return DashboardAnalytics(
            range = range,
            performance = performance,
            setups = setups.map { (setup, totals) -> DashboardSetupPerformance(setup, totals.count, totals.score) },
            summary = DashboardPeriodSummary(
                tradeCount = selected.size.toLong(),
                takeProfitCount = counts[FinalResultType.TAKE_PROFIT.ordinal],
                stopLossCount = counts[FinalResultType.STOP_LOSS.ordinal],
                breakEvenCount = counts[FinalResultType.BREAK_EVEN.ordinal],
                manualCloseCount = counts[FinalResultType.MANUAL_CLOSE.ordinal],
                score = cumulativeScore,
            ),
        )
    }

    private class SetupTotals {
        var count = 0L
            private set
        var score = 0L
            private set

        fun record(value: Long) {
            count = Math.incrementExact(count)
            score = Math.addExact(score, value)
        }
    }
}
