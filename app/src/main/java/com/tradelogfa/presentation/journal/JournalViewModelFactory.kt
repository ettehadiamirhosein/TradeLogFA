package com.tradelogfa.presentation.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.tradelogfa.domain.repository.TradeRepository
import java.time.LocalDate

internal class JournalViewModelFactory(
    private val tradeRepository: TradeRepository,
    private val date: LocalDate,
    private val startInEditor: Boolean = false,
    private val editorSession: JournalEditorSession = JournalEditorSession(),
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(JournalViewModel::class.java)) {
            "Unsupported ViewModel class: ${modelClass.name}"
        }
        return JournalViewModel(tradeRepository, date, startInEditor, editorSession) as T
    }
}
