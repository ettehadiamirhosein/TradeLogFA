package com.tradelogfa.app.account

import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.SavedTrade
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class LegacyImportPreview(
    val tradeCount: Int,
    val fingerprint: String,
) {
    init {
        require(tradeCount >= 0) { "A legacy trade count cannot be negative." }
        require(fingerprint.matches(SHA_256_PATTERN)) {
            "A legacy snapshot fingerprint must be a SHA-256 value."
        }
    }
}

class LegacyImportConsent private constructor(
    internal val accountId: AuthUserId,
    internal val preview: LegacyImportPreview,
) {
    companion object {
        fun afterExplicitUserConfirmation(
            accountId: AuthUserId,
            preview: LegacyImportPreview,
        ): LegacyImportConsent = LegacyImportConsent(accountId, preview)
    }
}

interface LegacyTradeImporter {
    suspend fun preview(): LegacyImportPreview

    suspend fun import(consent: LegacyImportConsent): LegacyImportResult
}

sealed interface LegacyImportResult {
    data class Imported(val tradeCount: Int) : LegacyImportResult

    data class AlreadyImported(val tradeCount: Int) : LegacyImportResult

    data object NoLegacyTrades : LegacyImportResult

    data object SourceChanged : LegacyImportResult

    data class DestinationConflict(val existingTradeCount: Int) : LegacyImportResult

    data object VerificationFailed : LegacyImportResult

    data object StorageFailure : LegacyImportResult
}

internal sealed interface LegacyImportDecision {
    data object Copy : LegacyImportDecision

    data object AlreadyImported : LegacyImportDecision

    data object NoLegacyTrades : LegacyImportDecision

    data object SourceChanged : LegacyImportDecision

    data class DestinationConflict(val existingTradeCount: Int) : LegacyImportDecision
}

internal fun decideLegacyImport(
    consent: LegacyImportConsent,
    sourceTrades: List<SavedTrade>,
    destinationTrades: List<SavedTrade>,
): LegacyImportDecision {
    val canonicalSource = sourceTrades.canonicalOrder()
    if (legacyImportPreview(canonicalSource) != consent.preview) {
        return LegacyImportDecision.SourceChanged
    }
    if (canonicalSource.isEmpty()) return LegacyImportDecision.NoLegacyTrades

    val canonicalDestination = destinationTrades.canonicalOrder()
    return when {
        canonicalDestination.isEmpty() -> LegacyImportDecision.Copy
        canonicalDestination == canonicalSource -> LegacyImportDecision.AlreadyImported
        else -> LegacyImportDecision.DestinationConflict(canonicalDestination.size)
    }
}

internal fun legacyImportPreview(trades: List<SavedTrade>): LegacyImportPreview {
    val digest = MessageDigest.getInstance("SHA-256")
    trades.canonicalOrder().forEach { savedTrade ->
        val trade = savedTrade.trade
        val canonicalLine = buildString {
            append(savedTrade.id.value)
            append('|')
            append(trade.journalDate.value.toEpochDay())
            append('|')
            append(trade.finalResult.type.name)
            append('|')
            append(trade.finalResult.level?.toString() ?: "null")
            append('\n')
        }
        digest.update(canonicalLine.toByteArray(StandardCharsets.UTF_8))
        with(trade.details) {
            // Length prefixes keep Persian prose (including newlines and delimiters) unambiguous.
            listOf(
                symbol, direction?.storageCode, timeframeMinutes?.toString(), session?.storageCode,
                setups.map { it.storageCode }.sorted().joinToString(","),
                marketConditions, entryReason, mistakes, strengths, lesson, description,
                imageIds.joinToString(",") { it.value },
            ).forEach { value ->
                val bytes = value?.toByteArray(StandardCharsets.UTF_8)
                digest.update("${bytes?.size ?: -1}:".toByteArray(StandardCharsets.UTF_8))
                if (bytes != null) digest.update(bytes)
            }
        }
    }
    return LegacyImportPreview(
        tradeCount = trades.size,
        fingerprint = digest.digest().joinToString(separator = "") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        },
    )
}

internal fun List<SavedTrade>.canonicalOrder(): List<SavedTrade> = sortedBy { it.id.value }

private val SHA_256_PATTERN = Regex("[0-9a-f]{64}")
