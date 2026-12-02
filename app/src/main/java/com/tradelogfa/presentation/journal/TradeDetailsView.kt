package com.tradelogfa.presentation.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.presentation.calendar.formatScore
import com.tradelogfa.presentation.theme.scoreColor
import com.tradelogfa.presentation.theme.scoreStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TradeContextSummary(details: TradeDetails) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        details.symbol?.let { Text(it, style = MaterialTheme.typography.titleSmall.scoreStyle()) }
        details.direction?.let { Text(stringResource(it.label), style = MaterialTheme.typography.bodyMedium) }
        details.timeframeMinutes?.let {
            Text(stringResource(R.string.trade_timeframe_value, it), style = MaterialTheme.typography.bodyMedium)
        }
        details.session?.let { Text(stringResource(it.label), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
internal fun TradeDetailsView(
    savedTrade: SavedTrade,
    loadImage: JournalImageLoader,
    onClose: () -> Unit,
) {
    val trade = savedTrade.trade
    val details = trade.details
    JournalTradeModal(onClose = onClose) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.trade_detail_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tradeResultLabel(trade.finalResult.type, trade.finalResult.level), style = MaterialTheme.typography.titleMedium)
                Text(
                    formatScore(trade.finalResult.score), color = scoreColor(trade.finalResult.score),
                    style = MaterialTheme.typography.titleLarge.scoreStyle(),
                )
            }
            if (details == TradeDetails()) {
                Text(stringResource(R.string.trade_detail_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TradeSectionHeading(R.string.trade_context_title)
                    TradeFact(R.string.trade_symbol, details.symbol, isSymbol = true)
                    TradeFact(R.string.trade_direction, details.direction?.let { stringResource(it.label) })
                    TradeFact(R.string.trade_timeframe, details.timeframeMinutes?.let { stringResource(R.string.trade_timeframe_value, it) })
                    TradeFact(R.string.trade_session, details.session?.let { stringResource(it.label) })
                }
                if (details.setups.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TradeSectionHeading(R.string.trade_setups)
                        TradeSetup.entries.filter { it in details.setups }.forEach {
                            Text(stringResource(it.label), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                val notes = TradeNote.entries.mapNotNull { note -> note.read(details)?.let { note to it } }
                if (notes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TradeSectionHeading(R.string.trade_notes)
                        notes.forEach { (note, value) -> TradeFact(note.label, value) }
                    }
                }
                if (details.imageIds.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TradeSectionHeading(R.string.trade_photos)
                        JournalPhotoGallery(details.imageIds.map { DraftPhoto.Saved(it) }, savedTrade.id, loadImage)
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.trade_detail_close))
        }
    }
}

@Composable
private fun TradeFact(label: Int, value: String?, isSymbol: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val style = MaterialTheme.typography.bodyLarge
        Text(value ?: stringResource(R.string.trade_detail_unknown), style = if (isSymbol && value != null) style.scoreStyle() else style)
    }
}
