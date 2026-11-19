package com.tradelogfa

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tradelogfa.app.TradeLogApplication
import com.tradelogfa.domain.repository.TradeRepository
import com.tradelogfa.presentation.calendar.AndroidJalaliDateConverter
import com.tradelogfa.presentation.calendar.CalendarScreen
import com.tradelogfa.presentation.calendar.CalendarViewModel
import com.tradelogfa.presentation.calendar.CalendarViewModelFactory
import com.tradelogfa.presentation.calendar.JalaliDateConverter
import com.tradelogfa.presentation.journal.JournalScreen
import com.tradelogfa.presentation.journal.JournalViewModel
import com.tradelogfa.presentation.journal.JournalViewModelFactory
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val appContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        (application as TradeLogApplication).container
    }

    private val calendarViewModel: CalendarViewModel by viewModels {
        CalendarViewModelFactory(
            tradeRepository = appContainer.tradeRepository,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TradeLogFaApp(
                calendarViewModel = calendarViewModel,
                tradeRepository = appContainer.tradeRepository,
            )
        }
    }
}

@Composable
private fun TradeLogFaApp(
    calendarViewModel: CalendarViewModel,
    tradeRepository: TradeRepository,
) {
    val calendarState by calendarViewModel.uiState.collectAsStateWithLifecycle()
    val jalaliDateConverter = remember { AndroidJalaliDateConverter() }
    var journalEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val journalDate = journalEpochDay?.let(LocalDate::ofEpochDay)

    BackHandler(enabled = journalDate != null) {
        journalEpochDay = null
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme {
            if (journalDate == null) {
                CalendarScreen(
                    state = calendarState,
                    jalaliDateConverter = jalaliDateConverter,
                    onPreviousMonth = calendarViewModel::previousMonth,
                    onNextMonth = calendarViewModel::nextMonth,
                    onSelectMonth = calendarViewModel::selectMonth,
                    onSelectDay = { selectedDate ->
                        calendarViewModel.selectDay(selectedDate)
                        journalEpochDay = selectedDate.toEpochDay()
                    },
                )
            } else {
                JournalRoute(
                    date = journalDate,
                    tradeRepository = tradeRepository,
                    jalaliDateConverter = jalaliDateConverter,
                    onBack = { journalEpochDay = null },
                )
            }
        }
    }
}

@Composable
private fun JournalRoute(
    date: LocalDate,
    tradeRepository: TradeRepository,
    jalaliDateConverter: JalaliDateConverter,
    onBack: () -> Unit,
) {
    val owner = remember(date) { JournalViewModelStoreOwner() }
    val factory = remember(date, tradeRepository) {
        JournalViewModelFactory(tradeRepository, date)
    }
    val viewModel = remember(owner, factory) {
        ViewModelProvider(owner, factory)[JournalViewModel::class.java]
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val jalaliDate = remember(date, jalaliDateConverter) {
        jalaliDateConverter.convert(date)
    }

    DisposableEffect(owner) {
        onDispose(owner.viewModelStore::clear)
    }

    JournalScreen(
        state = state,
        jalaliDate = jalaliDate,
        onBack = onBack,
        onResultTypeSelected = viewModel::selectResultType,
        onLevelChanged = viewModel::updateLevelInput,
        onSubmitTrade = viewModel::submitTrade,
        onEditTrade = viewModel::startEditing,
        onCancelEdit = viewModel::cancelEditing,
        onRequestDelete = viewModel::requestDelete,
        onCancelDelete = viewModel::cancelDelete,
        onConfirmDelete = viewModel::confirmDelete,
    )
}

private class JournalViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}
