package com.tradelogfa.presentation.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.scoring.DashboardAnalytics
import com.tradelogfa.domain.scoring.DashboardPeriod
import com.tradelogfa.domain.scoring.DashboardPeriodSummary
import com.tradelogfa.domain.scoring.DashboardPerformancePoint
import com.tradelogfa.domain.scoring.DashboardSetupPerformance
import com.tradelogfa.presentation.calendar.formatGregorianDate
import com.tradelogfa.presentation.calendar.formatGregorianMonth
import com.tradelogfa.presentation.calendar.formatScore
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.components.TradePanel
import com.tradelogfa.presentation.journal.label
import com.tradelogfa.presentation.theme.scoreColor
import com.tradelogfa.presentation.theme.scoreStyle
import com.tradelogfa.presentation.theme.tradeLogSemanticColors
import java.time.YearMonth
import kotlin.math.abs

@Composable
internal fun CumulativePerformanceCard(analytics: DashboardAnalytics, period: DashboardPeriod) {
    AnalyticsSection(R.string.dashboard_performance_title, emphasized = true) {
        val range = analytics.range
        if (range.start != range.endInclusive) {
            Text(
                text = stringResource(
                    R.string.dashboard_period_range,
                    formatGregorianDate(range.start),
                    formatGregorianDate(range.endInclusive),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (analytics.summary.tradeCount == 0L) {
            AnalyticsNote(R.string.dashboard_performance_empty)
        } else {
            var showData by remember(period) { mutableStateOf(false) }
            val points = analytics.performance
            val scale = remember(points) { PerformanceScoreScale.from(points) }
            val score = analytics.summary.score
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = formatScore(score),
                    color = scoreColor(score),
                    style = MaterialTheme.typography.displayMedium.scoreStyle(),
                )
                AnalyticsNote(
                    when (period) {
                        DashboardPeriod.DAILY -> R.string.dashboard_performance_by_trade
                        DashboardPeriod.WEEKLY, DashboardPeriod.MONTHLY -> R.string.dashboard_performance_by_day
                        DashboardPeriod.THREE_MONTH -> R.string.dashboard_performance_by_month
                    },
                )
            }
            ChartCaptions(
                stringResource(R.string.dashboard_performance_high, formatScore(scale.high)),
                stringResource(R.string.dashboard_performance_low, formatScore(scale.low)),
            )
            PerformancePlot(points, scale)
            val (startLabel, endLabel) = when (period) {
                DashboardPeriod.DAILY -> stringResource(R.string.dashboard_performance_start) to
                    stringResource(R.string.dashboard_analytics_trade_count, analytics.summary.tradeCount)
                DashboardPeriod.THREE_MONTH -> formatGregorianMonth(YearMonth.from(analytics.range.start)) to
                    formatGregorianMonth(YearMonth.from(analytics.range.endInclusive))
                else -> formatGregorianDate(analytics.range.start) to formatGregorianDate(analytics.range.endInclusive)
            }
            ChartCaptions(startLabel, endLabel)
            TextButton(onClick = { showData = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.dashboard_performance_data))
            }
            if (showData) PerformanceDataDialog(points, period, onDismiss = { showData = false })
        }
    }
}

internal class PerformanceScoreScale private constructor(val low: Long, val high: Long) {
    fun heightFraction(score: Long): Float = if (low == high) 0.5f else {
        ((high.toDouble() - score.toDouble()) / (high.toDouble() - low.toDouble())).toFloat()
    }

    companion object {
        fun from(points: List<DashboardPerformancePoint>): PerformanceScoreScale = PerformanceScoreScale(
            low = points.minOfOrNull { it.cumulativeScore }?.coerceAtMost(0L) ?: 0L,
            high = points.maxOfOrNull { it.cumulativeScore }?.coerceAtLeast(0L) ?: 0L,
        )
    }
}

