package com.tradelogfa.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomTradeRepositoryTest {
    private lateinit var database: TradeLogDatabase
    private lateinit var repository: RoomTradeRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            TradeLogDatabase::class.java,
        ).build()
        repository = RoomTradeRepository(database.tradeDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun createReadUpdateDelete_andMultipleTradesOnOneDate() = runTest {
        val date = GregorianJournalDate.of(2026, 11, 13)
        val firstId = repository.createTrade(
            CompletedTrade(date, TradeFinalResult.takeProfit(2)),
        )
        val secondId = repository.createTrade(
            CompletedTrade(date, TradeFinalResult.stopLoss(1)),
        )

        val savedOnDate = repository.observeTrades(date).first()
        assertEquals(listOf(firstId, secondId), savedOnDate.map { it.id })

        repository.updateTrade(
            SavedTrade(
                id = firstId,
                trade = CompletedTrade(date, TradeFinalResult.takeProfit(3)),
            ),
        )
        assertEquals(3L, repository.getTrade(firstId)?.trade?.finalResult?.score)

        repository.deleteTrade(secondId)
        assertEquals(listOf(firstId), repository.observeTrades(date).first().map { it.id })
    }

    @Test
    fun observeGregorianMonth_filtersBoundariesAndOrdersByDateThenId() = runTest {
        val beforeMonth = GregorianJournalDate.of(2026, 10, 31)
        val monthStart = GregorianJournalDate.of(2026, 11, 1)
        val monthMiddle = GregorianJournalDate.of(2026, 11, 15)
        val monthEnd = GregorianJournalDate.of(2026, 11, 30)
        val afterMonth = GregorianJournalDate.of(2026, 12, 1)

        repository.createTrade(CompletedTrade(beforeMonth, TradeFinalResult.takeProfit(1)))
        val firstAtStart = repository.createTrade(
            CompletedTrade(monthStart, TradeFinalResult.takeProfit(1)),
        )
        val secondAtStart = repository.createTrade(
            CompletedTrade(monthStart, TradeFinalResult.stopLoss(1)),
        )
        val middle = repository.createTrade(
            CompletedTrade(monthMiddle, TradeFinalResult.breakEven()),
        )
        val lastInMonth = repository.createTrade(
            CompletedTrade(monthEnd, TradeFinalResult.manualClose()),
        )
        repository.createTrade(CompletedTrade(afterMonth, TradeFinalResult.takeProfit(1)))

        val observed = repository.observeTrades(YearMonth.of(2026, 11)).first()

        assertEquals(
            listOf(firstAtStart, secondAtStart, middle, lastInMonth),
            observed.map { it.id },
        )
        assertEquals(
            listOf(monthStart, monthStart, monthMiddle, monthEnd),
            observed.map { it.trade.journalDate },
        )
    }
}
