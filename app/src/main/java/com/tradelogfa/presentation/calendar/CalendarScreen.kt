package com.tradelogfa.presentation.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.MarketSchedule
import com.tradelogfa.presentation.components.PeriodStepper
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.components.TradePanel
import com.tradelogfa.presentation.theme.scoreColor
import com.tradelogfa.presentation.theme.scoreStyle
import com.tradelogfa.presentation.theme.tradeLogSemanticColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth

@Composable
fun CalendarScreen(
    state: CalendarUiState,
    today: LocalDate,
    jalaliDateConverter: JalaliDateConverter,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onGoToToday: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMonthYearPicker by rememberSaveable { mutableStateOf(false) }
    val weeks = remember(state.selectedMonth) { calendarWeeks(state.selectedMonth) }
    val jalaliDates = remember(state.selectedMonth, jalaliDateConverter) {
        weeks.flatten()
            .filterNotNull()
            .associateWith(jalaliDateConverter::convertForDisplay)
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
                modifier = Modifier.widthIn(max = 576.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CalendarHeading(onGoToToday)
                MonthSummaryCard(
                    state = state,
                    onPreviousMonth = onPreviousMonth.takeUnless {
                        state.selectedMonth == YearMonth.of(Year.MIN_VALUE, 1)
                    },
                    onNextMonth = onNextMonth.takeUnless {
                        state.selectedMonth == YearMonth.of(Year.MAX_VALUE, 12)
                    },
                    onChooseMonth = { showMonthYearPicker = true },
                )
                CalendarStatus(state, onRetry)
                Text(
                    text = stringResource(R.string.calendar_date_legend),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                CalendarMonthGrid(weeks, jalaliDates, state, today, onSelectDay)
                state.selectedDate?.let { date ->
                    SelectedDaySummary(state, date, jalaliDates[date], onOpenDay = { onSelectDay(date) })
                }
            }
        }
    }

    if (showMonthYearPicker) {
        CalendarMonthYearPicker(
            initialMonth = state.selectedMonth,
            currentMonth = YearMonth.from(today),
            onResult = { month ->
                showMonthYearPicker = false
                if (month != null) onSelectMonth(month)
            },
        )
    }
}

