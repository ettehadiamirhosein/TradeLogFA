package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeFinalResult.Companion.breakEven
import com.tradelogfa.domain.model.TradeFinalResult.Companion.manualClose
import com.tradelogfa.domain.model.TradeFinalResult.Companion.stopLoss
import com.tradelogfa.domain.model.TradeFinalResult.Companion.takeProfit
import com.tradelogfa.domain.model.TradeSetup
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardTradingInsightsTest {
    @Test
    fun `eligibility uses both inclusive thresholds and excludes missing identity even with enough trades`() {
        val today = LocalDate.of(2026, 12, 1)
        val samples = listOf(
            Triple("boundary", 10, 5),
            Triple("too-few-decisive", 10, 4),
            Triple("too-few-trades", 9, 5),
            Triple("larger-sample", 20, 10),
            Triple(null, 10, 5),
        )
        val trades = samples.flatMapIndexed { groupIndex, (symbol, completed, decisive) ->
            List(completed) { index ->
                val result = when {
                    index < decisive -> takeProfit(1)
                    index % 2 == 0 -> manualClose()
                    else -> breakEven()
                }
                dashboardTrade(groupIndex * 100L + index + 1, today, result, TradeDetails(symbol = symbol))
            }
        }
        val performance = DashboardBreakdownCalculator.calculate(trades, DashboardPeriod.DAILY, today).symbols
        val groups = performance.groups.associateBy { it.identity }
        assertEquals(2, performance.eligibleGroupCount)
        assertTrue(checkNotNull(groups["boundary"]).isEligible)
        assertTrue(checkNotNull(groups["larger-sample"]).isEligible)
        assertFalse(checkNotNull(groups["too-few-decisive"]).isEligible)
        assertFalse(checkNotNull(groups["too-few-trades"]).isEligible)
        assertFalse(checkNotNull(groups[null]).isEligible)
        assertEquals(5L, groups["boundary"]?.summary?.decisiveCount)
        assertEquals(3L, groups["boundary"]?.summary?.breakEvenCount)
        assertEquals(2L, groups["boundary"]?.summary?.manualCloseCount)
        assertEquals(DashboardRankingAvailability.ALL_ELIGIBLE_GROUPS_TIED, performance.rankingAvailability)
        assertTrue(performance.groups.all { it.rank == null })
        assertEquals(DashboardGroupRankingStatus.UNAVAILABLE, groups["boundary"]?.rankingStatus)
        assertEquals(DashboardGroupRankingStatus.INELIGIBLE, groups[null]?.rankingStatus)
        assertTrue(performance.insights.isEmpty())
    }

    @Test
    fun `fewer than two eligible groups keep raw statistics without assigning rank or insights`() {
        for (samples in listOf(
            mapOf<String?, DashboardPeriodSummary>("A" to summary(9, 3, 5), "B" to summary(10, -5, 4)),
            mapOf<String?, DashboardPeriodSummary>("A" to summary(10, 3, 5), "B" to summary(10, 50, 4)),
        )) {
            val performance = rank(samples)
            assertEquals(DashboardRankingAvailability.INSUFFICIENT_ELIGIBLE_GROUPS, performance.rankingAvailability)
            assertEquals(samples, performance.groups.associate { it.identity to it.summary })
            assertTrue(performance.groups.all { it.rank == null })
            assertTrue(performance.insights.isEmpty())
        }
    }

    @Test
    fun `highest and lowest of two negative groups retain their signed scores and comparison evidence`() {
        val today = LocalDate.of(2026, 12, 1)
        val trades = List(20) { index ->
            val group = if (index < 10) "A" else "B"
            val result = if (index % 10 < 5) stopLoss(if (group == "A") 1 else 2) else breakEven()
            dashboardTrade(index + 1L, today, result, TradeDetails(symbol = group))
        }
        val performance = DashboardBreakdownCalculator.calculate(trades, DashboardPeriod.DAILY, today).symbols
        val (highest, lowest) = performance.insights
        assertEquals(DashboardInsightType.HIGHEST_AVERAGE_SCORE, highest.type)
        assertEquals(DashboardInsightType.LOWEST_AVERAGE_SCORE, lowest.type)
        assertEquals(DashboardDimension.SYMBOL, highest.dimension)
        assertEquals(2, highest.eligibleGroupCount)
        assertEquals("A", highest.groups.single().identity)
        assertEquals("B", lowest.groups.single().identity)
        assertEquals(lowest.groups, highest.oppositeExtreme)
        assertEquals(highest.groups, lowest.oppositeExtreme)
        val evidence = highest.groups.single().summary
        assertEquals(10L, evidence.tradeCount)
        assertEquals(5L, evidence.decisiveCount)
        assertEquals(-0.5, evidence.averageScorePerTrade)
        assertEquals(-5L, evidence.score)
        assertEquals(0.0, evidence.winRate)
        assertEquals(listOf(1, 2), performance.groups.map { it.rank })
        assertTrue(performance.groups.all { it.rankingStatus == DashboardGroupRankingStatus.RANKED })
    }

    @Test
    fun `true ties ignore net score and win rate and include all tied leaders in one insight`() {
        val samples = linkedMapOf<String?, DashboardPeriodSummary>(
            "B" to DashboardPeriodSummary(15, 5, 0, 10, 0, 15),
            "negative" to summary(12, -6, 6),
            "no-sample" to summary(9, 50, 5),
            "A" to DashboardPeriodSummary(10, 3, 2, 0, 5, 10),
            "zero" to summary(10, 0, 6),
        )
        val performance = rank(samples)
        assertEquals(performance, rank(samples.entries.reversed().associate { it.toPair() }))
        assertEquals(listOf("A", "B", "zero", "negative", "no-sample"), performance.groups.map { it.identity })
        assertEquals(listOf(1, 1, 3, 4, null), performance.groups.map { it.rank })
        assertEquals(listOf("A", "B"), performance.insights.first().groups.map { it.identity })
        assertEquals("negative", performance.insights.last().groups.single().identity)
        assertEquals(2, performance.insights.size)
    }

    @Test
    fun `distinct exact ratios rank even when Double conversion or display precision ties them`() {
        val precise = rank(mapOf(
            "A" to summary(Long.MAX_VALUE, Long.MAX_VALUE - 1, Long.MAX_VALUE),
            "B" to summary(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE),
        ))
        assertEquals(precise.groups[0].summary.averageScorePerTrade, precise.groups[1].summary.averageScorePerTrade)
        assertEquals(listOf("B", "A"), precise.groups.map { it.identity })

        val rounded = rank(mapOf("A" to summary(400, 1, 60), "B" to summary(300, 1, 60)))
        assertEquals(listOf("B", "A"), rounded.groups.map { it.identity })
        assertEquals(listOf(1, 2), rounded.groups.map { it.rank })
    }

    @Test
    fun `overflow sized cross products preserve order across zero and negative averages`() {
        val performance = rank(mapOf(
            "negative" to summary(Long.MAX_VALUE, Long.MIN_VALUE, Long.MAX_VALUE),
            "zero" to summary(Long.MAX_VALUE, 0, Long.MAX_VALUE),
            "positive" to summary(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE),
        ))
        assertEquals(listOf("positive", "zero", "negative"), performance.groups.map { it.identity })
        assertEquals(listOf(1, 2, 3), performance.groups.map { it.rank })
        val invalid = DashboardPeriodSummary(Long.MAX_VALUE, Long.MAX_VALUE, 1, 0, 0, 0)
        assertThrows(ArithmeticException::class.java) { rank(mapOf("invalid" to invalid)) }
    }

    @Test
    fun `a corresponding filter suppresses rankings even when two setup groups would rank`() {
        val today = LocalDate.of(2026, 12, 1)
        val mtr = TradeSetup.MTR
        val breakout = TradeSetup.ORIGIN_BREAKOUT
        val trades = List(11) { index ->
            val tags = if (index == 10) setOf(mtr) else setOf(mtr, breakout)
            dashboardTrade(index + 1L, today, if (index == 10) stopLoss(10) else takeProfit(1), TradeDetails(setups = tags))
        }
        val unfiltered = DashboardBreakdownCalculator.calculate(trades, DashboardPeriod.DAILY, today).setups
        val filtered = DashboardBreakdownCalculator.calculate(
            trades, DashboardPeriod.DAILY, today, DashboardFilters(setup = mtr),
        ).setups
        assertEquals(DashboardRankingAvailability.AVAILABLE, unfiltered.rankingAvailability)
        assertEquals(breakout, unfiltered.insights.first().groups.single().identity)
        assertEquals(2, filtered.eligibleGroupCount)
        assertEquals(DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE, filtered.rankingAvailability)
        assertTrue(filtered.groups.all { it.rank == null })
        assertTrue(filtered.insights.isEmpty())
        assertEquals(unfiltered.groups.associate { it.identity to it.summary }, filtered.groups.associate { it.identity to it.summary })
    }

    private fun rank(samples: Map<String?, DashboardPeriodSummary>): DashboardDimensionPerformance<String> =
        rankDashboardGroups(DashboardDimension.SYMBOL, samples, false, nullsLast(naturalOrder()))

    private fun summary(count: Long, score: Long, decisive: Long): DashboardPeriodSummary =
        DashboardPeriodSummary(count, decisive / 2, decisive - decisive / 2, count - decisive, 0, score)
}
