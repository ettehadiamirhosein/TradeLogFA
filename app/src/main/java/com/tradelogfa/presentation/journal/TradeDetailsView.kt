package com.tradelogfa.presentation.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.presentation.calendar.formatScore
import com.tradelogfa.presentation.components.TradeHeading
import com.tradelogfa.presentation.components.TradePanel
import com.tradelogfa.presentation.theme.scoreColor
import com.tradelogfa.presentation.theme.scoreStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TradeContextSummary(details: TradeDetails) {
    val facts = listOfNotNull(
        details.direction?.let { stringResource(it.label) },
        details.timeframeMinutes?.let { stringResource(R.string.trade_timeframe_value, it) },
        details.session?.let { stringResource(it.label) },
        details.imageIds.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.journal_trade_image_count, it.size) },
    )
    if (facts.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        facts.forEach { fact ->
            Surface(color = colors.surfaceContainer, contentColor = colors.onSurfaceVariant, shape = MaterialTheme.shapes.extraSmall) {
                Text(fact, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
internal fun TradeDetailsView(
    savedTrade: SavedTrade,
    loadImage: JournalImageLoader,
    onClose: () -> Unit,
    onEdit: () -> Unit,
) {
    val trade = savedTrade.trade
    val details = trade.details
    JournalTradeModal(onClose = onClose) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TradeHeading(stringResource(R.string.trade_detail_title), MaterialTheme.typography.headlineLarge)
            TradePanel(shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(journalTradeTitle(savedTrade), style = MaterialTheme.typography.titleLarge)
                    Text(
                        tradeResultLabel(trade.finalResult.type, trade.finalResult.level),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        formatScore(trade.finalResult.score),
                        color = scoreColor(trade.finalResult.score),
                        style = MaterialTheme.typography.headlineSmall.scoreStyle(),
                    )
                }
            }
            if (details == TradeDetails()) {
                Text(stringResource(R.string.trade_detail_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                JournalTradeSection(R.string.trade_context_title) {
                    TradeFact(R.string.trade_symbol, details.symbol, isSymbol = true)
                    TradeFact(R.string.trade_direction, details.direction?.let { stringResource(it.label) })
                    TradeFact(R.string.trade_timeframe, details.timeframeMinutes?.let { stringResource(R.string.trade_timeframe_value, it) })
                    TradeFact(R.string.trade_session, details.session?.let { stringResource(it.label) })
                }
                if (details.setups.isNotEmpty()) {
                    JournalTradeSection(R.string.trade_setups) {
                        TradeSetup.entries.filter { it in details.setups }.forEach {
                            Text(stringResource(it.label), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                val notes = TradeNote.entries.mapNotNull { note -> note.read(details)?.let { note to it } }
                if (notes.isNotEmpty()) {
                    JournalTradeSection(R.string.trade_notes) {
                        notes.forEach { (note, value) -> TradeFact(note.label, value) }
                    }
                }
                if (details.imageIds.isNotEmpty()) {
                    JournalTradeSection(R.string.trade_photos) {
                        JournalPhotoGallery(details.imageIds.map { DraftPhoto.Saved(it) }, savedTrade.id, loadImage)
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            Button(onClick = onEdit, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.journal_edit))
            }
            TextButton(onClick = onClose, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.trade_detail_close))
            }
        }
    }
}

@Composable
private fun TradeFact(label: Int, value: String?, isSymbol: Boolean = false) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val style = MaterialTheme.typography.bodyLarge
        Text(value ?: stringResource(R.string.trade_detail_unknown), style = if (isSymbol && value != null) style.scoreStyle() else style)
    }
}
