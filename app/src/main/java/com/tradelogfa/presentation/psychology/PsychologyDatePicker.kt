package com.tradelogfa.presentation.psychology

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.presentation.calendar.CalendarMonthYearPicker
import com.tradelogfa.presentation.calendar.formatGregorianDate
import com.tradelogfa.presentation.calendar.formatGregorianMonth
import com.tradelogfa.presentation.calendar.toPersianDigits
import com.tradelogfa.presentation.components.PeriodStepper
import com.tradelogfa.presentation.components.TradeHeading
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PsychologyDatePicker(
    selectedDay: LocalDate,
    today: LocalDate,
    onSelectDay: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentMonth = YearMonth.from(today)
    var browsedMonth by rememberSaveable { mutableStateOf(YearMonth.from(selectedDay)) }
    var chooseMonth by rememberSaveable { mutableStateOf(false) }
    val month = browsedMonth.coerceAtMost(currentMonth)

    if (chooseMonth) {
        CalendarMonthYearPicker(
            initialMonth = month,
            currentMonth = currentMonth,
            latestMonth = currentMonth,
            onResult = { chosen ->
                if (chosen != null) browsedMonth = chosen
                chooseMonth = false
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { TradeHeading(stringResource(R.string.psychology_choose_date), MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PeriodStepper(
                    previousLabel = stringResource(R.string.previous_month),
                    nextLabel = stringResource(R.string.next_month),
                    onPrevious = if (month > YearMonth.from(LocalDate.MIN)) ({ browsedMonth = month.minusMonths(1) }) else null,
                    onNext = if (month < currentMonth) ({ browsedMonth = month.plusMonths(1) }) else null,
                ) {
                    OutlinedButton(
                        onClick = { chooseMonth = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(formatGregorianMonth(month), textAlign = TextAlign.Center)
                            Text(
                                stringResource(R.string.calendar_choose_month_year),
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                Text(stringResource(R.string.psychology_choose_day), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (number in 1..month.lengthOfMonth()) {
                        val date = month.atDay(number)
                        FilterChip(
                            selected = date == selectedDay,
                            enabled = date <= today,
                            onClick = { onSelectDay(date) },
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            label = {
                                Text(
                                    number.toPersianDigits(),
                                    modifier = Modifier.clearAndSetSemantics {
                                        contentDescription = formatGregorianDate(date)
                                    },
                                )
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.calendar_picker_cancel))
            }
        },
    )
}
