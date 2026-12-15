package com.tradelogfa.presentation.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.presentation.calendar.JalaliDate
import com.tradelogfa.presentation.calendar.formatGregorianDate
import com.tradelogfa.presentation.calendar.formatJalaliDate
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.theme.scoreStyle

internal data class TradeEditorActions(
    val updateDraft: (TradeDraft.() -> TradeDraft) -> Unit,
    val selectResult: (FinalResultType) -> Unit,
    val updateLevel: (String) -> Unit,
    val stepLevel: (Int) -> Unit,
    val pickPhoto: (() -> Unit)?,
    val submit: () -> Unit,
    val cancel: () -> Unit,
    val keepEditing: () -> Unit,
    val discard: () -> Unit,
)

@Composable
internal fun AdvancedTradeEditor(
    state: JournalUiState,
    jalaliDate: JalaliDate?,
    actions: TradeEditorActions,
    loadImage: JournalImageLoader,
) {
    val editor = state.editor ?: return
    val draft = editor.draft
    val enabled = !state.isOperationInProgress && !state.showDiscardConfirmation
    JournalTradeModal(onClose = actions.cancel, canClose = enabled) {
        val focus = LocalFocusManager.current
        val outcomeRequester = remember { BringIntoViewRequester() }
        val symbolRequester = remember { BringIntoViewRequester() }
        val timeframeRequester = remember { BringIntoViewRequester() }
        LaunchedEffect(state.levelError, state.symbolRequired, state.invalidTimeframe) {
            when {
                state.levelError != null -> outcomeRequester.bringIntoView()
                state.symbolRequired -> symbolRequester.bringIntoView()
                state.invalidTimeframe -> timeframeRequester.bringIntoView()
            }
        }
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TradeHeading(
                    stringResource(if (state.isEditing) R.string.journal_edit_trade_title else R.string.journal_add_title),
                    MaterialTheme.typography.headlineLarge,
                )
                Text(formatGregorianDate(state.date), style = MaterialTheme.typography.bodyMedium)
                if (jalaliDate != null) {
                    Text(formatJalaliDate(jalaliDate), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            JournalTradeSection(R.string.journal_result_type) {
                ResultTypeChips(state.selectedResultType, enabled, actions.selectResult)
                if (state.requiresLevel) {
                    LevelField(
                        state, actions.updateLevel, actions.stepLevel,
                        modifier = Modifier.bringIntoViewRequester(outcomeRequester), enabled = enabled,
                    )
                }
            }
            JournalTradeSection(R.string.trade_context_title) {
                SymbolField(
                    value = draft.symbol,
                    enabled = enabled,
                    errorMessage = when {
                        state.symbolRequired -> stringResource(R.string.trade_symbol_required)
                        draft.isSymbolTooLong -> stringResource(R.string.trade_text_limit, TradeDetails.MAX_SYMBOL_LENGTH)
                        else -> null
                    },
                    onChange = { symbol -> actions.updateDraft { copy(symbol = symbol) } },
                    modifier = Modifier.bringIntoViewRequester(symbolRequester),
                )
                Text(stringResource(R.string.trade_direction), style = MaterialTheme.typography.titleSmall)
                TradeChoices(
                    TradeDirection.entries, enabled, { it == draft.direction }, { stringResource(it.label) },
                ) { direction -> actions.updateDraft { copy(direction = direction.takeUnless { it == this.direction }) } }
                OutlinedTextField(
                    value = draft.timeframeInput,
                    onValueChange = { minutes -> actions.updateDraft { copy(timeframeInput = minutes) } },
                    label = { Text(stringResource(R.string.trade_timeframe)) },
                    supportingText = if (state.invalidTimeframe) {
                        { Text(stringResource(R.string.trade_timeframe_error)) }
                    } else null,
                    isError = state.invalidTimeframe,
                    enabled = enabled,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    textStyle = MaterialTheme.typography.bodyLarge.scoreStyle(),
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(timeframeRequester),
                    shape = MaterialTheme.shapes.small,
                )
                Text(stringResource(R.string.trade_session), style = MaterialTheme.typography.titleSmall)
                TradeChoices(
                    TradeSession.entries, enabled, { it == draft.session }, { stringResource(it.label) },
                ) { session -> actions.updateDraft { copy(session = session.takeUnless { it == this.session }) } }
            }
            JournalTradeSection(R.string.trade_setups) {
                Text(
                    stringResource(R.string.trade_setups_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                TradeChoices(TradeSetup.entries, enabled, { it in draft.setups }, { stringResource(it.label) }) { setup ->
                    actions.updateDraft { copy(setups = if (setup in setups) setups - setup else setups + setup) }
                }
            }
            val pickPhoto = actions.pickPhoto
            if (pickPhoto != null || draft.photos.isNotEmpty()) {
                JournalTradeSection(R.string.trade_photos) {
                    if (pickPhoto != null) {
                        Text(
                            stringResource(R.string.trade_photo_limits, TradeDetails.MAX_IMAGES, TradeDetails.MAX_IMAGE_MIB),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    if (draft.photos.isNotEmpty()) {
                        JournalPhotoGallery(draft.photos, editor.tradeId, loadImage, enabled) { photo ->
                            actions.updateDraft { copy(photos = photos - photo) }
                        }
                    }
                    if (pickPhoto != null) {
                        OutlinedButton(
                            onClick = {
                                focus.clearFocus()
                                pickPhoto()
                            },
                            enabled = enabled && draft.photos.size < TradeDetails.MAX_IMAGES,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(painterResource(R.drawable.ic_trade_add), contentDescription = null, Modifier.size(20.dp))
                                Text(stringResource(R.string.trade_photo_add))
                            }
                        }
                        if (state.photoPickerUnavailable) FormError(stringResource(R.string.trade_photo_picker_error))
                    }
                }
            }
            JournalTradeSection(R.string.trade_notes) {
                TradeNote.entries.forEach { note ->
                    val tooLong = draft.isNoteTooLong(note)
                    OutlinedTextField(
                        value = draft.notes[note].orEmpty(),
                        onValueChange = { value -> actions.updateDraft { updateNote(note, value) } },
                        label = { Text(stringResource(note.label)) },
                        enabled = enabled,
                        isError = tooLong,
                        supportingText = if (tooLong) {
                            { Text(stringResource(R.string.trade_text_limit, TradeDetails.MAX_NOTE_LENGTH)) }
                        } else null,
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                    )
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
        Surface(color = colors.surfaceContainerLow) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.onlineWriteFailure != null -> FormError(onlineWriteFailureMessage(state.onlineWriteFailure))
                    state.imageWriteFailed -> FormError(stringResource(R.string.trade_photo_save_error))
                    state.submissionErrorMessage != null -> FormError(stringResource(R.string.journal_write_retry_message))
                    state.levelError != null || state.symbolRequired || state.invalidTimeframe ||
                        draft.isSymbolTooLong || draft.hasOversizedNote ->
                        FormError(stringResource(R.string.trade_form_invalid))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            focus.clearFocus()
                            actions.submit()
                        },
                        enabled = enabled && !draft.isSymbolTooLong && !draft.hasOversizedNote,
                        modifier = Modifier.weight(2f).heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        val label = when {
                            state.isSubmitting -> R.string.journal_submitting
                            state.isEditing -> R.string.journal_save_changes
                            else -> R.string.journal_submit
                        }
                        Text(stringResource(label))
                    }
                    TextButton(
                        onClick = {
                            focus.clearFocus()
                            actions.cancel()
                        },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.trade_form_cancel)) }
                }
            }
        }
    }
    if (state.showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = actions.keepEditing,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.trade_discard_title)) },
            text = { Text(stringResource(R.string.trade_discard_message)) },
            confirmButton = {
                TextButton(onClick = actions.discard, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.trade_discard_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = actions.keepEditing, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.trade_discard_keep_editing))
                }
            },
        )
    }
}

@Composable
private fun SymbolField(
    value: String,
    enabled: Boolean,
    errorMessage: String?,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Column(modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it.replace("\n", "").replace("\r", "")) },
            enabled = enabled,
            isError = errorMessage != null,
            singleLine = true,
            label = { Text(stringResource(R.string.trade_symbol)) },
            supportingText = {
                Text(errorMessage ?: stringResource(R.string.trade_symbol_hint))
            },
            textStyle = MaterialTheme.typography.bodyLarge.scoreStyle(),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            shape = MaterialTheme.shapes.small,
        )
        if (focused && enabled) {
            TradeChoices(symbolSuggestions(value), true, { it.equals(value, ignoreCase = true) }, { it }) { symbol ->
                onChange(symbol)
                focus.clearFocus()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> TradeChoices(
    options: List<T>,
    enabled: Boolean,
    isSelected: (T) -> Boolean,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = isSelected(option),
                onClick = { onSelect(option) },
                enabled = enabled,
                label = { Text(label(option)) },
                modifier = Modifier.heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.small,
            )
        }
    }
}

@Composable
private fun FormError(message: String) {
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
    )
}
