package com.tradelogfa.data.local

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TradeDetailsMappingTest {
    private val day = GregorianJournalDate.of(2026, 12, 2)

    @Test
    fun `complete details round trip through stable Room field values`() {
        val images = listOf(
            TradeImageId("88888888-0000-0000-0000-000000000001"),
            TradeImageId("11111111-0000-0000-0000-000000000002"),
        )
        val details = TradeDetails(
            symbol = "XAUUSD", direction = TradeDirection.BUY, timeframeMinutes = Int.MAX_VALUE,
            session = TradeSession.LONDON, setups = TradeSetup.entries.reversed().toSet(),
            marketConditions = "روند افزایشی", entryReason = "دلیل ورود", mistakes = "اشتباه‌ها",
            strengths = "نقاط قوت", lesson = "درس", description = "خط اول\nخط دوم|،", imageIds = images,
        )
        val trade = SavedTrade(TradeId(9), CompletedTrade(day, TradeFinalResult.stopLoss(2), details))
        val entity = trade.toEntity()

        assertEquals("BUY", entity.direction)
        assertEquals("LONDON", entity.session)
        assertEquals(TradeSetup.entries.map { it.storageCode }.sorted().joinToString(","), entity.setups)
        assertEquals(images.joinToString(",") { it.value }, entity.imageIds)
        assertEquals(trade, entity.toDomain())
        assertEquals(-2L, entity.toDomain().trade.finalResult.score)
    }

    @Test
    fun `v1 shape maps to unknown details with no new trade defaults`() {
        val entity = TradeEntity(11, day.value.toEpochDay(), FinalResultType.TAKE_PROFIT, 3)
        val trade = entity.toDomain()
        assertEquals(TradeDetails(), trade.trade.details)
        assertNull(trade.toEntity().setups)
        assertNull(trade.toEntity().imageIds)
        assertEquals(entity, trade.toEntity())
    }

    @Test
    fun `unknown codes and nonpositive minutes are rejected rather than guessed`() {
        val entity = TradeEntity(7, day.value.toEpochDay(), FinalResultType.BREAK_EVEN, null)
        assertThrows(NoSuchElementException::class.java) { entity.copy(direction = "future").toDomain() }
        assertThrows(NoSuchElementException::class.java) { entity.copy(session = "future").toDomain() }
        assertThrows(NoSuchElementException::class.java) { entity.copy(setups = "MISSPELLED").toDomain() }
        assertThrows(IllegalArgumentException::class.java) { entity.copy(timeframeMinutes = 0).toDomain() }
        assertThrows(IllegalArgumentException::class.java) { TradeImageId("../image") }
    }
}
