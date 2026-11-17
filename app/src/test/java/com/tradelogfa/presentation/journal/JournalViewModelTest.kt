package com.tradelogfa.presentation.journal

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.repository.TradeRepository
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JournalViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val date = LocalDate.of(2026, 11, 13)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `observed trades update count and exact daily score`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        assertTrue(viewModel.uiState.value.isLoading)

        repository.emit(
            date,
            listOf(
                savedTrade(1, TradeFinalResult.takeProfit(3)),
                savedTrade(2, TradeFinalResult.stopLoss(1)),
                savedTrade(3, TradeFinalResult.breakEven()),
            ),
        )
        runCurrent()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(3, viewModel.uiState.value.tradeCount)
        assertEquals(2L, viewModel.uiState.value.dailyScore)
        assertNull(viewModel.uiState.value.loadErrorMessage)
    }

    @Test
    fun `valid TP registration persists and resets form`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, emptyList())
        viewModel.updateLevelInput("2")
        viewModel.submitTrade()
        runCurrent()

        assertEquals(1, repository.createdTrades.size)
        assertEquals(date, repository.createdTrades.single().journalDate.value)
        assertEquals(TradeFinalResult.takeProfit(2), repository.createdTrades.single().finalResult)
        assertEquals(1, viewModel.uiState.value.tradeCount)
        assertEquals(2L, viewModel.uiState.value.dailyScore)
        assertEquals(FinalResultType.TAKE_PROFIT, viewModel.uiState.value.selectedResultType)
        assertEquals("1", viewModel.uiState.value.levelInput)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun `SL Break Even and Manual Close register with correct levels`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, emptyList())

        viewModel.selectResultType(FinalResultType.STOP_LOSS)
        viewModel.updateLevelInput("2")
        viewModel.submitTrade()
        runCurrent()

        viewModel.selectResultType(FinalResultType.BREAK_EVEN)
        viewModel.submitTrade()
        runCurrent()

        viewModel.selectResultType(FinalResultType.MANUAL_CLOSE)
        viewModel.submitTrade()
        runCurrent()

        assertEquals(
            listOf(
                TradeFinalResult.stopLoss(2),
                TradeFinalResult.breakEven(),
                TradeFinalResult.manualClose(),
            ),
            repository.createdTrades.map { it.finalResult },
        )
        assertTrue(repository.createdTrades.drop(1).all { it.finalResult.level == null })
        assertEquals(3, viewModel.uiState.value.tradeCount)
        assertEquals(-2L, viewModel.uiState.value.dailyScore)
    }

    @Test
    fun `invalid TP and SL levels are rejected without persistence`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        listOf("", "0", "-1", "abc", "999999999999").forEach { invalidValue ->
            viewModel.selectResultType(FinalResultType.TAKE_PROFIT)
            viewModel.updateLevelInput(invalidValue)
            viewModel.submitTrade()
            runCurrent()
            assertNotNull(viewModel.uiState.value.levelError)
        }

        viewModel.selectResultType(FinalResultType.STOP_LOSS)
        viewModel.updateLevelInput("0")
        viewModel.submitTrade()
        runCurrent()

        assertEquals(0, repository.createCallCount)
        assertTrue(repository.createdTrades.isEmpty())
    }

    @Test
    fun `duplicate submissions are ignored while create is in progress`() = runTest(dispatcher) {
        val repository = JournalTestRepository().apply {
            createGate = CompletableDeferred()
        }
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, emptyList())
        viewModel.updateLevelInput("1")
        viewModel.submitTrade()
        viewModel.submitTrade()
        runCurrent()

        assertTrue(viewModel.uiState.value.isSubmitting)
        assertEquals(1, repository.createCallCount)

        repository.createGate?.complete(Unit)
        runCurrent()

        assertFalse(viewModel.uiState.value.isSubmitting)
        assertEquals(1, repository.createdTrades.size)
    }

    @Test
    fun `create errors clear submitting state and are exposed`() = runTest(dispatcher) {
        val repository = JournalTestRepository().apply {
            createError = IllegalStateException("create failed")
        }
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        viewModel.submitTrade()
        runCurrent()

        assertFalse(viewModel.uiState.value.isSubmitting)
        assertEquals("create failed", viewModel.uiState.value.submissionErrorMessage)
        assertTrue(repository.createdTrades.isEmpty())
    }

    @Test
    fun `observation errors become non loading error state`() = runTest(dispatcher) {
        val repository = JournalTestRepository().apply {
            observationErrors[date] = IllegalStateException("load failed")
        }
        val viewModel = JournalViewModel(repository, date)

        runCurrent()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("load failed", viewModel.uiState.value.loadErrorMessage)
    }

    @Test
    fun `editing preserves trade ID and Gregorian journal date`() = runTest(dispatcher) {
        val original = savedTrade(77, TradeFinalResult.takeProfit(1))
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, listOf(original))
        runCurrent()

        viewModel.startEditing(original)
        viewModel.selectResultType(FinalResultType.STOP_LOSS)
        viewModel.updateLevelInput("3")
        viewModel.submitTrade()
        runCurrent()

        val updated = repository.updatedTrades.single()
        assertEquals(original.id, updated.id)
        assertEquals(original.trade.journalDate, updated.trade.journalDate)
        assertEquals(TradeFinalResult.stopLoss(3), updated.trade.finalResult)
        assertNull(viewModel.uiState.value.editingTradeId)
        assertEquals(-3L, viewModel.uiState.value.dailyScore)
    }

    @Test
    fun `editing supports Break Even and Manual Close without a level`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)
        val original = savedTrade(1, TradeFinalResult.takeProfit(2))

        runCurrent()
        repository.emit(date, listOf(original))
        runCurrent()

        viewModel.startEditing(original)
        viewModel.selectResultType(FinalResultType.BREAK_EVEN)
        viewModel.submitTrade()
        runCurrent()
        assertEquals(TradeFinalResult.breakEven(), repository.updatedTrades.last().trade.finalResult)

        val breakEvenTrade = viewModel.uiState.value.trades.single()
        viewModel.startEditing(breakEvenTrade)
        viewModel.selectResultType(FinalResultType.MANUAL_CLOSE)
        viewModel.submitTrade()
        runCurrent()

        assertEquals(TradeFinalResult.manualClose(), repository.updatedTrades.last().trade.finalResult)
        assertTrue(repository.updatedTrades.takeLast(2).all { it.trade.finalResult.level == null })
    }

    @Test
    fun `invalid edit preserves recoverable input without updating`() = runTest(dispatcher) {
        val original = savedTrade(1, TradeFinalResult.takeProfit(1))
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, listOf(original))
        runCurrent()
        viewModel.startEditing(original)
        viewModel.updateLevelInput("0")
        viewModel.submitTrade()
        runCurrent()

        assertEquals(0, repository.updateCallCount)
        assertEquals(original.id, viewModel.uiState.value.editingTradeId)
        assertEquals("0", viewModel.uiState.value.levelInput)
        assertNotNull(viewModel.uiState.value.levelError)
    }

    @Test
    fun `cancelling edit does not modify persisted trade`() = runTest(dispatcher) {
        val original = savedTrade(1, TradeFinalResult.takeProfit(1))
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, listOf(original))
        runCurrent()
        viewModel.startEditing(original)
        viewModel.updateLevelInput("5")
        viewModel.cancelEditing()
        runCurrent()

        assertEquals(0, repository.updateCallCount)
        assertNull(viewModel.uiState.value.editingTradeId)
        assertEquals(original, viewModel.uiState.value.trades.single())
    }

    @Test
    fun `delete cancellation keeps trade and confirmed delete removes it`() = runTest(dispatcher) {
        val original = savedTrade(1, TradeFinalResult.takeProfit(1))
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, listOf(original))
        runCurrent()

        viewModel.requestDelete(original)
        viewModel.cancelDelete()
        runCurrent()
        assertEquals(0, repository.deleteCallCount)
        assertEquals(original, viewModel.uiState.value.trades.single())

        viewModel.requestDelete(original)
        viewModel.confirmDelete()
        runCurrent()

        assertEquals(listOf(original.id), repository.deletedIds)
        assertNull(viewModel.uiState.value.pendingDeleteTrade)
        assertTrue(viewModel.uiState.value.trades.isEmpty())
        assertEquals(0L, viewModel.uiState.value.dailyScore)
    }

    @Test
    fun `repository update and delete errors keep forms open`() = runTest(dispatcher) {
        val original = savedTrade(1, TradeFinalResult.takeProfit(1))
        val repository = JournalTestRepository().apply {
            updateError = IllegalStateException("missing update ID")
            deleteError = IllegalStateException("missing delete ID")
        }
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, listOf(original))
        runCurrent()

        viewModel.startEditing(original)
        viewModel.updateLevelInput("4")
        viewModel.submitTrade()
        runCurrent()
        assertEquals(original.id, viewModel.uiState.value.editingTradeId)
        assertEquals("4", viewModel.uiState.value.levelInput)
        assertEquals("missing update ID", viewModel.uiState.value.submissionErrorMessage)

        viewModel.requestDelete(original)
        viewModel.confirmDelete()
        runCurrent()
        assertEquals(original, viewModel.uiState.value.pendingDeleteTrade)
        assertEquals("missing delete ID", viewModel.uiState.value.deleteErrorMessage)
    }

    @Test
    fun `duplicate update and delete submissions are ignored`() = runTest(dispatcher) {
        val original = savedTrade(1, TradeFinalResult.takeProfit(1))
        val repository = JournalTestRepository().apply {
            updateGate = CompletableDeferred()
            deleteGate = CompletableDeferred()
        }
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, listOf(original))
        runCurrent()

        viewModel.startEditing(original)
        viewModel.updateLevelInput("2")
        viewModel.submitTrade()
        viewModel.submitTrade()
        runCurrent()
        assertEquals(1, repository.updateCallCount)

        repository.updateGate?.complete(Unit)
        runCurrent()
        val updated = viewModel.uiState.value.trades.single()

        viewModel.requestDelete(updated)
        viewModel.confirmDelete()
        viewModel.confirmDelete()
        runCurrent()
        assertEquals(1, repository.deleteCallCount)

        repository.deleteGate?.complete(Unit)
        runCurrent()
        assertTrue(viewModel.uiState.value.trades.isEmpty())
    }

    private fun savedTrade(id: Long, result: TradeFinalResult): SavedTrade = SavedTrade(
        id = TradeId(id),
        trade = CompletedTrade(
            journalDate = GregorianJournalDate(date),
            finalResult = result,
        ),
    )
}

