package com.tradelogfa.presentation.psychology

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.PsychologyEmotion
import com.tradelogfa.domain.model.PsychologyEntry
import com.tradelogfa.domain.model.PsychologyMood
import com.tradelogfa.presentation.calendar.JalaliDateConverter
import com.tradelogfa.presentation.calendar.toPersianDigits
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.journal.JournalTradeModal

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PsychologyEditor(
    draft: PsychologyDraft,
    status: PsychologyEditorStatus,
    converter: JalaliDateConverter,
    onUpdate: ((PsychologyEntry) -> PsychologyEntry) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onCancelPrompt: () -> Unit,
    onDiscard: () -> Unit,
    onRequestDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val entry = draft.entry
    val enabled = status.writing == null
    val conflicted = status.error == PsychologyWriteError.CONFLICT
    val isNew = draft.original == null

    key(entry.date) {
        JournalTradeModal(onClose = onClose, canClose = enabled) {
            val focus = LocalFocusManager.current
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        focus.clearFocus()
                        onClose()
                    },
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.psychology_back), textAlign = TextAlign.Center)
                }
                Button(
                    onClick = {
                        focus.clearFocus()
                        onSave()
                    },
                    enabled = enabled && !conflicted && draft.canSave,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(
                            when (status.writing) {
                                PsychologyWrite.SAVE -> R.string.psychology_entry_saving
                                PsychologyWrite.DELETE -> R.string.psychology_entry_deleting
                                null -> R.string.psychology_entry_save
                            },
                        ),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            HorizontalDivider()
            val error = when (status.error) {
                PsychologyWriteError.SAVE -> R.string.psychology_entry_save_error
                PsychologyWriteError.DELETE -> R.string.psychology_entry_delete_error
                PsychologyWriteError.CONFLICT -> R.string.psychology_entry_conflict
                null -> null
            }
            if (error != null) {
                Text(
                    text = stringResource(error),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TradeHeading(
                    stringResource(if (isNew) R.string.psychology_entry_new else R.string.psychology_entry_edit),
                    MaterialTheme.typography.headlineMedium,
                )
                PsychologyDateLabel(entry.date, converter)
                Text(
                    stringResource(R.string.psychology_entry_optional),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                MoodMenu(R.string.psychology_pre_trade_mood, entry.preTradeMood, enabled) { mood ->
                    onUpdate { it.copy(preTradeMood = mood) }
                }
                MoodMenu(R.string.psychology_post_trade_mood, entry.postTradeMood, enabled) { mood ->
                    onUpdate { it.copy(postTradeMood = mood) }
                }
                Column {
                    TradeHeading(stringResource(R.string.psychology_discipline))
                    Text(stringResource(R.string.psychology_discipline_scale), style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PsychologyEntry.DISCIPLINE_RANGE.forEach { rating ->
                            FilterChip(
                                selected = entry.discipline == rating,
                                onClick = {
                                    onUpdate { current ->
                                        current.copy(discipline = rating.takeUnless { it == current.discipline })
                                    }
                                },
                                label = { Text(rating.toPersianDigits()) },
                                enabled = enabled,
                            )
                        }
                    }
                }
                Column {
                    TradeHeading(stringResource(R.string.psychology_emotions))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PsychologyEmotion.entries.forEach { emotion ->
                            FilterChip(
                                selected = emotion in entry.emotions,
                                onClick = {
                                    onUpdate { current ->
                                        val tags = if (emotion in current.emotions) {
                                            current.emotions - emotion
                                        } else {
                                            current.emotions + emotion
                                        }
                                        current.copy(emotions = tags)
                                    }
                                },
                                label = { Text(stringResource(emotion.label)) },
                                enabled = enabled,
                            )
                        }
                    }
                }
                HorizontalDivider()
                TradeHeading(stringResource(R.string.psychology_reflection), MaterialTheme.typography.titleLarge)
                ReflectionField(R.string.psychology_triggers, entry.triggers, enabled) { text ->
                    onUpdate { it.copy(triggers = text) }
                }
                ReflectionField(R.string.psychology_mistakes, entry.mistakes, enabled) { text ->
                    onUpdate { it.copy(mistakes = text) }
                }
                ReflectionField(R.string.psychology_strengths, entry.strengths, enabled) { text ->
                    onUpdate { it.copy(strengths = text) }
                }
                ReflectionField(R.string.psychology_lessons, entry.lessons, enabled) { text ->
                    onUpdate { it.copy(lessons = text) }
                }
                ReflectionField(R.string.psychology_next_day_intention, entry.nextDayIntention, enabled) { text ->
                    onUpdate { it.copy(nextDayIntention = text) }
                }
                ReflectionField(R.string.psychology_notes, entry.notes, enabled) { text ->
                    onUpdate { it.copy(notes = text) }
                }
                if (!isNew) {
                    TextButton(
                        onClick = {
                            focus.clearFocus()
                            onRequestDelete()
                        },
                        enabled = enabled && !conflicted,
                    ) {
                        Text(stringResource(R.string.psychology_delete_title), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            status.prompt?.let { prompt ->
                EditorConfirmation(prompt, onCancelPrompt, onDiscard, onConfirmDelete)
            }
        }
    }
}

@Composable
private fun MoodMenu(
    @StringRes label: Int,
    selected: PsychologyMood?,
    enabled: Boolean,
    onSelect: (PsychologyMood?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.psychology_mood_selection,
                    stringResource(label),
                    stringResource(selected?.label ?: R.string.psychology_mood_unset),
                ),
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Icon(
                painterResource(R.drawable.ic_dashboard_filter_expand),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val choices = listOf(null) + PsychologyMood.entries
            choices.forEach { mood ->
                DropdownMenuItem(
                    text = { Text(stringResource(mood?.label ?: R.string.psychology_mood_unset)) },
                    onClick = {
                        expanded = false
                        onSelect(mood)
                    },
                )
            }
        }
    }
}

@Composable
private fun ReflectionField(@StringRes label: Int, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val tooLong = value.length > PsychologyEntry.MAX_NOTE_LENGTH
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        enabled = enabled,
        isError = tooLong,
        supportingText = if (tooLong) {
            { Text(stringResource(R.string.psychology_note_too_long, PsychologyEntry.MAX_NOTE_LENGTH.toPersianDigits())) }
        } else {
            null
        },
        minLines = 2,
        maxLines = 6,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun EditorConfirmation(
    prompt: PsychologyEditorPrompt,
    onCancel: () -> Unit,
    onDiscard: () -> Unit,
    onDelete: () -> Unit,
) {
    val discard = prompt == PsychologyEditorPrompt.DISCARD
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(if (discard) R.string.psychology_discard_title else R.string.psychology_delete_title)) },
        text = { Text(stringResource(if (discard) R.string.psychology_discard_message else R.string.psychology_delete_message)) },
        confirmButton = {
            TextButton(onClick = if (discard) onDiscard else onDelete) {
                Text(
                    stringResource(if (discard) R.string.psychology_discard_confirm else R.string.journal_delete_confirm),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.psychology_keep_editing)) } },
    )
}

