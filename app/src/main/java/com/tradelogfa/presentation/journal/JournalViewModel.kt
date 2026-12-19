package com.tradelogfa.presentation.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.MarketSchedule
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.repository.OnlineTradeRequestException
import com.tradelogfa.domain.repository.TradeImageSource
import com.tradelogfa.domain.repository.TradeImageWriteException
import com.tradelogfa.domain.repository.TradeRepository
import com.tradelogfa.domain.scoring.TradeScoreCalculator
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class JournalViewModel(
    private val tradeRepository: TradeRepository,
    val date: LocalDate,
    startInEditor: Boolean = false,
    private val editorSession: JournalEditorSession = JournalEditorSession(),
) : ViewModel() {
    private val journalDate = GregorianJournalDate(date)
    private val writeInProgress = AtomicBoolean(false)
    private val mutableUiState = MutableStateFlow(JournalUiState(date = date))
    private var observationJob: Job? = null

    val uiState: StateFlow<JournalUiState> = mutableUiState.asStateFlow()

    init {
        if (!MarketSchedule.isClosed(date)) {
            val restored = editorSession.editor.value?.takeIf { it.date == date }
            if (restored != null) setEditor(restored)
            else if (startInEditor) startCreating()
        }
        viewModelScope.launch {
            editorSession.editor.collect { editor ->
                mutableUiState.update { state ->
                    if (state.isSubmitting) state
                    else state.copy(
                        editor = if (MarketSchedule.isClosed(date)) null else editor?.takeIf { it.date == date },
                    )
                }
            }
        }
        retryLoading()
    }

    fun startCreating() {
        if (MarketSchedule.isClosed(date) || !mutableUiState.value.canNavigate) return
        setEditor(JournalEditor(date, tradeId = null, initial = TradeDraft.newTrade()))
    }

    fun selectResultType(resultType: FinalResultType) = updateDraft {
        val changed = copy(resultType = resultType)
        changed.copy(levelInput = if (changed.requiresLevel) levelInput.ifBlank { "1" } else "")
    }

    fun updateLevelInput(value: String) = updateDraft { if (requiresLevel) copy(levelInput = value) else this }

    fun updateDraft(change: TradeDraft.() -> TradeDraft) {
        val editor = editableEditor() ?: return
        val before = editor.draft
        val after = before.change()
        if (after == before) return
        val updated = editor.copy(draft = after)
        editorSession.replace(updated)
        mutableUiState.update { state ->
            state.copy(
                editor = updated,
                levelError = state.levelError.takeIf {
                    before.levelInput == after.levelInput && before.resultType == after.resultType
                },
                symbolRequired = state.symbolRequired && before.symbol == after.symbol,
                invalidTimeframe = state.invalidTimeframe && before.timeframeInput == after.timeframeInput,
                submissionErrorMessage = null,
                imageWriteFailed = false,
                onlineWriteFailure = null,
            )
        }
    }

    fun stepLevel(delta: Int) {
        val level = mutableUiState.value.steppedLevel(delta) ?: return
        updateLevelInput(level.toString())
    }

    fun startEditing(trade: SavedTrade) {
        if (MarketSchedule.isClosed(date) || !mutableUiState.value.canNavigate ||
            trade.trade.journalDate != journalDate
        ) return
        setEditor(JournalEditor(date, trade.id, TradeDraft.from(trade.trade)))
    }

    fun cancelEditing() {
        val editor = editableEditor() ?: return
        if (editor.draft == editor.initial) setEditor(null)
        else mutableUiState.update { it.copy(showDiscardConfirmation = true) }
    }

    fun keepEditing() {
        mutableUiState.update { it.copy(showDiscardConfirmation = false) }
    }

    fun discardChanges() {
        if (mutableUiState.value.showDiscardConfirmation && !mutableUiState.value.isOperationInProgress) {
            setEditor(null)
        }
    }

    fun pickPhoto(launch: ((TradeImageSource?) -> Unit) -> Boolean) {
        val editor = editableEditor() ?: return
        if (editor.draft.photos.size >= TradeDetails.MAX_IMAGES) return
        val session = editorSession
        val token = editor.token
        val launched = launch { source -> if (source != null) session.addPickedPhoto(token, source) }
        mutableUiState.update { it.copy(photoPickerUnavailable = !launched) }
    }

    private fun editableEditor(): JournalEditor? {
        val state = mutableUiState.value
        if (state.isOperationInProgress || state.showDiscardConfirmation || state.pendingDeleteTrade != null) return null
        return editorSession.editor.value?.takeIf { it.date == date }
    }

    private fun setEditor(editor: JournalEditor?) {
        editorSession.replace(editor)
        mutableUiState.update { it.resetForm().copy(editor = editor, writeSuccess = null) }
    }

    fun submitTrade() {
        if (MarketSchedule.isClosed(date)) return
        val editor = editableEditor() ?: return
        val draft = editor.draft
        if (draft.isSymbolTooLong || draft.hasOversizedNote) return
        if (!writeInProgress.compareAndSet(false, true)) return

        val finalResult = createFinalResult(draft)
        val timeframeMinutes = draft.timeframeInput.toPositiveTradeIntOrNull()
        val newTrade = editor.tradeId == null
        val symbolRequired = newTrade && draft.symbol.isBlank()
        val invalidTimeframe = timeframeMinutes == null && (newTrade || draft.timeframeInput.isNotBlank())
        if (finalResult == null || symbolRequired || invalidTimeframe) {
            writeInProgress.set(false)
            mutableUiState.update {
                it.copy(
                    levelError = POSITIVE_LEVEL_ERROR.takeIf { finalResult == null },
                    symbolRequired = symbolRequired,
                    invalidTimeframe = invalidTimeframe,
                    submissionErrorMessage = null,
                    imageWriteFailed = false,
                    onlineWriteFailure = null,
                )
            }
            return
        }

        mutableUiState.update {
            it.copy(
                isSubmitting = true,
                levelError = null,
                symbolRequired = false,
                invalidTimeframe = false,
                submissionErrorMessage = null,
                imageWriteFailed = false,
                onlineWriteFailure = null,
                writeSuccess = null,
            )
        }
        // If the PIN interrupts this write, don't offer a retained create draft which might
        // already have committed. On a definite write failure the still-open form is restored.
        editorSession.replace(null)
        viewModelScope.launch {
            try {
                val completedTrade = CompletedTrade(
                    journalDate = journalDate,
                    finalResult = finalResult,
                    details = draft.details(timeframeMinutes),
                )
                val editingTradeId = editor.tradeId
                val pickedPhotos = draft.photos.filterIsInstance<DraftPhoto.Picked>().map { it.source }
                if (editingTradeId == null) {
                    tradeRepository.createTrade(completedTrade, pickedPhotos)
                } else {
                    tradeRepository.updateTrade(
                        SavedTrade(
                            id = editingTradeId,
                            trade = completedTrade,
                        ),
                        pickedPhotos,
                    )
                }
                val success = if (editingTradeId == null) JournalWriteSuccess.CREATED else JournalWriteSuccess.UPDATED
                mutableUiState.update { it.resetForm().copy(writeSuccess = success) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                editorSession.replace(editor)
                mutableUiState.update {
                    it.copy(
                        editor = editor,
                        imageWriteFailed = error is TradeImageWriteException,
                        onlineWriteFailure = (error as? OnlineTradeRequestException)?.failure,
                        submissionErrorMessage = error.message
                            ?: error::class.simpleName
                            ?: "ثبت معامله ناموفق بود.",
                    )
                }
            } finally {
                writeInProgress.set(false)
                mutableUiState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    fun requestDelete(trade: SavedTrade) {
        if (!mutableUiState.value.canNavigate || trade.trade.journalDate != journalDate) {
            return
        }
        mutableUiState.update {
            it.copy(
                pendingDeleteTrade = trade,
                deleteErrorMessage = null,
                onlineWriteFailure = null,
                writeSuccess = null,
            )
        }
    }

    fun cancelDelete() {
        if (mutableUiState.value.isDeleting) return
        mutableUiState.update {
            it.copy(
                pendingDeleteTrade = null,
                deleteErrorMessage = null,
                onlineWriteFailure = null,
            )
        }
    }

    fun confirmDelete() {
        val pendingTrade = mutableUiState.value.pendingDeleteTrade ?: return
        if (!writeInProgress.compareAndSet(false, true)) return

        mutableUiState.update {
            it.copy(
                isDeleting = true,
                deleteErrorMessage = null,
                onlineWriteFailure = null,
            )
        }
        viewModelScope.launch {
            try {
                tradeRepository.deleteTrade(pendingTrade.id)
                mutableUiState.update {
                    it.copy(
                        pendingDeleteTrade = null,
                        deleteErrorMessage = null,
                        writeSuccess = JournalWriteSuccess.DELETED,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableUiState.update {
                    it.copy(
                        deleteErrorMessage = error.message
                            ?: error::class.simpleName
                            ?: "حذف معامله ناموفق بود.",
                        onlineWriteFailure = (error as? OnlineTradeRequestException)?.failure,
                    )
                }
            } finally {
                writeInProgress.set(false)
                mutableUiState.update { it.copy(isDeleting = false) }
            }
        }
    }

    fun acknowledgeWriteSuccess(success: JournalWriteSuccess) {
        mutableUiState.update { if (it.writeSuccess == success) it.copy(writeSuccess = null) else it }
    }

    fun retryLoading() {
        if (mutableUiState.value.isOperationInProgress) return
        observationJob?.cancel()
        observationJob = viewModelScope.launch {
            observeJournalContent()
                .onStart {
                    mutableUiState.update {
                        it.copy(isLoading = true, loadErrorMessage = null)
                    }
                }
                .catch { error ->
                    mutableUiState.update {
                        it.copy(
                            isLoading = false,
                            loadErrorMessage = error.message
                                ?: error::class.simpleName
                                ?: "بارگذاری معاملات ناموفق بود.",
                        )
                    }
                }
                .collect { content ->
                    mutableUiState.update {
                        it.copy(
                            trades = content.trades,
                            tradeCount = content.trades.size,
                            dailyScore = content.dailyScore,
                            isLoading = false,
                            loadErrorMessage = null,
                        )
                    }
                }
        }
    }

    private fun observeJournalContent(): Flow<JournalContent> = flow {
        emitAll(tradeRepository.observeTrades(journalDate))
    }.map { savedTrades ->
        JournalContent(
            trades = savedTrades,
            dailyScore = TradeScoreCalculator.dailyScore(
                trades = savedTrades.map { it.trade },
                date = journalDate,
            ),
        )
    }

    private fun createFinalResult(draft: TradeDraft): TradeFinalResult? =
        when (draft.resultType) {
            FinalResultType.TAKE_PROFIT -> draft.levelInput.toPositiveTradeIntOrNull()
                ?.let(TradeFinalResult::takeProfit)

            FinalResultType.STOP_LOSS -> draft.levelInput.toPositiveTradeIntOrNull()
                ?.let(TradeFinalResult::stopLoss)

            FinalResultType.BREAK_EVEN -> TradeFinalResult.breakEven()
            FinalResultType.MANUAL_CLOSE -> TradeFinalResult.manualClose()
        }
}

private fun JournalUiState.resetForm(): JournalUiState = copy(
    editor = null,
    levelError = null,
    symbolRequired = false,
    invalidTimeframe = false,
    photoPickerUnavailable = false,
    imageWriteFailed = false,
    showDiscardConfirmation = false,
    submissionErrorMessage = null,
    onlineWriteFailure = null,
)

private data class JournalContent(
    val trades: List<SavedTrade>,
    val dailyScore: Long,
)

private const val POSITIVE_LEVEL_ERROR = "سطح TP یا SL باید یک عدد صحیح مثبت باشد."
