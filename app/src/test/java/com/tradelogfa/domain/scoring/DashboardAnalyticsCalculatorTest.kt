package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeSetup
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardAnalyticsCalculatorTest {
    private val today = LocalDate.of(2026, 12, 2)

    @Test
    fun `daily performance uses saved IDs and scores each of the four outcomes`() {
        val analytics = calculate(
            DashboardPeriod.DAILY,
            today,
            saved(50, today, TradeFinalResult.breakEven()),
            saved(11, today, TradeFinalResult.stopLoss(2)),
            saved(1, today.minusDays(1), TradeFinalResult.takeProfit(40)),
            saved(71, today, TradeFinalResult.manualClose()),
            saved(5, today, TradeFinalResult.takeProfit(3)),
            saved(87, today.plusDays(1), TradeFinalResult.stopLoss(30)),
        )

        assertEquals(DashboardDateRange(today, today), analytics.range)
        assertEquals(listOf(5L, 11L, 50L, 71L), analytics.performance.map { it.tradeId?.value })
        assertEquals(listOf(3L, 1L, 1L, 1L), analytics.performance.map { it.cumulativeScore })
        assertTrue(analytics.performance.all { it.date == today && it.tradeCount == 1L })
        assertEquals(DashboardPeriodSummary(4L, 1L, 1L, 1L, 1L, 1L), analytics.summary)
        assertEquals(50.0, checkNotNull(analytics.summary.winRate), 0.0)
    }

    @Test
    fun `weekly range owns Saturday through Friday across a year boundary`() {
        val friday = LocalDate.of(2021, 1, 1)
        val saturday = LocalDate.of(2020, 12, 26)
        val period = DashboardPeriod.WEEKLY

        assertEquals(DashboardDateRange(saturday, friday), period.rangeContaining(saturday))
        assertEquals(DashboardDateRange(saturday, friday), period.rangeContaining(friday))
        assertEquals(DashboardDateRange(friday.plusDays(1), friday.plusDays(7)), period.rangeContaining(friday.plusDays(1)))
    }

    @Test
    fun `weekly series groups by day and keeps quiet days flat`() {
        val friday = LocalDate.of(2021, 1, 1)
        val saturday = friday.minusDays(6)
        val midweek = saturday.plusDays(4)
        val analytics = calculate(
            DashboardPeriod.WEEKLY,
            friday,
            saved(5, friday, TradeFinalResult.stopLoss(2)),
            saved(3, midweek, TradeFinalResult.takeProfit(4)),
            saved(2, saturday, TradeFinalResult.takeProfit(3)),
            saved(4, midweek, TradeFinalResult.stopLoss(4)),
            saved(1, saturday.minusDays(1), TradeFinalResult.takeProfit(100)),
            saved(6, friday.plusDays(1), TradeFinalResult.stopLoss(100)),
        )

        assertEquals((0L..6L).map(saturday::plusDays), analytics.performance.map { it.date })
        assertTrue(analytics.performance.all { it.tradeId == null })
        assertEquals(listOf(1L, 0L, 0L, 0L, 2L, 0L, 1L), analytics.performance.map { it.tradeCount })
        assertEquals(listOf(3L, 3L, 3L, 3L, 3L, 3L, 1L), analytics.performance.map { it.cumulativeScore })
        assertEquals(DashboardPeriodSummary(4L, 2L, 2L, 0L, 0L, 1L), analytics.summary)
    }

    @Test
    fun `monthly series uses every Gregorian day including leap day`() {
        val first = LocalDate.of(2024, 2, 1)
        val last = LocalDate.of(2024, 2, 29)
        val analytics = calculate(
            DashboardPeriod.MONTHLY,
            first.plusDays(10),
            saved(3, last, TradeFinalResult.takeProfit(1)),
            saved(4, last, TradeFinalResult.stopLoss(2)),
            saved(1, first.minusDays(1), TradeFinalResult.takeProfit(30)),
            saved(2, first, TradeFinalResult.takeProfit(2)),
            saved(5, last.plusDays(1), TradeFinalResult.stopLoss(30)),
        )

        assertEquals(DashboardDateRange(first, last), analytics.range)
        assertEquals((0L..28L).map(first::plusDays), analytics.performance.map { it.date })
        assertEquals(DashboardPerformancePoint(first, null, 1L, 2L), analytics.performance.first())
        assertEquals(DashboardPerformancePoint(first.plusDays(14), null, 0L, 2L), analytics.performance[14])
        assertEquals(DashboardPerformancePoint(last, null, 2L, 1L), analytics.performance.last())
        assertEquals(DashboardPeriodSummary(3L, 2L, 1L, 0L, 0L, 1L), analytics.summary)
    }

    @Test
    fun `three months include the current month and two previous months across January`() {
        val november = LocalDate.of(2026, 11, 1)
        val january = LocalDate.of(2027, 1, 1)
        val januaryEnd = january.plusDays(30)
        val analytics = calculate(
            DashboardPeriod.THREE_MONTH,
            january.plusDays(1),
            saved(5, januaryEnd.plusDays(1), TradeFinalResult.takeProfit(30)),
            saved(4, januaryEnd, TradeFinalResult.stopLoss(2)),
            saved(3, november.plusDays(29), TradeFinalResult.breakEven()),
            saved(2, november, TradeFinalResult.takeProfit(3)),
            saved(1, november.minusDays(1), TradeFinalResult.stopLoss(30)),
        )

        assertEquals(DashboardDateRange(november, januaryEnd), analytics.range)
        assertEquals(
            listOf(
                DashboardPerformancePoint(november, null, 2L, 3L),
                DashboardPerformancePoint(november.plusMonths(1), null, 0L, 3L),
                DashboardPerformancePoint(january, null, 1L, 1L),
            ),
            analytics.performance,
        )
        assertEquals(DashboardPeriodSummary(3L, 1L, 1L, 1L, 0L, 1L), analytics.summary)
    }

    @Test
    fun `empty periods have no wins or losses and no artificial trade counts`() {
        for (period in DashboardPeriod.entries) {
            val analytics = calculate(period, today)
            assertEquals(DashboardPeriodSummary(0L, 0L, 0L, 0L, 0L, 0L), analytics.summary)
            assertNull(analytics.summary.winRate)
            assertEquals(TradeSetup.entries, analytics.setups.map { it.setup })
            assertTrue(analytics.setups.all { it.tradeCount == 0L && it.score == 0L })
            assertTrue(analytics.performance.all { it.tradeCount == 0L && it.cumulativeScore == 0L })
            if (period == DashboardPeriod.DAILY) assertTrue(analytics.performance.isEmpty())
        }
    }

    @Test
    fun `neutral outcomes are real trades without a defined win rate`() {
        val analytics = calculate(
            DashboardPeriod.DAILY,
            today,
            saved(1, today, TradeFinalResult.breakEven()),
            saved(2, today, TradeFinalResult.manualClose()),
        )

        assertEquals(DashboardPeriodSummary(2L, 0L, 0L, 1L, 1L, 0L), analytics.summary)
        assertEquals(listOf(0L, 0L), analytics.performance.map { it.cumulativeScore })
        assertNull(analytics.summary.winRate)
    }

    @Test
    fun `win rate uses decisive trade counts not levels with valid zero and hundred percent`() {
        val loss = saved(1, today, TradeFinalResult.stopLoss(10))
        val win = saved(2, today, TradeFinalResult.takeProfit(1))
        val secondWin = saved(3, today, TradeFinalResult.takeProfit(2))
        val be = saved(4, today, TradeFinalResult.breakEven())
        val manual = saved(5, today, TradeFinalResult.manualClose())

        assertEquals(0.0, checkNotNull(calculate(DashboardPeriod.DAILY, today, loss, manual).summary.winRate), 0.0)
        assertEquals(100.0, checkNotNull(calculate(DashboardPeriod.DAILY, today, win, be).summary.winRate), 0.0)
        val mixed = calculate(DashboardPeriod.DAILY, today, loss, win, secondWin, be, manual).summary
        assertEquals(-7L, mixed.score)
        assertEquals(200.0 / 3.0, checkNotNull(mixed.winRate), 0.0001)
    }

    @Test
    fun `overlapping setups count a trade once per tag but never inflate global results`() {
        val analytics = calculate(
            DashboardPeriod.MONTHLY,
            today,
            saved(1, today, TradeFinalResult.takeProfit(3), TradeSetup.BREAKEVEN, TradeSetup.MTR),
            saved(2, today, TradeFinalResult.stopLoss(2), TradeSetup.MTR, TradeSetup.ORIGIN_BREAKOUT),
            saved(3, today, TradeFinalResult.breakEven(), TradeSetup.BREAKEVEN),
            saved(4, today, TradeFinalResult.manualClose()),
            saved(5, today.minusMonths(1), TradeFinalResult.takeProfit(40), TradeSetup.MTR),
        )

        val setups = analytics.setups.associateBy { it.setup }
        assertEquals(DashboardSetupPerformance(TradeSetup.BREAKEVEN, 2L, 3L), setups[TradeSetup.BREAKEVEN])
        assertEquals(DashboardSetupPerformance(TradeSetup.MTR, 2L, 1L), setups[TradeSetup.MTR])
        assertEquals(DashboardSetupPerformance(TradeSetup.ORIGIN_BREAKOUT, 1L, -2L), setups[TradeSetup.ORIGIN_BREAKOUT])
        assertEquals(DashboardSetupPerformance(TradeSetup.ORIGIN_REVERSAL, 0L, 0L), setups[TradeSetup.ORIGIN_REVERSAL])
        assertEquals(5L, analytics.setups.sumOf { it.tradeCount })
        assertEquals(DashboardPeriodSummary(4L, 1L, 1L, 1L, 1L, 1L), analytics.summary)
        assertEquals(1L, analytics.performance.last().cumulativeScore)
    }

    @Test
    fun `cumulative and setup totals keep Long precision past the Int limit`() {
        val result = TradeFinalResult.takeProfit(Int.MAX_VALUE)
        val analytics = calculate(
            DashboardPeriod.THREE_MONTH,
            today,
            saved(1, today.minusMonths(1), result, TradeSetup.MTR),
            saved(2, today, result, TradeSetup.MTR),
        )

        val expected = Int.MAX_VALUE.toLong() * 2L
        assertEquals(expected, analytics.summary.score)
        assertEquals(expected, analytics.performance.last().cumulativeScore)
        assertEquals(expected, analytics.setups.single { it.setup == TradeSetup.MTR }.score)
    }

    private fun calculate(period: DashboardPeriod, today: LocalDate, vararg trades: SavedTrade): DashboardAnalytics =
        DashboardAnalyticsCalculator.calculate(trades.toList(), period, today)

    private fun saved(id: Long, date: LocalDate, result: TradeFinalResult, vararg setups: TradeSetup): SavedTrade =
        SavedTrade(TradeId(id), CompletedTrade(GregorianJournalDate(date), result, TradeDetails(setups = setups.toSet())))
}
