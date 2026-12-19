package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeSetup
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class DashboardPeriod {
    DAILY, WEEKLY, MONTHLY, THREE_MONTH;

    /** The default weekly preset clips the trading week to the reference date. */
    fun rangeContaining(today: LocalDate): DashboardDateRange = when (this) {
        DAILY -> DashboardDateRange(today, today)
        WEEKLY -> {
            val week = tradingWeekContaining(today)
            week.copy(endInclusive = minOf(today, week.endInclusive))
        }
        MONTHLY, THREE_MONTH -> {
            val currentMonth = YearMonth.from(today)
            val firstMonth = if (this == THREE_MONTH) currentMonth.minusMonths(2) else currentMonth
            DashboardDateRange(firstMonth.atDay(1), currentMonth.atEndOfMonth())
        }
    }

    /** A historical anchor must resolve to a period completed before the reference date. */
    fun resolveRange(today: LocalDate, historicalAnchor: LocalDate? = null): DashboardDateRange {
        if (historicalAnchor == null) return rangeContaining(today)
        val range = when (this) {
            WEEKLY -> tradingWeekContaining(historicalAnchor).also {
                require(historicalAnchor in it) { "A historical week anchor must be Monday through Friday." }
            }
            MONTHLY -> rangeContaining(historicalAnchor)
            DAILY, THREE_MONTH -> throw IllegalArgumentException("Only weeks and months support historical selection.")
        }
        require(range.endInclusive < today) { "The historical period must be completed." }
        return range
    }
}

internal fun tradingWeekContaining(date: LocalDate): DashboardDateRange {
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val friday = monday.with(TemporalAdjusters.next(DayOfWeek.FRIDAY))
    return DashboardDateRange(monday, friday)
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
    /** Null only when constructed without bucket data by a legacy caller. */
    val bucketScore: Long? = null,
) {
    val hasTrades: Boolean get() = tradeCount > 0L
}

data class DashboardSetupPerformance(val setup: TradeSetup, val tradeCount: Long, val score: Long)

data class DashboardPeriodSummary(
    val tradeCount: Long,
    val takeProfitCount: Long,
    val stopLossCount: Long,
    val breakEvenCount: Long,
    val manualCloseCount: Long,
    val score: Long,
) {
    val decisiveCount: Long get() = Math.addExact(takeProfitCount, stopLossCount)

    val winRate: Double? get() {
        val count = decisiveCount
        return if (count == 0L) null else takeProfitCount * 100.0 / count
    }

    val averageScorePerTrade: Double?
        get() = if (tradeCount == 0L) null else score.toDouble() / tradeCount
}

enum class DashboardDataAvailability {
    EMPTY_JOURNAL,
    EMPTY_PERIOD,
    NO_FILTER_MATCHES,
    HAS_DATA,
}

data class DashboardAnalytics(
    val range: DashboardDateRange,
    val performance: List<DashboardPerformancePoint>,
    val setups: List<DashboardSetupPerformance>,
    val summary: DashboardPeriodSummary,
    /** Unknown when the caller supplied a potentially prefiltered list. */
    val dataAvailability: DashboardDataAvailability? = null,
) {
    /** Origin of the curve, separate from the actual trade/day/month buckets. */
    val performanceBaselineScore: Long get() = 0L
}

/** Prepared main period, reusable by both calculators without resolving or filtering it again. */
class DashboardAnalyticsScope private constructor(
    val period: DashboardPeriod,
    val range: DashboardDateRange,
    val filters: DashboardFilters,
    internal val trades: List<SavedTrade>,
    val dataAvailability: DashboardDataAvailability,
) {
    companion object {
        fun prepare(
            trades: List<SavedTrade>,
            period: DashboardPeriod,
            today: LocalDate,
            filters: DashboardFilters,
            historicalAnchor: LocalDate? = null,
        ): DashboardAnalyticsScope {
            val range = period.resolveRange(today, historicalAnchor)
            val periodTrades = trades.filter { it.trade.journalDate.value in range }
            val selected = filters.applyTo(periodTrades)
            val availability = when {
                trades.isEmpty() -> DashboardDataAvailability.EMPTY_JOURNAL
                periodTrades.isEmpty() -> DashboardDataAvailability.EMPTY_PERIOD
                selected.isEmpty() -> DashboardDataAvailability.NO_FILTER_MATCHES
                else -> DashboardDataAvailability.HAS_DATA
            }
            return DashboardAnalyticsScope(period, range, filters, selected, availability)
        }
    }
}

