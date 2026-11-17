package com.tradelogfa.domain.model

enum class FinalResultType {
    TAKE_PROFIT,
    STOP_LOSS,
    BREAK_EVEN,
    MANUAL_CLOSE,
}

data class TradeFinalResult(
    val type: FinalResultType,
    val level: Int? = null,
) {
    init {
        when (type) {
            FinalResultType.TAKE_PROFIT,
            FinalResultType.STOP_LOSS,
            -> require(level != null && level > 0) {
                "Take-profit and stop-loss results require a positive level."
            }

            FinalResultType.BREAK_EVEN,
            FinalResultType.MANUAL_CLOSE,
            -> require(level == null) {
                "Break-even and manual-close results cannot have a level."
            }
        }
    }

    val score: Long
        get() = when (type) {
            FinalResultType.TAKE_PROFIT -> checkNotNull(level).toLong()
            FinalResultType.STOP_LOSS -> -checkNotNull(level).toLong()
            FinalResultType.BREAK_EVEN,
            FinalResultType.MANUAL_CLOSE,
            -> 0L
        }

    companion object {
        fun takeProfit(level: Int) = TradeFinalResult(FinalResultType.TAKE_PROFIT, level)

        fun stopLoss(level: Int) = TradeFinalResult(FinalResultType.STOP_LOSS, level)

        fun breakEven() = TradeFinalResult(FinalResultType.BREAK_EVEN)

        fun manualClose() = TradeFinalResult(FinalResultType.MANUAL_CLOSE)
    }
}
