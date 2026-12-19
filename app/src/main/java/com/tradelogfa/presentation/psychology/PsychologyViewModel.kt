package com.tradelogfa.presentation.psychology

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tradelogfa.domain.model.PsychologyEntry
import com.tradelogfa.domain.repository.PsychologyEntryConflictException
import com.tradelogfa.domain.repository.PsychologyJournalRepository
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface PsychologyJournalState {
    data object Loading : PsychologyJournalState
    data object Failed : PsychologyJournalState
    data class Ready(val entries: List<PsychologyEntry>) : PsychologyJournalState
}

internal data class PsychologyDraft(val entry: PsychologyEntry, val original: PsychologyEntry?) {
    val hasChanges: Boolean get() = entry != (original ?: PsychologyEntry(entry.date))
    val canSave: Boolean get() = hasChanges && entry.hasContent && entry.isWithinNoteLimit
}

/** Personal text stays in memory and is never serialized in saved UI state. */
internal class PsychologyEditorSession {
    val draft = MutableStateFlow<PsychologyDraft?>(null)
}

internal enum class PsychologyEditorPrompt { DISCARD, DELETE }
internal enum class PsychologyWrite { SAVE, DELETE }
internal enum class PsychologyWriteError { CONFLICT, SAVE, DELETE }

internal data class PsychologyEditorStatus(
    val prompt: PsychologyEditorPrompt? = null,
    val writing: PsychologyWrite? = null,
    val error: PsychologyWriteError? = null,
)

internal data class PsychologyUiState(
    val today: LocalDate,
    val selectedDay: LocalDate,
    val journal: PsychologyJournalState,
    val draft: PsychologyDraft?,
    val editor: PsychologyEditorStatus,
    val success: PsychologyWrite?,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class PsychologyViewModel(
    private val repository: PsychologyJournalRepository,
    private val editorSession: PsychologyEditorSession = PsychologyEditorSession(),
    private val selectedDay: MutableStateFlow<LocalDate?> = MutableStateFlow(null),
    private val currentDate: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {
    private val today = MutableStateFlow(currentDate())
    private val dates = combine(today, selectedDay) { today, selection -> today to (selection ?: today) }
    private val reload = MutableStateFlow(0)
    private val status = MutableStateFlow(PsychologyEditorStatus())
    private val success = MutableStateFlow<PsychologyWrite?>(null)
    private val journal = reload.flatMapLatest {
        flow { emitAll(repository.observeEntries()) }
            .map<List<PsychologyEntry>, PsychologyJournalState> { PsychologyJournalState.Ready(it) }
            .onStart { emit(PsychologyJournalState.Loading) }
            .catch { emit(PsychologyJournalState.Failed) }
    }

    init {
        editorSession.draft.value?.let { selectedDay.value = it.entry.date }
    }

    private val journalDay get() = selectedDay.value ?: today.value

    val uiState = combine(dates, journal, editorSession.draft, status, success) { (today, day), journal, draft, status, success ->
        PsychologyUiState(today, day, journal, draft, status, success)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(replayExpirationMillis = 0),
        PsychologyUiState(today.value, journalDay, PsychologyJournalState.Loading, null, PsychologyEditorStatus(), null),
    )

    val hasOpenEditor get() = editorSession.draft.value != null

    fun refreshToday() {
        today.value = currentDate()
    }

    fun retryLoading() {
        reload.update { it + 1 }
    }

    fun selectDay(date: LocalDate) {
        if (!hasOpenEditor && date <= today.value) selectedDay.value = date
    }

    fun goToToday() {
        if (!hasOpenEditor) selectedDay.value = null
    }

    fun editSelectedDay() = edit(journalDay)

    fun edit(date: LocalDate) {
        if (hasOpenEditor) return
        val journal = uiState.value.journal as? PsychologyJournalState.Ready ?: return
        val original = journal.entries.find { it.date == date }
        if (original == null && date > today.value) return

        // Both the day panel and history open the same date-bound editor.
        selectedDay.value = date
        success.value = null
        status.value = PsychologyEditorStatus()
        editorSession.draft.value = PsychologyDraft(original ?: PsychologyEntry(date), original)
    }

    fun updateDraft(change: (PsychologyEntry) -> PsychologyEntry) {
        val draft = editableDraft() ?: return
        val entry = change(draft.entry)
        require(entry.date == draft.entry.date)
        editorSession.draft.value = draft.copy(entry = entry)
        if (status.value.error != PsychologyWriteError.CONFLICT) status.value = PsychologyEditorStatus()
    }

    fun requestClose() {
        val draft = editableDraft() ?: return
        if (draft.hasChanges) {
            status.update { it.copy(prompt = PsychologyEditorPrompt.DISCARD) }
        } else {
            closeEditor()
        }
    }

    fun cancelPrompt() {
        status.update { it.copy(prompt = null) }
    }

    fun discardChanges() {
        if (status.value.prompt == PsychologyEditorPrompt.DISCARD) closeEditor()
    }

    fun save() {
        val draft = editableDraft() ?: return
        if (!draft.canSave || status.value.error == PsychologyWriteError.CONFLICT) return
        write(PsychologyWrite.SAVE) { repository.save(draft.entry, draft.original) }
    }

    fun requestDelete() {
        if (editableDraft()?.original != null && status.value.error != PsychologyWriteError.CONFLICT) {
            status.update { it.copy(prompt = PsychologyEditorPrompt.DELETE) }
        }
    }

    fun confirmDelete() {
        if (status.value.prompt != PsychologyEditorPrompt.DELETE) return
        val original = editorSession.draft.value?.original ?: return
        write(PsychologyWrite.DELETE) { repository.delete(original) }
    }

    fun acknowledgeSuccess(operation: PsychologyWrite) {
        success.compareAndSet(operation, null)
    }

    private fun editableDraft(): PsychologyDraft? = editorSession.draft.value.takeIf {
        status.value.writing == null && status.value.prompt == null
    }

    private fun closeEditor() {
        editorSession.draft.value = null
        status.value = PsychologyEditorStatus()
    }

    private fun write(operation: PsychologyWrite, action: suspend () -> Unit) {
        status.value = PsychologyEditorStatus(writing = operation)
        viewModelScope.launch {
            try {
                action()
                closeEditor()
                success.value = operation
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: PsychologyEntryConflictException) {
                status.value = PsychologyEditorStatus(error = PsychologyWriteError.CONFLICT)
            } catch (_: Exception) {
                val error = when (operation) {
                    PsychologyWrite.SAVE -> PsychologyWriteError.SAVE
                    PsychologyWrite.DELETE -> PsychologyWriteError.DELETE
                }
                status.value = PsychologyEditorStatus(error = error)
            } finally {
                status.update { it.copy(writing = null) }
            }
        }
    }
}
