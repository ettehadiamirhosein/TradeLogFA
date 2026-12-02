package com.tradelogfa.presentation.journal

import com.tradelogfa.R
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup

internal val TradeDirection.label: Int get() = when (this) {
    TradeDirection.BUY -> R.string.trade_direction_buy
    TradeDirection.SELL -> R.string.trade_direction_sell
}

internal val TradeSession.label: Int get() = when (this) {
    TradeSession.ASIA -> R.string.trade_session_asia
    TradeSession.LONDON -> R.string.trade_session_london
    TradeSession.NEW_YORK -> R.string.trade_session_new_york
    TradeSession.OTHER -> R.string.trade_session_other
}

internal val TradeSetup.label: Int get() = when (this) {
    TradeSetup.BREAKEVEN -> R.string.trade_setup_breakeven
    TradeSetup.MTR -> R.string.trade_setup_mtr
    TradeSetup.ORIGIN_BREAKOUT -> R.string.trade_setup_origin_breakout
    TradeSetup.ORIGIN_REVERSAL -> R.string.trade_setup_origin_reversal
    TradeSetup.DAY_RANGE_BREAKOUT -> R.string.trade_setup_day_range_breakout
    TradeSetup.DAY_RANGE_REVERSAL -> R.string.trade_setup_day_range_reversal
    TradeSetup.PREVIOUS_DAY_RANGE_BREAKOUT -> R.string.trade_setup_previous_day_range_breakout
    TradeSetup.PREVIOUS_DAY_RANGE_REVERSAL -> R.string.trade_setup_previous_day_range_reversal
}

internal val TradeNote.label: Int get() = when (this) {
    TradeNote.MARKET_CONDITIONS -> R.string.trade_note_market_conditions
    TradeNote.ENTRY_REASON -> R.string.trade_note_entry_reason
    TradeNote.MISTAKES -> R.string.trade_note_mistakes
    TradeNote.STRENGTHS -> R.string.trade_note_strengths
    TradeNote.LESSON -> R.string.trade_note_lesson
    TradeNote.DESCRIPTION -> R.string.trade_note_description
}
