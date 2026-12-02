package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup

/** A null filter means All, including trades where that field was never recorded. */
data class DashboardFilters(
    val symbol: String? = null,
    val session: TradeSession? = null,
    val direction: TradeDirection? = null,
    val timeframeMinutes: Int? = null,
    val setup: TradeSetup? = null,
) {
    val isActive: Boolean get() =
        symbol != null || session != null || direction != null || timeframeMinutes != null || setup != null

    fun applyTo(trades: List<SavedTrade>): List<SavedTrade> {
        if (!isActive) return trades
        val selectedSymbol = symbol?.trim()
        return trades.filter { saved ->
            val details = saved.trade.details
            (session == null || session == details.session) &&
                (direction == null || direction == details.direction) &&
                (timeframeMinutes == null || timeframeMinutes == details.timeframeMinutes) &&
                (setup == null || setup in details.setups) &&
                (selectedSymbol == null || selectedSymbol.equals(details.symbol?.trim(), ignoreCase = true))
        }
    }
}

/** Derived from the current journal before applying any filters or period. */
data class DashboardFilterOptions(
    val symbols: List<String> = emptyList(),
    val timeframes: List<Int> = emptyList(),
) {
    fun searchSymbols(input: String): List<String> {
        val query = input.trim()
        return if (query.isEmpty()) symbols else symbols.filter { it.contains(query, ignoreCase = true) }
    }

    companion object {
        fun from(trades: List<SavedTrade>): DashboardFilterOptions {
            val symbols = sortedSetOf(String.CASE_INSENSITIVE_ORDER)
            val timeframes = sortedSetOf<Int>()
            for (saved in trades) {
                val details = saved.trade.details
                details.symbol?.let { symbols.add(it.trim()) }
                details.timeframeMinutes?.let(timeframes::add)
            }
            return DashboardFilterOptions(symbols.toList(), timeframes.toList())
        }
    }
}
