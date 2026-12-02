package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.TradeFinalResult
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardStatsCalculatorTest {
    private val today = LocalDate.of(2027, 1, 2)

    @Test
    fun `totals use Gregorian day and month and count all four final results`() {
        val stats = DashboardStatsCalculator.calculate(
            listOf(
                completed(today.minusDays(1), TradeFinalResult.takeProfit(2)),
                completed(today, TradeFinalResult.stopLoss(3)),
                completed(today.minusDays(2), TradeFinalResult.takeProfit(5)),
                completed(today, TradeFinalResult.breakEven()),
                completed(today, TradeFinalResult.manualClose()),
            ),
            today,
        )

        assertEquals(5L, stats.totalTrades)
        assertEquals(4L, stats.totalScore)
        assertEquals(3L, stats.todayTradeCount)
        assertEquals(-3L, stats.todayScore)
        assertEquals(4L, stats.monthTradeCount)
        assertEquals(-1L, stats.monthScore)
        assertEquals(2L, stats.takeProfitCount)
        assertEquals(1L, stats.stopLossCount)
        assertEquals(1L, stats.breakEvenCount)
        assertEquals(1L, stats.manualCloseCount)
        assertEquals(today, stats.lastTradeDate)
    }

    @Test
    fun `zero with trades is distinct from empty and Int sized levels accumulate as Long`() {
        val empty = DashboardStatsCalculator.calculate(emptyList(), today)
        val takeProfit = completed(today, TradeFinalResult.takeProfit(Int.MAX_VALUE))
        val stopLoss = completed(today, TradeFinalResult.stopLoss(Int.MAX_VALUE))
        val zero = DashboardStatsCalculator.calculate(listOf(takeProfit, stopLoss), today)
        val large = DashboardStatsCalculator.calculate(listOf(takeProfit, takeProfit), today)

        assertFalse(empty.hasAnyTrades)
        assertNull(empty.lastTradeDate)
        assertTrue(empty.recentDays.isEmpty())
        assertTrue(zero.hasAnyTrades)
        assertEquals(2L, zero.todayTradeCount)
        assertEquals(0L, zero.totalScore)
        assertEquals(4_294_967_294L, large.monthScore)
    }

    @Test
    fun `recent activity keeps three latest distinct Gregorian days with all their trades`() {
        val previous = today.minusDays(1)
        val priorYear = today.minusDays(2)
        val older = today.minusDays(3)
        val stats = DashboardStatsCalculator.calculate(
            listOf(
                completed(older, TradeFinalResult.takeProfit(9)),
                completed(today, TradeFinalResult.takeProfit(3)),
                completed(priorYear, TradeFinalResult.breakEven()),
                completed(previous, TradeFinalResult.stopLoss(2)),
                completed(today, TradeFinalResult.stopLoss(3)),
                completed(older, TradeFinalResult.manualClose()),
                completed(priorYear, TradeFinalResult.manualClose()),
            ),
            today,
        )

        assertEquals(
            listOf(
                DashboardDaySummary(today, 2L, 0L),
                DashboardDaySummary(previous, 1L, -2L),
                DashboardDaySummary(priorYear, 2L, 0L),
            ),
            stats.recentDays,
        )
        assertEquals(7L, stats.totalTrades)
        assertEquals(7L, stats.totalScore)
    }

    private fun completed(date: LocalDate, result: TradeFinalResult): CompletedTrade =
        CompletedTrade(GregorianJournalDate(date), result)
}
