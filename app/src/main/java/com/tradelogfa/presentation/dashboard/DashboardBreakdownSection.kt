package com.tradelogfa.presentation.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.scoring.DashboardBreakdown
import com.tradelogfa.domain.scoring.DashboardDailyResultDistribution
import com.tradelogfa.domain.scoring.DashboardDimension
import com.tradelogfa.domain.scoring.DashboardDimensionPerformance
import com.tradelogfa.domain.scoring.DashboardGroupPerformance
import com.tradelogfa.domain.scoring.DashboardGroupRankingStatus
import com.tradelogfa.domain.scoring.DashboardInsightType
import com.tradelogfa.domain.scoring.DashboardPeriodSummary
import com.tradelogfa.domain.scoring.DashboardRankingAvailability
import com.tradelogfa.domain.scoring.DashboardTradingInsight
import com.tradelogfa.presentation.calendar.formatScore
import com.tradelogfa.presentation.components.PeriodStepper
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.components.TradePanel
import com.tradelogfa.presentation.journal.label
import com.tradelogfa.presentation.theme.scoreColor
import com.tradelogfa.presentation.theme.tradeLogSemanticColors
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DashboardBreakdownSection(
    breakdown: DashboardBreakdown,
    dimension: DashboardDimension,
    onSelectDimension: (DashboardDimension) -> Unit,
) {
    AnalyticsSection(R.string.dashboard_performance_analytics) {
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DashboardDimension.entries.forEach { option ->
                FilterChip(
                    selected = option == dimension,
                    onClick = { onSelectDimension(option) },
                    label = { Text(stringResource(option.title)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        key(dimension) {
            when (dimension) {
                DashboardDimension.SYMBOL -> DimensionContent(breakdown.symbols) { it }
                DashboardDimension.SESSION -> DimensionContent(breakdown.sessions) { stringResource(it.label) }
                DashboardDimension.DIRECTION -> DimensionContent(breakdown.directions) { stringResource(it.label) }
                DashboardDimension.TIMEFRAME -> DimensionContent(breakdown.timeframes) {
                    stringResource(R.string.trade_timeframe_value, it)
                }
                DashboardDimension.SETUP -> DimensionContent(breakdown.setups) { stringResource(it.label) }
            }
        }
    }
}

@Composable
private fun <K : Any> DimensionContent(
    performance: DashboardDimensionPerformance<K>,
    identityLabel: @Composable (K) -> String,
) {
    performance.overlapNotice?.let { AnalyticsNote(it) }
    TradeHeading(stringResource(R.string.dashboard_trading_insights), MaterialTheme.typography.titleSmall)
    val notice = rankingNotice(performance.groups.isEmpty(), performance.rankingAvailability)
    if (notice != null) {
        Text(
            stringResource(notice),
            modifier = Modifier.semantics(mergeDescendants = true) {},
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    performance.insights.forEach { insight -> TradingInsightCard(insight, identityLabel) }
    if (performance.groups.isEmpty()) return

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    TradeHeading(stringResource(R.string.dashboard_group_results), MaterialTheme.typography.titleSmall)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var expandedIdentity by rememberSaveable { mutableStateOf<String?>(null) }
    val lastPage = (performance.groups.size - 1) / GROUPS_PER_PAGE
    val visiblePage = page.coerceAtMost(lastPage)
    val first = visiblePage * GROUPS_PER_PAGE
    val end = minOf(first + GROUPS_PER_PAGE, performance.groups.size)
    val setupScale = if (performance.groupsOverlap) remember(performance.groups) {
        performance.groups.maxOf { abs(it.summary.score.toDouble()) }
    } else null
    performance.groups.subList(first, end).forEach { group ->
        // The prefix distinguishes a missing identity from any real instrument text.
        val groupKey = group.identity?.let { "value:$it" } ?: "missing"
        key(groupKey) {
            GroupPerformanceRow(
                title = group.identity?.let { identityLabel(it) }
                    ?: stringResource(performance.dimension.missingIdentity),
                group = group,
                expanded = expandedIdentity == groupKey,
                onToggle = { expandedIdentity = if (expandedIdentity == groupKey) null else groupKey },
                setupScale = setupScale,
            )
        }
    }
    if (lastPage > 0) {
        PeriodStepper(
            previousLabel = stringResource(R.string.dashboard_previous_groups),
            nextLabel = stringResource(R.string.dashboard_next_groups),
            onPrevious = if (visiblePage > 0) ({ page = visiblePage - 1 }) else null,
            onNext = if (visiblePage < lastPage) ({ page = visiblePage + 1 }) else null,
        ) {
            Text(
                stringResource(R.string.dashboard_group_page, first + 1, end, performance.groups.size),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun GroupPerformanceRow(
    title: String,
    group: DashboardGroupPerformance<*>,
    expanded: Boolean,
    onToggle: () -> Unit,
    setupScale: Double?,
) {
    val summary = group.summary
    val expandLabel = stringResource(if (expanded) R.string.dashboard_hide_outcomes else R.string.dashboard_show_outcomes)
    val expansionState = stringResource(if (expanded) R.string.dashboard_filters_expanded else R.string.dashboard_filters_collapsed)
    val badge = groupBadge(group)
    val statusText = if (group.rank != null) stringResource(badge, group.rank) else stringResource(badge)
    TradePanel(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = expandLabel, onClick = onToggle)
                .semantics { stateDescription = expansionState }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.dashboard_group_identity, title), style = MaterialTheme.typography.titleMedium)
            Text(statusText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.dashboard_group_average_value, averageText(summary)),
                style = MaterialTheme.typography.titleSmall,
                color = scoreColor(summary.score),
            )
            GroupEvidence(summary)
            if (setupScale != null) SetupScoreBar(summary.score, setupScale, hasTrades = true)
            if (expanded) {
                Text(
                    stringResource(
                        R.string.dashboard_group_outcomes,
                        summary.takeProfitCount, summary.stopLossCount, summary.breakEvenCount, summary.manualCloseCount,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun <K : Any> TradingInsightCard(
    insight: DashboardTradingInsight<K>,
    identityLabel: @Composable (K) -> String,
) {
    val group = insight.groups.first()
    val title = insight.type.title
    TradePanel(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(12.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            val name = identityLabel(checkNotNull(group.identity))
            val nameText = if (insight.groups.size > 1) {
                stringResource(R.string.dashboard_insight_tied_groups, name, insight.groups.size - 1)
            } else stringResource(R.string.dashboard_group_identity, name)
            Text(nameText, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.dashboard_group_average_value, averageText(group.summary)),
                style = MaterialTheme.typography.titleSmall,
                color = scoreColor(group.summary.score),
            )
            GroupEvidence(group.summary)
            Text(
                stringResource(
                    R.string.dashboard_insight_context,
                    insight.eligibleGroupCount,
                    averageText(insight.oppositeExtreme.first().summary),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GroupEvidence(summary: DashboardPeriodSummary) {
    val winRate = summary.winRate?.let { percentageText(it) } ?: stringResource(R.string.dashboard_metric_unavailable)
    val style = MaterialTheme.typography.bodySmall
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Text(stringResource(R.string.dashboard_group_sample, summary.tradeCount, summary.decisiveCount), style = style, color = secondary)
    Text(stringResource(R.string.dashboard_group_score_and_rate, formatScore(summary.score), winRate), style = style, color = secondary)
}

@Composable
internal fun DashboardDailyDistribution(distribution: DashboardDailyResultDistribution) {
    AnalyticsSection(R.string.dashboard_daily_distribution) {
        AnalyticsMetric(R.string.dashboard_active_days, distribution.activeDays.toString())
        val notice = distribution.emptyNotice
        if (notice != null) {
            AnalyticsNote(notice)
        } else {
            val scores = MaterialTheme.tradeLogSemanticColors
            Column(
                Modifier.semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DistributionLine(R.string.dashboard_positive_days, distribution.positiveDays, distribution.positivePercentage, scores.positive)
                DistributionLine(R.string.dashboard_negative_days, distribution.negativeDays, distribution.negativePercentage, scores.negative)
                DistributionLine(R.string.dashboard_neutral_days, distribution.neutralDays, distribution.neutralPercentage, scores.neutral)
            }
        }
    }
}

@Composable
private fun DistributionLine(@StringRes label: Int, count: Int, percentage: Double?, color: Color) {
    val name = stringResource(label)
    Text(
        if (percentage != null) stringResource(R.string.dashboard_day_distribution_value, name, count, percentageText(percentage))
        else stringResource(R.string.dashboard_day_distribution_count, name, count),
        style = MaterialTheme.typography.bodyMedium,
        color = color,
    )
}

@Composable
private fun averageText(summary: DashboardPeriodSummary): String =
    formattedAverageScore(summary.averageScorePerTrade) ?: stringResource(R.string.dashboard_metric_unavailable)

@Composable
private fun percentageText(value: Double): String =
    stringResource(R.string.dashboard_win_rate_formatted, formatDashboardDecimal(value, fractionDigits = 1))

internal fun formattedAverageScore(average: Double?): String? =
    average?.let { formatDashboardDecimal(it, fractionDigits = 2, signed = true) }

internal fun groupBadge(group: DashboardGroupPerformance<*>): Int = when {
    group.identity == null -> R.string.dashboard_group_unranked_missing
    else -> when (group.rankingStatus) {
        DashboardGroupRankingStatus.RANKED -> R.string.dashboard_group_rank
        DashboardGroupRankingStatus.INELIGIBLE -> R.string.dashboard_group_insufficient_sample
        DashboardGroupRankingStatus.UNAVAILABLE -> R.string.dashboard_group_unranked_eligible
    }
}

internal fun rankingNotice(empty: Boolean, availability: DashboardRankingAvailability): Int? =
    if (empty) R.string.dashboard_groups_empty else when (availability) {
        DashboardRankingAvailability.AVAILABLE -> null
        DashboardRankingAvailability.CORRESPONDING_FILTER_ACTIVE -> R.string.dashboard_ranking_filtered
        DashboardRankingAvailability.INSUFFICIENT_ELIGIBLE_GROUPS -> R.string.dashboard_ranking_insufficient
        DashboardRankingAvailability.ALL_ELIGIBLE_GROUPS_TIED -> R.string.dashboard_ranking_tied
    }

internal val DashboardDimensionPerformance<*>.overlapNotice: Int?
    get() = if (groupsOverlap) R.string.dashboard_setup_overlap else null

internal val DashboardDailyResultDistribution.emptyNotice: Int?
    get() = if (activeDays == 0) R.string.dashboard_daily_distribution_empty else null

internal val DashboardInsightType.title: Int get() = when (this) {
    DashboardInsightType.HIGHEST_AVERAGE_SCORE -> R.string.dashboard_insight_highest
    DashboardInsightType.LOWEST_AVERAGE_SCORE -> R.string.dashboard_insight_lowest
}

private val DashboardDimension.title: Int get() = when (this) {
    DashboardDimension.SYMBOL -> R.string.trade_symbol
    DashboardDimension.SESSION -> R.string.dashboard_dimension_session
    DashboardDimension.DIRECTION -> R.string.dashboard_dimension_direction
    DashboardDimension.TIMEFRAME -> R.string.dashboard_filter_timeframe
    DashboardDimension.SETUP -> R.string.dashboard_dimension_setup
}

internal val DashboardDimension.missingIdentity: Int get() = when (this) {
    DashboardDimension.SYMBOL -> R.string.dashboard_symbol_missing
    DashboardDimension.SESSION -> R.string.dashboard_session_missing
    DashboardDimension.DIRECTION -> R.string.dashboard_direction_missing
    DashboardDimension.TIMEFRAME -> R.string.dashboard_timeframe_missing
    DashboardDimension.SETUP -> R.string.dashboard_setup_missing
}

private const val GROUPS_PER_PAGE = 5
