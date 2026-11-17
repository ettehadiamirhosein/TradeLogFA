package com.tradelogfa.data.local

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TradeEntityMappingTest {
    @Test
    fun `saved TP trade round trip preserves identity date level and score`() {
        val savedTrade = SavedTrade(
            id = TradeId(42),
            trade = CompletedTrade(
                journalDate = GregorianJournalDate.of(2026, 11, 13),
                finalResult = TradeFinalResult.takeProfit(3),
            ),
        )

        val restored = savedTrade.toEntity().toDomain()

        assertEquals(savedTrade, restored)
        assertEquals(3L, restored.trade.finalResult.score)
    }

    @Test
    fun `manual close persists without a level`() {
        val trade = CompletedTrade(
            journalDate = GregorianJournalDate.of(2026, 11, 14),
            finalResult = TradeFinalResult.manualClose(),
        )

        val entity = trade.toEntity()

        assertNull(entity.resultLevel)
        assertEquals(0L, entity.resultType.let { TradeFinalResult(it, entity.resultLevel).score })
    }
}