@Composable
private fun CalendarHeading(onGoToToday: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TradeHeading(stringResource(R.string.calendar_title), MaterialTheme.typography.headlineLarge)
            Text(
                text = stringResource(R.string.calendar_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        OutlinedButton(
            onClick = onGoToToday,
            modifier = Modifier.heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.small,
        ) {
            Text(stringResource(R.string.calendar_today))
        }
    }
}

@Composable
private fun MonthSummaryCard(
    state: CalendarUiState,
    onPreviousMonth: (() -> Unit)?,
    onNextMonth: (() -> Unit)?,
    onChooseMonth: () -> Unit,
) {
    val displayedMonth = formatGregorianMonth(state.selectedMonth)
    val chooseMonthLabel = stringResource(R.string.calendar_choose_month_year)
    TradePanel(shape = MaterialTheme.shapes.large) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PeriodStepper(
                previousLabel = stringResource(R.string.previous_month),
                nextLabel = stringResource(R.string.next_month),
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
            ) {
                FilledTonalButton(
                    onClick = onChooseMonth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "$chooseMonthLabel، $displayedMonth"
                        },
                    shape = MaterialTheme.shapes.small,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(displayedMonth, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                            Text(chooseMonthLabel, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        }
                        Icon(painterResource(R.drawable.ic_dashboard_filter_expand), null, Modifier.size(16.dp))
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.month_score), style = MaterialTheme.typography.titleSmall)
                    when {
                        state.isLoading || state.errorMessage != null -> Unit
                        state.monthlyTradeCount == 0L -> Text(
                            stringResource(R.string.calendar_empty_month),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        else -> Text(
                            stringResource(R.string.trade_count_format, state.monthlyTradeCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!state.isLoading && state.errorMessage == null) {
                        OutcomeCounts(state.monthlyOutcomeCounts)
                    }
                }
                if (!state.isLoading && state.errorMessage == null && state.monthlyTradeCount > 0L) {
                    Text(
                        text = formatScore(state.monthlyScore),
                        modifier = Modifier.weight(1f, fill = false),
                        color = scoreColor(state.monthlyScore),
                        style = MaterialTheme.typography.headlineSmall.scoreStyle(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarStatus(state: CalendarUiState, onRetry: () -> Unit) {
    when {
        state.isLoading -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.calendar_loading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        state.errorMessage != null -> Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(stringResource(R.string.calendar_error_title), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}

@Composable
private fun WeekdayHeader() {
    TradePanel(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.small) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GridColumnSpacing)) {
            saturdayFirstWeekDays.forEach { dayOfWeek ->
                Box(
                    modifier = Modifier.weight(1f).heightIn(min = 36.dp)
                        .semantics { contentDescription = fullPersianWeekdayName(dayOfWeek) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = shortPersianWeekdayName(dayOfWeek),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Box(
                modifier = Modifier.width(WeeklyOutcomeWidth).heightIn(min = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.calendar_week_outcome_title),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun CalendarMonthGrid(
    weeks: List<List<LocalDate?>>,
    jalaliDates: Map<LocalDate, JalaliDate?>,
    state: CalendarUiState,
    today: LocalDate,
    onSelectDay: (LocalDate) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Retain the seven Gregorian columns and 48 dp targets on unusually narrow screens.
        val columns = saturdayFirstWeekDays.size
        val gridWidth = maxOf(maxWidth, 48.dp * columns + WeeklyOutcomeWidth + GridColumnSpacing * columns)
        val scroll = if (maxWidth < gridWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier
        val monthLoaded = !state.isLoading && state.errorMessage == null
        Column(modifier = scroll.width(gridWidth), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            WeekdayHeader()
            weeks.forEach { week ->
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(GridColumnSpacing),
                ) {
                    week.forEach { date ->
                        val cell = Modifier.weight(1f).fillMaxHeight().heightIn(min = 68.dp)
                        if (date == null) {
                            Spacer(cell)
                        } else {
                            CalendarDayCell(
                                date = date,
                                jalaliDate = jalaliDates[date],
                                summary = if (monthLoaded) state.daySummaries[date] else null,
                                isMonthLoaded = monthLoaded,
                                isSelected = state.selectedDate == date,
                                isToday = today == date,
                                onClick = { onSelectDay(date) },
                                modifier = cell,
                            )
                        }
                    }
                    WeekOutcomeBox(
                        counts = if (monthLoaded) state.outcomeCountsForWeek(week) else null,
                        modifier = Modifier.width(WeeklyOutcomeWidth).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    jalaliDate: JalaliDate?,
    summary: CalendarDaySummary?,
    isMonthLoaded: Boolean,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val description = dayContentDescription(date, jalaliDate, summary, isMonthLoaded, isToday)

    Surface(
        onClick = onClick,
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
                selected = isSelected
            },
        shape = MaterialTheme.shapes.extraSmall,
        color = if (isSelected) colors.primaryContainer else colors.surface,
        contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) colors.primary else colors.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .clearAndSetSemantics {}
                .padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val marker = if (isToday) {
                Modifier.background(colors.primary, CircleShape)
            } else {
                Modifier
            }
            Text(
                text = date.dayOfMonth.toString(),
                modifier = marker.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.titleMedium.scoreStyle(),
                color = if (isToday) colors.onPrimary else LocalContentColor.current,
            )
            if (jalaliDate != null) {
                Text(
                    text = formatCompactJalaliDate(jalaliDate),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
            }
            if (summary != null) {
                CalendarDayScore(summary.score)
            }
        }
    }
}

@Composable
private fun SelectedDaySummary(
    state: CalendarUiState,
    date: LocalDate,
    jalaliDate: JalaliDate?,
    onOpenDay: () -> Unit,
) {
    val summary = state.daySummaries[date]

    TradePanel {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TradeHeading(stringResource(R.string.selected_day_title))
            Text(formatGregorianDate(date), style = MaterialTheme.typography.titleSmall)
            if (jalaliDate != null) {
                Text(formatJalaliDate(jalaliDate), style = MaterialTheme.typography.bodySmall)
            }
            if (MarketSchedule.isClosed(date)) {
                Text(
                    text = stringResource(R.string.market_closed_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!state.isLoading && state.errorMessage == null) {
                if (summary == null) {
                    Text(stringResource(R.string.selected_day_no_trades), style = MaterialTheme.typography.bodyMedium)
                } else {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.day_score), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stringResource(R.string.trade_count_format, summary.tradeCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            formatScore(summary.score),
                            modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.titleLarge.scoreStyle(),
                            color = scoreColor(summary.score),
                        )
                    }
                }
            }
            TextButton(onClick = onOpenDay, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.calendar_open_selected_day))
            }
        }
    }
}

@Composable
private fun WeekOutcomeBox(counts: CalendarOutcomeCounts?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val scores = MaterialTheme.tradeLogSemanticColors
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        if (counts != null) {
            Column(
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Text(
                    text = stringResource(R.string.calendar_tp_count, counts.takeProfitCount),
                    color = scores.positive,
                    style = MaterialTheme.typography.labelSmall.scoreStyle(),
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.calendar_sl_count, counts.stopLossCount),
                    color = scores.negative,
                    style = MaterialTheme.typography.labelSmall.scoreStyle(),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun OutcomeCounts(counts: CalendarOutcomeCounts, modifier: Modifier = Modifier) {
    val scores = MaterialTheme.tradeLogSemanticColors
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.calendar_tp_count, counts.takeProfitCount),
            color = scores.positive,
            style = MaterialTheme.typography.labelMedium.scoreStyle(),
        )
        Text(
            text = stringResource(R.string.calendar_sl_count, counts.stopLossCount),
            color = scores.negative,
            style = MaterialTheme.typography.labelMedium.scoreStyle(),
        )
    }
}

@Composable
private fun CalendarDayScore(score: Long) {
    val scores = MaterialTheme.tradeLogSemanticColors
    val colors = MaterialTheme.colorScheme
    val (container, content) = when {
        score > 0L -> scores.positiveContainer to scores.onPositiveContainer
        score < 0L -> scores.negativeContainer to scores.onNegativeContainer
        else -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    Text(
        text = formatScore(score),
        modifier = Modifier.background(container, MaterialTheme.shapes.extraSmall).padding(horizontal = 3.dp),
        color = content,
        style = MaterialTheme.typography.labelMedium.scoreStyle(),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun dayContentDescription(
    date: LocalDate,
    jalaliDate: JalaliDate?,
    summary: CalendarDaySummary?,
    isMonthLoaded: Boolean,
    isToday: Boolean,
): String {
    val tradeDescription = when {
        !isMonthLoaded -> null
        summary == null -> stringResource(R.string.calendar_no_trades)
        else -> stringResource(R.string.calendar_day_score_description, summary.tradeCount, formatScore(summary.score))
    }
    return listOfNotNull(
        if (isToday) stringResource(R.string.calendar_today) else null,
        formatGregorianDate(date),
        jalaliDate?.let(::formatJalaliDate),
        tradeDescription,
    ).joinToString("، ")
}

private fun shortPersianWeekdayName(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.SATURDAY -> "ش"
    DayOfWeek.SUNDAY -> "ی"
    DayOfWeek.MONDAY -> "د"
    DayOfWeek.TUESDAY -> "س"
    DayOfWeek.WEDNESDAY -> "چ"
    DayOfWeek.THURSDAY -> "پ"
    DayOfWeek.FRIDAY -> "ج"
}

private fun fullPersianWeekdayName(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.SATURDAY -> "شنبه"
    DayOfWeek.SUNDAY -> "یکشنبه"
    DayOfWeek.MONDAY -> "دوشنبه"
    DayOfWeek.TUESDAY -> "سه‌شنبه"
    DayOfWeek.WEDNESDAY -> "چهارشنبه"
    DayOfWeek.THURSDAY -> "پنجشنبه"
    DayOfWeek.FRIDAY -> "جمعه"
}

private val GridColumnSpacing = 1.dp
private val WeeklyOutcomeWidth = 68.dp
