package com.tradelogfa.data.repository

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import kotlinx.coroutines.flow.Flow

interface TradeRepository {
    fun observeTrades(): Flow<List<SavedTrade>>

    fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>>

    suspend fun getTrade(id: TradeId): SavedTrade?

    suspend fun createTrade(trade: CompletedTrade): TradeId

    suspend fun updateTrade(trade: SavedTrade)

    suspend fun deleteTrade(id: TradeId)
}
