package com.tradelogfa.presentation.journal

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.domain.repository.TradeImageSource
import com.tradelogfa.domain.repository.OnlineTradeFailure
import com.tradelogfa.domain.repository.OnlineTradeProblem
import com.tradelogfa.domain.repository.OnlineTradeRequestException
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
    fun `weekends block creating and editing while existing trades remain readable`() = runTest(dispatcher) {
        val saturday = LocalDate.of(2026, 11, 14)
        val existing = SavedTrade(
            id = TradeId(1),
            trade = CompletedTrade(
                journalDate = GregorianJournalDate(saturday),
                finalResult = TradeFinalResult.takeProfit(2),
            ),
        )
        val repository = JournalTestRepository()
        val journal = JournalViewModel(repository, saturday, startInEditor = true)

        runCurrent()
        repository.emit(saturday, listOf(existing))
        runCurrent()

        assertTrue(journal.uiState.value.isMarketClosed)
        assertFalse(journal.uiState.value.isEditorOpen)
        assertEquals(1, journal.uiState.value.tradeCount)
        journal.startCreating()
        assertFalse(journal.uiState.value.isEditorOpen)
        journal.startEditing(existing)
        assertFalse(journal.uiState.value.isEditorOpen)
        journal.submitTrade()
        runCurrent()
        assertEquals(0, repository.createCallCount)
        assertEquals(0, repository.updateCallCount)
    }

    @Test
    fun `valid TP registration persists and resets form`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, emptyList())
        viewModel.startCreating()
        viewModel.updateLevelInput("2")
        viewModel.submitTrade()
        runCurrent()

        assertEquals(1, repository.createdTrades.size)
        assertEquals(date, repository.createdTrades.single().journalDate.value)
        assertEquals(TradeFinalResult.takeProfit(2), repository.createdTrades.single().finalResult)
        assertEquals(TradeDetails(symbol = "US30", timeframeMinutes = 5), repository.createdTrades.single().details)
        assertEquals(1, viewModel.uiState.value.tradeCount)
        assertEquals(2L, viewModel.uiState.value.dailyScore)
        assertEquals(FinalResultType.TAKE_PROFIT, viewModel.uiState.value.selectedResultType)
        assertEquals("1", viewModel.uiState.value.levelInput)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun `quick add accepts Persian numerals and only closes after persistence`() = runTest(dispatcher) {
        val repository = JournalTestRepository().apply { createGate = CompletableDeferred() }
        val journal = JournalViewModel(repository, date, startInEditor = true)

        assertTrue(journal.uiState.value.isEditorOpen)
        assertFalse(journal.uiState.value.canNavigate)
        journal.updateLevelInput("۱۲")
        journal.submitTrade()
        runCurrent()

        assertTrue(journal.uiState.value.isSubmitting)
        assertTrue(journal.uiState.value.isEditorOpen)
        assertNull(journal.uiState.value.writeSuccess)

        repository.createGate?.complete(Unit)
        runCurrent()

        assertEquals(TradeFinalResult.takeProfit(12), repository.createdTrades.single().finalResult)
        assertFalse(journal.uiState.value.isEditorOpen)
        assertTrue(journal.uiState.value.canNavigate)
        assertEquals(JournalWriteSuccess.CREATED, journal.uiState.value.writeSuccess)
        journal.acknowledgeWriteSuccess(JournalWriteSuccess.CREATED)
        assertNull(journal.uiState.value.writeSuccess)
    }

    @Test
    fun `late submit taps after save or cancel cannot create another trade`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val journal = JournalViewModel(repository, date, startInEditor = true)

        journal.submitTrade()
        runCurrent()
        journal.submitTrade()
        runCurrent()
        assertEquals(1, repository.createCallCount)

        journal.startCreating()
        journal.cancelEditing()
        journal.submitTrade()
        runCurrent()
        assertEquals(1, repository.createCallCount)
    }

    @Test
    fun `level stepper keeps positive Int bounds and does not write a draft`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val journal = JournalViewModel(repository, date, startInEditor = true)

        journal.stepLevel(-1)
        assertEquals("1", journal.uiState.value.levelInput)
        journal.updateLevelInput("۱۲")
        journal.stepLevel(1)
        assertEquals("13", journal.uiState.value.levelInput)
        journal.updateLevelInput(Int.MAX_VALUE.toString())
        journal.stepLevel(1)
        assertEquals(Int.MAX_VALUE.toString(), journal.uiState.value.levelInput)
        journal.updateLevelInput("")
        journal.stepLevel(1)
        assertEquals("", journal.uiState.value.levelInput)

        journal.selectResultType(FinalResultType.BREAK_EVEN)
        journal.stepLevel(1)
        assertEquals("", journal.uiState.value.levelInput)
        assertEquals(0, repository.createCallCount)
    }

    @Test
    fun `SL Break Even and Manual Close register with correct levels`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, emptyList())

        viewModel.startCreating()
        viewModel.selectResultType(FinalResultType.STOP_LOSS)
        viewModel.updateLevelInput("2")
        viewModel.submitTrade()
        runCurrent()

        viewModel.startCreating()
        viewModel.selectResultType(FinalResultType.BREAK_EVEN)
        viewModel.submitTrade()
        runCurrent()

        viewModel.startCreating()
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
        viewModel.startCreating()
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
        viewModel.startCreating()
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
        viewModel.startCreating()
        viewModel.submitTrade()
        runCurrent()

        assertFalse(viewModel.uiState.value.isSubmitting)
        assertEquals("create failed", viewModel.uiState.value.submissionErrorMessage)
        assertTrue(repository.createdTrades.isEmpty())
    }

    @Test
    fun `an offline save preserves the draft and exposes the connection problem`() = runTest(dispatcher) {
        val failure = OnlineTradeFailure(OnlineTradeProblem.OFFLINE)
        val repository = JournalTestRepository().apply { createError = OnlineTradeRequestException(failure) }
        val journal = JournalViewModel(repository, date)
        runCurrent()

        journal.startCreating()
        journal.updateLevelInput("3")
        journal.submitTrade()
        runCurrent()

        assertTrue(journal.uiState.value.isEditorOpen)
        assertEquals("3", journal.uiState.value.levelInput)
        assertEquals(failure, journal.uiState.value.onlineWriteFailure)
        assertFalse(journal.uiState.value.isSubmitting)
        assertTrue(repository.createdTrades.isEmpty())

        repository.createError = null
        journal.submitTrade()
        runCurrent()
        assertEquals(JournalWriteSuccess.CREATED, journal.uiState.value.writeSuccess)
        assertNull(journal.uiState.value.onlineWriteFailure)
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
    fun `retry recovers daily data without resetting the open draft`() = runTest(dispatcher) {
        val repository = JournalTestRepository().apply {
            observationErrors[date] = IllegalStateException("load failed")
        }
        val journal = JournalViewModel(repository, date)
        runCurrent()
        journal.startCreating()
        journal.updateLevelInput("٣")

        repository.observationErrors.remove(date)
        journal.retryLoading()
        runCurrent()
        repository.emit(date, listOf(savedTrade(1, TradeFinalResult.manualClose())))
        runCurrent()

        assertTrue(journal.uiState.value.isEditorOpen)
        assertEquals("٣", journal.uiState.value.levelInput)
        assertNull(journal.uiState.value.loadErrorMessage)
        assertEquals(1, journal.uiState.value.tradeCount)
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
        assertEquals(JournalWriteSuccess.UPDATED, viewModel.uiState.value.writeSuccess)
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
    fun `cancelling dirty edit requires confirmation and never modifies the saved trade`() = runTest(dispatcher) {
        val original = savedTrade(1, TradeFinalResult.takeProfit(1))
        val repository = JournalTestRepository()
        val viewModel = JournalViewModel(repository, date)

        runCurrent()
        repository.emit(date, listOf(original))
        runCurrent()
        viewModel.startEditing(original)
        viewModel.updateLevelInput("5")
        viewModel.cancelEditing()
        assertTrue(viewModel.uiState.value.showDiscardConfirmation)
        viewModel.submitTrade()
        viewModel.keepEditing()
        assertEquals("5", viewModel.uiState.value.levelInput)
        viewModel.cancelEditing()
        viewModel.discardChanges()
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
        assertFalse(viewModel.uiState.value.canNavigate)
        viewModel.cancelDelete()
        runCurrent()
        assertTrue(viewModel.uiState.value.canNavigate)
        assertEquals(0, repository.deleteCallCount)
        assertEquals(original, viewModel.uiState.value.trades.single())

        viewModel.requestDelete(original)
        viewModel.confirmDelete()
        runCurrent()

        assertEquals(listOf(original.id), repository.deletedIds)
        assertNull(viewModel.uiState.value.pendingDeleteTrade)
        assertEquals(JournalWriteSuccess.DELETED, viewModel.uiState.value.writeSuccess)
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
        assertTrue(viewModel.uiState.value.isEditorOpen)
        assertNull(viewModel.uiState.value.writeSuccess)

        // Journal mutations cannot replace a draft behind the confirmation dialog.
        viewModel.requestDelete(original)
        assertNull(viewModel.uiState.value.pendingDeleteTrade)
        viewModel.cancelEditing()
        viewModel.discardChanges()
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
        viewModel.submitTrade()
        runCurrent()
        assertEquals(1, repository.deleteCallCount)
        assertEquals(0, repository.createCallCount)

        repository.deleteGate?.complete(Unit)
        runCurrent()
        assertTrue(viewModel.uiState.value.trades.isEmpty())
    }

    @Test
    fun `advanced create preserves all form details and Breakeven setup does not set BE outcome`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val journal = JournalViewModel(repository, date, startInEditor = true)
        journal.updateDraft {
            copy(
                symbol = "  US30.cash ", direction = TradeDirection.SELL, timeframeInput = "۰۱",
                session = TradeSession.NEW_YORK, setups = setOf(TradeSetup.BREAKEVEN, TradeSetup.MTR),
            )
                .updateNote(TradeNote.MARKET_CONDITIONS, "بازار خنثی")
                .updateNote(TradeNote.ENTRY_REASON, "شکست مبدأ")
                .updateNote(TradeNote.MISTAKES, "ورود زودهنگام")
                .updateNote(TradeNote.STRENGTHS, "خروج طبق برنامه")
                .updateNote(TradeNote.LESSON, "صبر")
                .updateNote(TradeNote.DESCRIPTION, "خط اول\nخط دوم")
        }
        journal.updateLevelInput("۳")
        journal.submitTrade()
        runCurrent()

        val saved = repository.createdTrades.single()
        assertEquals(TradeFinalResult.takeProfit(3), saved.finalResult)
        assertEquals(
            TradeDetails(
                symbol = "US30.cash", direction = TradeDirection.SELL, timeframeMinutes = 1,
                session = TradeSession.NEW_YORK, setups = setOf(TradeSetup.BREAKEVEN, TradeSetup.MTR),
                marketConditions = "بازار خنثی", entryReason = "شکست مبدأ", mistakes = "ورود زودهنگام",
                strengths = "خروج طبق برنامه", lesson = "صبر", description = "خط اول\nخط دوم",
            ),
            saved.details,
        )
    }

    @Test
    fun `editing a legacy trade does not fill unknown details with defaults`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val journal = JournalViewModel(repository, date)
        val legacy = savedTrade(11, TradeFinalResult.takeProfit(3))
        repository.emit(date, listOf(legacy))
        runCurrent()

        journal.startEditing(legacy)
        assertEquals("", journal.uiState.value.editor?.draft?.symbol)
        assertEquals("", journal.uiState.value.editor?.draft?.timeframeInput)
        journal.selectResultType(FinalResultType.MANUAL_CLOSE)
        journal.submitTrade()
        runCurrent()

        assertEquals(listOf(legacy.copy(trade = legacy.trade.copy(finalResult = TradeFinalResult.manualClose()))), repository.updatedTrades)
    }

    @Test
    fun `symbol and timeframe validation fails before writes and keeps the draft`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val journal = JournalViewModel(repository, date, startInEditor = true)
        listOf("", "0", "-1", "1.5", "2147483648").forEach { invalid ->
            journal.updateDraft { copy(symbol = " ", timeframeInput = invalid) }
            journal.submitTrade()
            runCurrent()
            assertTrue(journal.uiState.value.symbolRequired)
            assertTrue(journal.uiState.value.invalidTimeframe)
            assertEquals(invalid, journal.uiState.value.editor?.draft?.timeframeInput)
        }
        assertEquals(0, repository.createCallCount)
    }

    @Test
    fun `oversized prose is not silently truncated or inserted into a Room row`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val journal = JournalViewModel(repository, date, startInEditor = true)
        val longNote = "آ".repeat(TradeDetails.MAX_NOTE_LENGTH + 1)
        journal.updateDraft { updateNote(TradeNote.DESCRIPTION, longNote) }
        journal.submitTrade()
        runCurrent()
        assertEquals(0, repository.createCallCount)
        assertEquals(longNote, journal.uiState.value.editor?.draft?.notes?.get(TradeNote.DESCRIPTION))

        journal.updateDraft { updateNote(TradeNote.DESCRIPTION, "همان نکته، کوتاه‌تر") }
        journal.submitTrade()
        runCurrent()
        assertEquals("همان نکته، کوتاه‌تر", repository.createdTrades.single().details.description)
    }

    @Test
    fun `picker result waits for the original draft while its journal consumer is cleared`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val session = JournalEditorSession()
        val initialOwner = journalOwner()
        val initial = ViewModelProvider(
            initialOwner, JournalViewModelFactory(repository, date, startInEditor = true, editorSession = session),
        )[JournalViewModel::class.java]
        initial.updateDraft { updateNote(TradeNote.LESSON, "پایبندی به حد ضرر") }
        var deliver: ((TradeImageSource?) -> Unit)? = null
        initial.pickPhoto { callback -> deliver = callback; true }
        initialOwner.viewModelStore.clear()

        val photo = TradeImageSource { byteArrayOf(1).inputStream() }
        checkNotNull(deliver)(photo)
        assertEquals(0, repository.createCallCount)

        val reopened = JournalViewModel(repository, date, editorSession = session)
        assertNotNull(reopened.uiState.value.editor?.draft?.photos?.single())
        reopened.submitTrade()
        runCurrent()
        assertEquals("پایبندی به حد ضرر", repository.createdTrades.single().details.lesson)
        assertEquals(listOf(photo), repository.copiedImages)
    }

    @Test
    fun `late picker result cannot attach to a replacement editor`() = runTest(dispatcher) {
        val repository = JournalTestRepository()
        val journal = JournalViewModel(repository, date, startInEditor = true)
        var deliver: ((TradeImageSource?) -> Unit)? = null
        journal.pickPhoto { callback -> deliver = callback; true }
        journal.cancelEditing()
        assertFalse(journal.uiState.value.isEditorOpen)

        journal.startCreating()
        checkNotNull(deliver)(TradeImageSource { byteArrayOf(1).inputStream() })
        runCurrent()
        assertTrue(journal.uiState.value.editor?.draft?.photos.orEmpty().isEmpty())
    }

    @Test
    fun `symbol search is case insensitive and does not constrain custom symbols`() {
        assertEquals(listOf("XAUUSD"), symbolSuggestions(" xAu "))
        assertTrue(symbolSuggestions("usd").first().startsWith("USD"))
        assertTrue(symbolSuggestions("ES1!").isEmpty())
        assertEquals("ES1!", TradeDraft(symbol = "ES1!").details(null).symbol)
    }

    private fun journalOwner() = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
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
    val copiedImages = mutableListOf<TradeImageSource>()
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

    override suspend fun createTrade(trade: CompletedTrade, imagesToCopy: List<TradeImageSource>): TradeId {
        return createTrade(trade).also { copiedImages.addAll(imagesToCopy) }
    }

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
