package com.tradelogfa.presentation.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.scoring.DashboardAnalytics
import com.tradelogfa.domain.scoring.DashboardComparisonAvailability
import com.tradelogfa.domain.scoring.DashboardDateRange
import com.tradelogfa.domain.scoring.DashboardPeriodComparison
import com.tradelogfa.presentation.calendar.JalaliDateConverter
import com.tradelogfa.presentation.calendar.convertForDisplay
import com.tradelogfa.presentation.calendar.formatGregorianDate
import com.tradelogfa.presentation.calendar.formatJalaliDate
import com.tradelogfa.presentation.calendar.formatScore
import com.tradelogfa.presentation.theme.scoreColor
import com.tradelogfa.presentation.theme.scoreStyle
import com.tradelogfa.presentation.theme.tradeLogSemanticColors
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun PerformanceOverview(analytics: DashboardAnalytics, emptyContent: @Composable () -> Unit) {
    val summary = analytics.summary
    val unavailable = stringResource(R.string.dashboard_metric_unavailable)
    val scores = MaterialTheme.tradeLogSemanticColors
    val winRate = summary.winRate?.let {
        stringResource(R.string.dashboard_win_rate_formatted, formatDashboardDecimal(it, fractionDigits = 1))
    }

    AnalyticsSection(R.string.dashboard_summary_title, emphasized = true) {
        DashboardRange(analytics.range)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = overviewColumnCount(maxWidth.value, LocalDensity.current.fontScale)
            val cells = listOf(
                R.string.dashboard_net_score to if (summary.tradeCount > 0) formatScore(summary.score) else unavailable,
                R.string.journal_trade_count to summary.tradeCount.toString(),
                R.string.dashboard_win_rate to (winRate ?: unavailable),
                R.string.dashboard_average_score to (summary.averageScorePerTrade?.let {
                    formatDashboardDecimal(it, fractionDigits = 2, signed = true)
                } ?: unavailable),
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                cells.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (label, value) ->
                            val netScore = label == R.string.dashboard_net_score
                            AnalyticsMetric(
                                label = label,
                                value = value,
                                modifier = Modifier.weight(1f),
                                color = when {
                                    value == unavailable -> scores.neutral
                                    netScore -> scoreColor(summary.score)
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                emphasized = netScore && summary.tradeCount > 0,
                            )
                        }
                    }
                }
            }
        }
        if (summary.tradeCount > 0 && winRate == null) AnalyticsNote(R.string.dashboard_ratio_empty)
        emptyContent()
    }
}

internal fun overviewColumnCount(contentWidthDp: Float, fontScale: Float): Int = when {
    contentWidthDp < 252f || fontScale >= 1.5f -> 1
    contentWidthDp >= 464f && fontScale < 1.15f -> 4
    else -> 2
}

@Composable
internal fun PeriodComparisonPanel(
    comparison: DashboardPeriodComparison,
    converter: JalaliDateConverter,
    historical: Boolean = false,
) {
    val scores = MaterialTheme.tradeLogSemanticColors
    val unavailable = stringResource(R.string.dashboard_metric_unavailable)
    AnalyticsSection(R.string.dashboard_comparison_title) {
        AnalyticsNote(if (historical) R.string.dashboard_comparison_historical_basis else R.string.dashboard_comparison_basis)
        ComparisonWindow(
            if (historical) R.string.dashboard_comparison_selected else R.string.dashboard_comparison_current,
            comparison.currentRange, converter,
        )
        ComparisonWindow(R.string.dashboard_comparison_previous, comparison.previousRange, converter)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        when (comparison.availability) {
            DashboardComparisonAvailability.BOTH_EMPTY -> AnalyticsNote(R.string.dashboard_comparison_both_empty)
            DashboardComparisonAvailability.CURRENT_EMPTY, DashboardComparisonAvailability.PREVIOUS_EMPTY -> {
                AnalyticsNote(
                    when {
                        comparison.availability == DashboardComparisonAvailability.PREVIOUS_EMPTY ->
                            R.string.dashboard_comparison_previous_empty
                        historical -> R.string.dashboard_comparison_selected_empty
                        else -> R.string.dashboard_comparison_current_empty
                    },
                )
                comparison.deltaTradeCount?.let {
                    ComparisonMetric(R.string.dashboard_change_count, formatScore(it), scores.neutral)
                }
            }
            DashboardComparisonAvailability.BOTH_HAVE_TRADES -> {
                comparison.deltaScore?.let {
                    ComparisonMetric(R.string.dashboard_change_score, formatScore(it), scoreColor(it))
                }
                comparison.deltaTradeCount?.let {
                    ComparisonMetric(R.string.dashboard_change_count, formatScore(it), scores.neutral)
                }
                val rate = comparison.deltaWinRatePercentagePoints
                val rateText = rate?.let { formatDashboardDecimal(it, fractionDigits = 1, signed = true) }
                ComparisonMetric(
                    R.string.dashboard_change_win_rate,
                    rateText ?: unavailable,
                    comparisonColor(rateText),
                )
                val averageText = comparison.deltaAverageScorePerTrade?.let {
                    formatDashboardDecimal(it, fractionDigits = 2, signed = true)
                }
                ComparisonMetric(R.string.dashboard_change_average, averageText ?: unavailable, comparisonColor(averageText))
            }
        }
    }
}

@Composable
private fun ComparisonMetric(@StringRes label: Int, value: String, color: Color) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            Modifier.weight(0.65f),
            style = MaterialTheme.typography.titleSmall.scoreStyle(),
            textAlign = TextAlign.End,
            color = color,
        )
    }
}

@Composable
private fun ComparisonWindow(@StringRes label: Int, range: DashboardDateRange, converter: JalaliDateConverter) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        DashboardRange(range, converter)
    }
}

@Composable
internal fun DashboardRange(range: DashboardDateRange, converter: JalaliDateConverter? = null) {
    val gregorianStart = formatGregorianDate(range.start)
    val singleDay = range.start == range.endInclusive
    val visible = if (singleDay) gregorianStart else {
        stringResource(R.string.dashboard_period_range, gregorianStart, formatGregorianDate(range.endInclusive))
    }
    val style = MaterialTheme.typography.bodySmall
    val colors = MaterialTheme.colorScheme
    Text(visible, style = style, color = colors.onSurfaceVariant)
    if (converter != null) {
        val dates = remember(range, converter) {
            val start = converter.convertForDisplay(range.start)?.let(::formatJalaliDate)
            val end = if (singleDay) start else converter.convertForDisplay(range.endInclusive)?.let(::formatJalaliDate)
            if (start != null && end != null) start to end else null
        }
        if (dates != null) {
            val (start, end) = dates
            Text(
                if (singleDay) start else stringResource(R.string.dashboard_period_range, start, end),
                style = style,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun comparisonColor(formatted: String?): Color = with(MaterialTheme.tradeLogSemanticColors) {
    when (formatted?.firstOrNull()) {
        '+' -> positive
        '−' -> negative
        else -> neutral
    }
}

/** Match journal score signs; remove the sign when the displayed precision rounds to zero. */
internal fun formatDashboardDecimal(value: Double, fractionDigits: Int, signed: Boolean = false): String {
    val symbols = DecimalFormatSymbols.getInstance(Locale.ROOT).apply { decimalSeparator = '٫' }
    val formatter = DecimalFormat("0", symbols).apply { maximumFractionDigits = fractionDigits }
    val magnitude = formatter.format(abs(value))
    return when {
        magnitude == "0" -> magnitude
        value < 0 -> "−$magnitude"
        signed -> "+$magnitude"
        else -> magnitude
    }
}
