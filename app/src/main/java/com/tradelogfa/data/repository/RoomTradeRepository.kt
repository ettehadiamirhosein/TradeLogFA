package com.tradelogfa.data.repository

import com.tradelogfa.data.local.TradeDao
import com.tradelogfa.data.local.toDomain
import com.tradelogfa.data.local.toEntity
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomTradeRepository(
    private val tradeDao: TradeDao,
) : TradeRepository {
    override fun observeTrades(): Flow<List<SavedTrade>> =
        tradeDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>> =
        tradeDao.observeByDate(date.value.toEpochDay())
            .map { entities -> entities.map { it.toDomain() } }

    override suspend fun getTrade(id: TradeId): SavedTrade? =
        tradeDao.getById(id.value)?.toDomain()

    override suspend fun createTrade(trade: CompletedTrade): TradeId =
        TradeId(tradeDao.insert(trade.toEntity()))

    override suspend fun updateTrade(trade: SavedTrade) {
        check(tradeDao.update(trade.toEntity()) == 1) {
            "Cannot update missing trade ${trade.id.value}."
        }
    }

    override suspend fun deleteTrade(id: TradeId) {
        check(tradeDao.deleteById(id.value) == 1) {
            "Cannot delete missing trade ${id.value}."
        }
    }
}
