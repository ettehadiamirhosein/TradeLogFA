package com.tradelogfa.domain.model

import java.util.UUID

enum class TradeDirection(val storageCode: String) {
    BUY("BUY"), SELL("SELL"),
}

enum class TradeSession(val storageCode: String) {
    ASIA("ASIA"), LONDON("LONDON"), NEW_YORK("NEW_YORK"), OTHER("OTHER"),
}

enum class TradeSetup(val storageCode: String) {
    BREAKEVEN("BREAKEVEN"),
    MTR("MTR"),
    ORIGIN_BREAKOUT("ORIGIN_BREAKOUT"),
    ORIGIN_REVERSAL("ORIGIN_REVERSAL"),
    DAY_RANGE_BREAKOUT("DAY_RANGE_BREAKOUT"),
    DAY_RANGE_REVERSAL("DAY_RANGE_REVERSAL"),
    PREVIOUS_DAY_RANGE_BREAKOUT("PREVIOUS_DAY_RANGE_BREAKOUT"),
    PREVIOUS_DAY_RANGE_REVERSAL("PREVIOUS_DAY_RANGE_REVERSAL"),
}

@JvmInline
value class TradeImageId(val value: String) {
    init {
        require(UUID.fromString(value).toString() == value) { "A trade image ID must be a canonical UUID." }
    }
}

/** Missing details remain unknown; creation defaults belong to the editor, not persistence. */
data class TradeDetails(
    val symbol: String? = null,
    val direction: TradeDirection? = null,
    val timeframeMinutes: Int? = null,
    val session: TradeSession? = null,
    val setups: Set<TradeSetup> = emptySet(),
    val marketConditions: String? = null,
    val entryReason: String? = null,
    val mistakes: String? = null,
    val strengths: String? = null,
    val lesson: String? = null,
    val description: String? = null,
    val imageIds: List<TradeImageId> = emptyList(),
) {
    init {
        require(symbol == null || (symbol.isNotBlank() && symbol.length <= MAX_SYMBOL_LENGTH)) {
            "Invalid trade symbol."
        }
        require(timeframeMinutes == null || timeframeMinutes > 0) { "Timeframe must be positive minutes." }
        // Keep even a fully populated UTF-8 row safely within Android's SQLite cursor window.
        require(listOf(marketConditions, entryReason, mistakes, strengths, lesson, description).all {
            it == null || it.length <= MAX_NOTE_LENGTH
        }) { "Trade note is too long." }
        require(imageIds.size <= MAX_IMAGES && imageIds.distinct().size == imageIds.size) {
            "Invalid trade image list."
        }
    }

    companion object {
        const val MAX_SYMBOL_LENGTH = 128
        const val MAX_NOTE_LENGTH = 16_384
        const val MAX_IMAGES = 5
        const val MAX_IMAGE_MIB = 20
    }
}
