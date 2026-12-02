package com.tradelogfa.presentation.journal

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.domain.repository.TradeImageSource
import com.tradelogfa.presentation.components.toLocalizedIntOrNull
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class TradeDraft(
    val resultType: FinalResultType = FinalResultType.TAKE_PROFIT,
    val levelInput: String = "1",
    val symbol: String = "",
    val direction: TradeDirection? = null,
    val timeframeInput: String = "",
    val session: TradeSession? = null,
    val setups: Set<TradeSetup> = emptySet(),
    val notes: Map<TradeNote, String> = emptyMap(),
    val photos: List<DraftPhoto> = emptyList(),
) {
    val requiresLevel: Boolean
        get() = resultType == FinalResultType.TAKE_PROFIT || resultType == FinalResultType.STOP_LOSS

    val isSymbolTooLong: Boolean get() = symbol.trim().length > TradeDetails.MAX_SYMBOL_LENGTH
    val hasOversizedNote: Boolean get() = TradeNote.entries.any(::isNoteTooLong)

    fun isNoteTooLong(note: TradeNote): Boolean = (notes[note]?.length ?: 0) > TradeDetails.MAX_NOTE_LENGTH

    fun details(timeframeMinutes: Int?): TradeDetails = TradeDetails(
        symbol = symbol.trim().takeIf { it.isNotEmpty() },
        direction = direction,
        timeframeMinutes = timeframeMinutes,
        session = session,
        setups = setups,
        marketConditions = noteForSave(TradeNote.MARKET_CONDITIONS),
        entryReason = noteForSave(TradeNote.ENTRY_REASON),
        mistakes = noteForSave(TradeNote.MISTAKES),
        strengths = noteForSave(TradeNote.STRENGTHS),
        lesson = noteForSave(TradeNote.LESSON),
        description = noteForSave(TradeNote.DESCRIPTION),
        imageIds = photos.filterIsInstance<DraftPhoto.Saved>().map { it.id },
    )

    fun updateNote(note: TradeNote, value: String): TradeDraft =
        copy(notes = if (value.isEmpty()) notes - note else notes + (note to value))

    private fun noteForSave(note: TradeNote): String? = notes[note]?.takeUnless { it.isBlank() }

    companion object {
        fun newTrade() = TradeDraft(symbol = "US30", timeframeInput = "5")

        fun from(trade: CompletedTrade) = with(trade.details) {
            TradeDraft(
                resultType = trade.finalResult.type,
                levelInput = trade.finalResult.level?.toString().orEmpty(),
                symbol = symbol.orEmpty(),
                direction = direction,
                timeframeInput = timeframeMinutes?.toString().orEmpty(),
                session = session,
                setups = setups,
                notes = TradeNote.entries.mapNotNull { note -> note.read(this)?.let { note to it } }.toMap(),
                photos = imageIds.map { DraftPhoto.Saved(it) },
            )
        }
    }
}

internal enum class TradeNote {
    MARKET_CONDITIONS, ENTRY_REASON, MISTAKES, STRENGTHS, LESSON, DESCRIPTION;

    fun read(details: TradeDetails): String? = when (this) {
        MARKET_CONDITIONS -> details.marketConditions
        ENTRY_REASON -> details.entryReason
        MISTAKES -> details.mistakes
        STRENGTHS -> details.strengths
        LESSON -> details.lesson
        DESCRIPTION -> details.description
    }
}

internal sealed interface DraftPhoto {
    data class Saved(val id: TradeImageId) : DraftPhoto
    class Picked(val source: TradeImageSource) : DraftPhoto
}

internal data class JournalEditor(
    val date: LocalDate,
    val tradeId: TradeId?,
    val initial: TradeDraft,
    val draft: TradeDraft = initial,
    val token: Any = Any(),
)

/** In-memory draft only; it can wait behind the PIN without keeping any Room consumer alive. */
internal class JournalEditorSession {
    private val mutableEditor = MutableStateFlow<JournalEditor?>(null)
    val editor = mutableEditor.asStateFlow()

    fun replace(value: JournalEditor?) {
        mutableEditor.value = value
    }

    fun addPickedPhoto(token: Any, source: TradeImageSource) {
        mutableEditor.update { current ->
            if (current == null || current.token !== token || current.draft.photos.size >= TradeDetails.MAX_IMAGES) current
            else current.copy(draft = current.draft.copy(photos = current.draft.photos + DraftPhoto.Picked(source)))
        }
    }
}

internal fun String.toPositiveTradeIntOrNull(): Int? {
    val value = trim()
    if (value.any { it !in '0'..'9' && it !in '۰'..'۹' && it !in '٠'..'٩' }) return null
    return value.toLocalizedIntOrNull()?.takeIf { it > 0 }
}

private val commonSymbols = listOf(
    "US30", "NAS100", "US500", "GER40", "UK100", "XAUUSD", "XAGUSD", "USOIL",
    "EURUSD", "GBPUSD", "USDJPY", "AUDUSD", "USDCHF", "USDCAD", "BTCUSD", "ETHUSD",
)

internal fun symbolSuggestions(input: String): List<String> {
    val query = input.trim()
    return commonSymbols.filter { it.contains(query, ignoreCase = true) }
        .sortedByDescending { it.startsWith(query, ignoreCase = true) }
        .take(5)
}
