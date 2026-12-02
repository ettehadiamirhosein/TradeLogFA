package com.tradelogfa.presentation.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.tradelogfa.domain.repository.TradeRepository
import java.time.LocalDate
import java.time.YearMonth

class CalendarViewModelFactory(
    private val tradeRepository: TradeRepository,
    private val initialMonth: YearMonth = YearMonth.now(),
    private val initialDate: LocalDate? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CalendarViewModel::class.java)) {
            "Unsupported ViewModel class: ${modelClass.name}"
        }
        return CalendarViewModel(tradeRepository, initialMonth, initialDate) as T
    }
}
