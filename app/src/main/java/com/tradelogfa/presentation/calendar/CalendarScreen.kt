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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.presentation.components.PeriodStepper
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
            Text(
                text = stringResource(R.string.calendar_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = CardDefaults.outlinedCardBorder(),
    ) {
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
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = displayedMonth,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "$chooseMonthLabel ▾",
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                        )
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
                }
                if (!state.isLoading && state.errorMessage == null && state.monthlyTradeCount > 0L) {
                    Text(
                        text = formatScore(state.monthlyScore),
                        modifier = Modifier.weight(1f, fill = false),
                        color = scoreColor(state.monthlyScore),
                        style = MaterialTheme.typography.titleLarge.scoreStyle(),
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
    Row(modifier = Modifier.fillMaxWidth()) {
        saturdayFirstWeekDays.forEach { dayOfWeek ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 32.dp)
                    .semantics {
                        contentDescription = fullPersianWeekdayName(dayOfWeek)
                    },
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
        val gridWidth = maxOf(maxWidth, 336.dp)
        val scroll = if (maxWidth < gridWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier
        Column(modifier = scroll.width(gridWidth), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WeekdayHeader()
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    week.forEach { date ->
                        val cell = Modifier.weight(1f).fillMaxHeight().heightIn(min = 68.dp)
                        if (date == null) {
                            Spacer(cell)
                        } else {
                            CalendarDayCell(
                                date = date,
                                jalaliDate = jalaliDates[date],
                                summary = state.daySummaries[date],
                                isMonthLoaded = !state.isLoading && state.errorMessage == null,
                                isSelected = state.selectedDate == date,
                                isToday = today == date,
                                onClick = { onSelectDay(date) },
                                modifier = cell,
                            )
                        }
                    }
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
    val palette = dayPalette(summary)
    val description = dayContentDescription(date, jalaliDate, summary, isMonthLoaded, isToday)

    Surface(
        onClick = onClick,
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            },
        shape = MaterialTheme.shapes.extraSmall,
        color = palette.containerColor,
        contentColor = palette.contentColor,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 2.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val marker = if (isToday) {
                Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
            } else {
                Modifier
            }
            Text(
                text = date.dayOfMonth.toString(),
                modifier = marker.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.titleMedium.scoreStyle(),
                color = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer else palette.contentColor,
            )
            if (jalaliDate != null) {
                Text(
                    text = formatCompactJalaliDate(jalaliDate),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
            }
            if (summary != null) {
                Text(
                    text = formatScore(summary.score),
                    color = palette.scoreColor,
                    style = MaterialTheme.typography.labelMedium.scoreStyle(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.selected_day_title),
                style = MaterialTheme.typography.labelMedium,
            )
            Text(formatGregorianDate(date), style = MaterialTheme.typography.titleSmall)
            if (jalaliDate != null) {
                Text(formatJalaliDate(jalaliDate), style = MaterialTheme.typography.bodySmall)
            }
            if (!state.isLoading && state.errorMessage == null) {
                if (summary == null) {
                    Text(stringResource(R.string.selected_day_no_trades), style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(
                        text = stringResource(R.string.calendar_day_score_description, summary.tradeCount, formatScore(summary.score)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scoreColor(summary.score),
                    )
                }
            }
            TextButton(onClick = onOpenDay, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.calendar_open_selected_day))
            }
        }
    }
}

@Composable
private fun dayPalette(summary: CalendarDaySummary?): DayPalette = with(MaterialTheme.tradeLogSemanticColors) {
    when {
        summary == null -> DayPalette(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            scoreColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        summary.score > 0L -> DayPalette(
            containerColor = positiveContainer,
            contentColor = onPositiveContainer,
            scoreColor = onPositiveContainer,
        )

        summary.score < 0L -> DayPalette(
            containerColor = negativeContainer,
            contentColor = onNegativeContainer,
            scoreColor = onNegativeContainer,
        )

        else -> DayPalette(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            scoreColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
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

private data class DayPalette(
    val containerColor: Color,
    val contentColor: Color,
    val scoreColor: Color,
)
