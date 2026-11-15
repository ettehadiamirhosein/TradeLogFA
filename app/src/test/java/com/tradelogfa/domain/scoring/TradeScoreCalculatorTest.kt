package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.TradeFinalResult
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class TradeScoreCalculatorTest {
    @Test
    fun `TP2 scores positive two`() {
        assertEquals(2, TradeScoreCalculator.score(TradeFinalResult.takeProfit(2)))
    }

    @Test
    fun `SL1 scores negative one`() {
        assertEquals(-1, TradeScoreCalculator.score(TradeFinalResult.stopLoss(1)))
    }

    @Test
    fun `break even scores zero`() {
        assertEquals(0, TradeScoreCalculator.score(TradeFinalResult.breakEven()))
    }

    @Test
    fun `manual close scores zero`() {
        assertEquals(0, TradeScoreCalculator.score(TradeFinalResult.manualClose()))
    }

    @Test
    fun `daily score sums TP2 SL1 and TP3 to positive four`() {
        val date = GregorianJournalDate.of(2026, 11, 13)
        val trades = listOf(
            CompletedTrade(date, TradeFinalResult.takeProfit(2)),
            CompletedTrade(date, TradeFinalResult.stopLoss(1)),
            CompletedTrade(date, TradeFinalResult.takeProfit(3)),
        )

        assertEquals(4, TradeScoreCalculator.dailyScore(trades, date))
    }

    @Test
    fun `monthly score includes only trades in selected Gregorian month`() {
        val trades = listOf(
            CompletedTrade(
                GregorianJournalDate.of(2026, 11, 1),
                TradeFinalResult.takeProfit(2),
            ),
            CompletedTrade(
                GregorianJournalDate.of(2026, 11, 15),
                TradeFinalResult.stopLoss(1),
            ),
            CompletedTrade(
                GregorianJournalDate.of(2026, 11, 30),
                TradeFinalResult.takeProfit(3),
            ),
            CompletedTrade(
                GregorianJournalDate.of(2026, 12, 1),
                TradeFinalResult.takeProfit(5),
            ),
        )

        assertEquals(
            4,
            TradeScoreCalculator.monthlyScore(trades, YearMonth.of(2026, 11)),
        )
    }
}
