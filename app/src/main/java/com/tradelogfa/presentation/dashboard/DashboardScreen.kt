package com.tradelogfa.presentation.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.background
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.scoring.DashboardDataAvailability
import com.tradelogfa.domain.scoring.DashboardDaySummary
import com.tradelogfa.domain.scoring.DashboardDimension
import com.tradelogfa.domain.scoring.DashboardFilters
import com.tradelogfa.domain.scoring.DashboardPeriod
import com.tradelogfa.presentation.calendar.JalaliDateConverter
import com.tradelogfa.presentation.calendar.convertForDisplay
import com.tradelogfa.presentation.calendar.formatGregorianDate
import com.tradelogfa.presentation.calendar.formatJalaliDate
import com.tradelogfa.presentation.calendar.formatScore
import com.tradelogfa.presentation.components.AddTradeButton
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.components.TradePanel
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
    onSelectPeriodDate: (DashboardPeriod, LocalDate) -> Unit,
    onStepPeriod: (DashboardPeriodStep) -> Unit,
    onSelectDimension: (DashboardDimension) -> Unit,
    onUpdateFilters: (DashboardFilters.() -> DashboardFilters) -> Unit,
    onResetFilters: () -> Unit,
    onRetry: () -> Unit,
    onOpenSecurity: (() -> Unit)? = null,
    onOpenAccountMode: (() -> Unit)? = null,
    onOpenProfile: (() -> Unit)? = null,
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
                    .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DashboardHeader(formatGregorianDate(state.today), jalaliToday, onOpenSecurity, onOpenProfile)
                if (state.analytics?.dataAvailability != DashboardDataAvailability.EMPTY_JOURNAL) {
                    AddTradeButton(stringResource(R.string.dashboard_add_trade), onAddTradeToday)
                }
                DashboardPeriodPicker(state.period, onSelectPeriod)
                DashboardHistoricalPeriodControls(state, jalaliDateConverter, onStepPeriod, onSelectPeriodDate) {
                    onSelectPeriod(state.period)
                }
                when {
                    state.isLoading -> DashboardLoading()
                    state.loadFailed -> DashboardError(onRetry)
                    else -> state.analytics?.let { analytics ->
                        DashboardFilterPanel(state.filters, state.filterOptions, onUpdateFilters, onResetFilters)
                        PerformanceOverview(analytics) {
                            when (analytics.dataAvailability) {
                                DashboardDataAvailability.EMPTY_JOURNAL -> {
                                    DashboardEmptyMessage(R.string.dashboard_empty_title)
                                    AnalyticsNote(R.string.dashboard_empty_message)
                                    AddTradeButton(stringResource(R.string.dashboard_add_trade), onAddTradeToday)
                                }
                                DashboardDataAvailability.EMPTY_PERIOD ->
                                    DashboardEmptyMessage(R.string.dashboard_period_empty_hint)
                                DashboardDataAvailability.NO_FILTER_MATCHES -> {
                                    DashboardEmptyMessage(R.string.dashboard_filters_no_matches)
                                    TextButton(onClick = onResetFilters, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text(stringResource(R.string.dashboard_filters_reset))
                                    }
                                }
                                DashboardDataAvailability.HAS_DATA, null -> Unit
                            }
                        }
                        state.comparison?.let { PeriodComparisonPanel(it, jalaliDateConverter, state.historicalAnchor != null) }
                        if (analytics.dataAvailability == DashboardDataAvailability.HAS_DATA) {
                            CumulativePerformanceCard(analytics, state.period)
                            TradeOutcomesCard(analytics.summary)
                        }
                        state.breakdown?.let {
                            DashboardBreakdownSection(it, state.dimension, onSelectDimension)
                            DashboardDailyDistribution(it.dailyDistribution)
                        }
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
private fun DashboardEmptyMessage(@StringRes message: Int) {
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun DashboardHeader(
    gregorianToday: String,
    jalaliToday: String?,
    onOpenSecurity: (() -> Unit)?,
    onOpenProfile: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TradeHeading(stringResource(R.string.dashboard_title), MaterialTheme.typography.headlineLarge)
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
        if (onOpenProfile != null) {
            TextButton(onClick = onOpenProfile) { Text(stringResource(R.string.account_profile)) }
        }
        if (onOpenSecurity != null) {
            OutlinedButton(
                onClick = onOpenSecurity,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.small,
            ) {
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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TradeHeading(stringResource(R.string.dashboard_period_picker), MaterialTheme.typography.titleSmall)
            TradePanel(color = colors.surfaceContainerLow) {
                Column(
                    Modifier.selectableGroup().padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DashboardPeriod.entries.chunked(columns).forEach { periods ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            periods.forEach { period ->
                                val selected = selectedPeriod == period
                                Box(
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow)
                                        .selectable(selected, role = Role.RadioButton, onClick = { onSelectPeriod(period) })
                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(period.label),
                                        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                        style = if (selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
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
        TradeHeading(stringResource(R.string.dashboard_recent_days))
        AnalyticsNote(R.string.dashboard_recent_days_scope)
        TradePanel {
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
