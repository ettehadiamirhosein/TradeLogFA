package com.tradelogfa.domain.repository

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import java.io.InputStream
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

/** Opens a fresh stream on demand. The caller of [open] closes it. */
fun interface TradeImageSource {
    fun open(): InputStream
}

class TradeImageWriteException(cause: Exception) : Exception("Could not save a trade image.", cause)

interface TradeRepository {
    fun observeTrades(): Flow<List<SavedTrade>>

    fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>>

    fun observeTrades(month: YearMonth): Flow<List<SavedTrade>>

    suspend fun getTrade(id: TradeId): SavedTrade?

    suspend fun createTrade(trade: CompletedTrade): TradeId

    /** Copies the selected images into this journal as part of saving the trade. */
    suspend fun createTrade(trade: CompletedTrade, imagesToCopy: List<TradeImageSource>): TradeId {
        check(imagesToCopy.isEmpty()) { "This repository does not support trade images." }
        return createTrade(trade)
    }

    /**
     * Replaces the persisted trade identified by [SavedTrade.id].
     *
     * Completes normally only when persistence reports exactly one affected trade.
     *
     * @throws IllegalStateException when the trade ID does not exist or persistence reports an
     * affected-row count other than one.
     */
    suspend fun updateTrade(trade: SavedTrade)

    suspend fun updateTrade(trade: SavedTrade, imagesToCopy: List<TradeImageSource>) {
        check(imagesToCopy.isEmpty()) { "This repository does not support trade images." }
        updateTrade(trade)
    }

    /** Reads a trade's own private attachment. Consume the source inside [read]; do not retain it. */
    suspend fun <T> readTradeImage(
        tradeId: TradeId,
        imageId: TradeImageId,
        read: (TradeImageSource) -> T,
    ): T? = null

    /**
     * Permanently removes the persisted trade identified by [id].
     *
     * Completes normally only when persistence reports exactly one affected trade.
     *
     * @throws IllegalStateException when the trade ID does not exist or persistence reports an
     * affected-row count other than one.
     */
    suspend fun deleteTrade(id: TradeId)
}
