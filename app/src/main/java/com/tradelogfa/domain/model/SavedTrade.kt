package com.tradelogfa.domain.model

@JvmInline
value class TradeId(val value: Long) {
    init {
        require(value > 0) { "A saved trade ID must be positive." }
    }
}

data class SavedTrade(
    val id: TradeId,
    val trade: CompletedTrade,
)
