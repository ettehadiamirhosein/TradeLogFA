package com.tradelogfa.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import java.time.Year
import java.time.YearMonth

@Composable
internal fun CalendarMonthYearPicker(
    initialMonth: YearMonth,
    onResult: (YearMonth?) -> Unit,
) {
    var draftMonthValue by rememberSaveable(initialMonth) {
        mutableStateOf(initialMonth.monthValue)
    }
    var draftYearInput by rememberSaveable(initialMonth) {
        mutableStateOf(initialMonth.year.toString())
    }
    val draft = MonthYearPickerDraft(
        initialMonth = initialMonth,
        monthValue = draftMonthValue,
        yearInput = draftYearInput,
    )
    val confirmedMonth = draft.confirmedMonthOrNull()

    AlertDialog(
        onDismissRequest = {
            onResult(draft.result(MonthYearPickerAction.CANCEL))
        },
        title = {
            Text(stringResource(R.string.calendar_month_year_picker_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = draftYearInput,
                    onValueChange = { draftYearInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.calendar_year_label)) },
                    supportingText = if (confirmedMonth == null) {
                        { Text(stringResource(R.string.calendar_year_invalid)) }
                    } else {
                        null
                    },
                    isError = confirmedMonth == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                persianGregorianMonthNames.chunked(MONTH_COLUMNS).forEach { monthNames ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        monthNames.forEach { monthName ->
                            val monthValue = persianGregorianMonthNames.indexOf(monthName) + 1
                            FilterChip(
                                selected = draftMonthValue == monthValue,
                                onClick = { draftMonthValue = monthValue },
                                label = {
                                    Text(
                                        text = monthName,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onResult(draft.result(MonthYearPickerAction.CONFIRM))
                },
                enabled = confirmedMonth != null,
            ) {
                Text(stringResource(R.string.calendar_picker_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onResult(draft.result(MonthYearPickerAction.CANCEL))
                },
            ) {
                Text(stringResource(R.string.calendar_picker_cancel))
            }
        },
    )
}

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

    fun result(action: MonthYearPickerAction): YearMonth? = when (action) {
        MonthYearPickerAction.CONFIRM -> confirmedMonthOrNull()
        MonthYearPickerAction.CANCEL -> null
    }
}

internal enum class MonthYearPickerAction {
    CONFIRM,
    CANCEL,
}

private fun String.toGregorianYearOrNull(): Int? {
    val normalized = trim().map { character ->
        when (character) {
            in '۰'..'۹' -> '0' + (character - '۰')
            in '٠'..'٩' -> '0' + (character - '٠')
            else -> character
        }
    }.joinToString(separator = "")
    val year = normalized.toIntOrNull() ?: return null
    return year.takeIf { it in Year.MIN_VALUE..Year.MAX_VALUE }
}

private const val MONTH_COLUMNS = 3
