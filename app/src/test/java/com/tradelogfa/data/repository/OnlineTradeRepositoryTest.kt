package com.tradelogfa.data.repository

import com.tradelogfa.app.account.OnlineJournalReadStatus
import com.tradelogfa.app.account.OnlineJournalWriteOperation
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.repository.OnlineTradeProblem
import com.tradelogfa.domain.repository.OnlineTradeRequestException
import com.tradelogfa.domain.repository.TradeRepository
import java.net.SocketTimeoutException
import java.time.YearMonth
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnlineTradeRepositoryTest {
    @Test
    fun `a successful write updates one shared snapshot and reaches another visible device on its next poll`() = runTest {
        val sameDay = saved(1, DAY)
        val older = saved(2, GregorianJournalDate.of(2024, 2, 1))
        val nextMonth = saved(3, GregorianJournalDate.of(2024, 3, 1))
        val server = SupabaseFixture(listOf(nextMonth, sameDay, older))
        val firstDevice = OnlineTradeRepository(server, MutableStateFlow(true), backgroundScope)
        val secondDevice = OnlineTradeRepository(server, MutableStateFlow(true), backgroundScope)
        firstDevice.setVisible(true)
        secondDevice.setVisible(true)
        runCurrent()

        assertEquals(listOf(nextMonth, sameDay, older), firstDevice.observeTrades().first())
        assertEquals(listOf(sameDay), firstDevice.observeTrades(DAY).first())
        assertEquals(listOf(older, sameDay), firstDevice.observeTrades(YearMonth.of(2024, 2)).first())
        assertEquals(2, server.snapshotRequests)

        val trade = CompletedTrade(DAY, TradeFinalResult.stopLoss(2))
        val newTrade = SavedTrade(firstDevice.createTrade(trade), trade)
        runCurrent()
        assertEquals(listOf(sameDay, newTrade), firstDevice.observeTrades(DAY).first())
        assertEquals(listOf(older, sameDay, newTrade), firstDevice.observeTrades(YearMonth.of(2024, 2)).first())
        assertEquals(listOf(sameDay), secondDevice.observeTrades(DAY).first())
        assertEquals(3, server.snapshotRequests)

        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(firstDevice.state.value.snapshot, secondDevice.state.value.snapshot)
        assertEquals(1, server.createRequests)
    }

    @Test
    fun `offline requests are blocked and reconnect reloads the last confirmed view`() = runTest {
        val before = saved(1, DAY)
        val after = saved(2, DAY)
        val server = SupabaseFixture(listOf(before))
        val connected = MutableStateFlow(false)
        val journal = OnlineTradeRepository(server, connected, backgroundScope)
        journal.setVisible(true)
        runCurrent()

        assertEquals(OnlineJournalReadStatus.Failed(OnlineTradeProblem.OFFLINE), journal.state.value.readStatus)
        assertNull(journal.state.value.snapshot)
        assertEquals(0, server.snapshotRequests)
        assertEquals(
            OnlineTradeProblem.OFFLINE,
            (runCatching { journal.getTrade(before.id) }.exceptionOrNull() as OnlineTradeRequestException).failure.problem,
        )
        val rejected = runCatching { journal.createTrade(after.trade) }.exceptionOrNull() as OnlineTradeRequestException
        assertEquals(OnlineTradeProblem.OFFLINE, rejected.failure.problem)
        assertFalse(rejected.failure.outcomeUnknown)
        assertEquals(0, server.createRequests)
        assertEquals(0, server.detailRequests)

        connected.value = true
        runCurrent()
        assertEquals(listOf(before), journal.state.value.snapshot)

        connected.value = false
        server.rows = listOf(after)
        runCurrent()
        assertEquals(listOf(before), journal.state.value.snapshot)
        assertEquals(OnlineJournalReadStatus.Failed(OnlineTradeProblem.OFFLINE), journal.state.value.readStatus)
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(1, server.snapshotRequests)

        connected.value = true
        runCurrent()
        assertEquals(listOf(after), journal.state.value.snapshot)
        assertEquals(0, server.createRequests)
    }

    @Test
    fun `a failed read keeps the confirmed rows and retries after a delay`() = runTest {
        val before = saved(1, DAY)
        val after = saved(2, DAY)
        val server = SupabaseFixture(listOf(before))
        val journal = OnlineTradeRepository(server, MutableStateFlow(true), backgroundScope)
        journal.setVisible(true)
        runCurrent()

        server.failRead = true
        journal.refresh()
        runCurrent()
        assertEquals(OnlineJournalReadStatus.Failed(OnlineTradeProblem.CONNECTION), journal.state.value.readStatus)
        assertEquals(listOf(before), journal.state.value.snapshot)
        assertEquals(2, server.snapshotRequests)
        server.failRead = false
        server.rows = listOf(after)

        advanceTimeBy(4_999)
        runCurrent()
        assertEquals(2, server.snapshotRequests)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(OnlineJournalReadStatus.Current, journal.state.value.readStatus)
        assertEquals(listOf(after), journal.state.value.snapshot)
    }

    @Test
    fun `an unconfirmed write is reconciled without a duplicate request`() = runTest {
        val server = SupabaseFixture(emptyList())
        val finishWrite = CompletableDeferred<Unit>()
        server.afterCreate = {
            finishWrite.await()
            throw SocketTimeoutException("The server committed the trade but the response was lost")
        }
        val journal = OnlineTradeRepository(server, MutableStateFlow(true), backgroundScope)
        journal.setVisible(true)
        runCurrent()

        val trade = CompletedTrade(DAY, TradeFinalResult.breakEven())
        val attempt = async { runCatching { journal.createTrade(trade) } }
        runCurrent()
        assertEquals(OnlineJournalWriteOperation.SAVING, journal.state.value.writeOperation)
        assertEquals(emptyList<SavedTrade>(), journal.state.value.snapshot)

        finishWrite.complete(Unit)
        val failure = (attempt.await().exceptionOrNull() as OnlineTradeRequestException).failure
        assertTrue(failure.outcomeUnknown)
        assertEquals(OnlineTradeProblem.CONNECTION, failure.problem)
        runCurrent()
        assertNull(journal.state.value.writeOperation)
        assertEquals(listOf(SavedTrade(TradeId(1), trade)), journal.state.value.snapshot)
        assertEquals(1, server.createRequests)
    }

    @Test
    fun `hiding stops polling and closing discards the account snapshot`() = runTest {
        val before = saved(1, DAY)
        val after = saved(2, DAY)
        val server = SupabaseFixture(listOf(before))
        val journal = OnlineTradeRepository(server, MutableStateFlow(true), backgroundScope)
        journal.setVisible(true)
        runCurrent()
        journal.setVisible(false)
        runCurrent()

        server.rows = listOf(after)
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(1, server.snapshotRequests)
        assertEquals(listOf(before), journal.state.value.snapshot)
        journal.setVisible(true)
        runCurrent()
        assertEquals(listOf(after), journal.state.value.snapshot)

        journal.close()
        journal.refresh()
        advanceTimeBy(60_000)
        runCurrent()
        assertNull(journal.state.value.snapshot)
        assertEquals(OnlineJournalReadStatus.Closed, journal.state.value.readStatus)
        assertEquals(2, server.snapshotRequests)
        assertEquals(
            OnlineTradeProblem.ACCESS,
            (runCatching { journal.getTrade(after.id) }.exceptionOrNull() as OnlineTradeRequestException).failure.problem,
        )
    }

    // The clients have separate request loops and only share their simulated Supabase server.
    private class SupabaseFixture(var rows: List<SavedTrade>) : TradeRepository {
        var snapshotRequests = 0
        var detailRequests = 0
        var createRequests = 0
        var failRead = false
        var afterCreate: suspend () -> Unit = {}

        override fun observeTrades() = flow {
            snapshotRequests++
            if (failRead) throw SocketTimeoutException("Request timed out")
            emit(rows)
        }

        override fun observeTrades(date: GregorianJournalDate) = error("Day views should use the shared snapshot")
        override fun observeTrades(month: YearMonth) = error("Month views should use the shared snapshot")

        override suspend fun getTrade(id: TradeId): SavedTrade? {
            detailRequests++
            return rows.firstOrNull { it.id == id }
        }

        override suspend fun createTrade(trade: CompletedTrade): TradeId {
            createRequests++
            val id = TradeId((rows.maxOfOrNull { it.id.value } ?: 0L) + 1L)
            rows = listOf(SavedTrade(id, trade)) + rows
            afterCreate()
            return id
        }

        override suspend fun updateTrade(trade: SavedTrade) = error("Not used in this fixture")
        override suspend fun deleteTrade(id: TradeId) = error("Not used in this fixture")
    }

    private companion object {
        val DAY = GregorianJournalDate.of(2024, 2, 29)

        fun saved(id: Long, date: GregorianJournalDate) = SavedTrade(TradeId(id), CompletedTrade(date, TradeFinalResult.breakEven()))
    }
}
