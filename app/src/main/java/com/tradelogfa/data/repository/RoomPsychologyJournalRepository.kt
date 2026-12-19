package com.tradelogfa.data.repository

import androidx.room.withTransaction
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.data.local.toDomain
import com.tradelogfa.data.local.toEntity
import com.tradelogfa.domain.model.PsychologyEntry
import com.tradelogfa.domain.repository.PsychologyEntryConflictException
import com.tradelogfa.domain.repository.PsychologyJournalRepository
import kotlinx.coroutines.flow.map

internal class RoomPsychologyJournalRepository(private val database: TradeLogDatabase) : PsychologyJournalRepository {
    private val dao = database.psychologyEntryDao()

    override fun observeEntries() = dao.observeEntries().map { entries -> entries.map { it.toDomain() } }

    override suspend fun save(entry: PsychologyEntry, original: PsychologyEntry?) {
        require(entry.hasContent && entry.isWithinNoteLimit)
        require(original == null || original.date == entry.date)
        val target = entry.toEntity()
        database.withTransaction {
            val saved = dao.getEntry(target.journalDateEpochDay)
            // A retry can find the identical entry already committed after an interrupted save.
            if (saved == target) return@withTransaction
            if (saved != original?.toEntity()) throw PsychologyEntryConflictException()

            if (saved == null) {
                dao.insert(target)
            } else {
                check(dao.update(target) == 1)
            }
        }
    }

    override suspend fun delete(entry: PsychologyEntry) {
        val original = entry.toEntity()
        database.withTransaction {
            if (dao.getEntry(original.journalDateEpochDay) != original) throw PsychologyEntryConflictException()
            check(dao.delete(original) == 1)
        }
    }
}
