package com.tradelogfa.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.repository.TradeRepository
import com.tradelogfa.domain.scoring.DashboardAnalytics
import com.tradelogfa.domain.scoring.DashboardAnalyticsCalculator
import com.tradelogfa.domain.scoring.DashboardFilterOptions
import com.tradelogfa.domain.scoring.DashboardFilters
import com.tradelogfa.domain.scoring.DashboardPeriod
import com.tradelogfa.domain.scoring.DashboardStats
import com.tradelogfa.domain.scoring.DashboardStatsCalculator
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

data class DashboardUiState(
    val stats: DashboardStats? = null,
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val period: DashboardPeriod = DashboardPeriod.DAILY,
    val analytics: DashboardAnalytics? = null,
    val filters: DashboardFilters = DashboardFilters(),
    val filterOptions: DashboardFilterOptions = DashboardFilterOptions(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val tradeRepository: TradeRepository,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val scoringDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val request = MutableStateFlow(DashboardRequest(todayProvider()))
    private val selection = MutableStateFlow(DashboardSelection())

    val uiState: StateFlow<DashboardUiState> = request.flatMapLatest { (today) ->
        flow<DashboardSnapshot?> {
            emit(null)
            tradeRepository.observeTrades().collect { trades ->
                val options = withContext(scoringDispatcher) { DashboardFilterOptions.from(trades) }
                emit(DashboardSnapshot(trades, options))
            }
        }.combine(selection, ::Pair).mapLatest { (snapshot, selected) ->
            val state = DashboardUiState(today = today, period = selected.period, filters = selected.filters)
            if (snapshot == null) state else withContext(scoringDispatcher) {
                val filteredTrades = selected.filters.applyTo(snapshot.trades)
                state.copy(
                    // Recent journal shortcuts span dates independently of the analytics period.
                    stats = DashboardStatsCalculator.calculate(filteredTrades.map(SavedTrade::trade), today),
                    analytics = DashboardAnalyticsCalculator.calculate(filteredTrades, selected.period, today),
                    filterOptions = snapshot.options,
                    isLoading = false,
                )
            }
        }.catch {
            emitAll(selection.map { selected ->
                DashboardUiState(
                    isLoading = false,
                    loadFailed = true,
                    today = today,
                    period = selected.period,
                    filters = selected.filters,
                )
            })
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DashboardUiState(today = request.value.today))

    fun selectPeriod(period: DashboardPeriod) {
        refreshToday()
        selection.update { it.copy(period = period) }
    }

    fun updateFilters(update: DashboardFilters.() -> DashboardFilters) {
        refreshToday()
        selection.update { it.copy(filters = it.filters.update()) }
    }

    fun resetFilters() = updateFilters { DashboardFilters() }

    fun refreshToday() {
        request.update { it.copy(today = todayProvider()) }
    }

    fun retry() {
        request.update { DashboardRequest(todayProvider(), it.attempt + 1) }
    }
}

private data class DashboardRequest(val today: LocalDate, val attempt: Int = 0)

private data class DashboardSelection(
    val period: DashboardPeriod = DashboardPeriod.DAILY,
    val filters: DashboardFilters = DashboardFilters(),
)

private data class DashboardSnapshot(val trades: List<SavedTrade>, val options: DashboardFilterOptions)

class DashboardViewModelFactory(
    private val tradeRepository: TradeRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
            "Unsupported ViewModel class: ${modelClass.name}"
        }
        return DashboardViewModel(tradeRepository) as T
    }
}
