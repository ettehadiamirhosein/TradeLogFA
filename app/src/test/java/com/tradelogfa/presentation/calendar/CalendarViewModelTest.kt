package com.tradelogfa.presentation.calendar

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.repository.TradeRepository
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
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
class CalendarViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial month is deterministic and empty data is not loading`() = runTest(dispatcher) {
        val month = YearMonth.of(2026, 11)
        val repository = CalendarTestRepository()
        val viewModel = CalendarViewModel(repository, initialMonth = month)

        runCurrent()
        assertEquals(month, viewModel.uiState.value.selectedMonth)
        assertTrue(viewModel.uiState.value.isLoading)

        repository.emit(month, emptyList())
        runCurrent()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.daySummaries.isEmpty())
        assertEquals(0L, viewModel.uiState.value.monthlyScore)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `next and previous month navigate across year boundary`() = runTest(dispatcher) {
        val repository = CalendarTestRepository()
        val viewModel = CalendarViewModel(
            repository,
            initialMonth = YearMonth.of(2026, 12),
        )

        runCurrent()
        viewModel.nextMonth()
        runCurrent()
        assertEquals(YearMonth.of(2027, 1), viewModel.uiState.value.selectedMonth)

        viewModel.previousMonth()
        runCurrent()
        assertEquals(YearMonth.of(2026, 12), viewModel.uiState.value.selectedMonth)
        assertEquals(
            listOf(YearMonth.of(2026, 12), YearMonth.of(2027, 1), YearMonth.of(2026, 12)),
            repository.observedMonths,
        )
    }

    @Test
    fun `direct month selection jumps to November 2026 in one update`() = runTest(dispatcher) {
        val initialMonth = YearMonth.of(2021, 4)
        val november2026 = YearMonth.of(2026, 11)
        val repository = CalendarTestRepository()
        val viewModel = CalendarViewModel(repository, initialMonth)

        runCurrent()
        viewModel.selectMonth(november2026)
        runCurrent()

        assertEquals(november2026, viewModel.uiState.value.selectedMonth)
        assertNull(viewModel.uiState.value.selectedDate)
        assertEquals(listOf(initialMonth, november2026), repository.observedMonths)
    }

    @Test
    fun `direct month selection crosses year and preserves valid day`() = runTest(dispatcher) {
        val repository = CalendarTestRepository()
        val viewModel = CalendarViewModel(repository, YearMonth.of(2026, 12))

        runCurrent()
        viewModel.selectDay(LocalDate.of(2026, 12, 15))
        viewModel.selectMonth(YearMonth.of(2027, 1))
        runCurrent()

        assertEquals(YearMonth.of(2027, 1), viewModel.uiState.value.selectedMonth)
        assertEquals(LocalDate.of(2027, 1, 15), viewModel.uiState.value.selectedDate)
    }

    @Test
    fun `navigation stops safely at supported YearMonth boundaries`() = runTest(dispatcher) {
        val repository = CalendarTestRepository()
        val minimumMonth = YearMonth.of(Year.MIN_VALUE, 1)
        val maximumMonth = YearMonth.of(Year.MAX_VALUE, 12)
        val minimumViewModel = CalendarViewModel(repository, initialMonth = minimumMonth)
        val maximumViewModel = CalendarViewModel(repository, initialMonth = maximumMonth)

        runCurrent()
        minimumViewModel.previousMonth()
        maximumViewModel.nextMonth()
        runCurrent()

        assertEquals(minimumMonth, minimumViewModel.uiState.value.selectedMonth)
        assertEquals(maximumMonth, maximumViewModel.uiState.value.selectedMonth)
    }

    @Test
    fun `direct month selection accepts both supported YearMonth boundaries`() = runTest(dispatcher) {
        val repository = CalendarTestRepository()
        val viewModel = CalendarViewModel(repository, YearMonth.of(2026, 11))
        val minimumMonth = YearMonth.of(Year.MIN_VALUE, 1)
        val maximumMonth = YearMonth.of(Year.MAX_VALUE, 12)

        runCurrent()
        viewModel.selectMonth(minimumMonth)
        runCurrent()
        assertEquals(minimumMonth, viewModel.uiState.value.selectedMonth)

        viewModel.selectMonth(maximumMonth)
        runCurrent()
        assertEquals(maximumMonth, viewModel.uiState.value.selectedMonth)
    }

    @Test
    fun `selected day is clamped safely for leap and non leap February`() = runTest(dispatcher) {
        val repository = CalendarTestRepository()
        val leapViewModel = CalendarViewModel(repository, YearMonth.of(2024, 1))
        val regularViewModel = CalendarViewModel(repository, YearMonth.of(2023, 1))

        runCurrent()
        leapViewModel.selectDay(LocalDate.of(2024, 1, 31))
        regularViewModel.selectDay(LocalDate.of(2023, 1, 31))
        leapViewModel.selectMonth(YearMonth.of(2024, 2))
        regularViewModel.selectMonth(YearMonth.of(2023, 2))
        runCurrent()

        assertEquals(LocalDate.of(2024, 2, 29), leapViewModel.uiState.value.selectedDate)
        assertEquals(LocalDate.of(2023, 2, 28), regularViewModel.uiState.value.selectedDate)

        regularViewModel.selectDay(LocalDate.of(2023, 3, 1))
        runCurrent()
        assertEquals(LocalDate.of(2023, 2, 28), regularViewModel.uiState.value.selectedDate)

        regularViewModel.selectDay(null)
        runCurrent()
        assertNull(regularViewModel.uiState.value.selectedDate)
    }

    @Test
    fun `daily summaries distinguish no trades from zero score trades`() = runTest(dispatcher) {
        val month = YearMonth.of(2026, 11)
        val scoredDate = LocalDate.of(2026, 11, 10)
        val zeroDate = LocalDate.of(2026, 11, 11)
        val noTradesDate = LocalDate.of(2026, 11, 12)
        val repository = CalendarTestRepository()
        val viewModel = CalendarViewModel(repository, initialMonth = month)

        runCurrent()
        repository.emit(
            month,
            listOf(
                savedTrade(1, scoredDate, TradeFinalResult.takeProfit(3)),
                savedTrade(2, scoredDate, TradeFinalResult.stopLoss(1)),
                savedTrade(3, zeroDate, TradeFinalResult.breakEven()),
                savedTrade(4, zeroDate, TradeFinalResult.manualClose()),
            ),
        )
        runCurrent()

        assertEquals(
            CalendarDaySummary(tradeCount = 2, score = 2L, takeProfitCount = 3L, stopLossCount = 1L),
            viewModel.uiState.value.daySummaries[scoredDate],
        )
        assertEquals(CalendarDaySummary(tradeCount = 2, score = 0L), viewModel.uiState.value.daySummaries[zeroDate])
        assertFalse(viewModel.uiState.value.daySummaries.containsKey(noTradesDate))
        assertEquals(2L, viewModel.uiState.value.monthlyScore)
        assertEquals(4L, viewModel.uiState.value.monthlyTradeCount)
        assertEquals(CalendarOutcomeCounts(3L, 1L), viewModel.uiState.value.monthlyOutcomeCounts)
    }

    @Test
    fun `direct month selection cancels obsolete flow and applies new month updates`() = runTest(dispatcher) {
        val november = YearMonth.of(2026, 11)
        val december = YearMonth.of(2026, 12)
        val repository = CalendarTestRepository()
        val viewModel = CalendarViewModel(repository, initialMonth = november)

        runCurrent()
        repository.emit(
            november,
            listOf(savedTrade(1, LocalDate.of(2026, 11, 1), TradeFinalResult.takeProfit(1))),
        )
        runCurrent()
        assertEquals(1L, viewModel.uiState.value.monthlyScore)

        viewModel.selectMonth(december)
        runCurrent()
        assertEquals(december, viewModel.uiState.value.selectedMonth)
        assertTrue(viewModel.uiState.value.isLoading)

        repository.emit(
            november,
            listOf(savedTrade(2, LocalDate.of(2026, 11, 1), TradeFinalResult.takeProfit(100))),
        )
        runCurrent()
        assertEquals(december, viewModel.uiState.value.selectedMonth)
        assertEquals(0L, viewModel.uiState.value.monthlyScore)

        repository.emit(
            december,
            listOf(savedTrade(3, LocalDate.of(2026, 12, 1), TradeFinalResult.stopLoss(2))),
        )
        runCurrent()
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(-2L, viewModel.uiState.value.monthlyScore)
    }

    @Test
    fun `repository failures become non loading error state`() = runTest(dispatcher) {
        val month = YearMonth.of(2026, 11)
        val repository = CalendarTestRepository().apply {
            fail(month, IllegalStateException("calendar load failed"))
        }
        val viewModel = CalendarViewModel(repository, initialMonth = month)

        runCurrent()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("calendar load failed", viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.daySummaries.isEmpty())
    }

    @Test
    fun `show date moves both selection and query to the exact Gregorian day`() = runTest(dispatcher) {
        val repository = CalendarTestRepository()
        val initial = YearMonth.of(2024, 2)
        val target = LocalDate.of(2024, 3, 1)
        val viewModel = CalendarViewModel(repository, initial, initial.atEndOfMonth())
        runCurrent()
        assertEquals(initial.atEndOfMonth(), viewModel.uiState.value.selectedDate)

        viewModel.showDate(target)
        runCurrent()

        assertEquals(target, viewModel.uiState.value.selectedDate)
        assertEquals(YearMonth.from(target), viewModel.uiState.value.selectedMonth)
        assertEquals(listOf(initial, YearMonth.from(target)), repository.observedMonths)
    }

    @Test
    fun `retry reloads the same month without losing the selected day`() = runTest(dispatcher) {
        val month = YearMonth.of(2026, 12)
        val date = month.atDay(4)
        val repository = CalendarTestRepository().apply { fail(month, IllegalStateException("read error")) }
        val calendar = CalendarViewModel(repository, month, date)
        runCurrent()
        assertEquals("read error", calendar.uiState.value.errorMessage)

        repository.recover(month)
        calendar.retry()
        runCurrent()
        repository.emit(month, listOf(savedTrade(1, date, TradeFinalResult.breakEven())))
        runCurrent()

        assertEquals(listOf(month, month), repository.observedMonths)
        assertEquals(date, calendar.uiState.value.selectedDate)
        assertNull(calendar.uiState.value.errorMessage)
        assertEquals(CalendarDaySummary(1, 0), calendar.uiState.value.daySummaries[date])
    }
}

private class CalendarTestRepository : TradeRepository {
    private val monthFlows = mutableMapOf<YearMonth, MutableSharedFlow<List<SavedTrade>>>()
    private val failures = mutableMapOf<YearMonth, Throwable>()

    val observedMonths = mutableListOf<YearMonth>()

    fun emit(month: YearMonth, trades: List<SavedTrade>) {
        check(monthFlow(month).tryEmit(trades)) { "Unable to emit test trades for $month" }
    }

    fun fail(month: YearMonth, error: Throwable) {
        failures[month] = error
    }

    fun recover(month: YearMonth) {
        failures.remove(month)
    }

    override fun observeTrades(): Flow<List<SavedTrade>> = flowOf(emptyList())

    override fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>> =
        flowOf(emptyList())

    override fun observeTrades(month: YearMonth): Flow<List<SavedTrade>> {
        observedMonths += month
        val failure = failures[month]
        return if (failure == null) {
            monthFlow(month)
        } else {
            flow { throw failure }
        }
    }

    override suspend fun getTrade(id: TradeId): SavedTrade? = null

    override suspend fun createTrade(trade: CompletedTrade): TradeId =
        error("Not used by CalendarViewModel")

    override suspend fun updateTrade(trade: SavedTrade) {
        error("Not used by CalendarViewModel")
    }

    override suspend fun deleteTrade(id: TradeId) {
        error("Not used by CalendarViewModel")
    }

    private fun monthFlow(month: YearMonth): MutableSharedFlow<List<SavedTrade>> =
        monthFlows.getOrPut(month) {
            MutableSharedFlow(replay = 1, extraBufferCapacity = 1)
        }
}

private fun savedTrade(
    id: Long,
    date: LocalDate,
    result: TradeFinalResult,
): SavedTrade = SavedTrade(
    id = TradeId(id),
    trade = CompletedTrade(
        journalDate = GregorianJournalDate(date),
        finalResult = result,
    ),
)
