package com.tradelogfa.presentation.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tradelogfa.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen(
    state: CalendarUiState,
    jalaliDateConverter: JalaliDateConverter,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMonthYearPicker by rememberSaveable { mutableStateOf(false) }
    val weeks = remember(state.selectedMonth) { calendarWeeks(state.selectedMonth) }
    val jalaliDates = remember(state.selectedMonth, jalaliDateConverter) {
        weeks.flatten()
            .filterNotNull()
            .associateWith(jalaliDateConverter::convert)
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CalendarHeading()
            MonthSummaryCard(
                state = state,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                onChooseMonth = { showMonthYearPicker = true },
            )
            CalendarStatus(state)
            WeekdayHeader()
            CalendarMonthGrid(
                weeks = weeks,
                jalaliDates = jalaliDates,
                state = state,
                onSelectDay = onSelectDay,
            )
            SelectedDaySummary(
                state = state,
                jalaliDate = state.selectedDate?.let(jalaliDates::get),
            )
            Text(
                text = stringResource(R.string.calendar_date_legend),
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
    }

    if (showMonthYearPicker) {
        CalendarMonthYearPicker(
            initialMonth = state.selectedMonth,
            onResult = { month ->
                showMonthYearPicker = false
                if (month != null) onSelectMonth(month)
            },
        )
    }
}

@Composable
private fun CalendarHeading() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.calendar_title),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.calendar_subtitle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun MonthSummaryCard(
    state: CalendarUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onChooseMonth: () -> Unit,
) {
    val displayedMonth = formatGregorianMonth(state.selectedMonth)
    val chooseMonthLabel = stringResource(R.string.calendar_choose_month_year)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onPreviousMonth) {
                    Text(stringResource(R.string.previous_month))
                }
                TextButton(
                    onClick = onChooseMonth,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "$chooseMonthLabel، $displayedMonth"
                        },
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = displayedMonth,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                        Text(
                            text = chooseMonthLabel,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
                TextButton(onClick = onNextMonth) {
                    Text(stringResource(R.string.next_month))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.month_score),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = if (state.isLoading) "…" else formatScore(state.monthlyScore),
                    color = scoreColor(state.monthlyScore),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }
}

@Composable
private fun CalendarStatus(state: CalendarUiState) {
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

        state.errorMessage != null -> StatusCard(
            title = stringResource(R.string.calendar_error_title),
            message = state.errorMessage,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )

        state.daySummaries.isEmpty() -> StatusCard(
            title = stringResource(R.string.calendar_empty_month),
            message = formatGregorianMonth(state.selectedMonth),
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusCard(
    title: String,
    message: String,
    containerColor: Color,
    contentColor: Color,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(text = message, style = MaterialTheme.typography.bodySmall)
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
                    .height(34.dp)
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
    jalaliDates: Map<LocalDate, JalaliDate>,
    state: CalendarUiState,
    onSelectDay: (LocalDate) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        weeks.forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    if (date == null) {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .height(DAY_CELL_HEIGHT),
                        )
                    } else {
                        CalendarDayCell(
                            date = date,
                            jalaliDate = checkNotNull(jalaliDates[date]),
                            summary = state.daySummaries[date],
                            isSelected = state.selectedDate == date,
                            onClick = { onSelectDay(date) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    jalaliDate: JalaliDate,
    summary: CalendarDaySummary?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = dayPalette(summary)
    val description = dayContentDescription(date, jalaliDate, summary, isSelected)

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(DAY_CELL_HEIGHT)
            .padding(1.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            },
        shape = RoundedCornerShape(12.dp),
        color = palette.containerColor,
        contentColor = palette.contentColor,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        shadowElevation = if (isSelected) 2.dp else 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                )
                Text(
                    text = formatCompactJalaliDate(jalaliDate),
                    color = palette.contentColor.copy(alpha = 0.72f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            if (summary == null) {
                Spacer(modifier = Modifier.height(20.dp))
            } else {
                Text(
                    text = formatScore(summary.score),
                    color = palette.scoreColor,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
            }
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primary,
                    ) {}
                }
            } else {
                Spacer(modifier = Modifier.height(5.dp))
            }
        }
    }
}

@Composable
private fun SelectedDaySummary(
    state: CalendarUiState,
    jalaliDate: JalaliDate?,
) {
    val selectedDate = state.selectedDate
    val summary = selectedDate?.let(state.daySummaries::get)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.selected_day_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            when {
                selectedDate == null -> Text(
                    text = stringResource(R.string.select_day_prompt),
                    style = MaterialTheme.typography.bodyMedium,
                )

                summary == null -> {
                    Text(
                        text = formatGregorianDate(selectedDate),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = checkNotNull(jalaliDate).let(::formatJalaliDate),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = stringResource(R.string.selected_day_no_trades),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                else -> {
                    Text(
                        text = formatGregorianDate(selectedDate),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = checkNotNull(jalaliDate).let(::formatJalaliDate),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.trade_count_format, summary.tradeCount),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.day_score),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(
                                text = formatScore(summary.score),
                                color = scoreColor(summary.score),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun dayPalette(summary: CalendarDaySummary?): DayPalette = when {
    summary == null -> DayPalette(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scoreColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    summary.score > 0L -> DayPalette(
        containerColor = PositiveContainer,
        contentColor = PositiveContent,
        scoreColor = PositiveContent,
    )

    summary.score < 0L -> DayPalette(
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        scoreColor = MaterialTheme.colorScheme.error,
    )

    else -> DayPalette(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        scoreColor = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}

@Composable
private fun scoreColor(score: Long): Color = when {
    score > 0L -> PositiveContent
    score < 0L -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun dayContentDescription(
    date: LocalDate,
    jalaliDate: JalaliDate,
    summary: CalendarDaySummary?,
    isSelected: Boolean,
): String {
    val tradeDescription = when {
        summary == null -> "بدون معامله"
        summary.score > 0L -> "${summary.tradeCount} معامله، امتیاز مثبت ${summary.score}"
        summary.score < 0L -> "${summary.tradeCount} معامله، امتیاز منفی ${summary.score.toString().removePrefix("-")}"
        else -> "${summary.tradeCount} معامله، امتیاز صفر"
    }
    val selectedDescription = if (isSelected) "، انتخاب‌شده" else ""
    return "${formatGregorianDate(date)}، ${formatJalaliDate(jalaliDate)}، " +
        "$tradeDescription$selectedDescription"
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

private val PositiveContainer = Color(0xFFD9F6E6)
private val PositiveContent = Color(0xFF0A6842)
private val DAY_CELL_HEIGHT = 82.dp