private class JournalTestRepository : TradeRepository {
    private val dateFlows = mutableMapOf<LocalDate, MutableSharedFlow<List<SavedTrade>>>()
    private val storedTrades = mutableMapOf<LocalDate, MutableList<SavedTrade>>()
    private var nextId = 1L

    val createdTrades = mutableListOf<CompletedTrade>()
    val updatedTrades = mutableListOf<SavedTrade>()
    val deletedIds = mutableListOf<TradeId>()
    val observationErrors = mutableMapOf<LocalDate, Throwable>()
    var createCallCount = 0
    var updateCallCount = 0
    var deleteCallCount = 0
    var createGate: CompletableDeferred<Unit>? = null
    var updateGate: CompletableDeferred<Unit>? = null
    var deleteGate: CompletableDeferred<Unit>? = null
    var createError: Throwable? = null
    var updateError: Throwable? = null
    var deleteError: Throwable? = null

    fun emit(date: LocalDate, trades: List<SavedTrade>) {
        storedTrades[date] = trades.toMutableList()
        check(dateFlow(date).tryEmit(trades)) { "Unable to emit test trades for $date" }
    }

    override fun observeTrades(): Flow<List<SavedTrade>> = flowOf(emptyList())

    override fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>> {
        val localDate = date.value
        val error = observationErrors[localDate]
        return if (error == null) {
            dateFlow(localDate)
        } else {
            flow { throw error }
        }
    }

