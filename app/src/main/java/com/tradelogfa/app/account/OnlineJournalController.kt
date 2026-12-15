package com.tradelogfa.app.account

import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.repository.OnlineTradeProblem
import kotlinx.coroutines.flow.StateFlow

interface OnlineJournalController {
    val state: StateFlow<OnlineJournalState>

    fun setVisible(visible: Boolean)

    fun refresh()
}

data class OnlineJournalState(
    val snapshot: List<SavedTrade>? = null,
    val readStatus: OnlineJournalReadStatus = OnlineJournalReadStatus.Loading,
    val writeOperation: OnlineJournalWriteOperation? = null,
)

sealed interface OnlineJournalReadStatus {
    data object Loading : OnlineJournalReadStatus
    data object Current : OnlineJournalReadStatus
    data class Failed(val problem: OnlineTradeProblem) : OnlineJournalReadStatus
    data object Closed : OnlineJournalReadStatus
}

enum class OnlineJournalWriteOperation { SAVING, DELETING }