/** One source of truth for all figures in the selected period; no aggregates are persisted. */
object DashboardAnalyticsCalculator {
    /** Accepts a potentially prefiltered list, as used by the existing dashboard. */
    fun calculate(trades: List<SavedTrade>, period: DashboardPeriod, today: LocalDate): DashboardAnalytics {
        val range = period.rangeContaining(today)
        val selected = trades.filter { it.trade.journalDate.value in range }
        return calculateSelected(selected, period, range, dataAvailability = null)
    }

    /** Accepts the full journal snapshot so empty states can be distinguished before filtering. */
    fun calculate(
        trades: List<SavedTrade>,
        period: DashboardPeriod,
        today: LocalDate,
        filters: DashboardFilters,
        historicalAnchor: LocalDate? = null,
    ): DashboardAnalytics = calculate(DashboardAnalyticsScope.prepare(trades, period, today, filters, historicalAnchor))

    fun calculate(scope: DashboardAnalyticsScope): DashboardAnalytics =
        calculateSelected(scope.trades, scope.period, scope.range, scope.dataAvailability)

    private fun calculateSelected(
        selected: List<SavedTrade>,
        period: DashboardPeriod,
        range: DashboardDateRange,
        dataAvailability: DashboardDataAvailability?,
    ): DashboardAnalytics {
        val totals = DashboardSummaryAccumulator()
        val setups = DashboardSetupAccumulator()

        fun record(trade: SavedTrade): Long {
            val result = trade.trade.finalResult
            val score = result.score
            totals.record(result)
            // Setups overlap, but the trade and its result above are only counted once globally.
            setups.record(trade.trade.details.setups, result)
            return score
        }

        val performance = if (period == DashboardPeriod.DAILY) {
            selected.sortedBy { it.id.value }.map { trade ->
                val bucketScore = record(trade)
                DashboardPerformancePoint(range.start, trade.id, 1L, totals.score, bucketScore)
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
                val bucketScore = bucket.fold(0L) { score, trade -> Math.addExact(score, record(trade)) }
                DashboardPerformancePoint(start, null, bucket.size.toLong(), totals.score, bucketScore)
            }
        }

        return DashboardAnalytics(
            range = range,
            performance = performance,
            setups = setups.legacyPerformance(),
            summary = totals.toSummary(),
            dataAvailability = dataAvailability,
        )
    }
}

/** Set membership ensures one contribution per setup; the null group tracks untagged trades. */
internal class DashboardSetupAccumulator {
    private val groups = mutableMapOf<TradeSetup?, DashboardSummaryAccumulator>()

    fun record(setups: Set<TradeSetup>, result: TradeFinalResult) {
        if (setups.isEmpty()) groups.getOrPut(null, ::DashboardSummaryAccumulator).record(result)
        else setups.forEach { groups.getOrPut(it, ::DashboardSummaryAccumulator).record(result) }
    }

    fun summaries(): Map<TradeSetup?, DashboardPeriodSummary> = groups.mapValues { (_, totals) -> totals.toSummary() }

    fun legacyPerformance(): List<DashboardSetupPerformance> = TradeSetup.entries.map { setup ->
        val totals = groups[setup]?.toSummary()
        DashboardSetupPerformance(setup, totals?.tradeCount ?: 0L, totals?.score ?: 0L)
    }
}

/** Shared outcome and score aggregation for the full period and each comparison window. */
internal class DashboardSummaryAccumulator {
    private val counts = LongArray(FinalResultType.entries.size)
    private var tradeCount = 0L
    var score = 0L
        private set

    fun record(result: TradeFinalResult) {
        score = Math.addExact(score, result.score)
        counts[result.type.ordinal] = Math.incrementExact(counts[result.type.ordinal])
        tradeCount = Math.incrementExact(tradeCount)
    }

    fun toSummary(): DashboardPeriodSummary = DashboardPeriodSummary(
        tradeCount = tradeCount,
        takeProfitCount = counts[FinalResultType.TAKE_PROFIT.ordinal],
        stopLossCount = counts[FinalResultType.STOP_LOSS.ordinal],
        breakEvenCount = counts[FinalResultType.BREAK_EVEN.ordinal],
        manualCloseCount = counts[FinalResultType.MANUAL_CLOSE.ordinal],
        score = score,
    )
}