    override fun observeTrades(month: YearMonth): Flow<List<SavedTrade>> = flowOf(emptyList())

    override suspend fun getTrade(id: TradeId): SavedTrade? =
        storedTrades.values.flatten().firstOrNull { it.id == id }

    override suspend fun createTrade(trade: CompletedTrade): TradeId {
        createCallCount += 1
        createGate?.await()
        createError?.let { throw it }

        createdTrades += trade
        val savedTrade = SavedTrade(TradeId(nextId++), trade)
        val date = trade.journalDate.value
        val updatedTrades = storedTrades.getOrPut(date, ::mutableListOf).apply {
            add(savedTrade)
        }.toList()
        check(dateFlow(date).tryEmit(updatedTrades)) { "Unable to emit persisted test trade" }
        return savedTrade.id
    }

    override suspend fun updateTrade(trade: SavedTrade) {
        updateCallCount += 1
        updateGate?.await()
        updateError?.let { throw it }

        val date = trade.trade.journalDate.value
        val trades = storedTrades[date]
            ?: throw IllegalStateException("Cannot update missing trade ${trade.id.value}.")
        val index = trades.indexOfFirst { it.id == trade.id }
        if (index < 0) {
            throw IllegalStateException("Cannot update missing trade ${trade.id.value}.")
        }
        trades[index] = trade
        updatedTrades += trade
        check(dateFlow(date).tryEmit(trades.toList())) { "Unable to emit updated test trade" }
    }

    override suspend fun deleteTrade(id: TradeId) {
        deleteCallCount += 1
        deleteGate?.await()
        deleteError?.let { throw it }

        val entry = storedTrades.entries.firstOrNull { (_, trades) ->
            trades.any { it.id == id }
        } ?: throw IllegalStateException("Cannot delete missing trade ${id.value}.")
        val removed = entry.value.removeAll { it.id == id }
        check(removed) { "Cannot delete missing trade ${id.value}." }
        deletedIds += id
        check(dateFlow(entry.key).tryEmit(entry.value.toList())) {
            "Unable to emit deleted test trade"
        }
    }

    private fun dateFlow(date: LocalDate): MutableSharedFlow<List<SavedTrade>> =
        dateFlows.getOrPut(date) {
            MutableSharedFlow(replay = 1, extraBufferCapacity = 1)
        }
}
