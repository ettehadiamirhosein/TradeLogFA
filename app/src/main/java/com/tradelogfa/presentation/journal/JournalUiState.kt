package com.tradelogfa.presentation.journal

import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import java.time.LocalDate

data class JournalUiState(
    val date: LocalDate,
    val trades: List<SavedTrade> = emptyList(),
    val tradeCount: Int = 0,
    val dailyScore: Long = 0L,
    val selectedResultType: FinalResultType = FinalResultType.TAKE_PROFIT,
    val levelInput: String = "1",
    val levelError: String? = null,
    val editingTradeId: TradeId? = null,
    val pendingDeleteTrade: SavedTrade? = null,
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val isDeleting: Boolean = false,
    val loadErrorMessage: String? = null,
    val submissionErrorMessage: String? = null,
    val deleteErrorMessage: String? = null,
) {
    val requiresLevel: Boolean
        get() = selectedResultType == FinalResultType.TAKE_PROFIT ||
            selectedResultType == FinalResultType.STOP_LOSS

    val isEditing: Boolean
        get() = editingTradeId != null

    val isOperationInProgress: Boolean
        get() = isSubmitting || isDeleting
}
