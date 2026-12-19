package com.tradelogfa.domain.repository

import com.tradelogfa.domain.model.PsychologyEntry
import kotlinx.coroutines.flow.Flow

interface PsychologyJournalRepository {
    /** Entries in descending Gregorian date order, scoped to this journal. */
    fun observeEntries(): Flow<List<PsychologyEntry>>

    /** Create when [original] is null, otherwise edit that snapshot of the same day. */
    suspend fun save(entry: PsychologyEntry, original: PsychologyEntry?)

    /** Delete only if the saved entry still matches the given snapshot. */
    suspend fun delete(entry: PsychologyEntry)
}

class PsychologyEntryConflictException : IllegalStateException("The psychology entry changed on disk.")
