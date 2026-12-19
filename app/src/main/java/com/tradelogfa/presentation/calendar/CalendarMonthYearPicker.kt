package com.tradelogfa.presentation.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.presentation.components.PeriodStepper
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.components.TradePanel
import com.tradelogfa.presentation.components.toLocalizedIntOrNull
import java.time.Year
import java.time.YearMonth

@Composable
internal fun CalendarMonthYearPicker(
    initialMonth: YearMonth,
    currentMonth: YearMonth,
    latestMonth: YearMonth? = null,
    onResult: (YearMonth?) -> Unit,
) {
    var draft by rememberSaveable(initialMonth, stateSaver = monthYearDraftSaver) {
        mutableStateOf(MonthYearPickerDraft(initialMonth))
    }
    val confirmedMonth = draft.confirmedMonthOrNull()
    val afterLatest = latestMonth != null && confirmedMonth != null && confirmedMonth > latestMonth
    val previousYear = draft.steppedYear(-1)
    val nextYear = draft.steppedYear(1)

    AlertDialog(
        onDismissRequest = {
            onResult(draft.result(MonthYearPickerAction.CANCEL))
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            TradeHeading(stringResource(R.string.calendar_month_year_picker_title), MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        shape = MaterialTheme.shapes.small,
                    )
                }
                if (confirmedMonth == null) {
                    Text(
                        stringResource(R.string.calendar_year_invalid),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (afterLatest) {
                    Text(
                        stringResource(R.string.calendar_picker_future_month),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (confirmedMonth != null) {
                    TradePanel(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            text = stringResource(R.string.calendar_picker_preview, formatGregorianMonth(confirmedMonth)),
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                TradeHeading(stringResource(R.string.calendar_gregorian_months), MaterialTheme.typography.titleSmall)
                MonthChoices(draft.monthValue, onSelect = { draft = draft.copy(monthValue = it) })
                OutlinedButton(
                    onClick = { draft = draft.withMonth(currentMonth) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small,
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
                enabled = confirmedMonth != null && !afterLatest,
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
        val columns = if (maxWidth < 224.dp || LocalDensity.current.fontScale >= 1.3f) 2 else 3
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..12).chunked(columns).forEach { monthValues ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    monthValues.forEach { month ->
                        val selected = selectedMonth == month
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small,
                            color = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
                            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
                            border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .selectable(selected, role = Role.RadioButton, onClick = { onSelect(month) })
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = persianGregorianMonthNames[month - 1],
                                    textAlign = TextAlign.Center,
                                    style = if (selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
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
