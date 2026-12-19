package com.tradelogfa.presentation.psychology

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.PsychologyEntry
import com.tradelogfa.presentation.calendar.CalendarMonthYearPicker
import com.tradelogfa.presentation.calendar.JalaliDateConverter
import com.tradelogfa.presentation.calendar.convertForDisplay
import com.tradelogfa.presentation.calendar.formatGregorianDate
import com.tradelogfa.presentation.calendar.formatGregorianMonth
import com.tradelogfa.presentation.calendar.formatJalaliDate
import com.tradelogfa.presentation.calendar.toPersianDigits
import com.tradelogfa.presentation.components.PeriodStepper
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.components.TradePanel
import com.tradelogfa.presentation.theme.TradeLogTheme
import java.time.LocalDate
import java.time.YearMonth

private enum class PsychologyPage { TODAY, TIPS, HISTORY }

@Composable
internal fun PsychologyScreen(
    state: PsychologyUiState,
    converter: JalaliDateConverter,
    onSelectDay: (LocalDate) -> Unit,
    onGoToToday: () -> Unit,
    onEditSelectedDay: () -> Unit,
    onEditHistoryEntry: (LocalDate) -> Unit,
    onRetry: () -> Unit,
    onSuccessShown: (PsychologyWrite) -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(PsychologyPage.TODAY) }
    var category by rememberSaveable { mutableStateOf<PsychologyTipCategory?>(null) }
    var selectedTipMonth by rememberSaveable { mutableStateOf<YearMonth?>(null) }
    var showTipMonthPicker by rememberSaveable { mutableStateOf(false) }
    var showJournalDatePicker by rememberSaveable { mutableStateOf(false) }
    val currentMonth = YearMonth.from(state.today)
    val latestPastDay = if (state.today > LocalDate.MIN) state.today.minusDays(1) else state.today
    val tipMonth = selectedTipMonth?.coerceAtMost(currentMonth) ?: YearMonth.from(latestPastDay)
    val pageState = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    val success = state.success
    val message = when (success) {
        PsychologyWrite.SAVE -> stringResource(R.string.psychology_entry_saved)
        PsychologyWrite.DELETE -> stringResource(R.string.psychology_entry_deleted)
        null -> null
    }
    LaunchedEffect(success) {
        if (success != null && message != null) {
            snackbar.showSnackbar(message)
            onSuccessShown(success)
        }
    }

    BackHandler(enabled = page != PsychologyPage.TODAY && state.draft == null) {
        page = PsychologyPage.TODAY
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { insets ->
        Box(
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            pageState.SaveableStateProvider(page.name) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (page != PsychologyPage.TODAY) {
                                TextButton(onClick = { page = PsychologyPage.TODAY }) {
                                    Text(stringResource(R.string.psychology_back))
                                }
                            }
                            TradeHeading(
                                text = stringResource(
                                    when (page) {
                                        PsychologyPage.TODAY -> R.string.nav_psychology
                                        PsychologyPage.TIPS -> R.string.psychology_tip_archive
                                        PsychologyPage.HISTORY -> R.string.psychology_journal_history
                                    },
                                ),
                                style = MaterialTheme.typography.headlineLarge,
                            )
                        }
                    }
                    when (page) {
                        PsychologyPage.TODAY -> {
                            item {
                                TradeLogTheme(darkTheme = true) {
                                    TipCard(
                                        tip = PsychologyTips.forDate(state.today),
                                        date = state.today,
                                        isDaily = true,
                                    )
                                }
                            }
                            item {
                                TextButton(onClick = { page = PsychologyPage.TIPS }) {
                                    Text(stringResource(R.string.psychology_tip_archive))
                                }
                            }
                            item {
                                JournalDayPanel(
                                    state = state.journal,
                                    date = state.selectedDay,
                                    today = state.today,
                                    converter = converter,
                                    onSelectDay = onSelectDay,
                                    onChooseDate = { showJournalDatePicker = true },
                                    onGoToToday = onGoToToday,
                                    onEdit = onEditSelectedDay,
                                    onRetry = onRetry,
                                    onHistory = { page = PsychologyPage.HISTORY },
                                )
                            }
                        }

                        PsychologyPage.TIPS -> {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TipMonthNavigation(
                                        month = tipMonth,
                                        currentMonth = currentMonth,
                                        onSelect = { selectedTipMonth = it },
                                        onChoose = { showTipMonthPicker = true },
                                    )
                                    TipCategoryFilter(category, onSelect = { category = it })
                                }
                            }
                            val tips = PsychologyTips.pastIn(tipMonth, state.today, category)
                            if (tips.isEmpty()) {
                                item { Text(stringResource(R.string.psychology_no_tips)) }
                            }
                            items(tips, key = { it.date.toEpochDay() }) { (date, tip) -> TipCard(tip, date) }
                        }

                        PsychologyPage.HISTORY -> when (val journal = state.journal) {
                            is PsychologyJournalState.Ready -> {
                                if (journal.entries.isEmpty()) {
                                    item { Text(stringResource(R.string.psychology_journal_empty_history)) }
                                }
                                items(journal.entries, key = { it.date.toEpochDay() }) { entry ->
                                    HistoryRow(entry, converter, onClick = { onEditHistoryEntry(entry.date) })
                                }
                            }
                            else -> item { JournalFeedback(journal, onRetry) }
                        }
                    }
                }
            }
        }
    }

    if (page == PsychologyPage.TODAY && showJournalDatePicker && state.draft == null) {
        PsychologyDatePicker(
            selectedDay = state.selectedDay,
            today = state.today,
            onSelectDay = { date ->
                onSelectDay(date)
                showJournalDatePicker = false
            },
            onDismiss = { showJournalDatePicker = false },
        )
    }

    if (page == PsychologyPage.TIPS && showTipMonthPicker) {
        CalendarMonthYearPicker(
            initialMonth = tipMonth,
            currentMonth = currentMonth,
            latestMonth = currentMonth,
            onResult = { month ->
                showTipMonthPicker = false
                if (month != null) selectedTipMonth = month
            },
        )
    }
}