@Composable
private fun PerformancePlot(points: List<DashboardPerformancePoint>, scale: PerformanceScoreScale) {
    val colors = MaterialTheme.colorScheme
    Canvas(
        Modifier.fillMaxWidth().height(152.dp)
            .clip(MaterialTheme.shapes.small).background(colors.surfaceDim),
    ) {
        val inset = minOf(12.dp.toPx(), size.width / 2f, size.height / 2f)
        val rtl = layoutDirection == LayoutDirection.Rtl
        val startX = if (rtl) size.width - inset else inset
        val endX = if (rtl) inset else size.width - inset
        val plotHeight = size.height - inset * 2f
        val baseline = inset + plotHeight * scale.heightFraction(0L)

        for (line in 0..2) {
            val y = inset + plotHeight * line / 2f
            drawLine(colors.outlineVariant, Offset(startX, y), Offset(endX, y), strokeWidth = 1.dp.toPx())
        }

        val curve = Path().apply { moveTo(startX, baseline) }
        val area = Path().apply { moveTo(startX, baseline) }
        points.forEachIndexed { index, point ->
            val x = startX + (endX - startX) * ((index + 1).toFloat() / points.size)
            val y = inset + plotHeight * scale.heightFraction(point.cumulativeScore)
            curve.lineTo(x, y)
            area.lineTo(x, y)
        }
        area.lineTo(endX, baseline)
        area.close()
        drawPath(area, color = colors.primary.copy(alpha = 0.14f))

        drawLine(
            color = colors.outline,
            start = Offset(startX, baseline),
            end = Offset(endX, baseline),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
        )

        drawPath(
            path = curve,
            color = colors.primary,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val lastPoint = Offset(endX, inset + plotHeight * scale.heightFraction(points.last().cumulativeScore))
        drawCircle(color = colors.surfaceDim, radius = 6.dp.toPx(), center = lastPoint)
        drawCircle(color = colors.primary, radius = 4.dp.toPx(), center = lastPoint)
    }
}

@Composable
private fun ChartCaptions(start: String, end: String) {
    val style = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(start, Modifier.weight(1f), style = style, color = color, textAlign = TextAlign.Start)
        Text(end, Modifier.weight(1f), style = style, color = color, textAlign = TextAlign.End)
    }
}

