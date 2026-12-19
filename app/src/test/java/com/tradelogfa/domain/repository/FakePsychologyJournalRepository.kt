package com.tradelogfa.domain.repository

import com.tradelogfa.domain.model.PsychologyEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

internal class FakePsychologyJournalRepository : PsychologyJournalRepository {
    private val entries = MutableStateFlow(emptyList<PsychologyEntry>())
    var loadFailure: Exception? = null
    var beforeSave: suspend () -> Unit = {}
    var saveCalls = 0
        private set

    override fun observeEntries() = flow {
        loadFailure?.let { throw it }
        emitAll(entries)
    }

    override suspend fun save(entry: PsychologyEntry, original: PsychologyEntry?) {
        saveCalls++
        beforeSave()
        val current = entries.value.find { it.date == entry.date }
        if (current == entry) return
        if (current != original) throw PsychologyEntryConflictException()
        entries.value = (entries.value.filterNot { it.date == entry.date } + entry).sortedByDescending { it.date }
    }

    override suspend fun delete(entry: PsychologyEntry) {
        if (entry !in entries.value) throw PsychologyEntryConflictException()
        entries.value = entries.value - entry
    }
}
