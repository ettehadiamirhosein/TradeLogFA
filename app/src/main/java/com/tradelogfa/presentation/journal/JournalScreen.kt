package com.tradelogfa.presentation.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.presentation.calendar.JalaliDate
import com.tradelogfa.presentation.calendar.formatGregorianDate
import com.tradelogfa.presentation.calendar.formatJalaliDate
import com.tradelogfa.presentation.calendar.formatScore

@Composable
fun JournalScreen(
    state: JournalUiState,
    jalaliDate: JalaliDate,
    onBack: () -> Unit,
    onResultTypeSelected: (FinalResultType) -> Unit,
    onLevelChanged: (String) -> Unit,
    onSubmitTrade: () -> Unit,
    onEditTrade: (SavedTrade) -> Unit,
    onCancelEdit: () -> Unit,
    onRequestDelete: (SavedTrade) -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    state.pendingDeleteTrade?.let { pendingTrade ->
        DeleteTradeDialog(
            trade = pendingTrade,
            isDeleting = state.isDeleting,
            errorMessage = state.deleteErrorMessage,
            onCancel = onCancelDelete,
            onConfirm = onConfirmDelete,
        )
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
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.journal_back))
            }
            JournalDateHeader(state, jalaliDate)
            JournalSummary(state)
            JournalLoadStatus(state)
            TradeList(
                trades = state.trades,
                actionsEnabled = !state.isOperationInProgress,
                onEditTrade = onEditTrade,
                onRequestDelete = onRequestDelete,
            )
            RegistrationForm(
                state = state,
                onResultTypeSelected = onResultTypeSelected,
                onLevelChanged = onLevelChanged,
                onSubmitTrade = onSubmitTrade,
                onCancelEdit = onCancelEdit,
            )
        }
    }
}

@Composable
private fun JournalDateHeader(
    state: JournalUiState,
    jalaliDate: JalaliDate,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.journal_screen_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = formatGregorianDate(state.date),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = formatJalaliDate(jalaliDate),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun JournalSummary(state: JournalUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SummaryValue(
                label = stringResource(R.string.journal_trade_count),
                value = state.tradeCount.toString(),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            SummaryValue(
                label = stringResource(R.string.journal_daily_score),
                value = formatScore(state.dailyScore),
                color = journalScoreColor(state.dailyScore),
            )
        }
    }
}

@Composable
private fun SummaryValue(
    label: String,
    value: String,
    color: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        Text(
            text = value,
            color = color,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
        )
    }
}

@Composable
private fun JournalLoadStatus(state: JournalUiState) {
    when {
        state.isLoading -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.journal_loading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        state.loadErrorMessage != null -> JournalMessageCard(
            title = stringResource(R.string.journal_load_error),
            message = state.loadErrorMessage,
            isError = true,
        )

        state.trades.isEmpty() -> JournalMessageCard(
            title = stringResource(R.string.journal_empty),
            message = formatGregorianDate(state.date),
            isError = false,
        )
    }
}

@Composable
private fun TradeList(
    trades: List<SavedTrade>,
    actionsEnabled: Boolean,
    onEditTrade: (SavedTrade) -> Unit,
    onRequestDelete: (SavedTrade) -> Unit,
) {
    if (trades.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.journal_trades_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        trades.forEach { savedTrade ->
            key(savedTrade.id.value) {
                TradeResultCard(
                    savedTrade = savedTrade,
                    actionsEnabled = actionsEnabled,
                    onEdit = { onEditTrade(savedTrade) },
                    onDelete = { onRequestDelete(savedTrade) },
                )
            }
        }
    }
}

