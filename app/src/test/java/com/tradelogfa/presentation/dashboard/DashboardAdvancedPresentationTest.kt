package com.tradelogfa.presentation.dashboard

import com.tradelogfa.R
import com.tradelogfa.domain.scoring.DashboardDailyResultDistribution
import com.tradelogfa.domain.scoring.DashboardDateRange
import com.tradelogfa.domain.scoring.DashboardDimension
import com.tradelogfa.domain.scoring.DashboardDimensionPerformance
import com.tradelogfa.domain.scoring.DashboardGroupPerformance
import com.tradelogfa.domain.scoring.DashboardInsightType
import com.tradelogfa.domain.scoring.DashboardPeriod
import com.tradelogfa.domain.scoring.DashboardPeriodSummary
import com.tradelogfa.domain.scoring.DashboardRankingAvailability
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardAdvancedPresentationTest {
    @Test
    fun `group badge distinguishes tied ranks insufficient sample missing identity and no comparison`() {
        val sample = DashboardPeriodSummary(10, 5, 0, 5, 0, 5)
        val leader = DashboardGroupPerformance("ES", sample, isEligible = true, rank = 1)
        val tied = leader.copy(identity = "XAUUSD")
        assertEquals(R.string.dashboard_group_rank, groupBadge(leader))
        assertEquals(groupBadge(leader), groupBadge(tied))
        assertEquals(leader.rank, tied.rank)
        assertEquals(R.string.dashboard_group_insufficient_sample, groupBadge(leader.copy(isEligible = false, rank = null)))
        assertEquals(R.string.dashboard_group_unranked_missing, groupBadge(leader.copy(identity = null, isEligible = false, rank = null)))
        assertEquals(R.string.dashboard_group_unranked_eligible, groupBadge(leader.copy(rank = null)))
        assertEquals(R.string.dashboard_session_missing, DashboardDimension.SESSION.missingIdentity)
    }

    @Test
    fun `ranking reasons overlap and typed insight labels use distinct resources`() {
        assertNull(rankingNotice(false, DashboardRankingAvailability.AVAILABLE))
        assertEquals(R.string.dashboard_groups_empty, rankingNotice(true, DashboardRankingAvailability.INSUFFICIENT_ELIGIBLE_GROUPS))
        assertEquals(R.string.dashboard_ranking_insufficient, rankingNotice(false, DashboardRankingAvailability.INSUFFICIENT_ELIGIBLE_GROUPS))
        assertEquals(R.string.dashboard_ranking_filtered, rankingNotice(false, DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE))
        assertEquals(R.string.dashboard_ranking_tied, rankingNotice(false, DashboardRankingAvailability.ALL_ELIGIBLE_GROUPS_TIED))
        val result = DashboardDimensionPerformance<String>(
            DashboardDimension.SETUP, emptyList(), 0, DashboardRankingAvailability.INSUFFICIENT_ELIGIBLE_GROUPS,
            emptyList(), groupsOverlap = true,
        )
        assertEquals(R.string.dashboard_setup_overlap, result.overlapNotice)
        assertNull(result.copy(groupsOverlap = false).overlapNotice)
        assertEquals(R.string.dashboard_insight_highest, DashboardInsightType.HIGHEST_AVERAGE_SCORE.title)
        assertEquals(R.string.dashboard_insight_lowest, DashboardInsightType.LOWEST_AVERAGE_SCORE.title)
    }

    @Test
    fun `negative averages retain their sign and undefined metrics and empty days stay unavailable`() {
        assertEquals("−3٫25", formattedAverageScore(-3.25))
        assertEquals("0", formattedAverageScore(0.0))
        assertNull(formattedAverageScore(null))
        assertEquals(R.string.dashboard_daily_distribution_empty, DashboardDailyResultDistribution(0, 0, 0).emptyNotice)
        assertNull(DashboardDailyResultDistribution(0, 0, 1).emptyNotice)
    }

    @Test
    fun `direct weekly date input accepts localized digits and rejects weekends future and invalid dates`() {
        val friday = LocalDate.of(2024, 3, 1)
        val sunday = friday.plusDays(2)
        assertEquals(LocalDate.of(2024, 2, 29), parseDashboardDate("۲۰۲۴", "٢", "۲۹"))
        assertNull(parseDashboardDate("۲۰۲۳", "۲", "۲۹"))
        assertEquals(DashboardPeriodDateIssue.WEEKEND, DashboardPeriod.WEEKLY.dateIssue(sunday, sunday))
        assertEquals(DashboardPeriodDateIssue.WEEKEND, DashboardPeriod.WEEKLY.dateIssue(sunday, friday.plusDays(1)))
        assertEquals(DashboardPeriodDateIssue.FUTURE, DashboardPeriod.WEEKLY.dateIssue(sunday, sunday.plusDays(1)))
        assertNull(DashboardPeriod.WEEKLY.selectDate(sunday, friday)?.historicalAnchor)
        val earlier = friday.minusWeeks(1)
        val historical = checkNotNull(DashboardPeriod.WEEKLY.selectDate(sunday, earlier))
        assertEquals(earlier, historical.historicalAnchor)
        assertEquals(DashboardDateRange(earlier.minusDays(4), earlier), historical.navigation(sunday).range)
        assertEquals(R.string.dashboard_week_weekend_date, DashboardPeriodDateIssue.WEEKEND.message)
    }

    @Test
    fun `month stepping reaches a complete leap month and never passes the current month`() {
        val today = LocalDate.of(2024, 3, 12)
        val current = DashboardPeriodSelection(DashboardPeriod.MONTHLY)
        assertFalse(current.navigation(today).hasNext)
        assertEquals(R.string.dashboard_current_period, periodModeLabel(false))
        val previous = checkNotNull(current.step(today, DashboardPeriodStep.PREVIOUS))
        val february = LocalDate.of(2024, 2, 1)
        assertEquals(DashboardDateRange(february, february.withDayOfMonth(29)), previous.navigation(today).range)
        assertEquals(R.string.dashboard_historical_period, periodModeLabel(previous.historicalAnchor != null))
        assertTrue(previous.navigation(today).hasNext)
        assertEquals(current, previous.step(today, DashboardPeriodStep.NEXT))
        assertNull(DashboardPeriod.MONTHLY.selectDate(today, today.plusMonths(1)))
    }
}
