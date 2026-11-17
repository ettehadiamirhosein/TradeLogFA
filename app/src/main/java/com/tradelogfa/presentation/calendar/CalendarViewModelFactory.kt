package com.tradelogfa.presentation.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.tradelogfa.domain.repository.TradeRepository

class CalendarViewModelFactory(
    private val tradeRepository: TradeRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CalendarViewModel::class.java)) {
            "Unsupported ViewModel class: ${modelClass.name}"
        }
        return CalendarViewModel(tradeRepository) as T
    }
}