@Composable
private fun TradeResultCard(
    savedTrade: SavedTrade,
    actionsEnabled: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val result = savedTrade.trade.finalResult
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = resultLabel(result.type, result.level),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatScore(result.score),
                    color = journalScoreColor(result.score),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onEdit, enabled = actionsEnabled) {
                    Text(stringResource(R.string.journal_edit))
                }
                TextButton(onClick = onDelete, enabled = actionsEnabled) {
                    Text(
                        text = stringResource(R.string.journal_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun RegistrationForm(
    state: JournalUiState,
    onResultTypeSelected: (FinalResultType) -> Unit,
    onLevelChanged: (String) -> Unit,
    onSubmitTrade: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(
                    if (state.isEditing) {
                        R.string.journal_edit_trade_title
                    } else {
                        R.string.journal_new_trade_title
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.journal_result_type),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
            )
            ResultTypeChips(
                selectedType = state.selectedResultType,
                enabled = !state.isOperationInProgress,
                onSelected = onResultTypeSelected,
            )
            if (state.requiresLevel) {
                OutlinedTextField(
                    value = state.levelInput,
                    onValueChange = onLevelChanged,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isOperationInProgress,
                    label = { Text(stringResource(R.string.journal_level)) },
                    supportingText = {
                        Text(
                            text = state.levelError
                                ?: stringResource(R.string.journal_level_hint),
                        )
                    },
                    isError = state.levelError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            }
            if (state.submissionErrorMessage != null) {
                JournalMessageCard(
                    title = stringResource(R.string.journal_submit_error),
                    message = state.submissionErrorMessage,
                    isError = true,
                )
            }
            Button(
                onClick = onSubmitTrade,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isOperationInProgress,
            ) {
                Text(
                    if (state.isSubmitting) {
                        stringResource(R.string.journal_submitting)
                    } else if (state.isEditing) {
                        stringResource(R.string.journal_save_changes)
                    } else {
                        stringResource(R.string.journal_submit)
                    },
                )
            }
            if (state.isEditing) {
                TextButton(
                    onClick = onCancelEdit,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isOperationInProgress,
                ) {
                    Text(stringResource(R.string.journal_cancel_edit))
                }
            }
        }
    }
}

@Composable
private fun DeleteTradeDialog(
    trade: SavedTrade,
    isDeleting: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {
            if (!isDeleting) onCancel()
        },
        title = { Text(stringResource(R.string.journal_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.journal_delete_message))
                Text(
                    text = resultLabel(
                        trade.trade.finalResult.type,
                        trade.trade.finalResult.level,
                    ),
                    fontWeight = FontWeight.Bold,
                )
                if (errorMessage != null) {
                    Text(
                        text = "${stringResource(R.string.journal_delete_error)}: $errorMessage",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !isDeleting) {
                Text(
                    text = if (isDeleting) {
                        stringResource(R.string.journal_deleting)
                    } else {
                        stringResource(R.string.journal_delete_confirm)
                    },
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !isDeleting) {
                Text(stringResource(R.string.journal_delete_cancel))
            }
        },
    )
}

@Composable
private fun ResultTypeChips(
    selectedType: FinalResultType,
    enabled: Boolean,
    onSelected: (FinalResultType) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ResultTypeChip(
                type = FinalResultType.TAKE_PROFIT,
                label = stringResource(R.string.journal_tp),
                selectedType = selectedType,
                enabled = enabled,
                onSelected = onSelected,
                modifier = Modifier.weight(1f),
            )
            ResultTypeChip(
                type = FinalResultType.STOP_LOSS,
                label = stringResource(R.string.journal_sl),
                selectedType = selectedType,
                enabled = enabled,
                onSelected = onSelected,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ResultTypeChip(
                type = FinalResultType.BREAK_EVEN,
                label = stringResource(R.string.journal_break_even),
                selectedType = selectedType,
                enabled = enabled,
                onSelected = onSelected,
                modifier = Modifier.weight(1f),
            )
            ResultTypeChip(
                type = FinalResultType.MANUAL_CLOSE,
                label = stringResource(R.string.journal_manual_close),
                selectedType = selectedType,
                enabled = enabled,
                onSelected = onSelected,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ResultTypeChip(
    type: FinalResultType,
    label: String,
    selectedType: FinalResultType,
    enabled: Boolean,
    onSelected: (FinalResultType) -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selectedType == type,
        onClick = { onSelected(type) },
        label = {
            Text(
                text = label,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        },
        modifier = modifier,
        enabled = enabled,
    )
}

@Composable
private fun JournalMessageCard(
    title: String,
    message: String,
    isError: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        ),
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
private fun journalScoreColor(score: Long): Color = when {
    score > 0L -> PositiveScore
    score < 0L -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun resultLabel(type: FinalResultType, level: Int?): String = when (type) {
    FinalResultType.TAKE_PROFIT -> "حد سود TP${checkNotNull(level)}"
    FinalResultType.STOP_LOSS -> "حد ضرر SL${checkNotNull(level)}"
    FinalResultType.BREAK_EVEN -> "سر‌به‌سر"
    FinalResultType.MANUAL_CLOSE -> "بستن دستی"
}

private val PositiveScore = Color(0xFF0A6842)
