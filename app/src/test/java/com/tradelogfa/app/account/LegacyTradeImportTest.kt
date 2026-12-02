package com.tradelogfa.app.account

import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LegacyTradeImportTest {
    @Test
    fun `snapshot fingerprint is deterministic regardless of input ordering`() {
        val first = savedTrade(1, day = 1, level = 2)
        val second = savedTrade(2, day = 2, level = 1)

        assertEquals(
            legacyImportPreview(listOf(first, second)),
            legacyImportPreview(listOf(second, first)),
        )
    }

    @Test
    fun `consent applies only to exact legacy snapshot`() {
        val source = listOf(savedTrade(1, day = 1, level = 2))
        val consent = LegacyImportConsent.afterExplicitUserConfirmation(
            accountId = AuthUserId("account-a"),
            preview = legacyImportPreview(source),
        )
        val changedSource = source + savedTrade(2, day = 2, level = 1)

        assertEquals(
            LegacyImportDecision.SourceChanged,
            decideLegacyImport(consent, changedSource, emptyList()),
        )
    }

    @Test
    fun `empty destination copies and exact destination is retry safe`() {
        val source = listOf(
            savedTrade(1, day = 1, level = 2),
            savedTrade(2, day = 2, level = 1),
        )
        val consent = LegacyImportConsent.afterExplicitUserConfirmation(
            accountId = AuthUserId("account-a"),
            preview = legacyImportPreview(source),
        )

        assertEquals(LegacyImportDecision.Copy, decideLegacyImport(consent, source, emptyList()))
        assertEquals(
            LegacyImportDecision.AlreadyImported,
            decideLegacyImport(consent, source, source.reversed()),
        )
    }

    @Test
    fun `nonempty different destination is never merged automatically`() {
        val source = listOf(savedTrade(1, day = 1, level = 2))
        val destination = listOf(savedTrade(10, day = 10, level = 3))
        val consent = LegacyImportConsent.afterExplicitUserConfirmation(
            accountId = AuthUserId("account-a"),
            preview = legacyImportPreview(source),
        )

        assertEquals(
            LegacyImportDecision.DestinationConflict(existingTradeCount = 1),
            decideLegacyImport(consent, source, destination),
        )
    }

    @Test
    fun `fingerprint detects persisted trade changes`() {
        val original = savedTrade(1, day = 1, level = 2)

        assertNotEquals(
            legacyImportPreview(listOf(original)),
            legacyImportPreview(listOf(savedTrade(1, day = 1, level = 3))),
        )
    }

    @Test
    fun `consent rejects an edit that only changes advanced details or photos`() {
        val original = savedTrade(1, day = 1, level = 2)
        val preview = legacyImportPreview(listOf(original))
        val consent = LegacyImportConsent.afterExplicitUserConfirmation(AuthUserId("account-a"), preview)
        val changed = original.copy(trade = original.trade.copy(details = original.trade.details.copy(description = "تغییر|\n")))
        val withPhoto = original.copy(trade = original.trade.copy(details = original.trade.details.copy(
            imageIds = listOf(TradeImageId("10000000-0000-0000-0000-000000000001")),
        )))

        assertEquals(LegacyImportDecision.SourceChanged, decideLegacyImport(consent, listOf(changed), emptyList()))
        assertEquals(LegacyImportDecision.SourceChanged, decideLegacyImport(consent, listOf(withPhoto), emptyList()))
    }
}

private fun savedTrade(id: Long, day: Int, level: Int): SavedTrade = SavedTrade(
    id = TradeId(id),
    trade = CompletedTrade(
        journalDate = GregorianJournalDate.of(2026, 11, day),
        finalResult = TradeFinalResult.takeProfit(level),
    ),
)
