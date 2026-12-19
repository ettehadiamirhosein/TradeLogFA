package com.tradelogfa.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.repository.TradeRepository
import com.tradelogfa.domain.scoring.DashboardAnalytics
import com.tradelogfa.domain.scoring.DashboardAnalyticsCalculator
import com.tradelogfa.domain.scoring.DashboardAnalyticsScope
import com.tradelogfa.domain.scoring.DashboardBreakdown
import com.tradelogfa.domain.scoring.DashboardBreakdownCalculator
import com.tradelogfa.domain.scoring.DashboardDimension
import com.tradelogfa.domain.scoring.DashboardFilterOptions
import com.tradelogfa.domain.scoring.DashboardFilters
import com.tradelogfa.domain.scoring.DashboardPeriod
import com.tradelogfa.domain.scoring.DashboardPeriodComparison
import com.tradelogfa.domain.scoring.DashboardPeriodComparisonCalculator
import com.tradelogfa.domain.scoring.DashboardStats
import com.tradelogfa.domain.scoring.DashboardStatsCalculator
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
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
    val comparison: DashboardPeriodComparison? = null,
    val breakdown: DashboardBreakdown? = null,
    val historicalAnchor: LocalDate? = null,
    val periodNavigation: DashboardPeriodNavigation? = null,
    val dimension: DashboardDimension = DashboardDimension.SETUP,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val tradeRepository: TradeRepository,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val scoringDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val retryAttempt = MutableStateFlow(0)
    private val selection = MutableStateFlow(DashboardSelection(todayProvider()))
    private val dimension = MutableStateFlow(DashboardDimension.SETUP)

    private val analyticsState = retryAttempt.flatMapLatest {
        flow<DashboardSnapshot?> {
            emit(null)
            tradeRepository.observeTrades().collect { trades ->
                val snapshot = withContext(scoringDispatcher) {
                    val journal = trades.toList()
                    DashboardSnapshot(journal, DashboardFilterOptions.from(journal))
                }
                emit(snapshot)
            }
        }.combine(selection, ::Pair).mapLatest { (snapshot, selected) ->
            val (today, choice, filters) = selected
            val (period, anchor) = choice
            val state = selected.toUiState()
            if (snapshot == null) state else withContext(scoringDispatcher) {
                val trades = snapshot.trades
                val scope = DashboardAnalyticsScope.prepare(trades, period, today, filters, anchor)
                val analytics = DashboardAnalyticsCalculator.calculate(scope)
                ensureActive()
                val breakdown = DashboardBreakdownCalculator.calculate(scope)
                ensureActive()
                state.copy(
                    stats = snapshot.statsOn(today),
                    analytics = analytics,
                    breakdown = breakdown,
                    comparison = DashboardPeriodComparisonCalculator.calculate(trades, period, filters, today, anchor),
                    filterOptions = snapshot.options,
                    isLoading = false,
                )
            }
        }.catch {
            emitAll(selection.map { selected ->
                selected.toUiState().copy(isLoading = false, loadFailed = true)
            })
        }
    }.buffer(0)

    val uiState: StateFlow<DashboardUiState> = analyticsState.combine(dimension) { state, selectedDimension ->
        state.copy(dimension = selectedDimension)
    }.filter { state ->
        val current = selection.value
        state.today == current.today && state.period == current.choice.period &&
            state.historicalAnchor == current.choice.historicalAnchor && state.filters == current.filters
    }.stateIn(viewModelScope, SharingStarted.Eagerly, selection.value.toUiState())

    fun selectPeriod(period: DashboardPeriod) {
        val today = todayProvider()
        selection.update { it.copy(today = today, choice = it.choice.switchTo(period, today)) }
    }

    fun selectPeriodDate(period: DashboardPeriod, date: LocalDate) {
        val today = todayProvider()
        val choice = period.selectDate(today, date) ?: return
        selection.update {
            if (it.choice.period == period) it.copy(today = today, choice = choice) else it
        }
    }

    fun stepPeriod(direction: DashboardPeriodStep) {
        val today = todayProvider()
        selection.update {
            val choice = it.choice.atReferenceDate(today)
            it.copy(today = today, choice = choice.step(today, direction) ?: choice)
        }
    }

    fun selectDimension(value: DashboardDimension) {
        dimension.value = value
    }

    fun updateFilters(update: DashboardFilters.() -> DashboardFilters) {
        val today = todayProvider()
        selection.update { it.copy(today = today, choice = it.choice.atReferenceDate(today), filters = it.filters.update()) }
    }

    fun resetFilters() = updateFilters { DashboardFilters() }

    fun refreshToday() {
        val today = todayProvider()
        selection.update { it.copy(today = today, choice = it.choice.atReferenceDate(today)) }
    }

    fun retry() {
        refreshToday()
        retryAttempt.update { it + 1 }
    }
}

private data class DashboardSelection(
    val today: LocalDate,
    val choice: DashboardPeriodSelection = DashboardPeriodSelection(),
    val filters: DashboardFilters = DashboardFilters(),
) {
    fun toUiState() = DashboardUiState(
        today = today,
        period = choice.period,
        filters = filters,
        historicalAnchor = choice.historicalAnchor,
        periodNavigation = choice.navigation(today),
    )
}

private class DashboardSnapshot(val trades: List<SavedTrade>, val options: DashboardFilterOptions) {
    // Recent activity is independent of the analytics selection. Accessed by the serial mapLatest calculation.
    private var datedStats: Pair<LocalDate, DashboardStats>? = null

    fun statsOn(today: LocalDate): DashboardStats {
        val cached = datedStats
        if (cached?.first == today) return cached.second
        return DashboardStatsCalculator.calculate(trades.map(SavedTrade::trade), today).also {
            datedStats = today to it
        }
    }
}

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