private val PsychologyMood.label: Int get() = when (this) {
    PsychologyMood.CALM -> R.string.psychology_mood_calm
    PsychologyMood.FOCUSED -> R.string.psychology_mood_focused
    PsychologyMood.NEUTRAL -> R.string.psychology_mood_neutral
    PsychologyMood.TENSE -> R.string.psychology_mood_tense
    PsychologyMood.TIRED -> R.string.psychology_mood_tired
    PsychologyMood.EXCITED -> R.string.psychology_mood_excited
    PsychologyMood.DISCOURAGED -> R.string.psychology_mood_discouraged
}

private val PsychologyEmotion.label: Int get() = when (this) {
    PsychologyEmotion.FEAR -> R.string.psychology_emotion_fear
    PsychologyEmotion.FOMO -> R.string.psychology_emotion_fomo
    PsychologyEmotion.IMPATIENCE -> R.string.psychology_emotion_impatience
    PsychologyEmotion.ANGER -> R.string.psychology_emotion_anger
    PsychologyEmotion.OVERCONFIDENCE -> R.string.psychology_emotion_overconfidence
    PsychologyEmotion.DOUBT -> R.string.psychology_emotion_doubt
    PsychologyEmotion.RELIEF -> R.string.psychology_emotion_relief
    PsychologyEmotion.SATISFACTION -> R.string.psychology_emotion_satisfaction
}
