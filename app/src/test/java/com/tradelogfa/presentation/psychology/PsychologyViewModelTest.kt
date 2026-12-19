package com.tradelogfa.presentation.psychology

import com.tradelogfa.domain.model.PsychologyEmotion
import com.tradelogfa.domain.model.PsychologyEntry
import com.tradelogfa.domain.model.PsychologyMood
import com.tradelogfa.domain.repository.FakePsychologyJournalRepository
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PsychologyViewModelTest {
    private val date = LocalDate.of(2024, 2, 29)
    private val repository = FakePsychologyJournalRepository()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `saving and reopening a day shows all fields and editing keeps one entry`() = runTest {
        val model = startModel()
        val entry = PsychologyEntry(
            date, PsychologyMood.TENSE, PsychologyMood.CALM, 4,
            setOf(PsychologyEmotion.FEAR, PsychologyEmotion.RELIEF),
            triggers = "صدای اعلان", mistakes = "عجله کردم", strengths = "مکث کردم", lessons = "دلیل را بنویسم",
            nextDayIntention = "چک‌لیست پیش از ورود", notes = "خط اول\nخط دوم، 🙂",
        )
        model.edit(date)
        model.updateDraft { entry }
        model.save()
        runCurrent()

        assertEquals(PsychologyWrite.SAVE, model.uiState.value.success)
        assertFalse(model.hasOpenEditor)
        assertEquals(listOf(entry), repository.observeEntries().first())
        model.edit(date)
        runCurrent()
        assertEquals(entry, model.uiState.value.draft?.entry)
        model.updateDraft { it.copy(discipline = null, emotions = emptySet()) }
        model.save()
        runCurrent()
        assertEquals(listOf(entry.copy(discipline = null, emotions = emptySet())), repository.observeEntries().first())
    }

    @Test
    fun `selecting a day and immediately opening it keeps two dates independent`() = runTest {
        val previous = date.minusDays(1)
        val previousEntry = PsychologyEntry(previous, discipline = 3, notes = "یادداشت روز پیش")
        repository.save(previousEntry, null)
        val model = startModel()

        model.selectDay(previous)
        model.editSelectedDay()
        runCurrent()
        assertEquals(previous, model.uiState.value.selectedDay)
        assertEquals(previousEntry, model.uiState.value.draft?.original)
        model.requestClose()

        model.selectDay(date)
        model.editSelectedDay()
        runCurrent()
        assertEquals(PsychologyEntry(date), model.uiState.value.draft?.entry)
        assertNull(model.uiState.value.draft?.original)
        val entry = PsychologyEntry(date, notes = "یادداشت امروز")
        model.updateDraft { entry }
        model.save()
        runCurrent()
        assertEquals(listOf(entry, previousEntry), repository.observeEntries().first())

        model.edit(previous) // From history: selecting the editor also selects its date.
        runCurrent()
        assertEquals(previous, model.uiState.value.selectedDay)
        assertEquals(previousEntry, model.uiState.value.draft?.entry)
        model.requestClose()
        model.editSelectedDay()
        runCurrent()
        assertEquals(previousEntry, model.uiState.value.draft?.entry)
    }

    @Test
    fun `date changes cannot drop an unsaved draft or move it to another day`() = runTest {
        val model = startModel()
        val previous = date.minusDays(1)
        model.selectDay(previous)
        model.editSelectedDay()
        model.updateDraft { it.copy(notes = "متن ذخیره‌نشده") }

        model.goToToday()
        model.selectDay(date)
        model.edit(date)
        model.requestClose()
        runCurrent()
        assertEquals(previous, model.uiState.value.selectedDay)
        assertEquals(PsychologyEditorPrompt.DISCARD, model.uiState.value.editor.prompt)

        model.cancelPrompt()
        runCurrent()
        assertEquals(PsychologyEntry(previous, notes = "متن ذخیره‌نشده"), model.uiState.value.draft?.entry)
        model.requestClose()
        model.discardChanges()
        model.selectDay(date)
        model.editSelectedDay()
        runCurrent()
        assertEquals(PsychologyEntry(date), model.uiState.value.draft?.entry)
        assertTrue(repository.observeEntries().first().isEmpty())
    }

    @Test
    fun `a restored selection stays on that date as today changes and the shortcut follows today`() = runTest {
        val restoredDay = date.minusYears(1)
        var today = date
        val model = startModel(PsychologyViewModel(repository, selectedDay = MutableStateFlow(restoredDay)) { today })
        assertEquals(restoredDay, model.uiState.value.selectedDay)
        model.selectDay(today)
        today = today.plusDays(1)
        model.refreshToday()
        runCurrent()
        assertEquals(date, model.uiState.value.selectedDay)

        model.selectDay(today.plusDays(1))
        runCurrent()
        assertEquals(date, model.uiState.value.selectedDay)
        model.goToToday()
        runCurrent()
        assertEquals(today, model.uiState.value.selectedDay)
    }

    @Test
    fun `back asks before losing a draft and an untouched editor closes directly`() = runTest {
        val model = startModel()
        model.edit(date)
        model.requestClose()
        assertFalse(model.hasOpenEditor)
        model.edit(date)
        model.updateDraft { it.copy(notes = "پیش‌نویس") }
        model.requestClose()
        runCurrent()
        assertEquals(PsychologyEditorPrompt.DISCARD, model.uiState.value.editor.prompt)

        model.cancelPrompt()
        runCurrent()
        assertEquals("پیش‌نویس", model.uiState.value.draft?.entry?.notes)
        model.requestClose()
        model.discardChanges()
        runCurrent()
        assertFalse(model.hasOpenEditor)
        assertTrue(repository.observeEntries().first().isEmpty())
    }

    @Test
    fun `a draft stays on its original date across midnight and view model recreation`() = runTest {
        val editor = PsychologyEditorSession()
        var today = date
        val model = startModel(PsychologyViewModel(repository, editor) { today })
        model.edit(date)
        model.updateDraft { it.copy(lessons = "صبر") }

        today = today.plusDays(1)
        model.refreshToday()
        runCurrent()
        assertEquals(today, model.uiState.value.today)
        assertEquals(date, model.uiState.value.selectedDay)
        assertEquals(date, model.uiState.value.draft?.entry?.date)
        val recreated = startModel(PsychologyViewModel(repository, editor) { today })
        assertEquals(date, recreated.uiState.value.selectedDay)
        assertEquals("صبر", recreated.uiState.value.draft?.entry?.lessons)
        recreated.save()
        runCurrent()
        assertEquals(date, repository.observeEntries().first().single().date)
        assertEquals(date, recreated.uiState.value.selectedDay)

        recreated.edit(today.plusDays(1))
        assertFalse(recreated.hasOpenEditor)
        recreated.edit(today)
        runCurrent()
        assertEquals(today, recreated.uiState.value.draft?.entry?.date)
        assertNull(recreated.uiState.value.draft?.original)
    }

    @Test
    fun `a saved draft does not reappear when observation stops and restarts`() = runTest {
        val session = PsychologyEditorSession()
        val entry = PsychologyEntry(date, notes = "پیش‌نویس")
        session.draft.value = PsychologyDraft(entry, null)
        val model = PsychologyViewModel(repository, session) { date }
        val subscription = backgroundScope.launch { model.uiState.collect {} }
        runCurrent()
        assertEquals(entry, model.uiState.value.draft?.entry)

        model.save()
        runCurrent()
        subscription.cancel()
        runCurrent()

        assertNull(model.uiState.value.draft)
        startModel(model)
        assertNull(model.uiState.value.draft)
        assertEquals(PsychologyJournalState.Ready(listOf(entry)), model.uiState.value.journal)
    }

    @Test
    fun `invalid and repeated saves are blocked and a failed write can be retried`() = runTest {
        val model = startModel()
        model.edit(date)
        model.updateDraft { it.copy(notes = " \n") }
        model.save()
        model.updateDraft { it.copy(notes = "آ".repeat(PsychologyEntry.MAX_NOTE_LENGTH + 1)) }
        model.save()
        runCurrent()
        assertEquals(0, repository.saveCalls)

        val pending = CompletableDeferred<Unit>()
        repository.beforeSave = { pending.await() }
        model.updateDraft { it.copy(notes = "نوشتهٔ من") }
        model.save()
        model.save()
        model.requestClose()
        model.updateDraft { it.copy(notes = "نباید تغییر کند") }
        runCurrent()
        assertEquals(1, repository.saveCalls)
        assertEquals(PsychologyWrite.SAVE, model.uiState.value.editor.writing)

        pending.completeExceptionally(IOException("Test write failure"))
        runCurrent()
        assertEquals(PsychologyWriteError.SAVE, model.uiState.value.editor.error)
        assertEquals("نوشتهٔ من", model.uiState.value.draft?.entry?.notes)
        repository.beforeSave = {}
        model.save()
        runCurrent()
        assertEquals("نوشتهٔ من", repository.observeEntries().first().single().notes)
        assertFalse(model.hasOpenEditor)
    }

    @Test
    fun `deletion requires confirmation and a stale edit cannot overwrite a newer entry`() = runTest {
        val saved = PsychologyEntry(date, discipline = 2)
        repository.save(saved, null)
        val model = startModel()
        model.edit(date)
        model.requestDelete()
        model.cancelPrompt()
        model.confirmDelete()
        assertEquals(listOf(saved), repository.observeEntries().first())

        val newer = saved.copy(discipline = 5)
        repository.save(newer, saved)
        model.updateDraft { it.copy(discipline = 1) }
        model.save()
        runCurrent()
        assertEquals(PsychologyWriteError.CONFLICT, model.uiState.value.editor.error)
        assertEquals(listOf(newer), repository.observeEntries().first())

        model.requestClose()
        model.discardChanges()
        model.edit(date)
        model.requestDelete()
        model.confirmDelete()
        runCurrent()
        assertTrue(repository.observeEntries().first().isEmpty())
        assertEquals(PsychologyWrite.DELETE, model.uiState.value.success)
    }

    @Test
    fun `a read failure does not offer an empty editor and retry reloads storage`() = runTest {
        repository.loadFailure = IOException("Test read failure")
        val model = startModel()
        assertEquals(PsychologyJournalState.Failed, model.uiState.value.journal)
        model.edit(date)
        assertFalse(model.hasOpenEditor)

        repository.loadFailure = null
        model.retryLoading()
        runCurrent()
        assertEquals(PsychologyJournalState.Ready(emptyList()), model.uiState.value.journal)
        model.edit(date)
        assertTrue(model.hasOpenEditor)
    }

    private fun TestScope.startModel(
        model: PsychologyViewModel = PsychologyViewModel(repository) { date },
    ): PsychologyViewModel {
        backgroundScope.launch { model.uiState.collect {} }
        runCurrent()
        return model
    }
}
