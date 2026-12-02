package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardFiltersTest {
    @Test
    fun `all includes legacy trades and a specific filter only requires its own field`() {
        val legacy = saved(1)
        val symbolOnly = saved(2, TradeDetails(symbol = "US30"))
        val otherSessionOnly = saved(3, TradeDetails(session = TradeSession.OTHER))
        val trades = listOf(legacy, symbolOnly, otherSessionOnly)

        assertFalse(DashboardFilters().isActive)
        assertEquals(trades, DashboardFilters().applyTo(trades))
        assertEquals(listOf(symbolOnly), DashboardFilters(symbol = "US30").applyTo(trades))
        assertEquals(listOf(otherSessionOnly), DashboardFilters(session = TradeSession.OTHER).applyTo(trades))
        assertTrue(DashboardFilters(timeframeMinutes = 5).applyTo(trades).isEmpty())
    }

    @Test
    fun `all active filters must match the same trade and symbol matching is exact`() {
        val details = TradeDetails(
            symbol = "  xauUSD ",
            session = TradeSession.LONDON,
            direction = TradeDirection.BUY,
            timeframeMinutes = 17,
            setups = setOf(TradeSetup.MTR, TradeSetup.ORIGIN_BREAKOUT),
        )
        val matching = saved(1, details)
        val variants = listOf(
            details.copy(symbol = "XAUUSDm"),
            details.copy(symbol = null),
            details.copy(session = TradeSession.ASIA),
            details.copy(session = null),
            details.copy(direction = TradeDirection.SELL),
            details.copy(direction = null),
            details.copy(timeframeMinutes = 15),
            details.copy(timeframeMinutes = null),
            details.copy(setups = setOf(TradeSetup.ORIGIN_BREAKOUT)),
            details.copy(setups = emptySet()),
        ).mapIndexed { index, variant -> saved(index + 2L, variant) }

        val filters = DashboardFilters("XAUUSD", TradeSession.LONDON, TradeDirection.BUY, 17, TradeSetup.MTR)
        assertTrue(filters.isActive)
        assertEquals(listOf(matching), filters.applyTo(variants + matching))
        assertTrue(filters.copy(symbol = "XAU").applyTo(variants + matching).isEmpty())
    }

    @Test
    fun `each M86 setup filters by its tag rather than the final outcome`() {
        assertEquals(8, TradeSetup.entries.size)
        val tagged = TradeSetup.entries.mapIndexed { index, setup ->
            saved(index + 1L, TradeDetails(setups = setOf(setup)))
        }
        val onlyBreakEvenOutcome = saved(100, result = TradeFinalResult.breakEven())
        for ((index, setup) in TradeSetup.entries.withIndex()) {
            assertEquals(listOf(tagged[index]), DashboardFilters(setup = setup).applyTo(tagged + onlyBreakEvenOutcome))
        }
    }

    @Test
    fun `symbol search and timeframe options use only distinct recorded values`() {
        val legacy = saved(1)
        assertEquals(DashboardFilterOptions(), DashboardFilterOptions.from(listOf(legacy)))
        val options = DashboardFilterOptions.from(
            listOf(
                saved(2, TradeDetails(symbol = " XAUUSD ", timeframeMinutes = 17)),
                saved(3, TradeDetails(symbol = "xauusd", timeframeMinutes = 17)),
                saved(4, TradeDetails(symbol = "XAGUSD", timeframeMinutes = 1440)),
                saved(5, TradeDetails(symbol = "نفت", timeframeMinutes = 1)),
                legacy,
            ),
        )

        assertEquals(listOf("XAGUSD", "XAUUSD", "نفت"), options.symbols)
        assertEquals(listOf(1, 17, 1440), options.timeframes)
        assertEquals(options.symbols, options.searchSymbols("  "))
        assertEquals(listOf("XAGUSD", "XAUUSD"), options.searchSymbols(" usd "))
        assertEquals(listOf("نفت"), options.searchSymbols("نف"))
        assertTrue(options.searchSymbols("US30").isEmpty())
    }

    private fun saved(
        id: Long,
        details: TradeDetails = TradeDetails(),
        result: TradeFinalResult = TradeFinalResult.takeProfit(1),
    ) = SavedTrade(TradeId(id), CompletedTrade(GregorianJournalDate(LocalDate.of(2026, 12, 2)), result, details))
}
