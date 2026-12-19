package com.tradelogfa.presentation.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.scoring.DashboardPeriod
import com.tradelogfa.presentation.calendar.CalendarMonthYearPicker
import com.tradelogfa.presentation.calendar.JalaliDateConverter
import com.tradelogfa.presentation.calendar.formatGregorianMonth
import com.tradelogfa.presentation.components.PeriodStepper
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.components.TradePanel
import com.tradelogfa.presentation.components.toLocalizedIntOrNull
import com.tradelogfa.presentation.theme.scoreStyle
import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth

@Composable
internal fun DashboardHistoricalPeriodControls(
    state: DashboardUiState,
    converter: JalaliDateConverter,
    onStep: (DashboardPeriodStep) -> Unit,
    onSelectDate: (DashboardPeriod, LocalDate) -> Unit,
    onCurrent: () -> Unit,
) {
    val period = state.period
    if (period != DashboardPeriod.WEEKLY && period != DashboardPeriod.MONTHLY) return
    val navigation = state.periodNavigation ?: return
    val weekly = period == DashboardPeriod.WEEKLY
    val historical = state.historicalAnchor != null
    val chooseLabel = stringResource(
        if (weekly) R.string.dashboard_choose_week_date else R.string.calendar_choose_month_year,
    )
    var pickerOpen by rememberSaveable(period) { mutableStateOf(false) }

    TradePanel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PeriodStepper(
                previousLabel = stringResource(if (weekly) R.string.dashboard_previous_week else R.string.previous_month),
                nextLabel = stringResource(if (weekly) R.string.dashboard_next_week else R.string.next_month),
                onPrevious = if (navigation.hasPrevious) ({ onStep(DashboardPeriodStep.PREVIOUS) }) else null,
                onNext = if (navigation.hasNext) ({ onStep(DashboardPeriodStep.NEXT) }) else null,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!weekly) {
                        Text(
                            formatGregorianMonth(YearMonth.from(navigation.range.start)),
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Text(
                        stringResource(periodModeLabel(historical)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            DashboardRange(navigation.range, converter)
            OutlinedButton(
                onClick = { pickerOpen = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(chooseLabel) }
            if (historical) {
                TextButton(onClick = onCurrent, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.dashboard_return_current_period))
                }
            }
        }
    }

    if (pickerOpen) {
        if (weekly) {
            DashboardWeekDateDialog(
                initialDate = state.historicalAnchor ?: navigation.range.endInclusive,
                today = state.today,
                onDismiss = { pickerOpen = false },
                onConfirm = { date ->
                    onSelectDate(period, date)
                    pickerOpen = false
                },
            )
        } else {
            val currentMonth = YearMonth.from(state.today)
            CalendarMonthYearPicker(
                initialMonth = YearMonth.from(navigation.range.start),
                currentMonth = currentMonth,
                latestMonth = currentMonth,
                onResult = { month ->
                    if (month != null) onSelectDate(period, month.atDay(1))
                    pickerOpen = false
                },
            )
        }
    }
}

@Composable
private fun DashboardWeekDateDialog(
    initialDate: LocalDate,
    today: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    var year by rememberSaveable(initialDate) { mutableStateOf(initialDate.year.toString()) }
    var month by rememberSaveable(initialDate) { mutableStateOf(initialDate.monthValue.toString()) }
    var day by rememberSaveable(initialDate) { mutableStateOf(initialDate.dayOfMonth.toString()) }
    var showError by rememberSaveable(initialDate) { mutableStateOf(false) }
    val hint = if (showError) weekDateIssue(today, year, month, day) else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { TradeHeading(stringResource(R.string.dashboard_choose_week_date)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnalyticsNote(R.string.dashboard_week_date_instruction)
                WeekDateField(year, R.string.calendar_year_label, hint != null, Modifier.fillMaxWidth()) {
                    year = it
                    showError = false
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeekDateField(month, R.string.dashboard_gregorian_month_number, hint != null, Modifier.weight(1f)) {
                        month = it
                        showError = false
                    }
                    WeekDateField(day, R.string.dashboard_gregorian_day_number, hint != null, Modifier.weight(1f)) {
                        day = it
                        showError = false
                    }
                }
                if (hint != null) {
                    Text(
                        stringResource(hint.message),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val date = parseDashboardDate(year, month, day)
                    if (date != null && DashboardPeriod.WEEKLY.dateIssue(today, date) == null) onConfirm(date)
                    else showError = true
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.calendar_picker_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.calendar_picker_cancel))
            }
        },
    )
}

@Composable
private fun WeekDateField(value: String, label: Int, isError: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        modifier = modifier,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.scoreStyle(),
    )
}

internal fun parseDashboardDate(year: String, month: String, day: String): LocalDate? {
    val y = year.replace('−', '-').toLocalizedIntOrNull() ?: return null
    val m = month.toLocalizedIntOrNull() ?: return null
    val d = day.toLocalizedIntOrNull() ?: return null
    return try {
        LocalDate.of(y, m, d)
    } catch (_: DateTimeException) {
        null
    }
}

private fun weekDateIssue(today: LocalDate, year: String, month: String, day: String): DashboardPeriodDateIssue? {
    val date = parseDashboardDate(year, month, day) ?: return DashboardPeriodDateIssue.INVALID
    return DashboardPeriod.WEEKLY.dateIssue(today, date)
}

internal val DashboardPeriodDateIssue.message: Int get() = when (this) {
    DashboardPeriodDateIssue.INVALID -> R.string.dashboard_week_invalid_date
    DashboardPeriodDateIssue.WEEKEND -> R.string.dashboard_week_weekend_date
    DashboardPeriodDateIssue.FUTURE -> R.string.dashboard_week_future_date
}

internal fun periodModeLabel(historical: Boolean): Int =
    if (historical) R.string.dashboard_historical_period else R.string.dashboard_current_period
