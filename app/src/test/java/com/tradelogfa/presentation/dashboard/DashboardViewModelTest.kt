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
import com.tradelogfa.domain.scoring.DashboardDaySummary
import com.tradelogfa.domain.scoring.DashboardFilterOptions
import com.tradelogfa.domain.scoring.DashboardFilters
import com.tradelogfa.domain.scoring.DashboardPeriod
import com.tradelogfa.domain.scoring.DashboardPeriodSummary
import com.tradelogfa.domain.scoring.DashboardSetupPerformance
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
            assertEquals(listOf(1, 7, 31, 3)[index], analytics.performance.size)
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
    fun `all M87 sections use the same matching trades in every period`() = runTest(dispatcher) {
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
                listOf(DashboardDaySummary(december, 5, 5), DashboardDaySummary(olderDate, 1, -2)),
                state.stats?.recentDays,
            )
        }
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
        assertTrue(checkNotNull(unmatched.stats).recentDays.isEmpty())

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
        assertEquals(1L, dashboard.uiState.value.stats?.totalTrades)
        assertEquals(0L, dashboard.uiState.value.stats?.totalScore)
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
