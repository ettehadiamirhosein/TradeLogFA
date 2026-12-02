package com.tradelogfa.presentation.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.scoring.DashboardDaySummary
import com.tradelogfa.domain.scoring.DashboardPeriod
import com.tradelogfa.presentation.calendar.JalaliDateConverter
import com.tradelogfa.presentation.calendar.convertForDisplay
import com.tradelogfa.presentation.calendar.formatGregorianDate
import com.tradelogfa.presentation.calendar.formatJalaliDate
import com.tradelogfa.presentation.calendar.formatScore
import com.tradelogfa.presentation.theme.scoreColor
import com.tradelogfa.presentation.theme.scoreStyle
import java.time.LocalDate

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    jalaliDateConverter: JalaliDateConverter,
    onOpenJournalDay: (LocalDate) -> Unit,
    onAddTradeToday: () -> Unit,
    onSelectPeriod: (DashboardPeriod) -> Unit,
    onRetry: () -> Unit,
    onOpenSecurity: (() -> Unit)? = null,
    onOpenAccountMode: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val jalaliToday = remember(state.today, jalaliDateConverter) {
        jalaliDateConverter.convertForDisplay(state.today)?.let(::formatJalaliDate)
    }
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DashboardHeader(formatGregorianDate(state.today), jalaliToday, onOpenSecurity)
                Button(
                    onClick = onAddTradeToday,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(R.string.dashboard_add_trade))
                }
                DashboardPeriodPicker(state.period, onSelectPeriod)
                when {
                    state.isLoading -> DashboardLoading()
                    state.loadFailed -> DashboardError(onRetry)
                    else -> state.analytics?.let { analytics ->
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
                        CumulativePerformanceCard(analytics, state.period)
                        OutcomeRatioCard(analytics.summary)
                        SetupPerformanceCard(analytics.setups)
                        AnalyticsSummaryCard(analytics.summary)
                    }
                }
                state.stats?.recentDays?.takeIf { it.isNotEmpty() }?.let { days ->
                    RecentJournalDays(days, jalaliDateConverter, onOpenJournalDay)
                }
                if (onOpenAccountMode != null) {
                    TextButton(onClick = onOpenAccountMode, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.dashboard_account))
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardHeader(
    gregorianToday: String,
    jalaliToday: String?,
    onOpenSecurity: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.dashboard_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = gregorianToday,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (jalaliToday != null) {
                Text(
                    text = jalaliToday,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (onOpenSecurity != null) {
            TextButton(onClick = onOpenSecurity, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.debug_local_security))
            }
        }
    }
}

@Composable
private fun DashboardPeriodPicker(selectedPeriod: DashboardPeriod, onSelectPeriod: (DashboardPeriod) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.3f) 2 else 4
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.dashboard_period_picker),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            Column(Modifier.selectableGroup()) {
                DashboardPeriod.entries.chunked(columns).forEach { periods ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        periods.forEach { period ->
                            val selected = selectedPeriod == period
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectPeriod(period) },
                                label = {
                                    Text(
                                        text = stringResource(period.label),
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = MaterialTheme.shapes.small,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primaryContainer,
                                    selectedLabelColor = colors.onPrimaryContainer,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    selectedBorderColor = colors.primary,
                                    selectedBorderWidth = 2.dp,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val DashboardPeriod.label: Int get() = when (this) {
    DashboardPeriod.DAILY -> R.string.dashboard_period_daily
    DashboardPeriod.WEEKLY -> R.string.dashboard_period_weekly
    DashboardPeriod.MONTHLY -> R.string.dashboard_period_monthly
    DashboardPeriod.THREE_MONTH -> R.string.dashboard_period_three_month
}

@Composable
private fun RecentJournalDays(
    days: List<DashboardDaySummary>,
    jalaliDateConverter: JalaliDateConverter,
    onOpenDay: (LocalDate) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val openDayLabel = stringResource(R.string.dashboard_open_recent_day)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.dashboard_recent_days),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colors.surface,
        ) {
            Column {
                days.forEachIndexed { index, day ->
                    if (index > 0) HorizontalDivider(color = colors.outlineVariant)
                    val jalaliDate = remember(day.date, jalaliDateConverter) {
                        jalaliDateConverter.convertForDisplay(day.date)?.let(::formatJalaliDate)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClickLabel = openDayLabel) { onOpenDay(day.date) }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_journal_book),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = colors.primary,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(formatGregorianDate(day.date), style = MaterialTheme.typography.titleSmall)
                            if (jalaliDate != null) {
                                Text(jalaliDate, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = stringResource(R.string.trade_count_format, day.tradeCount),
                                color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(0.55f, fill = false),
                            horizontalAlignment = Alignment.End,
                        ) {
                            Text(
                                text = stringResource(R.string.day_score),
                                color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                text = formatScore(day.score),
                                style = MaterialTheme.typography.titleMedium.scoreStyle(),
                                color = scoreColor(day.score),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardLoading() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 160.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Text(
            text = stringResource(R.string.dashboard_loading),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun DashboardError(onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.dashboard_error_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}
