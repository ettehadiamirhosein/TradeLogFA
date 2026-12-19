package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeFinalResult.Companion.breakEven
import com.tradelogfa.domain.model.TradeFinalResult.Companion.manualClose
import com.tradelogfa.domain.model.TradeFinalResult.Companion.stopLoss
import com.tradelogfa.domain.model.TradeFinalResult.Companion.takeProfit
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class DashboardPeriodComparisonCalculatorTest {
    private val today = LocalDate.of(2026, 12, 1)
    private val yesterday = today.minusDays(1)

    @Test
    fun `daily comparison crosses January into the previous Gregorian year`() {
        assertRanges(DashboardPeriod.DAILY, "2025-01-01", "2025-01-01", "2025-01-01", "2024-12-31", "2024-12-31")
    }

    @Test
    fun `weekly windows align elapsed trading days and stop at Friday across a year boundary`() {
        assertRanges(DashboardPeriod.WEEKLY, "2020-12-28", "2020-12-28", "2020-12-28", "2020-12-21", "2020-12-21")
        assertRanges(DashboardPeriod.WEEKLY, "2020-12-29", "2020-12-28", "2020-12-29", "2020-12-21", "2020-12-22")
        for (reference in listOf("2021-01-01", "2021-01-02", "2021-01-03")) {
            assertRanges(DashboardPeriod.WEEKLY, reference, "2020-12-28", "2021-01-01", "2020-12-21", "2020-12-25")
        }
    }

    @Test
    fun `monthly windows align elapsed days and start at the prior calendar month`() {
        assertRanges(DashboardPeriod.MONTHLY, "2025-01-01", "2025-01-01", "2025-01-01", "2024-12-01", "2024-12-01")
        assertRanges(DashboardPeriod.MONTHLY, "2025-05-15", "2025-05-01", "2025-05-15", "2025-04-01", "2025-04-15")
        assertRanges(DashboardPeriod.MONTHLY, "2025-05-31", "2025-05-01", "2025-05-30", "2025-04-01", "2025-04-30")
    }

    @Test
    fun `February uses its actual length both as a previous and as a current window`() {
        assertRanges(DashboardPeriod.MONTHLY, "2025-03-31", "2025-03-01", "2025-03-28", "2025-02-01", "2025-02-28")
        assertRanges(DashboardPeriod.MONTHLY, "2024-03-31", "2024-03-01", "2024-03-29", "2024-02-01", "2024-02-29")
        assertRanges(DashboardPeriod.MONTHLY, "2024-02-29", "2024-02-01", "2024-02-29", "2024-01-01", "2024-01-29")
    }

    @Test
    fun `a historical week compares two complete trading weeks without weekend records`() {
        val friday = LocalDate.of(2021, 1, 1)
        val previousFriday = friday.minusWeeks(1)
        val trades = listOf(
            dashboardTrade(1, friday, takeProfit(3)),
            dashboardTrade(2, previousFriday, stopLoss(2)),
            dashboardTrade(3, previousFriday.plusDays(1), stopLoss(50)),
            dashboardTrade(4, previousFriday.plusDays(2), stopLoss(50)),
            dashboardTrade(5, friday.plusDays(1), takeProfit(50)),
            dashboardTrade(6, friday.plusDays(2), takeProfit(50)),
        )
        val comparison = DashboardPeriodComparisonCalculator.calculate(
            trades, DashboardPeriod.WEEKLY, DashboardFilters(), today, historicalAnchor = friday.minusDays(2),
        )
        assertEquals(DashboardDateRange(friday.minusDays(4), friday), comparison.currentRange)
        assertEquals(DashboardDateRange(previousFriday.minusDays(4), previousFriday), comparison.previousRange)
        assertEquals(1L, comparison.currentSummary.tradeCount)
        assertEquals(1L, comparison.previousSummary.tradeCount)
        assertEquals(5L, comparison.deltaScore)
    }

    @Test
    fun `a historical month stays complete even when comparison clips its window`() {
        for (year in listOf(2024, 2025)) {
            val march = LocalDate.of(year, 3, 1)
            val last = march.plusDays(30)
            val februaryEnd = march.minusDays(1)
            val trades = listOf(
                dashboardTrade(1, march, takeProfit(2)),
                dashboardTrade(2, last, takeProfit(5)),
                dashboardTrade(3, februaryEnd, stopLoss(1)),
            )
            val filters = DashboardFilters()
            val anchor = march.plusDays(12)
            val main = DashboardAnalyticsCalculator.calculate(
                trades, DashboardPeriod.MONTHLY, today, filters, historicalAnchor = anchor,
            )
            val comparison = DashboardPeriodComparisonCalculator.calculate(
                trades, DashboardPeriod.MONTHLY, filters, today, historicalAnchor = anchor,
            )
            assertEquals(DashboardDateRange(march, last), main.range)
            assertEquals(7L, main.summary.score)
            assertEquals(DashboardDateRange(march, march.withDayOfMonth(februaryEnd.dayOfMonth)), comparison.currentRange)
            assertEquals(DashboardDateRange(februaryEnd.withDayOfMonth(1), februaryEnd), comparison.previousRange)
            assertEquals(2L, comparison.currentSummary.score)
            assertEquals(-1L, comparison.previousSummary.score)
        }
    }

    @Test
    fun `three month comparison starts three full months before the current window`() {
        assertRanges(DashboardPeriod.THREE_MONTH, "2026-12-15", "2026-10-01", "2026-12-15", "2026-07-01", "2026-09-14")
        assertRanges(DashboardPeriod.THREE_MONTH, "2027-01-02", "2026-11-01", "2027-01-02", "2026-08-01", "2026-10-02")
        assertRanges(DashboardPeriod.THREE_MONTH, "2025-07-31", "2025-05-01", "2025-07-28", "2025-02-01", "2025-04-30")
    }

    @Test
    fun `comparison returns absolute score count percentage point and average differences`() {
        val comparison = compare(
            dashboardTrade(1, yesterday, takeProfit(1)),
            dashboardTrade(2, yesterday, takeProfit(1)),
            dashboardTrade(3, yesterday, stopLoss(1)),
            dashboardTrade(4, yesterday, stopLoss(2)),
            dashboardTrade(5, yesterday, stopLoss(4)),
            dashboardTrade(6, today, takeProfit(1)),
            dashboardTrade(7, today, stopLoss(3)),
            dashboardTrade(8, today, breakEven()),
            dashboardTrade(9, today, manualClose()),
        )

        assertEquals(DashboardPeriodSummary(5L, 2L, 3L, 0L, 0L, -5L), comparison.previousSummary)
        assertEquals(DashboardPeriodSummary(4L, 1L, 1L, 1L, 1L, -2L), comparison.currentSummary)
        assertEquals(DashboardComparisonAvailability.BOTH_HAVE_TRADES, comparison.availability)
        assertEquals(3L, comparison.deltaScore)
        assertEquals(-1L, comparison.deltaTradeCount)
        assertEquals(10.0, checkNotNull(comparison.deltaWinRatePercentagePoints), 0.0)
        assertEquals(0.5, checkNotNull(comparison.deltaAverageScorePerTrade), 0.0)
    }

    @Test
    fun `zero scores with trades are comparable and undefined win rate does not block other differences`() {
        val previousWin = dashboardTrade(1, yesterday, takeProfit(2))
        val previousLoss = dashboardTrade(2, yesterday, stopLoss(2))
        val comparison = compare(previousWin, previousLoss, dashboardTrade(3, today, breakEven()))

        assertEquals(DashboardComparisonAvailability.BOTH_HAVE_TRADES, comparison.availability)
        assertEquals(0L, comparison.currentSummary.score)
        assertEquals(0L, comparison.previousSummary.score)
        assertEquals(0L, comparison.deltaScore)
        assertEquals(-1L, comparison.deltaTradeCount)
        assertNull(comparison.deltaWinRatePercentagePoints)
        assertEquals(0.0, checkNotNull(comparison.deltaAverageScorePerTrade), 0.0)

        val currentPositive = compare(previousWin, previousLoss, dashboardTrade(3, today, takeProfit(3)))
        assertEquals(3L, currentPositive.deltaScore)
        assertEquals(3.0, checkNotNull(currentPositive.deltaAverageScorePerTrade), 0.0)
    }

    @Test
    fun `both sides empty means all differences are unavailable`() {
        val comparison = compare(dashboardTrade(1, today.plusDays(1), takeProfit(1)))
        assertEquals(DashboardComparisonAvailability.BOTH_EMPTY, comparison.availability)
        assertNull(comparison.deltaTradeCount)
        assertNoPerformanceDifferences(comparison)
    }

    @Test
    fun `current empty means negative count difference only`() {
        val comparison = compare(dashboardTrade(1, yesterday, takeProfit(2)))
        assertEquals(DashboardComparisonAvailability.CURRENT_EMPTY, comparison.availability)
        assertEquals(-1L, comparison.deltaTradeCount)
        assertNoPerformanceDifferences(comparison)
    }

    @Test
    fun `previous empty means positive count difference only`() {
        val comparison = compare(dashboardTrade(1, today, manualClose()))
        assertEquals(DashboardComparisonAvailability.PREVIOUS_EMPTY, comparison.availability)
        assertEquals(1L, comparison.deltaTradeCount)
        assertNoPerformanceDifferences(comparison)
    }

    @Test
    fun `one snapshot applies all five filters and inclusive clipped boundaries to both periods`() {
        val filters = DashboardFilters(" ES ", TradeSession.LONDON, TradeDirection.BUY, 15, TradeSetup.MTR)
        val matching = TradeDetails(
            symbol = " es ",
            session = TradeSession.LONDON,
            direction = TradeDirection.BUY,
            timeframeMinutes = 15,
            setups = setOf(TradeSetup.MTR, TradeSetup.ORIGIN_BREAKOUT),
        )
        val tuesday = LocalDate.of(2026, 12, 1)
        val dates = listOf(tuesday.minusDays(1), tuesday, tuesday.minusDays(8), tuesday.minusDays(7))
        val boundaryTrades = dates.mapIndexed { index, date ->
            dashboardTrade(index + 1L, date, takeProfit(index + 1), matching)
        }
        val nonmatchingDetails = listOf(
            matching.copy(symbol = "MES"),
            matching.copy(session = TradeSession.OTHER),
            matching.copy(direction = TradeDirection.SELL),
            matching.copy(timeframeMinutes = null),
            matching.copy(setups = emptySet()),
        )
        val excludedByFilter = nonmatchingDetails.flatMapIndexed { index, details ->
            listOf(
                dashboardTrade(10L + 2 * index, tuesday, stopLoss(99), details),
                dashboardTrade(11L + 2 * index, tuesday.minusWeeks(1), stopLoss(99), details),
            )
        }
        val excludedByDate = listOf(
            dashboardTrade(20, tuesday.plusDays(1), takeProfit(50), matching),
            dashboardTrade(21, tuesday.minusDays(6), takeProfit(70), matching),
            dashboardTrade(22, tuesday.minusDays(3), takeProfit(90), matching),
            dashboardTrade(23, tuesday.minusDays(2), takeProfit(90), matching),
        )
        val snapshot = boundaryTrades + excludedByFilter + excludedByDate

        val comparison = DashboardPeriodComparisonCalculator.calculate(snapshot, DashboardPeriod.WEEKLY, filters, tuesday)
        assertEquals(DashboardPeriodSummary(2L, 2L, 0L, 0L, 0L, 3L), comparison.currentSummary)
        assertEquals(DashboardPeriodSummary(2L, 2L, 0L, 0L, 0L, 7L), comparison.previousSummary)
        assertEquals(-4L, comparison.deltaScore)

        val main = DashboardAnalyticsCalculator.calculate(snapshot, DashboardPeriod.WEEKLY, tuesday, filters)
        assertEquals(tuesday, main.range.endInclusive)
        assertEquals(comparison.currentSummary, main.summary)
    }

    @Test
    fun `score difference rejects Long overflow rather than wrapping`() {
        val comparison = compare(dashboardTrade(1, today, takeProfit(1)), dashboardTrade(2, yesterday, stopLoss(1)))
        val extreme = comparison.copy(currentSummary = comparison.currentSummary.copy(score = Long.MAX_VALUE))
        assertThrows(ArithmeticException::class.java) { extreme.deltaScore }
    }

    private fun compare(vararg trades: SavedTrade): DashboardPeriodComparison =
        DashboardPeriodComparisonCalculator.calculate(trades.toList(), DashboardPeriod.DAILY, DashboardFilters(), today)

    private fun assertNoPerformanceDifferences(comparison: DashboardPeriodComparison) {
        assertNull(comparison.deltaScore)
        assertNull(comparison.deltaWinRatePercentagePoints)
        assertNull(comparison.deltaAverageScorePerTrade)
    }

    private fun assertRanges(
        period: DashboardPeriod,
        referenceDate: String,
        currentStart: String,
        currentEnd: String,
        previousStart: String,
        previousEnd: String,
    ) {
        val comparison = DashboardPeriodComparisonCalculator.calculate(
            emptyList(), period, DashboardFilters(), LocalDate.parse(referenceDate),
        )
        assertEquals(DashboardDateRange(LocalDate.parse(currentStart), LocalDate.parse(currentEnd)), comparison.currentRange)
        assertEquals(DashboardDateRange(LocalDate.parse(previousStart), LocalDate.parse(previousEnd)), comparison.previousRange)
        assertEquals(
            ChronoUnit.DAYS.between(comparison.currentRange.start, comparison.currentRange.endInclusive),
            ChronoUnit.DAYS.between(comparison.previousRange.start, comparison.previousRange.endInclusive),
        )
    }
}
