package com.tradelogfa.app.routing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.tradelogfa.domain.repository.PsychologyJournalRepository
import com.tradelogfa.presentation.calendar.JalaliDateConverter
import com.tradelogfa.presentation.psychology.PsychologyEditor
import com.tradelogfa.presentation.psychology.PsychologyEditorSession
import com.tradelogfa.presentation.psychology.PsychologyScreen
import com.tradelogfa.presentation.psychology.PsychologyViewModel
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
internal fun PsychologyRoute(
    owner: ViewModelStoreOwner,
    repository: PsychologyJournalRepository,
    editorSession: PsychologyEditorSession,
    selectedDay: MutableStateFlow<LocalDate?>,
    jalaliDateConverter: JalaliDateConverter,
    onBack: () -> Unit,
    onSelectTab: (JournalTab) -> Unit,
) {
    val viewModel = remember(owner, repository, editorSession, selectedDay) {
        val factory = viewModelFactory {
            initializer { PsychologyViewModel(repository, editorSession, selectedDay) }
        }
        ViewModelProvider(owner, factory)[PsychologyViewModel::class.java]
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ObserveLocalDate(viewModel)

    fun navigateIfIdle(action: () -> Unit) {
        if (!viewModel.hasOpenEditor) action()
    }

    BackHandler { navigateIfIdle(onBack) }
    JournalFrame(
        selectedTab = JournalTab.PSYCHOLOGY,
        onSelectTab = { tab -> navigateIfIdle { onSelectTab(tab) } },
        navigationEnabled = state.draft == null,
    ) {
        PsychologyScreen(
            state = state,
            converter = jalaliDateConverter,
            onSelectDay = viewModel::selectDay,
            onGoToToday = viewModel::goToToday,
            onEditSelectedDay = viewModel::editSelectedDay,
            onEditHistoryEntry = viewModel::edit,
            onRetry = viewModel::retryLoading,
            onSuccessShown = viewModel::acknowledgeSuccess,
        )
        state.draft?.let { draft ->
            PsychologyEditor(
                draft = draft,
                status = state.editor,
                converter = jalaliDateConverter,
                onUpdate = viewModel::updateDraft,
                onSave = viewModel::save,
                onClose = viewModel::requestClose,
                onCancelPrompt = viewModel::cancelPrompt,
                onDiscard = viewModel::discardChanges,
                onRequestDelete = viewModel::requestDelete,
                onConfirmDelete = viewModel::confirmDelete,
            )
        }
    }
}

@Composable
private fun ObserveLocalDate(viewModel: PsychologyViewModel) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(context, lifecycle, viewModel) {
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) = viewModel.refreshToday()
        }
        val dates = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = viewModel.refreshToday()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, dates, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            context.unregisterReceiver(dates)
        }
    }
}
