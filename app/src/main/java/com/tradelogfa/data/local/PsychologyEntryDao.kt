package com.tradelogfa.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PsychologyEntryDao {
    @Query("SELECT * FROM psychology_entries ORDER BY journal_date_epoch_day DESC")
    fun observeEntries(): Flow<List<PsychologyEntryEntity>>

    @Query("SELECT * FROM psychology_entries WHERE journal_date_epoch_day = :epochDay")
    suspend fun getEntry(epochDay: Long): PsychologyEntryEntity?

    @Insert
    suspend fun insert(entry: PsychologyEntryEntity)

    @Update
    suspend fun update(entry: PsychologyEntryEntity): Int

    @Delete
    suspend fun delete(entry: PsychologyEntryEntity): Int
}
