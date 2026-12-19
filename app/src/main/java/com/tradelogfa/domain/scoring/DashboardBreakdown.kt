package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import java.time.LocalDate

enum class DashboardDimension { SYMBOL, SESSION, DIRECTION, TIMEFRAME, SETUP }

enum class DashboardRankingAvailability {
    AVAILABLE,
    CORRESPONDING_FILTER_ACTIVE,
    INSUFFICIENT_ELIGIBLE_GROUPS,
    ALL_ELIGIBLE_GROUPS_TIED,
}

enum class DashboardGroupRankingStatus { RANKED, INELIGIBLE, UNAVAILABLE }

data class DashboardGroupPerformance<K : Any>(
    /** Null denotes missing metadata, never a rankable category. */
    val identity: K?,
    val summary: DashboardPeriodSummary,
    val isEligible: Boolean,
    /** Competition rank (1, 1, 3); null when this group cannot be ranked. */
    val rank: Int?,
) {
    val rankingStatus: DashboardGroupRankingStatus
        get() = when {
            rank != null -> DashboardGroupRankingStatus.RANKED
            !isEligible -> DashboardGroupRankingStatus.INELIGIBLE
            else -> DashboardGroupRankingStatus.UNAVAILABLE
        }
}

data class DashboardDimensionPerformance<K : Any>(
    val dimension: DashboardDimension,
    val groups: List<DashboardGroupPerformance<K>>,
    val eligibleGroupCount: Int,
    val rankingAvailability: DashboardRankingAvailability,
    val insights: List<DashboardTradingInsight<K>>,
    val groupsOverlap: Boolean = false,
)

data class DashboardDailyResultDistribution(
    val positiveDays: Int,
    val negativeDays: Int,
    val neutralDays: Int,
) {
    val activeDays: Int get() = positiveDays + negativeDays + neutralDays
    val positivePercentage: Double? get() = percentage(positiveDays)
    val negativePercentage: Double? get() = percentage(negativeDays)
    val neutralPercentage: Double? get() = percentage(neutralDays)

    private fun percentage(days: Int): Double? = if (activeDays == 0) null else 100.0 * days / activeDays
}

data class DashboardBreakdown(
    val range: DashboardDateRange,
    val dataAvailability: DashboardDataAvailability,
    val summary: DashboardPeriodSummary,
    val symbols: DashboardDimensionPerformance<String>,
    val sessions: DashboardDimensionPerformance<TradeSession>,
    val directions: DashboardDimensionPerformance<TradeDirection>,
    val timeframes: DashboardDimensionPerformance<Int>,
    val setups: DashboardDimensionPerformance<TradeSetup>,
    val dailyDistribution: DashboardDailyResultDistribution,
)

object DashboardBreakdownCalculator {
    fun calculate(
        trades: List<SavedTrade>,
        period: DashboardPeriod,
        today: LocalDate,
        filters: DashboardFilters = DashboardFilters(),
        historicalAnchor: LocalDate? = null,
    ): DashboardBreakdown = calculate(DashboardAnalyticsScope.prepare(trades, period, today, filters, historicalAnchor))

    /** Visits each scoped trade once, plus one contribution per setup tag. */
    fun calculate(scope: DashboardAnalyticsScope): DashboardBreakdown {
        val total = DashboardSummaryAccumulator()
        val symbols = sortedMapOf<String?, SymbolGroup>(nullsLast(String.CASE_INSENSITIVE_ORDER))
        val sessions = mutableMapOf<TradeSession?, DashboardSummaryAccumulator>()
        val directions = mutableMapOf<TradeDirection?, DashboardSummaryAccumulator>()
        val timeframes = mutableMapOf<Int?, DashboardSummaryAccumulator>()
        val setups = DashboardSetupAccumulator()
        val dailyScores = mutableMapOf<LocalDate, Long>()

        for (saved in scope.trades) {
            val trade = saved.trade
            val details = trade.details
            val result = trade.finalResult
            val date = trade.journalDate.value
            total.record(result)

            val symbol = details.symbol?.trim()?.takeIf(String::isNotEmpty)
            val symbolGroup = symbols.getOrPut(symbol) { SymbolGroup(symbol) }
            // Choose a stable stored spelling without altering instrument identity.
            val label = symbolGroup.label
            if (symbol != null && label != null && symbol < label) symbolGroup.label = symbol
            symbolGroup.totals.record(result)
            sessions.getOrPut(details.session, ::DashboardSummaryAccumulator).record(result)
            directions.getOrPut(details.direction, ::DashboardSummaryAccumulator).record(result)
            timeframes.getOrPut(details.timeframeMinutes, ::DashboardSummaryAccumulator).record(result)
            setups.record(details.setups, result)
            dailyScores[date] = Math.addExact(dailyScores[date] ?: 0L, result.score)
        }

        var positiveDays = 0
        var negativeDays = 0
        var neutralDays = 0
        for (score in dailyScores.values) {
            when {
                score > 0L -> positiveDays++
                score < 0L -> negativeDays++
                else -> neutralDays++
            }
        }

        val filters = scope.filters
        return DashboardBreakdown(
            range = scope.range,
            dataAvailability = scope.dataAvailability,
            summary = total.toSummary(),
            symbols = rankDashboardGroups(
                DashboardDimension.SYMBOL, symbols.values.associate { it.label to it.totals.toSummary() },
                filters.symbol != null, nullsLast(String.CASE_INSENSITIVE_ORDER),
            ),
            sessions = rankDashboardGroups(
                DashboardDimension.SESSION, sessions.mapValues { it.value.toSummary() },
                filters.session != null, nullsLast(naturalOrder()),
            ),
            directions = rankDashboardGroups(
                DashboardDimension.DIRECTION, directions.mapValues { it.value.toSummary() },
                filters.direction != null, nullsLast(naturalOrder()),
            ),
            timeframes = rankDashboardGroups(
                DashboardDimension.TIMEFRAME, timeframes.mapValues { it.value.toSummary() },
                filters.timeframeMinutes != null, nullsLast(naturalOrder()),
            ),
            setups = rankDashboardGroups(
                DashboardDimension.SETUP, setups.summaries(),
                filters.setup != null, nullsLast(naturalOrder()),
            ),
            dailyDistribution = DashboardDailyResultDistribution(positiveDays, negativeDays, neutralDays),
        )
    }

    private class SymbolGroup(var label: String?, val totals: DashboardSummaryAccumulator = DashboardSummaryAccumulator())
}