@Composable
private fun TipCard(tip: PsychologyTip, date: LocalDate, isDaily: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    TradePanel(shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isDaily) {
                Text(
                    text = stringResource(R.string.psychology_daily_tip),
                    color = colors.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text(formatGregorianDate(date), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            TradeHeading(stringResource(tip.title), MaterialTheme.typography.headlineSmall)
            Text(stringResource(tip.body), style = MaterialTheme.typography.bodyLarge)
            HorizontalDivider(Modifier.width(32.dp), thickness = 2.dp, color = colors.primary)
            Text(stringResource(tip.category.label), color = colors.primary, style = MaterialTheme.typography.labelMedium)
            val work = stringResource(tip.source)
            val source = tip.sourcePage?.let {
                stringResource(R.string.psychology_source_page, work, it.toPersianDigits())
            } ?: work
            Text(
                text = stringResource(R.string.psychology_source, source),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun TipMonthNavigation(
    month: YearMonth,
    currentMonth: YearMonth,
    onSelect: (YearMonth) -> Unit,
    onChoose: () -> Unit,
) {
    PeriodStepper(
        previousLabel = stringResource(R.string.previous_month),
        nextLabel = stringResource(R.string.next_month),
        onPrevious = if (month > YearMonth.from(LocalDate.MIN)) ({ onSelect(month.minusMonths(1)) }) else null,
        onNext = if (month < currentMonth) ({ onSelect(month.plusMonths(1)) }) else null,
    ) {
        OutlinedButton(onClick = onChoose, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formatGregorianMonth(month), textAlign = TextAlign.Center)
                Text(
                    text = stringResource(R.string.calendar_choose_month_year),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TipCategoryFilter(selected: PsychologyTipCategory?, onSelect: (PsychologyTipCategory?) -> Unit) {
    Column {
        Text(stringResource(R.string.psychology_archive_description), style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.psychology_category_all)) },
            )
            PsychologyTipCategory.entries.forEach { category ->
                FilterChip(
                    selected = selected == category,
                    onClick = { onSelect(category) },
                    label = { Text(stringResource(category.label)) },
                )
            }
        }
    }
}

@Composable
private fun JournalDayPanel(
    state: PsychologyJournalState,
    date: LocalDate,
    today: LocalDate,
    converter: JalaliDateConverter,
    onSelectDay: (LocalDate) -> Unit,
    onChooseDate: () -> Unit,
    onGoToToday: () -> Unit,
    onEdit: () -> Unit,
    onRetry: () -> Unit,
    onHistory: () -> Unit,
) {
    TradePanel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TradeHeading(stringResource(R.string.psychology_journal), MaterialTheme.typography.titleLarge)
            PeriodStepper(
                previousLabel = stringResource(R.string.journal_previous_day),
                nextLabel = stringResource(R.string.journal_next_day),
                onPrevious = if (date > LocalDate.MIN) ({ onSelectDay(date.minusDays(1).coerceAtMost(today)) }) else null,
                onNext = if (date < today) ({ onSelectDay(date.plusDays(1)) }) else null,
            ) {
                OutlinedButton(
                    onClick = onChooseDate,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PsychologyDateLabel(date, converter, centered = true)
                        Text(
                            stringResource(R.string.psychology_choose_date),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            if (date != today) {
                TextButton(onClick = onGoToToday, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.psychology_today))
                }
            }
            if (state is PsychologyJournalState.Ready) {
                val saved = state.entries.any { it.date == date }
                val canEdit = saved || date <= today
                if (!saved) {
                    Text(stringResource(if (canEdit) R.string.psychology_journal_empty_day else R.string.psychology_journal_future_day))
                }
                Button(onClick = onEdit, enabled = canEdit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(if (saved) R.string.psychology_entry_edit else R.string.psychology_entry_new))
                }
            } else {
                JournalFeedback(state, onRetry)
            }
            TextButton(onClick = onHistory) { Text(stringResource(R.string.psychology_journal_history)) }
        }
    }
}

@Composable
private fun JournalFeedback(state: PsychologyJournalState, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (state) {
            PsychologyJournalState.Loading -> {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.psychology_journal_loading))
            }
            PsychologyJournalState.Failed -> {
                Text(stringResource(R.string.psychology_journal_load_error), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
            }
            is PsychologyJournalState.Ready -> Unit
        }
    }
}

@Composable
private fun HistoryRow(entry: PsychologyEntry, converter: JalaliDateConverter, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PsychologyDateLabel(entry.date, converter)
            entry.discipline?.let { rating ->
                Text(
                    text = stringResource(R.string.psychology_discipline_summary, rating.toPersianDigits()),
                    color = colors.primary,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
internal fun PsychologyDateLabel(date: LocalDate, converter: JalaliDateConverter, centered: Boolean = false) {
    val jalali = remember(date, converter) { converter.convertForDisplay(date) }
    val alignment = if (centered) TextAlign.Center else TextAlign.Start
    Column(horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        Text(formatGregorianDate(date), style = MaterialTheme.typography.titleMedium, textAlign = alignment)
        if (jalali != null) {
            Text(
                text = formatJalaliDate(jalali),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                textAlign = alignment,
            )
        }
    }
}
