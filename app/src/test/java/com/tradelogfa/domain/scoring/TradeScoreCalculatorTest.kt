package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.TradeFinalResult
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TradeScoreCalculatorTest {
    @Test
    fun `TP2 scores positive two`() {
        assertEquals(2L, TradeScoreCalculator.score(TradeFinalResult.takeProfit(2)))
    }

    @Test
    fun `SL1 scores negative one`() {
        assertEquals(-1L, TradeScoreCalculator.score(TradeFinalResult.stopLoss(1)))
    }

    @Test
    fun `break even scores zero`() {
        assertEquals(0L, TradeScoreCalculator.score(TradeFinalResult.breakEven()))
    }

    @Test
    fun `manual close scores zero`() {
        assertEquals(0L, TradeScoreCalculator.score(TradeFinalResult.manualClose()))
    }

    @Test
    fun `TP with maximum Int level is represented as Long`() {
        assertEquals(
            Int.MAX_VALUE.toLong(),
            TradeScoreCalculator.score(TradeFinalResult.takeProfit(Int.MAX_VALUE)),
        )
    }

    @Test
    fun `SL with maximum Int level is represented as negative Long`() {
        assertEquals(
            -Int.MAX_VALUE.toLong(),
            TradeScoreCalculator.score(TradeFinalResult.stopLoss(Int.MAX_VALUE)),
        )
    }

    @Test
    fun `daily score sums TP2 SL1 and TP3 to positive four`() {
        val date = GregorianJournalDate.of(2026, 11, 13)
        val trades = listOf(
            CompletedTrade(date, TradeFinalResult.takeProfit(2)),
            CompletedTrade(date, TradeFinalResult.stopLoss(1)),
            CompletedTrade(date, TradeFinalResult.takeProfit(3)),
        )

        assertEquals(4L, TradeScoreCalculator.dailyScore(trades, date))
    }

    @Test
    fun `daily total can exceed maximum Int`() {
        val date = GregorianJournalDate.of(2026, 11, 13)
        val trades = listOf(
            CompletedTrade(date, TradeFinalResult.takeProfit(Int.MAX_VALUE)),
            CompletedTrade(date, TradeFinalResult.takeProfit(Int.MAX_VALUE)),
        )

        assertEquals(
            Int.MAX_VALUE.toLong() * 2L,
            TradeScoreCalculator.dailyScore(trades, date),
        )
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
            4L,
            TradeScoreCalculator.monthlyScore(trades, YearMonth.of(2026, 11)),
        )
    }

    @Test
    fun `monthly total can be lower than minimum Int`() {
        val month = YearMonth.of(2026, 11)
        val trades = listOf(
            CompletedTrade(
                GregorianJournalDate.of(2026, 11, 1),
                TradeFinalResult.stopLoss(Int.MAX_VALUE),
            ),
            CompletedTrade(
                GregorianJournalDate.of(2026, 11, 30),
                TradeFinalResult.stopLoss(Int.MAX_VALUE),
            ),
        )

        assertEquals(
            -(Int.MAX_VALUE.toLong() * 2L),
            TradeScoreCalculator.monthlyScore(trades, month),
        )
    }

    @Test
    fun `mixed TP SL and zero results use exact Long total`() {
        val date = GregorianJournalDate.of(2026, 11, 13)
        val trades = listOf(
            CompletedTrade(date, TradeFinalResult.takeProfit(5)),
            CompletedTrade(date, TradeFinalResult.stopLoss(2)),
            CompletedTrade(date, TradeFinalResult.breakEven()),
            CompletedTrade(date, TradeFinalResult.manualClose()),
        )

        assertEquals(3L, TradeScoreCalculator.dailyScore(trades, date))
    }

    @Test
    fun `zero and negative TP SL levels are rejected`() {
        val invalidResults: List<() -> TradeFinalResult> = listOf(
            { TradeFinalResult.takeProfit(0) },
            { TradeFinalResult.takeProfit(-1) },
            { TradeFinalResult.stopLoss(0) },
            { TradeFinalResult.stopLoss(-1) },
        )

        invalidResults.forEach { createResult ->
            assertThrows(IllegalArgumentException::class.java) {
                createResult()
            }
        }
    }
}
