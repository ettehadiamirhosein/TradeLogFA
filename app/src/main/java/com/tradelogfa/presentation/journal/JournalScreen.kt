package com.tradelogfa.presentation.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.presentation.calendar.JalaliDate
import com.tradelogfa.presentation.calendar.formatGregorianDate
import com.tradelogfa.presentation.calendar.formatJalaliDate
import com.tradelogfa.presentation.calendar.formatScore
import com.tradelogfa.presentation.components.PeriodStepper
import com.tradelogfa.presentation.theme.scoreColor
import com.tradelogfa.presentation.theme.scoreStyle

@Composable
internal fun JournalScreen(
    state: JournalUiState,
    jalaliDate: JalaliDate?,
    backLabel: String,
    onBack: () -> Unit,
    onPreviousDay: (() -> Unit)?,
    onNextDay: (() -> Unit)?,
    onStartCreating: () -> Unit,
    onEditTrade: (SavedTrade) -> Unit,
    onRequestDelete: (SavedTrade) -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onRetry: () -> Unit,
    onWriteSuccessShown: (JournalWriteSuccess) -> Unit,
    editorActions: TradeEditorActions,
    loadImage: JournalImageLoader,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var viewedId by remember { mutableStateOf<TradeId?>(null) }
    val success = state.writeSuccess
    val successMessage = when (success) {
        JournalWriteSuccess.CREATED -> stringResource(R.string.journal_created_notice)
        JournalWriteSuccess.UPDATED -> stringResource(R.string.journal_updated_notice)
        JournalWriteSuccess.DELETED -> stringResource(R.string.journal_deleted_notice)
        null -> null
    }
    LaunchedEffect(success) {
        if (success != null && successMessage != null) {
            snackbarHostState.showSnackbar(successMessage)
            onWriteSuccessShown(success)
        }
    }

    state.pendingDeleteTrade?.let { pendingTrade ->
        DeleteTradeDialog(
            trade = pendingTrade,
            isDeleting = state.isDeleting,
            errorMessage = state.deleteErrorMessage,
            onCancel = onCancelDelete,
            onConfirm = onConfirmDelete,
        )
    }

    if (state.isEditorOpen && state.pendingDeleteTrade == null) {
        AdvancedTradeEditor(state, jalaliDate, editorActions, loadImage)
    } else if (state.pendingDeleteTrade == null) {
        state.trades.firstOrNull { it.id == viewedId }?.let { trade ->
            TradeDetailsView(trade, loadImage, onClose = { viewedId = null })
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { insets ->
        Box(
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = onBack,
                            enabled = state.canNavigate,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(backLabel) }
                        Text(
                            stringResource(R.string.journal_screen_title),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                }
                item { JournalDateHeader(state, jalaliDate, onPreviousDay, onNextDay) }
                item {
                    Button(
                        onClick = onStartCreating,
                        enabled = state.canNavigate,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.small,
                    ) { Text(stringResource(R.string.journal_add_title)) }
                }
                if (state.isLoading || state.loadErrorMessage != null || state.trades.isEmpty()) {
                    item { JournalLoadStatus(state, onRetry) }
                } else {
                    item {
                        Text(
                            stringResource(R.string.journal_trades_title),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    items(state.trades, key = { it.id.value }) { trade ->
                        TradeResultCard(
                            savedTrade = trade,
                            actionsEnabled = state.canNavigate,
                            onRead = { viewedId = trade.id },
                            onEdit = { onEditTrade(trade) },
                            onDelete = { onRequestDelete(trade) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JournalDateHeader(
    state: JournalUiState,
    jalaliDate: JalaliDate?,
    onPreviousDay: (() -> Unit)?,
    onNextDay: (() -> Unit)?,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PeriodStepper(
                previousLabel = stringResource(R.string.journal_previous_day),
                nextLabel = stringResource(R.string.journal_next_day),
                onPrevious = onPreviousDay.takeIf { state.canNavigate },
                onNext = onNextDay.takeIf { state.canNavigate },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatGregorianDate(state.date),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    if (jalaliDate != null) {
                        Text(
                            text = formatJalaliDate(jalaliDate),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            if (!state.isLoading && state.loadErrorMessage == null && state.tradeCount > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                JournalSummary(state)
            }
        }
    }
}

@Composable
private fun JournalSummary(state: JournalUiState) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SummaryValue(
            label = stringResource(R.string.journal_trade_count),
            value = state.tradeCount.toString(),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        SummaryValue(
            label = stringResource(R.string.journal_daily_score),
            value = formatScore(state.dailyScore),
            color = scoreColor(state.dailyScore),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SummaryValue(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier,
) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            color = color,
            style = MaterialTheme.typography.headlineSmall.scoreStyle(),
        )
    }
}

@Composable
private fun JournalLoadStatus(state: JournalUiState, onRetry: () -> Unit) {
    when {
        state.isLoading -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.journal_loading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        state.loadErrorMessage != null -> JournalMessageCard(
            title = stringResource(R.string.journal_load_error),
            isError = true,
            onRetry = onRetry.takeUnless { state.isOperationInProgress },
        )

        state.trades.isEmpty() -> JournalMessageCard(
            title = stringResource(R.string.journal_empty),
            message = stringResource(R.string.journal_no_trades_hint),
            isError = false,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TradeResultCard(
    savedTrade: SavedTrade,
    actionsEnabled: Boolean,
    onRead: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val result = savedTrade.trade.finalResult
    val accent = scoreColor(result.score)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(4.dp).heightIn(min = 24.dp).clip(RoundedCornerShape(2.dp)).background(accent))
                Text(
                    text = tradeResultLabel(result.type, result.level),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = formatScore(result.score),
                    color = accent,
                    style = MaterialTheme.typography.titleLarge.scoreStyle(),
                )
            }
            TradeContextSummary(savedTrade.trade.details)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            ) {
                TextButton(onClick = onRead, enabled = actionsEnabled, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.trade_detail_action))
                }
                TextButton(onClick = onEdit, enabled = actionsEnabled, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.journal_edit))
                }
                TextButton(
                    onClick = onDelete,
                    enabled = actionsEnabled,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.journal_delete))
                }
            }
        }
    }
}

@Composable
internal fun LevelField(
    state: JournalUiState,
    onLevelChanged: (String) -> Unit,
    onLevelStepped: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LevelStepButton(
                glyph = "+",
                label = stringResource(R.string.journal_level_increase),
                enabled = enabled && state.steppedLevel(1) != null,
                onClick = { onLevelStepped(1) },
            )
            OutlinedTextField(
                value = state.levelInput,
                onValueChange = onLevelChanged,
                modifier = Modifier.weight(1f),
                enabled = enabled,
                label = { Text(stringResource(R.string.journal_level)) },
                isError = state.levelError != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = MaterialTheme.typography.bodyLarge.scoreStyle().copy(textAlign = TextAlign.Center),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
            )
            LevelStepButton(
                glyph = "−",
                label = stringResource(R.string.journal_level_decrease),
                enabled = enabled && state.steppedLevel(-1) != null,
                onClick = { onLevelStepped(-1) },
            )
        }
        Text(
            text = state.levelError ?: stringResource(R.string.journal_level_hint),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (state.levelError == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun LevelStepButton(glyph: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp).semantics { contentDescription = label },
        shape = MaterialTheme.shapes.small,
    ) {
        Text(glyph, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge.scoreStyle())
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
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(R.string.journal_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.journal_delete_message))
                Text(
                    text = tradeResultLabel(
                        trade.trade.finalResult.type,
                        trade.trade.finalResult.level,
                    ),
                    fontWeight = FontWeight.Bold,
                )
                if (errorMessage != null) {
                    Text(
                        text = stringResource(R.string.journal_delete_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isDeleting,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(
                    text = if (isDeleting) stringResource(R.string.journal_deleting) else stringResource(R.string.journal_delete_confirm),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !isDeleting, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.journal_delete_cancel))
            }
        },
    )
}

@Composable
internal fun ResultTypeChips(
    selectedType: FinalResultType,
    enabled: Boolean,
    onSelected: (FinalResultType) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ResultTypeChip(
                type = FinalResultType.BREAK_EVEN,
                label = stringResource(R.string.trade_outcome_be),
                selectedType = selectedType,
                enabled = enabled,
                onSelected = onSelected,
                modifier = Modifier.weight(1f),
            )
            ResultTypeChip(
                type = FinalResultType.MANUAL_CLOSE,
                label = stringResource(R.string.trade_outcome_mc),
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
            )
        },
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
    )
}

@Composable
private fun JournalMessageCard(
    title: String,
    isError: Boolean,
    message: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (message != null) Text(message, style = MaterialTheme.typography.bodyMedium)
            if (onRetry != null) {
                TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}

@Composable
internal fun tradeResultLabel(type: FinalResultType, level: Int?): String = when (type) {
    FinalResultType.TAKE_PROFIT -> stringResource(R.string.journal_tp_with_level, checkNotNull(level))
    FinalResultType.STOP_LOSS -> stringResource(R.string.journal_sl_with_level, checkNotNull(level))
    FinalResultType.BREAK_EVEN -> stringResource(R.string.journal_break_even)
    FinalResultType.MANUAL_CLOSE -> stringResource(R.string.journal_manual_close)
}
