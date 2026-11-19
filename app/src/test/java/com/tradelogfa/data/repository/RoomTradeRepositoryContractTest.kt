package com.tradelogfa.data.repository

import com.tradelogfa.data.local.TradeDao
import com.tradelogfa.data.local.TradeEntity
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RoomTradeRepositoryContractTest {
    @Test
    fun `update existing trade replaces the persisted value`() = runTest {
        val existing = savedTrade(1, level = 1)
        val dao = TestTradeDao(existing)
        val repository = RoomTradeRepository(dao)
        val updated = savedTrade(1, level = 3)

        repository.updateTrade(updated)

        assertEquals(updated, repository.getTrade(existing.id))
    }

    @Test
    fun `delete existing trade removes the persisted value`() = runTest {
        val existing = savedTrade(1, level = 1)
        val repository = RoomTradeRepository(TestTradeDao(existing))

        repository.deleteTrade(existing.id)

        assertNull(repository.getTrade(existing.id))
    }

    @Test
    fun `update nonexistent trade throws IllegalStateException`() = runTest {
        val missing = savedTrade(404, level = 1)
        val repository = RoomTradeRepository(TestTradeDao())

        val error = assertIllegalState {
            repository.updateTrade(missing)
        }

        assertEquals("Cannot update missing trade 404.", error.message)
    }

    @Test
    fun `delete nonexistent trade throws IllegalStateException`() = runTest {
        val missingId = TradeId(404)
        val repository = RoomTradeRepository(TestTradeDao())

        val error = assertIllegalState {
            repository.deleteTrade(missingId)
        }

        assertEquals("Cannot delete missing trade 404.", error.message)
    }

    @Test
    fun `update and delete leave unrelated trades unchanged`() = runTest {
        val target = savedTrade(1, level = 1)
        val unrelated = savedTrade(2, level = 2)
        val repository = RoomTradeRepository(TestTradeDao(target, unrelated))

        repository.updateTrade(savedTrade(1, level = 3))
        assertEquals(unrelated, repository.getTrade(unrelated.id))

        repository.deleteTrade(target.id)
        assertEquals(unrelated, repository.getTrade(unrelated.id))
    }

    @Test
    fun `unexpected affected row counts throw IllegalStateException`() = runTest {
        val existing = savedTrade(1, level = 1)
        val dao = TestTradeDao(existing)
        val repository = RoomTradeRepository(dao)

        dao.updateAffectedRowsOverride = 2
        assertNotNull(assertIllegalState { repository.updateTrade(existing) })

        dao.deleteAffectedRowsOverride = 2
        assertNotNull(assertIllegalState { repository.deleteTrade(existing.id) })
    }

    private suspend fun assertIllegalState(block: suspend () -> Unit): IllegalStateException {
        try {
            block()
            throw AssertionError("Expected IllegalStateException")
        } catch (error: IllegalStateException) {
            return error
        }
    }

    private fun savedTrade(id: Long, level: Int): SavedTrade = SavedTrade(
        id = TradeId(id),
        trade = CompletedTrade(
            journalDate = GregorianJournalDate.of(2026, 11, 13),
            finalResult = TradeFinalResult.takeProfit(level),
        ),
    )
}

private class TestTradeDao(
    vararg initialTrades: SavedTrade,
) : TradeDao {
    private val trades = initialTrades.associate { trade ->
        trade.id.value to trade.toTestEntity()
    }.toMutableMap()
    private val state = MutableStateFlow(snapshot())

    var updateAffectedRowsOverride: Int? = null
    var deleteAffectedRowsOverride: Int? = null

    override suspend fun insert(trade: TradeEntity): Long {
        return insertEntity(trade)
    }

    override fun insertForImport(trade: TradeEntity): Long = insertEntity(trade)

    override fun snapshotForImport(): List<TradeEntity> = trades.values.sortedBy { it.id }

    private fun insertEntity(trade: TradeEntity): Long {
        val id = if (trade.id == 0L) {
            (trades.keys.maxOrNull() ?: 0L) + 1L
        } else {
            trade.id
        }
        check(!trades.containsKey(id)) { "Duplicate test trade ID $id" }
        trades[id] = trade.copy(id = id)
        publish()
        return id
    }

    override fun observeAll(): Flow<List<TradeEntity>> = state

    override fun observeByDate(epochDay: Long): Flow<List<TradeEntity>> = state.map { entities ->
        entities.filter { it.journalDateEpochDay == epochDay }
            .sortedBy { it.id }
    }

    override fun observeByEpochDayRange(
        startEpochDay: Long,
        endExclusiveEpochDay: Long,
    ): Flow<List<TradeEntity>> = state.map { entities ->
        entities.filter {
            it.journalDateEpochDay >= startEpochDay &&
                it.journalDateEpochDay < endExclusiveEpochDay
        }.sortedWith(compareBy(TradeEntity::journalDateEpochDay, TradeEntity::id))
    }

    override suspend fun getById(id: Long): TradeEntity? = trades[id]

    override suspend fun update(trade: TradeEntity): Int {
        updateAffectedRowsOverride?.let { return it }
        if (!trades.containsKey(trade.id)) return 0
        trades[trade.id] = trade
        publish()
        return 1
    }

    override suspend fun deleteById(id: Long): Int {
        deleteAffectedRowsOverride?.let { return it }
        if (trades.remove(id) == null) return 0
        publish()
        return 1
    }

    private fun publish() {
        state.value = snapshot()
    }

    private fun snapshot(): List<TradeEntity> = trades.values.sortedWith(
        compareByDescending<TradeEntity> { it.journalDateEpochDay }.thenBy { it.id },
    )
}

private fun SavedTrade.toTestEntity(): TradeEntity = TradeEntity(
    id = id.value,
    journalDateEpochDay = trade.journalDate.value.toEpochDay(),
    resultType = trade.finalResult.type,
    resultLevel = trade.finalResult.level,
)
