package com.tradelogfa.presentation.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.domain.scoring.DashboardFilterOptions
import com.tradelogfa.domain.scoring.DashboardFilters
import com.tradelogfa.presentation.components.TradePanel
import com.tradelogfa.presentation.journal.label
import com.tradelogfa.presentation.theme.scoreStyle

@Composable
internal fun DashboardFilterPanel(
    filters: DashboardFilters,
    options: DashboardFilterOptions,
    onUpdateFilters: (DashboardFilters.() -> DashboardFilters) -> Unit,
    onResetFilters: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val activeCount = listOfNotNull(
        filters.symbol, filters.session, filters.direction, filters.timeframeMinutes, filters.setup,
    ).size
    val expansionState = stringResource(
        if (expanded) R.string.dashboard_filters_expanded else R.string.dashboard_filters_collapsed,
    )
    TradePanel {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .semantics { stateDescription = expansionState }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.dashboard_filters_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (filters.isActive) {
                            stringResource(R.string.dashboard_filters_active, activeCount)
                        } else {
                            stringResource(R.string.dashboard_filters_all_trades)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (filters.isActive) colors.primary else colors.onSurfaceVariant,
                    )
                }
                Icon(
                    painterResource(R.drawable.ic_dashboard_filter_expand),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).rotate(if (expanded) 180f else 0f),
                    tint = colors.primary,
                )
            }
            if (filters.isActive) ActiveFilterSummary(filters, onUpdateFilters)
            if (expanded) {
                HorizontalDivider(color = colors.outlineVariant)
                DashboardFilterFields(filters, options, onUpdateFilters, onResetFilters)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveFilterSummary(
    filters: DashboardFilters,
    onUpdateFilters: (DashboardFilters.() -> DashboardFilters) -> Unit,
) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
        AnalyticsNote(R.string.dashboard_filter_summary_scope)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            filters.symbol?.let {
                ActiveFilterChip(R.string.trade_symbol, it) { onUpdateFilters { copy(symbol = null) } }
            }
            filters.session?.let {
                ActiveFilterChip(R.string.dashboard_filter_session, stringResource(it.label)) {
                    onUpdateFilters { copy(session = null) }
                }
            }
            filters.direction?.let {
                ActiveFilterChip(R.string.dashboard_filter_direction, stringResource(it.label)) {
                    onUpdateFilters { copy(direction = null) }
                }
            }
            filters.timeframeMinutes?.let {
                ActiveFilterChip(R.string.dashboard_filter_timeframe, stringResource(R.string.trade_timeframe_value, it)) {
                    onUpdateFilters { copy(timeframeMinutes = null) }
                }
            }
            filters.setup?.let {
                ActiveFilterChip(R.string.dashboard_filter_setup, stringResource(it.label)) {
                    onUpdateFilters { copy(setup = null) }
                }
            }
        }
    }
}

