package com.tradelogfa.domain.scoring

import java.math.BigInteger

enum class DashboardInsightType { HIGHEST_AVERAGE_SCORE, LOWEST_AVERAGE_SCORE }

data class DashboardTradingInsight<K : Any>(
    val type: DashboardInsightType,
    val dimension: DashboardDimension,
    /** Includes every group tied at this extreme. */
    val groups: List<DashboardGroupPerformance<K>>,
    val oppositeExtreme: List<DashboardGroupPerformance<K>>,
    val eligibleGroupCount: Int,
)

private const val MIN_COMPLETED_TRADES = 10L
private const val MIN_DECISIVE_OUTCOMES = 5L
private const val MIN_ELIGIBLE_GROUPS = 2

internal fun <K : Any> rankDashboardGroups(
    dimension: DashboardDimension,
    summaries: Map<K?, DashboardPeriodSummary>,
    correspondingFilterActive: Boolean,
    identityOrder: Comparator<K?>,
): DashboardDimensionPerformance<K> {
    val groups = summaries.map { (identity, summary) ->
        DashboardGroupPerformance(
            identity, summary,
            isEligible = identity != null && summary.tradeCount >= MIN_COMPLETED_TRADES &&
                summary.decisiveCount >= MIN_DECISIVE_OUTCOMES,
            rank = null,
        )
    }
    val byIdentity = Comparator<DashboardGroupPerformance<K>> { left, right ->
        identityOrder.compare(left.identity, right.identity)
    }
    val (eligible, ineligible) = groups.partition { it.isEligible }
    val availability = when {
        correspondingFilterActive -> DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE
        eligible.size < MIN_ELIGIBLE_GROUPS -> DashboardRankingAvailability.INSUFFICIENT_ELIGIBLE_GROUPS
        eligible.all { compareAverageScores(it.summary, eligible.first().summary) == 0 } ->
            DashboardRankingAvailability.ALL_ELIGIBLE_GROUPS_TIED
        else -> DashboardRankingAvailability.AVAILABLE
    }
    if (availability != DashboardRankingAvailability.AVAILABLE) {
        return DashboardDimensionPerformance(
            dimension, groups.sortedWith(byIdentity), eligible.size, availability, emptyList(),
            groupsOverlap = dimension == DashboardDimension.SETUP,
        )
    }

    // Identity order affects display only; rank uses the exact primary ratio.
    val byDescendingAverage = Comparator<DashboardGroupPerformance<K>> { left, right ->
        compareAverageScores(right.summary, left.summary)
    }
    val sorted = eligible.sortedWith(byDescendingAverage.then(byIdentity))
    var rank = 1
    val ranked = sorted.mapIndexed { index, group ->
        if (index > 0 && compareAverageScores(group.summary, sorted[index - 1].summary) != 0) {
            rank = index + 1
        }
        group.copy(rank = rank)
    }
    val highest = ranked.takeWhile { it.rank == ranked.first().rank }
    val lowest = ranked.takeLastWhile { it.rank == ranked.last().rank }
    return DashboardDimensionPerformance(
        dimension = dimension,
        groups = ranked + ineligible.sortedWith(byIdentity),
        eligibleGroupCount = eligible.size,
        rankingAvailability = availability,
        insights = listOf(
            DashboardTradingInsight(DashboardInsightType.HIGHEST_AVERAGE_SCORE, dimension, highest, lowest, eligible.size),
            DashboardTradingInsight(DashboardInsightType.LOWEST_AVERAGE_SCORE, dimension, lowest, highest, eligible.size),
        ),
        groupsOverlap = dimension == DashboardDimension.SETUP,
    )
}

/** Counts are positive for eligible groups. Cross-products must not overflow a Long. */
private fun compareAverageScores(left: DashboardPeriodSummary, right: DashboardPeriodSummary): Int {
    val leftProduct = BigInteger.valueOf(left.score).multiply(BigInteger.valueOf(right.tradeCount))
    val rightProduct = BigInteger.valueOf(right.score).multiply(BigInteger.valueOf(left.tradeCount))
    return leftProduct.compareTo(rightProduct)
}
