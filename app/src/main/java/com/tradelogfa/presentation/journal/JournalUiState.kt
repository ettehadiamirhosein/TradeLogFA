package com.tradelogfa.presentation.journal

import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.MarketSchedule
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.repository.OnlineTradeFailure
import java.time.LocalDate

internal data class JournalUiState(
    val date: LocalDate,
    val trades: List<SavedTrade> = emptyList(),
    val tradeCount: Int = 0,
    val dailyScore: Long = 0L,
    val editor: JournalEditor? = null,
    val levelError: String? = null,
    val symbolRequired: Boolean = false,
    val invalidTimeframe: Boolean = false,
    val showDiscardConfirmation: Boolean = false,
    val photoPickerUnavailable: Boolean = false,
    val imageWriteFailed: Boolean = false,
    val pendingDeleteTrade: SavedTrade? = null,
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val isDeleting: Boolean = false,
    val loadErrorMessage: String? = null,
    val submissionErrorMessage: String? = null,
    val deleteErrorMessage: String? = null,
    val onlineWriteFailure: OnlineTradeFailure? = null,
    val writeSuccess: JournalWriteSuccess? = null,
) {
    val isMarketClosed: Boolean get() = MarketSchedule.isClosed(date)
    val isEditorOpen: Boolean get() = editor != null
    val editingTradeId: TradeId? get() = editor?.tradeId
    val selectedResultType: FinalResultType get() = editor?.draft?.resultType ?: FinalResultType.TAKE_PROFIT
    val levelInput: String get() = editor?.draft?.levelInput ?: "1"

    val requiresLevel: Boolean
        get() = editor?.draft?.requiresLevel == true

    val isEditing: Boolean
        get() = editingTradeId != null

    val isOperationInProgress: Boolean
        get() = isSubmitting || isDeleting

    val canNavigate: Boolean
        get() = !isOperationInProgress && !isEditorOpen && pendingDeleteTrade == null

    internal fun positiveLevelOrNull(): Int? = levelInput.toPositiveTradeIntOrNull()

    internal fun steppedLevel(delta: Int): Int? {
        if (!isEditorOpen || !requiresLevel || isOperationInProgress || showDiscardConfirmation) return null
        val level = positiveLevelOrNull() ?: return null
        return (level.toLong() + delta).takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt()
    }
}

enum class JournalWriteSuccess {
    CREATED, UPDATED, DELETED,
}
