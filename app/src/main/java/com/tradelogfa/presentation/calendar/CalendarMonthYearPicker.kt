package com.tradelogfa.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.presentation.components.PeriodStepper
import com.tradelogfa.presentation.components.toLocalizedIntOrNull
import java.time.Year
import java.time.YearMonth
import androidx.compose.foundation.layout.padding

@Composable
internal fun CalendarMonthYearPicker(
    initialMonth: YearMonth,
    currentMonth: YearMonth,
    onResult: (YearMonth?) -> Unit,
) {
    var draft by rememberSaveable(initialMonth, stateSaver = monthYearDraftSaver) {
        mutableStateOf(MonthYearPickerDraft(initialMonth))
    }
    val confirmedMonth = draft.confirmedMonthOrNull()
    val previousYear = draft.steppedYear(-1)
    val nextYear = draft.steppedYear(1)

    AlertDialog(
        onDismissRequest = {
            onResult(draft.result(MonthYearPickerAction.CANCEL))
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(
                text = stringResource(R.string.calendar_month_year_picker_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PeriodStepper(
                    previousLabel = stringResource(R.string.calendar_year_previous),
                    nextLabel = stringResource(R.string.calendar_year_next),
                    onPrevious = previousYear?.let { year -> { draft = draft.copy(yearInput = year.toString()) } },
                    onNext = nextYear?.let { year -> { draft = draft.copy(yearInput = year.toString()) } },
                ) {
                    OutlinedTextField(
                        value = draft.yearInput,
                        onValueChange = { draft = draft.copy(yearInput = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.calendar_year_label)) },
                        isError = confirmedMonth == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            textDirection = TextDirection.Ltr,
                            textAlign = TextAlign.Center,
                        ),
                        singleLine = true,
                    )
                }
                if (confirmedMonth == null) {
                    Text(
                        stringResource(R.string.calendar_year_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                MonthChoices(draft.monthValue, onSelect = { draft = draft.copy(monthValue = it) })
                if (confirmedMonth != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.calendar_picker_preview, formatGregorianMonth(confirmedMonth)),
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                TextButton(
                    onClick = { draft = draft.withMonth(currentMonth) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.calendar_picker_current_month))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onResult(draft.result(MonthYearPickerAction.CONFIRM))
                },
                enabled = confirmedMonth != null,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.small,
            ) {
                Text(stringResource(R.string.calendar_picker_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onResult(draft.result(MonthYearPickerAction.CANCEL))
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.calendar_picker_cancel))
            }
        },
    )
}

@Composable
private fun MonthChoices(selectedMonth: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 240.dp || LocalDensity.current.fontScale >= 1.4f) 2 else 3
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..12).chunked(columns).forEach { monthValues ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    monthValues.forEach { month ->
                        val selected = selectedMonth == month
                        FilterChip(
                            selected = selected,
                            onClick = { onSelect(month) },
                            label = {
                                Text(
                                    text = persianGregorianMonthNames[month - 1],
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

private val monthYearDraftSaver = listSaver<MonthYearPickerDraft, Any>(
    save = { listOf(it.initialMonth.year, it.initialMonth.monthValue, it.monthValue, it.yearInput) },
    restore = {
        MonthYearPickerDraft(
            initialMonth = YearMonth.of(it[0] as Int, it[1] as Int),
            monthValue = it[2] as Int,
            yearInput = it[3] as String,
        )
    },
)

internal data class MonthYearPickerDraft(
    val initialMonth: YearMonth,
    val monthValue: Int = initialMonth.monthValue,
    val yearInput: String = initialMonth.year.toString(),
) {
    init {
        require(monthValue in 1..12) { "Month must be between 1 and 12" }
    }

    fun confirmedMonthOrNull(): YearMonth? {
        val year = yearInput.toGregorianYearOrNull() ?: return null
        return YearMonth.of(year, monthValue)
    }

    fun steppedYear(offset: Int): Int? {
        val year = yearInput.toGregorianYearOrNull() ?: return null
        return (year.toLong() + offset).takeIf { it in Year.MIN_VALUE.toLong()..Year.MAX_VALUE.toLong() }
            ?.toInt()
    }

    fun withMonth(month: YearMonth): MonthYearPickerDraft =
        copy(monthValue = month.monthValue, yearInput = month.year.toString())

    fun result(action: MonthYearPickerAction): YearMonth? = when (action) {
        MonthYearPickerAction.CONFIRM -> confirmedMonthOrNull()
        MonthYearPickerAction.CANCEL -> null
    }
}

internal enum class MonthYearPickerAction {
    CONFIRM,
    CANCEL,
}

private fun String.toGregorianYearOrNull(): Int? =
    replace('−', '-').toLocalizedIntOrNull()?.takeIf { it in Year.MIN_VALUE..Year.MAX_VALUE }
