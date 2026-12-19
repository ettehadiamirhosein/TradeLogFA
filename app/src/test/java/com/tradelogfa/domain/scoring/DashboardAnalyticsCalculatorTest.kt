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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
            saved(11, today, TradeFinalResult.stopLoss(1)),
            saved(1, today.minusDays(1), TradeFinalResult.takeProfit(40)),
            saved(71, today, TradeFinalResult.manualClose()),
            saved(5, today, TradeFinalResult.takeProfit(3)),
            saved(87, today.plusDays(1), TradeFinalResult.stopLoss(30)),
        )

        assertEquals(DashboardDateRange(today, today), analytics.range)
        assertEquals(listOf(5L, 11L, 50L, 71L), analytics.performance.map { it.tradeId?.value })
        assertEquals(listOf(3L, 2L, 2L, 2L), analytics.performance.map { it.cumulativeScore })
        assertEquals(listOf(3L, -1L, 0L, 0L), analytics.performance.map { it.bucketScore })
        assertTrue(analytics.performance.all { it.date == today && it.tradeCount == 1L && it.hasTrades })
        assertEquals(DashboardPeriodSummary(4L, 1L, 1L, 1L, 1L, 2L), analytics.summary)
        assertEquals(50.0, checkNotNull(analytics.summary.winRate), 0.0)
        assertEquals(0.5, checkNotNull(analytics.summary.averageScorePerTrade), 0.0)
        assertCurveTotals(analytics)
    }

    @Test
    fun `current trading week starts on Monday stops at the reference day and caps at Friday`() {
        val friday = LocalDate.of(2021, 1, 1)
        val monday = LocalDate.of(2020, 12, 28)
        val tuesday = monday.plusDays(1)
        val period = DashboardPeriod.WEEKLY

        assertEquals(DashboardDateRange(monday, monday), period.rangeContaining(monday))
        assertEquals(DashboardDateRange(monday, tuesday), period.rangeContaining(tuesday))
        for (reference in listOf(friday, friday.plusDays(1), friday.plusDays(2))) {
            assertEquals(DashboardDateRange(monday, friday), period.rangeContaining(reference))
        }
    }

    @Test
    fun `weekly series groups by day and keeps quiet days flat`() {
        val friday = LocalDate.of(2021, 1, 1)
        val monday = friday.minusDays(4)
        val midweek = monday.plusDays(2)
        val analytics = calculate(
            DashboardPeriod.WEEKLY,
            friday,
            saved(5, friday, TradeFinalResult.stopLoss(2)),
            saved(3, midweek, TradeFinalResult.takeProfit(4)),
            saved(2, monday, TradeFinalResult.takeProfit(3)),
            saved(4, midweek, TradeFinalResult.stopLoss(4)),
            saved(1, monday.minusDays(1), TradeFinalResult.takeProfit(100)),
            saved(6, friday.plusDays(1), TradeFinalResult.stopLoss(100)),
            saved(7, friday.plusDays(2), TradeFinalResult.stopLoss(100)),
        )

        assertEquals((0L..4L).map(monday::plusDays), analytics.performance.map { it.date })
        assertTrue(analytics.performance.all { it.tradeId == null })
        assertEquals(listOf(1L, 0L, 2L, 0L, 1L), analytics.performance.map { it.tradeCount })
        assertEquals(listOf(3L, 3L, 3L, 3L, 1L), analytics.performance.map { it.cumulativeScore })
        assertEquals(listOf(3L, 0L, 0L, 0L, -2L), analytics.performance.map { it.bucketScore })
        assertFalse(analytics.performance[1].hasTrades)
        assertTrue(analytics.performance[2].hasTrades)
        assertEquals(DashboardPeriodSummary(4L, 2L, 2L, 0L, 0L, 1L), analytics.summary)
        assertCurveTotals(analytics)
    }

    @Test
    fun `historical trading week is complete and uses filters without weekend trades`() {
        val monday = LocalDate.of(2020, 12, 28)
        val friday = monday.plusDays(4)
        val matching = TradeDetails(symbol = "ES")
        val trades = listOf(
            dashboardTrade(1, monday, TradeFinalResult.takeProfit(3), matching),
            dashboardTrade(2, friday, TradeFinalResult.stopLoss(1), matching),
            dashboardTrade(3, friday, TradeFinalResult.takeProfit(9), TradeDetails(symbol = "NQ")),
            dashboardTrade(4, friday.plusDays(1), TradeFinalResult.takeProfit(50), matching),
            dashboardTrade(5, friday.plusDays(2), TradeFinalResult.takeProfit(50), matching),
        )
        val filters = DashboardFilters(symbol = "es")
        val analytics = DashboardAnalyticsCalculator.calculate(
            trades, DashboardPeriod.WEEKLY, today, filters, historicalAnchor = monday.plusDays(1),
        )
        assertEquals(DashboardDateRange(monday, friday), analytics.range)
        assertEquals(DashboardPeriodSummary(2L, 1L, 1L, 0L, 0L, 2L), analytics.summary)
        assertEquals(5, analytics.performance.size)
        assertCurveTotals(analytics)

        val empty = DashboardAnalyticsCalculator.calculate(
            trades, DashboardPeriod.WEEKLY, today, filters, historicalAnchor = monday.minusWeeks(1),
        )
        assertEquals(DashboardDataAvailability.EMPTY_PERIOD, empty.dataAvailability)
        assertEquals(5, empty.performance.size)
        assertCurveTotals(empty)
    }

    @Test
    fun `historical selection rejects weekend anchors for weeks and rejects incomplete or future periods`() {
        val reference = LocalDate.of(2021, 1, 6)
        for (anchor in listOf(
            LocalDate.of(2021, 1, 2),
            LocalDate.of(2021, 1, 3),
            LocalDate.of(2021, 1, 4),
            LocalDate.of(2021, 1, 11),
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                DashboardPeriod.WEEKLY.resolveRange(reference, anchor)
            }
        }
        for (anchor in listOf(reference, reference.plusMonths(1))) {
            assertThrows(IllegalArgumentException::class.java) {
                DashboardPeriod.MONTHLY.resolveRange(reference, anchor)
            }
        }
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
        assertEquals(DashboardPerformancePoint(first, null, 1L, 2L, 2L), analytics.performance.first())
        assertEquals(DashboardPerformancePoint(first.plusDays(14), null, 0L, 2L, 0L), analytics.performance[14])
        assertEquals(DashboardPerformancePoint(last, null, 2L, 1L, -1L), analytics.performance.last())
        assertEquals(DashboardPeriodSummary(3L, 2L, 1L, 0L, 0L, 1L), analytics.summary)
        assertCurveTotals(analytics)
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
                DashboardPerformancePoint(november, null, 2L, 3L, 3L),
                DashboardPerformancePoint(november.plusMonths(1), null, 0L, 3L, 0L),
                DashboardPerformancePoint(january, null, 1L, 1L, -2L),
            ),
            analytics.performance,
        )
        assertEquals(DashboardPeriodSummary(3L, 1L, 1L, 1L, 0L, 1L), analytics.summary)
        assertCurveTotals(analytics)
    }

    @Test
    fun `empty periods have no wins or losses and no artificial trade counts`() {
        for (period in DashboardPeriod.entries) {
            val analytics = calculate(period, today)
            assertEquals(DashboardPeriodSummary(0L, 0L, 0L, 0L, 0L, 0L), analytics.summary)
            assertNull(analytics.summary.winRate)
            assertNull(analytics.summary.averageScorePerTrade)
            assertNull(analytics.dataAvailability)
            assertEquals(TradeSetup.entries, analytics.setups.map { it.setup })
            assertTrue(analytics.setups.all { it.tradeCount == 0L && it.score == 0L })
            assertTrue(analytics.performance.all { !it.hasTrades && it.bucketScore == 0L && it.cumulativeScore == 0L })
            val expectedPoints = when (period) {
                DashboardPeriod.DAILY -> 0
                DashboardPeriod.WEEKLY -> 3
                DashboardPeriod.MONTHLY -> 31
                DashboardPeriod.THREE_MONTH -> 3
            }
            assertEquals(expectedPoints, analytics.performance.size)
            assertCurveTotals(analytics)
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
        assertEquals(0.0, checkNotNull(analytics.summary.averageScorePerTrade), 0.0)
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
        assertEquals(-1.4, checkNotNull(mixed.averageScorePerTrade), 0.0)
    }

    @Test
    fun `each single outcome has the expected score win rate and average`() {
        val cases = listOf(
            Triple(TradeFinalResult.takeProfit(3), 3L, 100.0),
            Triple(TradeFinalResult.stopLoss(2), -2L, 0.0),
            Triple(TradeFinalResult.breakEven(), 0L, null),
            Triple(TradeFinalResult.manualClose(), 0L, null),
        )
        for ((result, score, winRate) in cases) {
            val analytics = calculate(DashboardPeriod.DAILY, today, saved(1, today, result))
            assertEquals(1L, analytics.summary.tradeCount)
            assertEquals(score, analytics.summary.score)
            assertEquals(winRate, analytics.summary.winRate)
            assertEquals(score.toDouble(), checkNotNull(analytics.summary.averageScorePerTrade), 0.0)
            assertCurveTotals(analytics)
        }
    }

    @Test
    fun `win rate rejects overflow of decisive outcome counts`() {
        val summary = DashboardPeriodSummary(Long.MAX_VALUE, Long.MAX_VALUE, 1L, 0L, 0L, 0L)
        assertThrows(ArithmeticException::class.java) { summary.winRate }
    }

    @Test
    fun `full snapshot distinguishes all availability states and reuses the filter for the chart and summary`() {
        val outside = dashboardTrade(1, today.minusDays(1), TradeFinalResult.takeProfit(10), TradeDetails(symbol = "ES"))
        val unspecified = saved(2, today, TradeFinalResult.takeProfit(10))
        val neutral = dashboardTrade(3, today, TradeFinalResult.breakEven(), TradeDetails(symbol = " es "))
        val filters = DashboardFilters(symbol = " ES ")
        fun analyze(vararg trades: SavedTrade) =
            DashboardAnalyticsCalculator.calculate(trades.toList(), DashboardPeriod.DAILY, today, filters)

        assertEquals(DashboardDataAvailability.EMPTY_JOURNAL, analyze().dataAvailability)
        assertEquals(DashboardDataAvailability.EMPTY_PERIOD, analyze(outside).dataAvailability)
        assertEquals(DashboardDataAvailability.NO_FILTER_MATCHES, analyze(outside, unspecified).dataAvailability)
        val matching = analyze(outside, unspecified, neutral)
        assertEquals(DashboardDataAvailability.HAS_DATA, matching.dataAvailability)
        assertEquals(DashboardPeriodSummary(1L, 0L, 0L, 1L, 0L, 0L), matching.summary)
        assertEquals(neutral.id, matching.performance.single().tradeId)
        assertCurveTotals(matching)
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
            saved(1, today, result, TradeSetup.MTR),
            saved(2, today, result, TradeSetup.MTR),
        )

        val expected = Int.MAX_VALUE.toLong() * 2L
        assertEquals(expected, analytics.summary.score)
        assertEquals(expected, analytics.performance.last().bucketScore)
        assertEquals(expected, analytics.setups.single { it.setup == TradeSetup.MTR }.score)
        assertEquals(Int.MAX_VALUE.toDouble(), checkNotNull(analytics.summary.averageScorePerTrade), 0.0)
        assertCurveTotals(analytics)
    }

    private fun assertCurveTotals(analytics: DashboardAnalytics) {
        var runningScore = analytics.performanceBaselineScore
        assertEquals(0L, runningScore)
        for (point in analytics.performance) {
            runningScore += checkNotNull(point.bucketScore)
            assertEquals(runningScore, point.cumulativeScore)
        }
        assertEquals(analytics.summary.score, runningScore)
        assertEquals(analytics.summary.tradeCount, analytics.performance.sumOf { it.tradeCount })
    }

    private fun calculate(period: DashboardPeriod, today: LocalDate, vararg trades: SavedTrade): DashboardAnalytics =
        DashboardAnalyticsCalculator.calculate(trades.toList(), period, today)

    private fun saved(id: Long, date: LocalDate, result: TradeFinalResult, vararg setups: TradeSetup): SavedTrade =
        dashboardTrade(id, date, result, TradeDetails(setups = setups.toSet()))
}

internal fun dashboardTrade(
    id: Long,
    date: LocalDate,
    result: TradeFinalResult,
    details: TradeDetails = TradeDetails(),
): SavedTrade = SavedTrade(TradeId(id), CompletedTrade(GregorianJournalDate(date), result, details))
