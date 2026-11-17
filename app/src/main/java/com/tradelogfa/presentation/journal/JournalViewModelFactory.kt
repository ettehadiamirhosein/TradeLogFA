package com.tradelogfa.presentation.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.tradelogfa.domain.repository.TradeRepository
import java.time.LocalDate

class JournalViewModelFactory(
    private val tradeRepository: TradeRepository,
    private val date: LocalDate,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(JournalViewModel::class.java)) {
            "Unsupported ViewModel class: ${modelClass.name}"
        }
        return JournalViewModel(tradeRepository, date) as T
    }
}
