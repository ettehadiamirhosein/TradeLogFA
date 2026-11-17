package com.tradelogfa.domain.repository

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

interface TradeRepository {
    fun observeTrades(): Flow<List<SavedTrade>>

    fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>>

    fun observeTrades(month: YearMonth): Flow<List<SavedTrade>>

    suspend fun getTrade(id: TradeId): SavedTrade?

    suspend fun createTrade(trade: CompletedTrade): TradeId

    /**
     * Replaces the persisted trade identified by [SavedTrade.id].
     *
     * Completes normally only when persistence reports exactly one affected trade.
     *
     * @throws IllegalStateException when the trade ID does not exist or persistence reports an
     * affected-row count other than one.
     */
    suspend fun updateTrade(trade: SavedTrade)

    /**
     * Permanently removes the persisted trade identified by [id].
     *
     * Completes normally only when persistence reports exactly one affected trade.
     *
     * @throws IllegalStateException when the trade ID does not exist or persistence reports an
     * affected-row count other than one.
     */
    suspend fun deleteTrade(id: TradeId)
}
