package com.tradelogfa.presentation.dashboard

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.domain.repository.TradeRepository
import com.tradelogfa.domain.scoring.DashboardComparisonAvailability
import com.tradelogfa.domain.scoring.DashboardDataAvailability
import com.tradelogfa.domain.scoring.DashboardDailyResultDistribution
import com.tradelogfa.domain.scoring.DashboardDateRange
import com.tradelogfa.domain.scoring.DashboardDaySummary
import com.tradelogfa.domain.scoring.DashboardDimension
import com.tradelogfa.domain.scoring.DashboardFilterOptions
import com.tradelogfa.domain.scoring.DashboardFilters
import com.tradelogfa.domain.scoring.DashboardPeriod
import com.tradelogfa.domain.scoring.DashboardPeriodSummary
import com.tradelogfa.domain.scoring.DashboardRankingAvailability
import com.tradelogfa.domain.scoring.DashboardSetupPerformance
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val december = LocalDate.of(2026, 12, 31)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `historical weekly snapshot scopes all five dimensions and preserves Recent Activity`() = runTest(dispatcher) {
        val monday = LocalDate.of(2026, 11, 23)
        val friday = monday.plusDays(4)
        val anchor = monday.plusDays(2)
        val details = TradeDetails(
            "XAUUSD", TradeDirection.BUY, 15, TradeSession.LONDON, setOf(TradeSetup.MTR, TradeSetup.ORIGIN_BREAKOUT),
        )
        val repository = DashboardTestRepository().apply {
            trades.value = List(10) { index ->
                saved(
                    if (index < 5) monday else friday,
                    if (index < 5) TradeFinalResult.takeProfit(2) else TradeFinalResult.manualClose(),
                    index + 1L,
                    details,
                )
            } + listOf(
                saved(monday.minusWeeks(1), TradeFinalResult.stopLoss(3), 11, details),
                saved(friday.plusDays(1), TradeFinalResult.takeProfit(100), 12, details),
                saved(friday.plusDays(2), TradeFinalResult.takeProfit(100), 13, details),
                saved(friday, TradeFinalResult.takeProfit(9), 14, details.copy(symbol = "EURUSD")),
                saved(december, TradeFinalResult.takeProfit(50), 15, details),
            )
        }
        val dashboard = DashboardViewModel(repository, { december }, dispatcher)
        dashboard.selectPeriod(DashboardPeriod.WEEKLY)
        dashboard.updateFilters { copy(symbol = "XAUUSD", setup = TradeSetup.MTR) }
        dashboard.selectDimension(DashboardDimension.SESSION)
        runCurrent()
        val recent = dashboard.uiState.value.stats?.recentDays

        dashboard.selectPeriodDate(DashboardPeriod.WEEKLY, anchor)
        runCurrent()
        val state = dashboard.uiState.value
        val analytics = checkNotNull(state.analytics)
        val breakdown = checkNotNull(state.breakdown)
        assertEquals(anchor, state.historicalAnchor)
        assertEquals(DashboardDimension.SESSION, state.dimension)
        assertEquals(DashboardDateRange(monday, friday), state.periodNavigation?.range)
        assertEquals(analytics.range, breakdown.range)
        assertEquals(analytics.summary, breakdown.summary)
        assertEquals(10L, breakdown.summary.tradeCount)
        assertEquals(10L, analytics.performance.last().cumulativeScore)
        for (group in listOf(
            breakdown.symbols.groups.single(), breakdown.sessions.groups.single(),
            breakdown.directions.groups.single(), breakdown.timeframes.groups.single(),
        ) + breakdown.setups.groups) {
            assertEquals(analytics.summary, group.summary)
            assertTrue(group.isEligible)
        }
        assertEquals(DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE, breakdown.symbols.rankingAvailability)
        assertEquals(DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE, breakdown.setups.rankingAvailability)
        assertTrue(breakdown.setups.insights.isEmpty())
        assertEquals(DashboardDailyResultDistribution(1, 0, 1), breakdown.dailyDistribution)
        assertEquals(DashboardDateRange(monday.minusWeeks(1), friday.minusWeeks(1)), state.comparison?.previousRange)
        assertEquals(13L, state.comparison?.deltaScore)
        assertEquals(recent, state.stats?.recentDays)

        dashboard.selectDimension(DashboardDimension.TIMEFRAME)
        runCurrent()
        assertSame(breakdown, dashboard.uiState.value.breakdown)
        assertSame(analytics, dashboard.uiState.value.analytics)
        dashboard.updateFilters { copy(symbol = "EURUSD") }
        runCurrent()
        assertEquals(anchor, dashboard.uiState.value.historicalAnchor)
        assertEquals(DashboardDimension.TIMEFRAME, dashboard.uiState.value.dimension)
        assertEquals(1L, dashboard.uiState.value.breakdown?.summary?.tradeCount)
        assertEquals(recent, dashboard.uiState.value.stats?.recentDays)
        assertEquals(1, repository.observations)
    }

    @Test
    fun `historical monthly charts and breakdown include days outside comparison and anchor survives switching`() = runTest(dispatcher) {
        val march = LocalDate.of(2024, 3, 1)
        val anchor = march.plusDays(12)
        val monthEnd = march.withDayOfMonth(31)
        val details = TradeDetails(symbol = "ES", session = TradeSession.ASIA)
        val repository = DashboardTestRepository().apply {
            trades.value = listOf(
                saved(anchor, TradeFinalResult.takeProfit(3), 1, details),
                saved(monthEnd, TradeFinalResult.takeProfit(7), 2, details),
                saved(march.minusDays(1), TradeFinalResult.stopLoss(2), 3, details),
                saved(december, TradeFinalResult.takeProfit(50), 4, details),
            )
        }
        val dashboard = DashboardViewModel(repository, { december }, dispatcher)
        dashboard.selectPeriod(DashboardPeriod.MONTHLY)
        dashboard.selectPeriodDate(DashboardPeriod.MONTHLY, anchor)
        dashboard.updateFilters { copy(session = TradeSession.ASIA) }
        dashboard.selectDimension(DashboardDimension.DIRECTION)
        runCurrent()

        val historical = dashboard.uiState.value
        assertEquals(anchor, historical.historicalAnchor)
        assertEquals(DashboardDateRange(march, monthEnd), historical.breakdown?.range)
        assertEquals(31, historical.analytics?.performance?.size)
        assertEquals(10L, historical.breakdown?.summary?.score)
        assertEquals(2, historical.breakdown?.dailyDistribution?.activeDays)
        assertEquals(3L, historical.comparison?.currentSummary?.score)
        assertEquals(march.withDayOfMonth(29), historical.comparison?.currentRange?.endInclusive)
        assertEquals(march.minusDays(1), historical.comparison?.previousRange?.endInclusive)
        assertEquals(DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE, historical.breakdown?.sessions?.rankingAvailability)
        assertEquals(DashboardDimension.DIRECTION, historical.dimension)

        dashboard.selectPeriod(DashboardPeriod.WEEKLY)
        runCurrent()
        assertEquals(anchor, dashboard.uiState.value.historicalAnchor)
        assertEquals(3L, dashboard.uiState.value.breakdown?.summary?.score)
        dashboard.selectPeriod(DashboardPeriod.MONTHLY)
        runCurrent()
        assertEquals(anchor, dashboard.uiState.value.historicalAnchor)
        assertEquals(10L, dashboard.uiState.value.breakdown?.summary?.score)
        assertEquals(historical.filters, dashboard.uiState.value.filters)
        assertEquals(historical.dimension, dashboard.uiState.value.dimension)

        dashboard.selectPeriod(DashboardPeriod.MONTHLY)
        runCurrent()
        assertNull(dashboard.uiState.value.historicalAnchor)
        assertEquals(50L, dashboard.uiState.value.breakdown?.summary?.score)
        assertEquals(1, repository.observations)
    }

    @Test
    fun `rapid changes suppress obsolete selections and keep each delivered snapshot coherent`() = runTest(dispatcher) {
        val monday = LocalDate.of(2026, 11, 23)
        val details = TradeDetails(symbol = "XAUUSD")
        val repository = DashboardTestRepository().apply {
            trades.value = listOf(saved(monday, TradeFinalResult.takeProfit(1), 1, details))
        }
        val dashboard = DashboardViewModel(repository, { december }, dispatcher)
        val observed = mutableListOf<DashboardUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { dashboard.uiState.collect { observed += it } }
        runCurrent()
        observed.clear()

        dashboard.selectPeriod(DashboardPeriod.MONTHLY)
        dashboard.updateFilters { copy(symbol = "missing") }
        dashboard.selectPeriod(DashboardPeriod.WEEKLY)
        dashboard.selectPeriodDate(DashboardPeriod.WEEKLY, monday)
        repository.trades.value = listOf(
            saved(monday, TradeFinalResult.takeProfit(9), 1, details),
            saved(december, TradeFinalResult.takeProfit(99), 2),
        )
        dashboard.updateFilters { copy(symbol = "XAUUSD") }
        runCurrent()

        val loaded = observed.filter { it.breakdown != null }
        assertTrue(loaded.isNotEmpty())
        assertTrue(loaded.all {
            it.historicalAnchor == monday && it.period == DashboardPeriod.WEEKLY &&
                it.filters.symbol == "XAUUSD" &&
                it.breakdown?.summary == it.analytics?.summary && it.breakdown?.range == it.analytics?.range
        })
        assertEquals(9L, loaded.last().breakdown?.summary?.score)
        assertEquals(1, repository.observations)
    }

    @Test
    fun `stepping stops at the current preset and Retry keeps history and dimension`() = runTest(dispatcher) {
        val friday = LocalDate.of(2021, 1, 1)
        val sunday = friday.plusDays(2)
        val repository = DashboardTestRepository().apply { fail = true }
        val dashboard = DashboardViewModel(repository, { sunday }, dispatcher)
        dashboard.selectPeriod(DashboardPeriod.WEEKLY)
        dashboard.selectDimension(DashboardDimension.SYMBOL)
        dashboard.stepPeriod(DashboardPeriodStep.PREVIOUS)
        runCurrent()
        assertTrue(dashboard.uiState.value.loadFailed)
        val historical = checkNotNull(dashboard.uiState.value.historicalAnchor)

        repository.fail = false
        repository.trades.value = listOf(saved(friday.minusWeeks(1), TradeFinalResult.takeProfit(4)))
        dashboard.retry()
        runCurrent()
        assertEquals(historical, dashboard.uiState.value.historicalAnchor)
        assertEquals(DashboardDimension.SYMBOL, dashboard.uiState.value.dimension)
        assertEquals(4L, dashboard.uiState.value.breakdown?.summary?.score)

        dashboard.stepPeriod(DashboardPeriodStep.NEXT)
        dashboard.stepPeriod(DashboardPeriodStep.NEXT)
        dashboard.selectPeriodDate(DashboardPeriod.WEEKLY, sunday)
        runCurrent()
        assertNull(dashboard.uiState.value.historicalAnchor)
        assertEquals(DashboardDateRange(friday.minusDays(4), friday), dashboard.uiState.value.analytics?.range)
        assertFalse(checkNotNull(dashboard.uiState.value.periodNavigation).hasNext)
        assertEquals(2, repository.observations)
    }

    @Test
    fun `statistics react to repository creates edits and deletes`() = runTest(dispatcher) {
        val repository = DashboardTestRepository()
        val dashboard = DashboardViewModel(repository, { december }, dispatcher)
        runCurrent()
        assertFalse(checkNotNull(dashboard.uiState.value.stats).hasAnyTrades)
        assertEquals(0L, dashboard.uiState.value.analytics?.summary?.tradeCount)

        repository.trades.value = listOf(saved(december, TradeFinalResult.takeProfit(3)))
        runCurrent()
        assertEquals(3L, dashboard.uiState.value.stats?.todayScore)
        assertEquals(3L, dashboard.uiState.value.analytics?.performance?.single()?.cumulativeScore)
        assertEquals(listOf(DashboardDaySummary(december, 1L, 3L)), dashboard.uiState.value.stats?.recentDays)

        repository.trades.value = listOf(saved(december, TradeFinalResult.stopLoss(2)))
        runCurrent()
        assertEquals(-2L, dashboard.uiState.value.stats?.todayScore)
        assertEquals(1L, dashboard.uiState.value.analytics?.summary?.stopLossCount)
        assertEquals(listOf(DashboardDaySummary(december, 1L, -2L)), dashboard.uiState.value.stats?.recentDays)

        repository.trades.value = emptyList()
        runCurrent()
        assertFalse(checkNotNull(dashboard.uiState.value.stats).hasAnyTrades)
        assertTrue(checkNotNull(dashboard.uiState.value.stats).recentDays.isEmpty())
        assertTrue(checkNotNull(dashboard.uiState.value.analytics).performance.isEmpty())
    }

    @Test
    fun `resuming on next date recalculates periods even without trade writes`() = runTest(dispatcher) {
        var today = december
        val repository = DashboardTestRepository().apply {
            trades.value = listOf(saved(december, TradeFinalResult.takeProfit(3)))
        }
        val dashboard = DashboardViewModel(repository, { today }, dispatcher)
        dashboard.selectPeriod(DashboardPeriod.MONTHLY)
        runCurrent()
        assertEquals(3L, dashboard.uiState.value.stats?.monthScore)
        assertEquals(3L, dashboard.uiState.value.analytics?.summary?.score)

        today = today.plusDays(1)
        dashboard.refreshToday()
        runCurrent()

        val state = dashboard.uiState.value
        assertEquals(today, state.today)
        assertEquals(0L, state.stats?.todayTradeCount)
        assertEquals(0L, state.stats?.monthTradeCount)
        assertEquals(3L, state.stats?.totalScore)
        assertEquals(DashboardPeriod.MONTHLY, state.period)
        assertEquals(0L, state.analytics?.summary?.tradeCount)
        assertEquals(DashboardDataAvailability.EMPTY_PERIOD, state.analytics?.dataAvailability)
        assertEquals(DashboardDateRange(today, today), state.comparison?.currentRange)
        assertEquals(1, repository.observations)
    }

    @Test
    fun `weekly preset excludes weekend trades while daily and recent activity still include them`() = runTest(dispatcher) {
        val friday = LocalDate.of(2021, 1, 1)
        val saturday = friday.plusDays(1)
        val sunday = friday.plusDays(2)
        val details = TradeDetails(symbol = "ES")
        val repository = DashboardTestRepository().apply {
            trades.value = listOf(
                saved(friday.minusWeeks(1), TradeFinalResult.stopLoss(1), 1, details),
                saved(friday, TradeFinalResult.takeProfit(2), 2, details),
                saved(saturday, TradeFinalResult.takeProfit(5), 3, details),
                saved(sunday, TradeFinalResult.takeProfit(7), 4, details),
            )
        }
        val dashboard = DashboardViewModel(repository, { sunday }, dispatcher)
        dashboard.updateFilters { copy(symbol = "es") }
        dashboard.selectPeriod(DashboardPeriod.WEEKLY)
        runCurrent()

        val weekly = dashboard.uiState.value
        val expectedRange = DashboardDateRange(friday.minusDays(4), friday)
        assertEquals(expectedRange, weekly.analytics?.range)
        assertEquals(expectedRange, weekly.comparison?.currentRange)
        assertEquals(2L, weekly.analytics?.summary?.score)
        assertEquals(3L, weekly.comparison?.deltaScore)
        assertEquals(listOf(sunday, saturday, friday), weekly.stats?.recentDays?.map { it.date })

        dashboard.selectPeriod(DashboardPeriod.DAILY)
        runCurrent()
        val daily = dashboard.uiState.value
        assertEquals(DashboardDateRange(sunday, sunday), daily.analytics?.range)
        assertEquals(7L, daily.analytics?.summary?.score)
        assertEquals(weekly.filters, daily.filters)
        assertEquals(weekly.stats, daily.stats)
        assertEquals(1, repository.observations)
    }

    @Test
    fun `switching periods updates the series outcome counts setups and summary from one live observation`() = runTest(dispatcher) {
        val repository = DashboardTestRepository().apply {
            trades.value = listOf(
                saved(december, TradeFinalResult.takeProfit(3), 1, TradeSetup.MTR),
                saved(december.minusDays(2), TradeFinalResult.stopLoss(2), 2, TradeSetup.BREAKEVEN),
                saved(december.withDayOfMonth(1), TradeFinalResult.breakEven(), 3, TradeSetup.MTR),
                saved(december.minusMonths(1), TradeFinalResult.takeProfit(5), 4, TradeSetup.MTR),
                saved(december.minusMonths(3), TradeFinalResult.manualClose(), 5),
            )
        }
        val dashboard = DashboardViewModel(repository, { december }, dispatcher)
        runCurrent()
        assertEquals(DashboardPeriod.DAILY, dashboard.uiState.value.period)
        val stats = dashboard.uiState.value.stats

        for ((index, period) in DashboardPeriod.entries.withIndex()) {
            dashboard.selectPeriod(period)
            runCurrent()
            val state = dashboard.uiState.value
            val analytics = checkNotNull(state.analytics)
            assertEquals(period, state.period)
            assertEquals(listOf(1, 4, 31, 3)[index], analytics.performance.size)
            assertEquals(listOf(3L, 1L, 1L, 6L)[index], analytics.performance.last().cumulativeScore)
            assertEquals(listOf(1L, 1L, 1L, 2L)[index], analytics.summary.takeProfitCount)
            assertEquals(listOf(0L, 1L, 1L, 1L)[index], analytics.summary.stopLossCount)
            assertEquals(listOf(1L, 1L, 2L, 3L)[index], analytics.setups.single { it.setup == TradeSetup.MTR }.tradeCount)
            assertEquals((index + 1).toLong(), analytics.summary.tradeCount)
            assertEquals(analytics.performance.last().cumulativeScore, analytics.summary.score)
            assertEquals(stats, state.stats) // The recent-day shortcuts stay independent of the analytics period.
        }
        assertEquals(1, repository.observations)
    }

    @Test
    fun `period analytics use matching trades while recent activity keeps the full journal`() = runTest(dispatcher) {
        val details = TradeDetails(
            symbol = "US30",
            session = TradeSession.NEW_YORK,
            direction = TradeDirection.BUY,
            timeframeMinutes = 5,
            setups = setOf(TradeSetup.MTR, TradeSetup.ORIGIN_REVERSAL),
        )
        val onlyMtr = details.copy(setups = setOf(TradeSetup.MTR))
        val olderDate = december.minusMonths(1)
        val repository = DashboardTestRepository().apply {
            trades.value = listOf(
                saved(december, TradeFinalResult.takeProfit(7), 1, details),
                saved(december, TradeFinalResult.takeProfit(2), 2, details.copy(symbol = "us30")),
                saved(december, TradeFinalResult.stopLoss(4), 3, onlyMtr),
                saved(december, TradeFinalResult.breakEven(), 4, details),
                saved(december, TradeFinalResult.manualClose(), 5, details),
                saved(december, TradeFinalResult.takeProfit(100), 6, details.copy(symbol = "US30m")),
                saved(december, TradeFinalResult.takeProfit(20), 7),
                saved(olderDate, TradeFinalResult.stopLoss(2), 8, onlyMtr),
            )
        }
        val dashboard = DashboardViewModel(repository, { december }, dispatcher)
        runCurrent()
        assertEquals(DashboardFilters(), dashboard.uiState.value.filters)
        assertEquals(125L, dashboard.uiState.value.analytics?.summary?.score)

        val filters = DashboardFilters("US30", TradeSession.NEW_YORK, TradeDirection.BUY, 5, TradeSetup.MTR)
        dashboard.updateFilters { copy(symbol = filters.symbol, session = filters.session) }
        dashboard.updateFilters {
            copy(direction = filters.direction, timeframeMinutes = filters.timeframeMinutes, setup = filters.setup)
        }
        for (period in DashboardPeriod.entries) {
            dashboard.selectPeriod(period)
            runCurrent()

            val state = dashboard.uiState.value
            val analytics = checkNotNull(state.analytics)
            val includesOlderTrade = period == DashboardPeriod.THREE_MONTH
            val expected = if (includesOlderTrade) DashboardPeriodSummary(6, 2, 2, 1, 1, 3)
            else DashboardPeriodSummary(5, 2, 1, 1, 1, 5)
            assertEquals(filters, state.filters)
            assertEquals(expected, analytics.summary)
            val winRate = if (includesOlderTrade) 50.0 else 200.0 / 3.0
            assertEquals(winRate, checkNotNull(analytics.summary.winRate), 0.0001)
            assertEquals(expected.tradeCount, analytics.performance.sumOf { it.tradeCount })
            assertEquals(expected.score, analytics.performance.last().cumulativeScore)
            if (period == DashboardPeriod.DAILY) {
                assertEquals((1L..5L).toList(), analytics.performance.map { it.tradeId?.value })
                assertEquals(listOf(7L, 9L, 5L, 5L, 5L), analytics.performance.map { it.cumulativeScore })
            }
            val bySetup = analytics.setups.associateBy { it.setup }
            assertEquals(TradeSetup.entries, analytics.setups.map { it.setup })
            assertEquals(DashboardSetupPerformance(TradeSetup.MTR, expected.tradeCount, expected.score), bySetup[TradeSetup.MTR])
            assertEquals(DashboardSetupPerformance(TradeSetup.ORIGIN_REVERSAL, 4, 9), bySetup[TradeSetup.ORIGIN_REVERSAL])
            assertEquals(
                listOf(DashboardDaySummary(december, 7, 125), DashboardDaySummary(olderDate, 1, -2)),
                state.stats?.recentDays,
            )
        }
        assertEquals(1, repository.observations)
    }

    @Test
    fun `overview and comparison track the same repository snapshot across filters and periods`() = runTest(dispatcher) {
        val today = december.withDayOfMonth(2)
        val yesterday = today.minusDays(1)
        val symbol = TradeDetails(symbol = "ES")
        val repository = DashboardTestRepository().apply {
            trades.value = listOf(
                saved(today, TradeFinalResult.takeProfit(3), 1, symbol),
                saved(today, TradeFinalResult.stopLoss(1), 2, symbol),
                saved(today, TradeFinalResult.breakEven(), 3, symbol),
                saved(today, TradeFinalResult.manualClose(), 4, symbol),
                saved(yesterday, TradeFinalResult.stopLoss(2), 5, symbol),
                saved(yesterday, TradeFinalResult.takeProfit(30), 6, TradeDetails(symbol = "NQ")),
                saved(today.plusDays(1), TradeFinalResult.takeProfit(6), 7, symbol),
                saved(today.minusMonths(1), TradeFinalResult.takeProfit(1), 8, symbol),
            )
        }
        val dashboard = DashboardViewModel(repository, { today }, dispatcher)
        dashboard.updateFilters { copy(symbol = "es") }
        runCurrent()

        val daily = dashboard.uiState.value
        val overview = checkNotNull(daily.analytics).summary
        val comparison = checkNotNull(daily.comparison)
        assertEquals(DashboardPeriodSummary(4L, 1L, 1L, 1L, 1L, 2L), overview)
        assertEquals(50.0, checkNotNull(overview.winRate), 0.0)
        assertEquals(0.5, checkNotNull(overview.averageScorePerTrade), 0.0)
        assertEquals(overview, comparison.currentSummary)
        assertEquals(4L, comparison.deltaScore)
        assertEquals(3L, comparison.deltaTradeCount)
        assertEquals(50.0, checkNotNull(comparison.deltaWinRatePercentagePoints), 0.0)
        assertEquals(2.5, checkNotNull(comparison.deltaAverageScorePerTrade), 0.0)

        dashboard.selectPeriod(DashboardPeriod.MONTHLY)
        runCurrent()
        val monthly = dashboard.uiState.value
        assertEquals(december, monthly.analytics?.range?.endInclusive)
        assertEquals(6L, monthly.analytics?.summary?.score)
        assertEquals(DashboardDateRange(yesterday, today), monthly.comparison?.currentRange)
        assertEquals(0L, monthly.comparison?.currentSummary?.score)
        assertEquals(-1L, monthly.comparison?.deltaScore)

        repository.trades.value = repository.trades.value.filterNot { it.id.value == 1L || it.id.value == 8L }
        runCurrent()
        val updated = dashboard.uiState.value
        assertEquals(3L, updated.analytics?.summary?.score)
        assertEquals(-3L, updated.comparison?.currentSummary?.score)
        assertEquals(DashboardComparisonAvailability.PREVIOUS_EMPTY, updated.comparison?.availability)
        assertEquals(4L, updated.comparison?.deltaTradeCount)
        assertNull(updated.comparison?.deltaScore)
        assertEquals(1, repository.observations)
    }

    @Test
    fun `typed empty states distinguish journal period filters and neutral trades`() = runTest(dispatcher) {
        val repository = DashboardTestRepository()
        val dashboard = DashboardViewModel(repository, { december }, dispatcher)
        assertTrue(dashboard.uiState.value.isLoading)
        runCurrent()
        assertEquals(DashboardDataAvailability.EMPTY_JOURNAL, dashboard.uiState.value.analytics?.dataAvailability)
        assertEquals(DashboardComparisonAvailability.BOTH_EMPTY, dashboard.uiState.value.comparison?.availability)
        assertNull(dashboard.uiState.value.analytics?.summary?.averageScorePerTrade)
        assertNull(dashboard.uiState.value.comparison?.deltaTradeCount)

        val previous = saved(december.minusDays(1), TradeFinalResult.stopLoss(3), 1, TradeDetails(symbol = "ES"))
        repository.trades.value = listOf(previous)
        runCurrent()
        assertEquals(DashboardDataAvailability.EMPTY_PERIOD, dashboard.uiState.value.analytics?.dataAvailability)
        assertEquals(DashboardComparisonAvailability.CURRENT_EMPTY, dashboard.uiState.value.comparison?.availability)
        assertEquals(-1L, dashboard.uiState.value.comparison?.deltaTradeCount)
        assertNull(dashboard.uiState.value.comparison?.deltaAverageScorePerTrade)

        val neutral = saved(december, TradeFinalResult.manualClose(), 2, TradeDetails(symbol = "ES"))
        repository.trades.value += neutral
        dashboard.updateFilters { copy(symbol = "NQ") }
        runCurrent()
        assertEquals(DashboardDataAvailability.NO_FILTER_MATCHES, dashboard.uiState.value.analytics?.dataAvailability)
        assertEquals(DashboardComparisonAvailability.BOTH_EMPTY, dashboard.uiState.value.comparison?.availability)
        assertEquals(2, dashboard.uiState.value.stats?.recentDays?.size)

        dashboard.resetFilters()
        runCurrent()
        val state = dashboard.uiState.value
        assertEquals(DashboardDataAvailability.HAS_DATA, state.analytics?.dataAvailability)
        assertEquals(DashboardComparisonAvailability.BOTH_HAVE_TRADES, state.comparison?.availability)
        assertNull(state.analytics?.summary?.winRate)
        assertEquals(0.0, checkNotNull(state.analytics?.summary?.averageScorePerTrade), 0.0)
        assertNull(state.comparison?.deltaWinRatePercentagePoints)
        assertEquals(3L, state.comparison?.deltaScore)
        assertEquals(1, repository.observations)
    }

    @Test
    fun `active filters and options react to journal changes and reset keeps the period`() = runTest(dispatcher) {
        val legacy = saved(december, TradeFinalResult.takeProfit(4), 1)
        val custom = saved(december, TradeFinalResult.manualClose(), 2, TradeDetails(symbol = "DAX.cash", timeframeMinutes = 17))
        val details = TradeDetails(symbol = "US30", timeframeMinutes = 5)
        val trade = saved(december, TradeFinalResult.breakEven(), 3, details)
        val repository = DashboardTestRepository().apply { trades.value = listOf(legacy, custom, trade) }
        val dashboard = DashboardViewModel(repository, { december }, dispatcher)
        dashboard.selectPeriod(DashboardPeriod.WEEKLY)
        dashboard.updateFilters { copy(symbol = "US30", timeframeMinutes = 5) }
        runCurrent()

        assertEquals(DashboardFilterOptions(listOf("DAX.cash", "US30"), listOf(5, 17)), dashboard.uiState.value.filterOptions)
        assertEquals(DashboardPeriodSummary(1, 0, 0, 1, 0, 0), dashboard.uiState.value.analytics?.summary)
        assertNull(dashboard.uiState.value.analytics?.summary?.winRate)

        val edited = trade.copy(trade = trade.trade.copy(details = details.copy(timeframeMinutes = 15)))
        repository.trades.value = listOf(legacy, custom, edited)
        runCurrent()
        assertEquals(listOf(15, 17), dashboard.uiState.value.filterOptions.timeframes)
        assertEquals(0L, dashboard.uiState.value.analytics?.summary?.tradeCount)

        val newTrade = saved(december, TradeFinalResult.stopLoss(8), 4, details)
        repository.trades.value += newTrade
        runCurrent()
        assertEquals(DashboardPeriodSummary(1, 0, 1, 0, 0, -8), dashboard.uiState.value.analytics?.summary)
        assertEquals(0.0, checkNotNull(dashboard.uiState.value.analytics?.summary?.winRate), 0.0)

        repository.trades.value = listOf(legacy, custom)
        runCurrent()
        val unmatched = dashboard.uiState.value
        assertEquals(DashboardFilters(symbol = "US30", timeframeMinutes = 5), unmatched.filters)
        assertEquals(DashboardFilterOptions(listOf("DAX.cash"), listOf(17)), unmatched.filterOptions)
        assertEquals(DashboardPeriodSummary(0, 0, 0, 0, 0, 0), unmatched.analytics?.summary)
        assertNull(unmatched.analytics?.summary?.winRate)
        assertTrue(checkNotNull(unmatched.analytics).performance.all { it.tradeCount == 0L && it.cumulativeScore == 0L })
        assertEquals(listOf(DashboardDaySummary(december, 2, 4)), unmatched.stats?.recentDays)

        dashboard.resetFilters()
        runCurrent()
        val reset = dashboard.uiState.value
        assertEquals(DashboardFilters(), reset.filters)
        assertEquals(DashboardPeriod.WEEKLY, reset.period)
        assertEquals(DashboardPeriodSummary(2, 1, 0, 0, 1, 4), reset.analytics?.summary)
        assertEquals(1, repository.observations)
    }

    @Test
    fun `failed load is not an empty journal and is recoverable on retry`() = runTest(dispatcher) {
        val repository = DashboardTestRepository().apply { fail = true }
        val dashboard = DashboardViewModel(repository, { december }, dispatcher)
        runCurrent()
        assertTrue(dashboard.uiState.value.loadFailed)
        assertFalse(dashboard.uiState.value.isLoading)
        assertNull(dashboard.uiState.value.stats)
        assertNull(dashboard.uiState.value.comparison)
        dashboard.selectPeriod(DashboardPeriod.WEEKLY)
        dashboard.updateFilters { copy(session = TradeSession.OTHER) }
        runCurrent()
        assertEquals(DashboardPeriod.WEEKLY, dashboard.uiState.value.period)
        assertTrue(dashboard.uiState.value.loadFailed)

        repository.fail = false
        repository.trades.value = listOf(
            saved(december, TradeFinalResult.breakEven(), 1, TradeDetails(session = TradeSession.OTHER)),
            saved(december, TradeFinalResult.takeProfit(9), 2),
        )
        dashboard.retry()
        runCurrent()

        assertFalse(dashboard.uiState.value.loadFailed)
        assertEquals(DashboardPeriod.WEEKLY, dashboard.uiState.value.period)
        assertEquals(DashboardFilters(session = TradeSession.OTHER), dashboard.uiState.value.filters)
        assertEquals(1L, dashboard.uiState.value.analytics?.summary?.breakEvenCount)
        assertNull(dashboard.uiState.value.analytics?.summary?.winRate)
        assertEquals(2L, dashboard.uiState.value.stats?.totalTrades)
        assertEquals(9L, dashboard.uiState.value.stats?.totalScore)
        assertEquals(DashboardComparisonAvailability.PREVIOUS_EMPTY, dashboard.uiState.value.comparison?.availability)
        assertEquals(2, repository.observations)
    }

    private fun saved(date: LocalDate, result: TradeFinalResult, id: Long = 1L, vararg setups: TradeSetup): SavedTrade =
        saved(date, result, id, TradeDetails(setups = setups.toSet()))

    private fun saved(date: LocalDate, result: TradeFinalResult, id: Long, details: TradeDetails): SavedTrade =
        SavedTrade(TradeId(id), CompletedTrade(GregorianJournalDate(date), result, details))
}

private class DashboardTestRepository : TradeRepository {
    val trades = MutableStateFlow<List<SavedTrade>>(emptyList())
    var fail = false
    var observations = 0
        private set

    override fun observeTrades(): Flow<List<SavedTrade>> {
        observations++
        check(!fail) { "Test repository read failure" }
        return trades
    }

    override fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>> = error("Not used")
    override fun observeTrades(month: YearMonth): Flow<List<SavedTrade>> = error("Not used")
    override suspend fun getTrade(id: TradeId): SavedTrade? = error("Not used")
    override suspend fun createTrade(trade: CompletedTrade): TradeId = error("Not used")
    override suspend fun updateTrade(trade: SavedTrade): Unit = error("Not used")
    override suspend fun deleteTrade(id: TradeId): Unit = error("Not used")
}
