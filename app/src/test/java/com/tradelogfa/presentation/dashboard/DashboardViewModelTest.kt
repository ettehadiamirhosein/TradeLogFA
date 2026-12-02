package com.tradelogfa.presentation.dashboard

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.domain.repository.TradeRepository
import com.tradelogfa.domain.scoring.DashboardDaySummary
import com.tradelogfa.domain.scoring.DashboardPeriod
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
            assertEquals(stats, state.stats) // The existing recent-day shortcuts stay independent of the filter.
        }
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
        runCurrent()
        assertEquals(DashboardPeriod.WEEKLY, dashboard.uiState.value.period)
        assertTrue(dashboard.uiState.value.loadFailed)

        repository.fail = false
        repository.trades.value = listOf(saved(december, TradeFinalResult.breakEven()))
        dashboard.retry()
        runCurrent()

        assertFalse(dashboard.uiState.value.loadFailed)
        assertEquals(DashboardPeriod.WEEKLY, dashboard.uiState.value.period)
        assertEquals(1L, dashboard.uiState.value.analytics?.summary?.breakEvenCount)
        assertNull(dashboard.uiState.value.analytics?.summary?.winRate)
        assertEquals(1L, dashboard.uiState.value.stats?.totalTrades)
        assertEquals(0L, dashboard.uiState.value.stats?.totalScore)
    }

    private fun saved(date: LocalDate, result: TradeFinalResult, id: Long = 1L, vararg setups: TradeSetup): SavedTrade =
        SavedTrade(TradeId(id), CompletedTrade(GregorianJournalDate(date), result, TradeDetails(setups = setups.toSet())))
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
