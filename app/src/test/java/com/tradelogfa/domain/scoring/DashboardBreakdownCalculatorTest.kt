package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeFinalResult.Companion.breakEven
import com.tradelogfa.domain.model.TradeFinalResult.Companion.manualClose
import com.tradelogfa.domain.model.TradeFinalResult.Companion.stopLoss
import com.tradelogfa.domain.model.TradeFinalResult.Companion.takeProfit
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardBreakdownCalculatorTest {
    private val today = LocalDate.of(2026, 12, 1)

    @Test
    fun `empty snapshot has no groups or active days and undefined rates`() {
        val result = analyze(emptyList())
        assertEquals(DashboardDataAvailability.EMPTY_JOURNAL, result.dataAvailability)
        assertEquals(0L, result.summary.tradeCount)
        assertEquals(0L, result.summary.score)
        assertNull(result.summary.winRate)
        assertNull(result.summary.averageScorePerTrade)
        for (dimension in listOf(result.symbols, result.sessions, result.directions, result.timeframes, result.setups)) {
            assertTrue(dimension.groups.isEmpty())
            assertEquals(0, dimension.eligibleGroupCount)
            assertEquals(DashboardRankingAvailability.INSUFFICIENT_ELIGIBLE_GROUPS, dimension.rankingAvailability)
            assertTrue(dimension.insights.isEmpty())
        }
        assertEquals(0, result.dailyDistribution.activeDays)
        assertNull(result.dailyDistribution.positivePercentage)
        assertNull(result.dailyDistribution.negativePercentage)
        assertNull(result.dailyDistribution.neutralPercentage)
    }

    @Test
    fun `prepared snapshot is shared with P0 and does not retain the caller list`() {
        val details = TradeDetails("ES", TradeDirection.BUY, 15, TradeSession.OTHER, setOf(TradeSetup.MTR))
        val snapshot = mutableListOf(dashboardTrade(1, today, takeProfit(3), details))
        val scope = DashboardAnalyticsScope.prepare(snapshot, DashboardPeriod.DAILY, today, DashboardFilters())
        snapshot[0] = dashboardTrade(2, today, stopLoss(8))
        val main = DashboardAnalyticsCalculator.calculate(scope)
        val advanced = DashboardBreakdownCalculator.calculate(scope)

        assertEquals(main.range, advanced.range)
        assertEquals(main.summary, advanced.summary)
        assertEquals(DashboardPeriodSummary(1, 1, 0, 0, 0, 3), advanced.summary)
        assertEquals(100.0, advanced.summary.winRate)
        assertEquals(3.0, advanced.summary.averageScorePerTrade)
        for (dimension in listOf(advanced.symbols, advanced.sessions, advanced.directions, advanced.timeframes, advanced.setups)) {
            assertEquals(advanced.summary, dimension.groups.single().summary)
            assertNull(dimension.groups.single().rank)
        }
        assertEquals(1, advanced.dailyDistribution.positiveDays)
    }

    @Test
    fun `symbols trim and ignore case exactly like filters but keep distinct instruments`() {
        val names = listOf(" es ", "ES", "ES.micro", "E S", null, "i", "İ")
        val trades = names.mapIndexed { index, symbol ->
            dashboardTrade(index + 1L, today, takeProfit(index + 1), TradeDetails(symbol = symbol))
        }
        val result = analyze(trades)
        assertEquals(setOf("ES", "ES.micro", "E S", null, "i"), result.symbols.groups.map { it.identity }.toSet())
        assertEquals(3L, result.symbols.groups.single { it.identity == "ES" }.summary.score)
        assertEquals(13L, result.symbols.groups.single { it.identity == "i" }.summary.score)
        assertEquals(5L, result.symbols.groups.single { it.identity == null }.summary.score)
        assertEquals(result, analyze(trades.reversed()))

        for (symbol in names.filterNotNull()) {
            val filtered = analyze(trades, filters = DashboardFilters(symbol = symbol))
            val rawGroup = result.symbols.groups.single { it.identity?.equals(symbol.trim(), ignoreCase = true) == true }
            assertEquals(rawGroup.summary, filtered.symbols.groups.single().summary)
            assertEquals(DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE, filtered.symbols.rankingAvailability)
        }
    }

    @Test
    fun `blank symbols and invalid timeframes cannot enter a valid snapshot`() {
        for (symbol in listOf("", " \t ")) {
            assertThrows(IllegalArgumentException::class.java) { TradeDetails(symbol = symbol) }
        }
        for (minutes in listOf(0, -1)) {
            assertThrows(IllegalArgumentException::class.java) { TradeDetails(timeframeMinutes = minutes) }
        }
    }

    @Test
    fun `sessions preserve all enum values including OTHER and keep missing metadata separate`() {
        val trades = TradeSession.entries.flatMapIndexed { index, session ->
            listOf(
                dashboardTrade(index * 2L + 1, today, takeProfit(3), TradeDetails(session = session)),
                dashboardTrade(index * 2L + 2, today, stopLoss(1), TradeDetails(session = session)),
            )
        } + dashboardTrade(100, today, manualClose())
        val performance = analyze(trades).sessions
        assertEquals(TradeSession.entries + listOf(null), performance.groups.map { it.identity })
        for (session in TradeSession.entries) {
            val filtered = analyze(trades, filters = DashboardFilters(session = session)).sessions
            assertEquals(session, filtered.groups.single().identity)
            assertEquals(DashboardPeriodSummary(2, 1, 1, 0, 0, 2), filtered.groups.single().summary)
            assertEquals(DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE, filtered.rankingAvailability)
        }
        assertEquals(1L, performance.groups.single { it.identity == null }.summary.manualCloseCount)
    }

    @Test
    fun `directions and exact positive minute keys aggregate separately including zero scores and missing values`() {
        val trades = listOf(
            dashboardTrade(1, today, takeProfit(2), TradeDetails(direction = TradeDirection.BUY, timeframeMinutes = 1)),
            dashboardTrade(2, today, stopLoss(2), TradeDetails(direction = TradeDirection.BUY, timeframeMinutes = 1)),
            dashboardTrade(3, today, stopLoss(3), TradeDetails(direction = TradeDirection.SELL, timeframeMinutes = 60)),
            dashboardTrade(4, today, breakEven(), TradeDetails(direction = TradeDirection.SELL, timeframeMinutes = 61)),
            dashboardTrade(5, today, manualClose()),
            dashboardTrade(6, today, breakEven(), TradeDetails(timeframeMinutes = Int.MAX_VALUE)),
        )
        val result = analyze(trades)
        assertEquals(TradeDirection.entries + listOf(null), result.directions.groups.map { it.identity })
        assertEquals(0L, result.directions.groups.first().summary.score)
        assertEquals(-3L, result.directions.groups[1].summary.score)
        assertEquals(listOf(1, 60, 61, Int.MAX_VALUE, null), result.timeframes.groups.map { it.identity })
        assertNull(result.timeframes.groups.single { it.identity == 61 }.summary.winRate)

        val byDirection = analyze(trades, filters = DashboardFilters(direction = TradeDirection.SELL))
        assertEquals(2L, byDirection.directions.groups.single().summary.tradeCount)
        assertEquals(listOf(60, 61), byDirection.timeframes.groups.map { it.identity })
        assertEquals(DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE, byDirection.directions.rankingAvailability)

        val byTimeframe = analyze(trades, filters = DashboardFilters(timeframeMinutes = 60))
        assertEquals(-3L, byTimeframe.timeframes.groups.single().summary.score)
        assertEquals(TradeDirection.SELL, byTimeframe.directions.groups.single().identity)
        assertEquals(DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE, byTimeframe.timeframes.rankingAvailability)
    }

    @Test
    fun `set membership deduplicates tags but preserves overlaps and P0 setup totals`() {
        val tags = listOf(TradeSetup.MTR, TradeSetup.BREAKEVEN, TradeSetup.MTR).toSet()
        val trades = listOf(
            dashboardTrade(1, today, takeProfit(4), TradeDetails(setups = tags)),
            dashboardTrade(2, today, stopLoss(2), TradeDetails(setups = setOf(TradeSetup.MTR))),
            dashboardTrade(3, today, breakEven()),
        )
        val scope = DashboardAnalyticsScope.prepare(trades, DashboardPeriod.DAILY, today, DashboardFilters())
        val result = DashboardBreakdownCalculator.calculate(scope)
        assertEquals(3L, result.summary.tradeCount)
        assertEquals(2L, result.summary.score)
        assertTrue(result.setups.groupsOverlap)
        assertFalse(result.symbols.groupsOverlap)
        assertEquals(4L, result.setups.groups.sumOf { it.summary.tradeCount })
        val setupStats = result.setups.groups.associate { it.identity to it.summary }
        assertEquals(DashboardPeriodSummary(2, 1, 1, 0, 0, 2), setupStats[TradeSetup.MTR])
        assertEquals(DashboardPeriodSummary(1, 1, 0, 0, 0, 4), setupStats[TradeSetup.BREAKEVEN])
        assertEquals(1L, setupStats[null]?.breakEvenCount)
        for (setup in DashboardAnalyticsCalculator.calculate(scope).setups) {
            assertEquals(setup.tradeCount, setupStats[setup.setup]?.tradeCount ?: 0L)
            assertEquals(setup.score, setupStats[setup.setup]?.score ?: 0L)
        }
    }

    @Test
    fun `all five AND filters use one scope and setup filter retains eligible co-occurring tags without ranking`() {
        val details = TradeDetails(
            "ES", TradeDirection.BUY, 15, TradeSession.LONDON, setOf(TradeSetup.MTR, TradeSetup.ORIGIN_BREAKOUT),
        )
        val matching = List(10) { index ->
            dashboardTrade(index + 1L, today, if (index < 5) takeProfit(3) else manualClose(), details)
        } + dashboardTrade(11, today, stopLoss(2), details.copy(setups = setOf(TradeSetup.MTR)))
        val distractors = listOf(
            details.copy(symbol = "ES.micro"), details.copy(direction = TradeDirection.SELL),
            details.copy(timeframeMinutes = 5), details.copy(session = TradeSession.OTHER),
            details.copy(setups = setOf(TradeSetup.ORIGIN_BREAKOUT)),
        ).mapIndexed { index, detail -> dashboardTrade(30 + index.toLong(), today, stopLoss(99), detail) }
        val outside = dashboardTrade(40, today.minusDays(1), stopLoss(99), details)
        val filters = DashboardFilters(" es ", TradeSession.LONDON, TradeDirection.BUY, 15, TradeSetup.MTR)
        val result = analyze(matching + distractors + outside, filters = filters)
        assertEquals(DashboardPeriodSummary(11, 5, 1, 0, 5, 13), result.summary)
        val singleGroups = listOf(result.symbols, result.sessions, result.directions, result.timeframes)
        assertTrue(singleGroups.all { it.groups.single().summary == result.summary })
        assertTrue((singleGroups + result.setups).all {
            it.rankingAvailability == DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE &&
                it.insights.isEmpty() && it.groups.all { group -> group.rank == null }
        })
        assertEquals(2, result.setups.eligibleGroupCount)
        assertEquals(setOf(TradeSetup.MTR, TradeSetup.ORIGIN_BREAKOUT), result.setups.groups.map { it.identity }.toSet())
        assertEquals(DashboardDailyResultDistribution(1, 0, 0), result.dailyDistribution)
    }

    @Test
    fun `filtering one dimension still allows meaningful ranking in another`() {
        val trades = List(20) { index ->
            val buy = index < 10
            dashboardTrade(
                index + 1L, today, if (buy) takeProfit(1) else stopLoss(1),
                TradeDetails("ES", if (buy) TradeDirection.BUY else TradeDirection.SELL),
            )
        }
        val result = analyze(trades, filters = DashboardFilters(symbol = "ES"))
        assertEquals(DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE, result.symbols.rankingAvailability)
        assertEquals(DashboardRankingAvailability.AVAILABLE, result.directions.rankingAvailability)
        assertEquals(listOf(1, 2), result.directions.groups.map { it.rank })
    }

    @Test
    fun `daily distribution handles neutral cancellation excludes empty days and uses date and filter scope`() {
        val es = TradeDetails(symbol = "ES")
        val monday = LocalDate.of(2026, 12, 7)
        val friday = monday.plusDays(4)
        val saturday = friday.plusDays(1)
        val sunday = friday.plusDays(2)
        val trades = listOf(
            dashboardTrade(1, monday, takeProfit(3), es),
            dashboardTrade(2, monday, stopLoss(3), es),
            dashboardTrade(3, monday.plusDays(2), stopLoss(2), es),
            dashboardTrade(4, friday, takeProfit(2), es),
            dashboardTrade(5, saturday, takeProfit(10), es),
            dashboardTrade(6, sunday, breakEven(), es),
            dashboardTrade(7, monday.plusDays(1), stopLoss(9), TradeDetails(symbol = "NQ")),
        )
        val filters = DashboardFilters(symbol = "ES")
        val weekly = DashboardDailyResultDistribution(1, 1, 1)
        for (reference in listOf(friday, saturday, sunday)) {
            assertEquals(weekly, analyze(trades, DashboardPeriod.WEEKLY, reference, filters).dailyDistribution)
        }
        val tuesday = monday.plusDays(1)
        assertEquals(DashboardDailyResultDistribution(0, 0, 1), analyze(
            trades, DashboardPeriod.WEEKLY, tuesday, filters,
        ).dailyDistribution)
        assertEquals(weekly, analyze(
            trades, DashboardPeriod.WEEKLY, today.plusMonths(4), filters, historicalAnchor = tuesday,
        ).dailyDistribution)

        val monthly = analyze(trades, DashboardPeriod.MONTHLY, today, filters)
        assertEquals(DashboardDailyResultDistribution(2, 1, 2), monthly.dailyDistribution)
        assertEquals(5, monthly.dailyDistribution.activeDays)
        assertEquals(40.0, monthly.dailyDistribution.positivePercentage)
        assertEquals(20.0, monthly.dailyDistribution.negativePercentage)
        assertEquals(40.0, monthly.dailyDistribution.neutralPercentage)
        assertEquals(weekly.activeDays, weekly.positiveDays + weekly.negativeDays + weekly.neutralDays)
    }

    @Test
    fun `historical month uses the full month for eligibility even when its comparison is shorter`() {
        val februaryEnd = LocalDate.of(2024, 2, 29)
        val march = februaryEnd.plusDays(1)
        val marchEnd = march.withDayOfMonth(31)
        val es = TradeDetails(symbol = "ES")
        val trades = List(10) { index ->
            dashboardTrade(index + 1L, if (index < 9) march else marchEnd, takeProfit(2), es)
        } + dashboardTrade(11, februaryEnd, stopLoss(5), es)
        val result = analyze(trades, DashboardPeriod.MONTHLY, today, historicalAnchor = march.plusDays(10))
        val comparison = DashboardPeriodComparisonCalculator.calculate(
            trades, DashboardPeriod.MONTHLY, DashboardFilters(), today, historicalAnchor = march,
        )
        assertEquals(DashboardDateRange(march, marchEnd), result.range)
        assertEquals(10L, result.summary.tradeCount)
        assertTrue(result.symbols.groups.single().isEligible)
        assertEquals(2, result.dailyDistribution.activeDays)
        assertEquals(9L, comparison.currentSummary.tradeCount)

        val empty = analyze(trades, DashboardPeriod.MONTHLY, today, historicalAnchor = march.minusYears(1))
        assertEquals(DashboardDataAvailability.EMPTY_PERIOD, empty.dataAvailability)
        assertEquals(0, empty.dailyDistribution.activeDays)
        assertEquals(DashboardDataAvailability.NO_FILTER_MATCHES, analyze(
            trades, DashboardPeriod.MONTHLY, today, DashboardFilters(symbol = "NQ"), historicalAnchor = march,
        ).dataAvailability)
    }

    @Test
    fun `week spanning New Year excludes weekend records from eligibility but three month scope includes them`() {
        val friday = LocalDate.of(2021, 1, 1)
        val es = TradeDetails(symbol = "ES")
        val trades = List(11) { index ->
            val date = when (index) {
                9 -> friday.plusDays(1)
                10 -> friday.plusDays(2)
                else -> friday.minusDays(index % 5L)
            }
            dashboardTrade(index + 1L, date, takeProfit(Int.MAX_VALUE), es)
        }
        val weekly = analyze(trades, DashboardPeriod.WEEKLY, today, historicalAnchor = friday)
        assertEquals(DashboardDateRange(LocalDate.of(2020, 12, 28), friday), weekly.range)
        assertFalse(weekly.symbols.groups.single().isEligible)
        assertEquals(9L * Int.MAX_VALUE, weekly.summary.score)
        assertEquals(5, weekly.dailyDistribution.activeDays)

        val threeMonths = analyze(trades, DashboardPeriod.THREE_MONTH, friday)
        assertTrue(threeMonths.symbols.groups.single().isEligible)
        assertEquals(11L * Int.MAX_VALUE, threeMonths.symbols.groups.single().summary.score)
        assertEquals(7, threeMonths.dailyDistribution.activeDays)
    }

    private fun analyze(
        trades: List<SavedTrade>,
        period: DashboardPeriod = DashboardPeriod.DAILY,
        reference: LocalDate = today,
        filters: DashboardFilters = DashboardFilters(),
        historicalAnchor: LocalDate? = null,
    ): DashboardBreakdown = DashboardBreakdownCalculator.calculate(trades, period, reference, filters, historicalAnchor)
}