@Composable
private fun PerformanceDataDialog(
    points: List<DashboardPerformancePoint>,
    period: DashboardPeriod,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(R.string.dashboard_performance_data)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                items(points, key = { it.tradeId?.value ?: it.date.toEpochDay() }) { point ->
                    val id = point.tradeId
                    val label = when {
                        id != null -> stringResource(R.string.dashboard_performance_trade_id, id.value)
                        period == DashboardPeriod.THREE_MONTH -> formatGregorianMonth(YearMonth.from(point.date))
                        else -> formatGregorianDate(point.date)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            .semantics(mergeDescendants = true) {},
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            if (id == null) {
                                Text(
                                    stringResource(R.string.dashboard_analytics_trade_count, point.tradeCount),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        Text(
                            text = formatScore(point.cumulativeScore),
                            modifier = Modifier.weight(0.65f, fill = false),
                            textAlign = TextAlign.End,
                            color = scoreColor(point.cumulativeScore),
                            style = MaterialTheme.typography.titleSmall.scoreStyle(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.dashboard_close_chart_data))
            }
        },
    )
}

@Composable
internal fun OutcomeRatioCard(summary: DashboardPeriodSummary) {
    val scores = MaterialTheme.tradeLogSemanticColors
    AnalyticsSection(R.string.dashboard_ratio_title) {
        AnalyticsNote(R.string.dashboard_ratio_count_basis)
        if (summary.winRate != null) {
            Row(
                modifier = Modifier.fillMaxWidth().height(12.dp).clip(MaterialTheme.shapes.extraSmall),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (summary.takeProfitCount > 0L) {
                    Box(Modifier.weight(summary.takeProfitCount.toFloat()).fillMaxHeight().background(scores.positive))
                }
                if (summary.stopLossCount > 0L) {
                    Box(Modifier.weight(summary.stopLossCount.toFloat()).fillMaxHeight().background(scores.negative))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AnalyticsMetric(R.string.journal_tp, summary.takeProfitCount.toString(), Modifier.weight(1f), scores.positive)
            AnalyticsMetric(R.string.journal_sl, summary.stopLossCount.toString(), Modifier.weight(1f), scores.negative)
        }
        if (summary.winRate == null) AnalyticsNote(R.string.dashboard_ratio_empty)
    }
}

@Composable
internal fun SetupPerformanceCard(setups: List<DashboardSetupPerformance>) {
    AnalyticsSection(R.string.dashboard_setup_performance_title) {
        if (setups.none { it.tradeCount > 0L }) {
            AnalyticsNote(R.string.dashboard_setups_empty)
        } else {
            AnalyticsNote(R.string.dashboard_setup_chart_basis)
            val maxMagnitude = remember(setups) { setups.maxOf { abs(it.score.toDouble()) } }
            setups.forEachIndexed { index, setup ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SetupPerformanceRow(setup, maxMagnitude)
            }
        }
    }
}

@Composable
private fun SetupPerformanceRow(setup: DashboardSetupPerformance, maxMagnitude: Double) {
    val colors = MaterialTheme.colorScheme
    val resultColor = scoreColor(setup.score)
    val tagged = setup.tradeCount > 0L
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(setup.setup.label), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = stringResource(R.string.dashboard_analytics_trade_count, setup.tradeCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Text(
                text = if (tagged) formatScore(setup.score) else stringResource(R.string.dashboard_no_trades_short),
                modifier = Modifier.weight(0.55f, fill = false),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.titleSmall.scoreStyle(),
                color = resultColor,
            )
        }
        Canvas(
            Modifier.fillMaxWidth().height(8.dp)
                .clip(MaterialTheme.shapes.extraSmall).background(colors.surfaceVariant),
        ) {
            val zero = Offset(size.width / 2f, size.height / 2f)
            drawLine(colors.outline, Offset(zero.x, 0f), Offset(zero.x, size.height), strokeWidth = 1.dp.toPx())
            if (setup.score != 0L) {
                // Signed numeric axis: negative to the left, positive to the right even in RTL.
                val end = zero.x + (setup.score / maxMagnitude).toFloat() * zero.x
                drawLine(resultColor, zero, Offset(end, zero.y), strokeWidth = size.height)
            } else if (tagged) {
                drawCircle(resultColor, radius = 3.dp.toPx(), center = zero)
            }
        }
    }
}

@Composable
internal fun AnalyticsSummaryCard(summary: DashboardPeriodSummary) {
    val colors = MaterialTheme.colorScheme
    val scores = MaterialTheme.tradeLogSemanticColors
    AnalyticsSection(R.string.dashboard_summary_title) {
        val winRate = summary.winRate?.let { stringResource(R.string.dashboard_win_rate_value, it) }
            ?: stringResource(R.string.dashboard_no_trades_short)
        Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.small) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnalyticsMetric(R.string.journal_trade_count, summary.tradeCount.toString(), Modifier.weight(1f))
                AnalyticsMetric(R.string.dashboard_win_rate, winRate, Modifier.weight(1f))
            }
        }
        AnalyticsNote(R.string.dashboard_win_rate_note)
        val cells = listOf(
            Triple(R.string.journal_tp, summary.takeProfitCount, scores.positive),
            Triple(R.string.journal_sl, summary.stopLossCount, scores.negative),
            Triple(R.string.trade_outcome_be, summary.breakEvenCount, scores.neutral),
            Triple(R.string.trade_outcome_mc, summary.manualCloseCount, scores.neutral),
        )
        cells.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (label, count, color) ->
                    AnalyticsMetric(label, count.toString(), Modifier.weight(1f), color)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AnalyticsMetric(
            R.string.dashboard_total_score,
            if (summary.tradeCount > 0L) formatScore(summary.score) else stringResource(R.string.dashboard_no_trades_short),
            color = scoreColor(summary.score),
        )
        AnalyticsNote(R.string.dashboard_score_note)
    }
}

@Composable
private fun AnalyticsMetric(
    @StringRes label: Int,
    value: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleLarge.scoreStyle(), color = color)
    }
}

@Composable
private fun AnalyticsNote(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AnalyticsSection(
    @StringRes title: Int,
    emphasized: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    TradePanel(
        shape = if (emphasized) MaterialTheme.shapes.large else MaterialTheme.shapes.medium,
        color = if (emphasized) colors.surfaceContainer else colors.surface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TradeHeading(stringResource(title))
            content()
        }
    }
}
