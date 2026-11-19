package com.tradelogfa.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TradeDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(trade: TradeEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertForImport(trade: TradeEntity): Long

    @Query(
        """
        SELECT * FROM completed_trades
        ORDER BY journal_date_epoch_day DESC, id ASC
        """,
    )
    fun observeAll(): Flow<List<TradeEntity>>

    @Query(
        """
        SELECT * FROM completed_trades
        ORDER BY id ASC
        """,
    )
    fun snapshotForImport(): List<TradeEntity>

    @Query(
        """
        SELECT * FROM completed_trades
        WHERE journal_date_epoch_day = :epochDay
        ORDER BY id ASC
        """,
    )
    fun observeByDate(epochDay: Long): Flow<List<TradeEntity>>

    @Query(
        """
        SELECT * FROM completed_trades
        WHERE journal_date_epoch_day >= :startEpochDay
            AND journal_date_epoch_day < :endExclusiveEpochDay
        ORDER BY journal_date_epoch_day ASC, id ASC
        """,
    )
    fun observeByEpochDayRange(
        startEpochDay: Long,
        endExclusiveEpochDay: Long,
    ): Flow<List<TradeEntity>>

    @Query("SELECT * FROM completed_trades WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TradeEntity?

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun update(trade: TradeEntity): Int

    @Query("DELETE FROM completed_trades WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
