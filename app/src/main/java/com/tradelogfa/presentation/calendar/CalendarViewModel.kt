package com.tradelogfa.presentation.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.repository.TradeRepository
import com.tradelogfa.domain.scoring.TradeScoreCalculator
import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    private val tradeRepository: TradeRepository,
    initialMonth: YearMonth = YearMonth.now(),
    initialDate: LocalDate? = null,
) : ViewModel() {
    private val selection = MutableStateFlow(
        CalendarSelection(
            selectedMonth = initialMonth,
            selectedDate = initialDate?.takeIf { YearMonth.from(it) == initialMonth },
        ),
    )

    private val retryAttempt = MutableStateFlow(0)
    private val monthLoadState = combine(
        selection.map { it.selectedMonth }.distinctUntilChanged(),
        retryAttempt,
    ) { month, _ -> month }.flatMapLatest(::observeMonth)

    val uiState: StateFlow<CalendarUiState> = combine(
        selection,
        monthLoadState,
        ::toUiState,
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = CalendarUiState(initialMonth, selection.value.selectedDate),
    )

    fun previousMonth() {
        moveMonthBy(-1L)
    }

    fun nextMonth() {
        moveMonthBy(1L)
    }

    fun selectMonth(month: YearMonth) {
        selection.update { current -> current.withMonth(month) }
    }

    fun showDate(date: LocalDate) {
        selection.value = CalendarSelection(YearMonth.from(date), date)
    }

    fun retry() {
        retryAttempt.update { it + 1 }
    }

    fun selectDay(date: LocalDate?) {
        selection.update { current ->
            if (date == null || YearMonth.from(date) == current.selectedMonth) {
                current.copy(selectedDate = date)
            } else {
                current
            }
        }
    }

    private fun moveMonthBy(months: Long) {
        selection.update { current ->
            val targetMonth = try {
                current.selectedMonth.plusMonths(months)
            } catch (_: DateTimeException) {
                return@update current
            }
            current.withMonth(targetMonth)
        }
    }

    private fun observeMonth(month: YearMonth): Flow<CalendarMonthLoadState> = flow {
        emitAll(tradeRepository.observeTrades(month))
    }.map<List<SavedTrade>, CalendarMonthLoadState> { trades ->
        CalendarMonthLoadState.Loaded(
            month = month,
            content = trades.toMonthContent(month),
        )
    }.onStart {
        emit(CalendarMonthLoadState.Loading(month))
    }.catch { error ->
        emit(
            CalendarMonthLoadState.Failed(
                month = month,
                message = error.message ?: error::class.simpleName ?: "Unknown calendar error",
            ),
        )
    }

    private fun toUiState(
        selection: CalendarSelection,
        loadState: CalendarMonthLoadState,
    ): CalendarUiState {
        if (selection.selectedMonth != loadState.month) {
            return CalendarUiState(
                selectedMonth = selection.selectedMonth,
                selectedDate = selection.selectedDate,
            )
        }

        return when (loadState) {
            is CalendarMonthLoadState.Loading -> CalendarUiState(
                selectedMonth = selection.selectedMonth,
                selectedDate = selection.selectedDate,
            )

            is CalendarMonthLoadState.Loaded -> CalendarUiState(
                selectedMonth = selection.selectedMonth,
                selectedDate = selection.selectedDate,
                daySummaries = loadState.content.daySummaries,
                monthlyScore = loadState.content.monthlyScore,
                isLoading = false,
            )

            is CalendarMonthLoadState.Failed -> CalendarUiState(
                selectedMonth = selection.selectedMonth,
                selectedDate = selection.selectedDate,
                isLoading = false,
                errorMessage = loadState.message,
            )
        }
    }
}

private data class CalendarSelection(
    val selectedMonth: YearMonth,
    val selectedDate: LocalDate?,
) {
    fun withMonth(month: YearMonth): CalendarSelection = copy(
        selectedMonth = month,
        selectedDate = selectedDate?.let { date ->
            month.atDay(minOf(date.dayOfMonth, month.lengthOfMonth()))
        },
    )
}

private data class CalendarMonthContent(
    val daySummaries: Map<LocalDate, CalendarDaySummary>,
    val monthlyScore: Long,
)

private sealed interface CalendarMonthLoadState {
    val month: YearMonth

    data class Loading(
        override val month: YearMonth,
    ) : CalendarMonthLoadState

    data class Loaded(
        override val month: YearMonth,
        val content: CalendarMonthContent,
    ) : CalendarMonthLoadState

    data class Failed(
        override val month: YearMonth,
        val message: String,
    ) : CalendarMonthLoadState
}

private fun List<SavedTrade>.toMonthContent(month: YearMonth): CalendarMonthContent {
    val completedTrades = map { it.trade }
    val daySummaries = completedTrades
        .groupBy { it.journalDate }
        .map { (date, trades) ->
            var takeProfitCount = 0L
            var stopLossCount = 0L
            for (trade in trades) {
                val result = trade.finalResult
                when (result.type) {
                    FinalResultType.TAKE_PROFIT ->
                        takeProfitCount = Math.addExact(takeProfitCount, checkNotNull(result.level).toLong())
                    FinalResultType.STOP_LOSS ->
                        stopLossCount = Math.addExact(stopLossCount, checkNotNull(result.level).toLong())
                    FinalResultType.BREAK_EVEN,
                    FinalResultType.MANUAL_CLOSE,
                    -> Unit
                }
            }
            date.value to CalendarDaySummary(
                tradeCount = trades.size,
                score = TradeScoreCalculator.dailyScore(trades, date),
                takeProfitCount = takeProfitCount,
                stopLossCount = stopLossCount,
            )
        }
        .toMap()
        .toSortedMap()

    return CalendarMonthContent(
        daySummaries = daySummaries,
        monthlyScore = TradeScoreCalculator.monthlyScore(completedTrades, month),
    )
}