@Composable
private fun ActiveFilterChip(@StringRes title: Int, value: String, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val label = stringResource(R.string.dashboard_filter_summary_item, stringResource(title), value)
    val removeLabel = stringResource(R.string.dashboard_filter_remove, label)
    Row(
        Modifier.heightIn(min = 48.dp)
            .clip(shape)
            .clickable(role = Role.Button, onClickLabel = removeLabel, onClick = onRemove)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = shape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium)
                Text("×", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardFilterFields(
    filters: DashboardFilters,
    options: DashboardFilterOptions,
    onUpdateFilters: (DashboardFilters.() -> DashboardFilters) -> Unit,
    onResetFilters: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        val columns = if (maxWidth < 280.dp || LocalDensity.current.fontScale >= 1.3f) 1 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = columns,
            ) {
                DashboardFilterSelector(
                    title = R.string.trade_symbol,
                    selected = filters.symbol,
                    options = options.symbols,
                    optionLabel = { it },
                    onSelect = { symbol -> onUpdateFilters { copy(symbol = symbol) } },
                    modifier = Modifier.weight(1f),
                    search = options::searchSymbols,
                    isSelected = { it.equals(filters.symbol, ignoreCase = true) },
                    emptyOptionsMessage = R.string.dashboard_filter_symbols_empty,
                )
                DashboardFilterSelector(
                    title = R.string.dashboard_filter_session,
                    selected = filters.session,
                    options = TradeSession.entries,
                    optionLabel = { stringResource(it.label) },
                    onSelect = { session -> onUpdateFilters { copy(session = session) } },
                    modifier = Modifier.weight(1f),
                )
                DashboardFilterSelector(
                    title = R.string.dashboard_filter_direction,
                    selected = filters.direction,
                    options = TradeDirection.entries,
                    optionLabel = { stringResource(it.label) },
                    onSelect = { direction -> onUpdateFilters { copy(direction = direction) } },
                    modifier = Modifier.weight(1f),
                )
                DashboardFilterSelector(
                    title = R.string.dashboard_filter_timeframe,
                    selected = filters.timeframeMinutes,
                    options = options.timeframes,
                    optionLabel = { stringResource(R.string.trade_timeframe_value, it) },
                    onSelect = { timeframe -> onUpdateFilters { copy(timeframeMinutes = timeframe) } },
                    modifier = Modifier.weight(1f),
                    emptyOptionsMessage = R.string.dashboard_filter_timeframes_empty,
                )
            }
            DashboardFilterSelector(
                title = R.string.dashboard_filter_setup,
                selected = filters.setup,
                options = TradeSetup.entries,
                optionLabel = { stringResource(it.label) },
                onSelect = { setup -> onUpdateFilters { copy(setup = setup) } },
            )
            TextButton(
                onClick = onResetFilters,
                enabled = filters.isActive,
                modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.dashboard_filters_reset)) }
        }
    }
}

@Composable
private fun <T : Any> DashboardFilterSelector(
    @StringRes title: Int,
    selected: T?,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onSelect: (T?) -> Unit,
    modifier: Modifier = Modifier,
    search: ((String) -> List<T>)? = null,
    isSelected: (T) -> Boolean = { it == selected },
    @StringRes emptyOptionsMessage: Int? = null,
) {
    var showPicker by remember { mutableStateOf(false) }
    val titleText = stringResource(title)
    val allLabel = stringResource(R.string.dashboard_filter_all)
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = { showPicker = true },
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp).semantics { role = Role.Button },
        shape = MaterialTheme.shapes.small,
        color = if (selected == null) colors.surfaceContainerLow else colors.primaryContainer,
        contentColor = if (selected == null) colors.onSurface else colors.onPrimaryContainer,
        border = BorderStroke(1.dp, if (selected == null) colors.outline else colors.primary),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected == null) colors.onSurfaceVariant else colors.onPrimaryContainer,
                )
                Text(
                    text = selected?.let { optionLabel(it) } ?: allLabel,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Icon(painterResource(R.drawable.ic_dashboard_filter_expand), null, Modifier.size(16.dp))
        }
    }
    if (!showPicker) return

    var query by remember { mutableStateOf("") }
    val visibleOptions = remember(options, query) { search?.invoke(query) ?: options }
    val emptyMessage = when {
        options.isEmpty() -> emptyOptionsMessage
        visibleOptions.isEmpty() -> R.string.dashboard_filter_symbol_not_found
        else -> null
    }
    fun choose(value: T?) {
        showPicker = false
        onSelect(value)
    }

    AlertDialog(
        onDismissRequest = { showPicker = false },
        containerColor = colors.surface,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(titleText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (search != null) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.dashboard_filter_symbol_search)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        textStyle = MaterialTheme.typography.bodyLarge.scoreStyle(),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                key(query) {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp).selectableGroup()) {
                        item { DashboardFilterChoice(allLabel, selected == null) { choose(null) } }
                        items(visibleOptions, key = { it }) { option ->
                            DashboardFilterChoice(optionLabel(option), isSelected(option)) { choose(option) }
                        }
                        if (emptyMessage != null) {
                            item {
                                Text(
                                    text = stringResource(emptyMessage),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                                        .semantics { liveRegion = LiveRegionMode.Polite },
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { showPicker = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.dashboard_filter_close))
            }
        },
    )
}

@Composable
private fun DashboardFilterChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
