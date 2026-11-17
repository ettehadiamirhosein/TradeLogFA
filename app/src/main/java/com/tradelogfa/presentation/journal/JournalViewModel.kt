package com.tradelogfa.presentation.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.repository.TradeRepository
import com.tradelogfa.domain.scoring.TradeScoreCalculator
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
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

class JournalViewModel(
    private val tradeRepository: TradeRepository,
    val date: LocalDate,
) : ViewModel() {
    private val journalDate = GregorianJournalDate(date)
    private val submissionInProgress = AtomicBoolean(false)
    private val deletionInProgress = AtomicBoolean(false)
    private val mutableUiState = MutableStateFlow(JournalUiState(date = date))

    val uiState: StateFlow<JournalUiState> = mutableUiState.asStateFlow()

    init {
        observeTrades()
    }

    fun selectResultType(resultType: FinalResultType) {
        if (mutableUiState.value.isOperationInProgress) return
        mutableUiState.update { current ->
            val requiresLevel = resultType == FinalResultType.TAKE_PROFIT ||
                resultType == FinalResultType.STOP_LOSS
            current.copy(
                selectedResultType = resultType,
                levelInput = if (requiresLevel) current.levelInput.ifBlank { "1" } else "",
                levelError = null,
                submissionErrorMessage = null,
            )
        }
    }

    fun updateLevelInput(value: String) {
        if (mutableUiState.value.isOperationInProgress || !mutableUiState.value.requiresLevel) return
        mutableUiState.update {
            it.copy(
                levelInput = value,
                levelError = null,
                submissionErrorMessage = null,
            )
        }
    }

    fun startEditing(trade: SavedTrade) {
        if (mutableUiState.value.isOperationInProgress || trade.trade.journalDate != journalDate) {
            return
        }
        mutableUiState.update {
            it.copy(
                selectedResultType = trade.trade.finalResult.type,
                levelInput = trade.trade.finalResult.level?.toString().orEmpty(),
                levelError = null,
                editingTradeId = trade.id,
                submissionErrorMessage = null,
            )
        }
    }

    fun cancelEditing() {
        if (mutableUiState.value.isOperationInProgress) return
        mutableUiState.update(JournalUiState::resetForm)
    }

    fun submitTrade() {
        if (!submissionInProgress.compareAndSet(false, true)) return

        val current = mutableUiState.value
        val finalResult = createFinalResult(current)
        if (finalResult == null) {
            submissionInProgress.set(false)
            mutableUiState.update {
                it.copy(levelError = POSITIVE_LEVEL_ERROR)
            }
            return
        }

        mutableUiState.update {
            it.copy(
                isSubmitting = true,
                levelError = null,
                submissionErrorMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                val completedTrade = CompletedTrade(
                    journalDate = journalDate,
                    finalResult = finalResult,
                )
                val editingTradeId = current.editingTradeId
                if (editingTradeId == null) {
                    tradeRepository.createTrade(completedTrade)
                } else {
                    tradeRepository.updateTrade(
                        SavedTrade(
                            id = editingTradeId,
                            trade = completedTrade,
                        ),
                    )
                }
                mutableUiState.update(JournalUiState::resetForm)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableUiState.update {
                    it.copy(
                        submissionErrorMessage = error.message
                            ?: error::class.simpleName
                            ?: "ثبت معامله ناموفق بود.",
                    )
                }
            } finally {
                submissionInProgress.set(false)
                mutableUiState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    fun requestDelete(trade: SavedTrade) {
        if (mutableUiState.value.isOperationInProgress || trade.trade.journalDate != journalDate) {
            return
        }
        mutableUiState.update {
            it.copy(
                pendingDeleteTrade = trade,
                deleteErrorMessage = null,
            )
        }
    }

    fun cancelDelete() {
        if (mutableUiState.value.isDeleting) return
        mutableUiState.update {
            it.copy(
                pendingDeleteTrade = null,
                deleteErrorMessage = null,
            )
        }
    }

    fun confirmDelete() {
        if (!deletionInProgress.compareAndSet(false, true)) return
        val pendingTrade = mutableUiState.value.pendingDeleteTrade
        if (pendingTrade == null) {
            deletionInProgress.set(false)
            return
        }

        mutableUiState.update {
            it.copy(
                isDeleting = true,
                deleteErrorMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                tradeRepository.deleteTrade(pendingTrade.id)
                mutableUiState.update { current ->
                    val withoutDeleteDialog = current.copy(
                        pendingDeleteTrade = null,
                        deleteErrorMessage = null,
                    )
                    if (current.editingTradeId == pendingTrade.id) {
                        withoutDeleteDialog.resetForm()
                    } else {
                        withoutDeleteDialog
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableUiState.update {
                    it.copy(
                        deleteErrorMessage = error.message
                            ?: error::class.simpleName
                            ?: "حذف معامله ناموفق بود.",
                    )
                }
            } finally {
                deletionInProgress.set(false)
                mutableUiState.update { it.copy(isDeleting = false) }
            }
        }
    }

    private fun observeTrades() {
        viewModelScope.launch {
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

    private fun createFinalResult(state: JournalUiState): TradeFinalResult? =
        when (state.selectedResultType) {
            FinalResultType.TAKE_PROFIT -> state.positiveLevelOrNull()
                ?.let(TradeFinalResult::takeProfit)

            FinalResultType.STOP_LOSS -> state.positiveLevelOrNull()
                ?.let(TradeFinalResult::stopLoss)

            FinalResultType.BREAK_EVEN -> TradeFinalResult.breakEven()
            FinalResultType.MANUAL_CLOSE -> TradeFinalResult.manualClose()
        }

    private fun JournalUiState.positiveLevelOrNull(): Int? =
        levelInput.trim().toIntOrNull()?.takeIf { it > 0 }
}

private fun JournalUiState.resetForm(): JournalUiState = copy(
    selectedResultType = FinalResultType.TAKE_PROFIT,
    levelInput = "1",
    levelError = null,
    editingTradeId = null,
    submissionErrorMessage = null,
)

private data class JournalContent(
    val trades: List<SavedTrade>,
    val dailyScore: Long,
)

private const val POSITIVE_LEVEL_ERROR = "سطح TP یا SL باید یک عدد صحیح مثبت باشد."
