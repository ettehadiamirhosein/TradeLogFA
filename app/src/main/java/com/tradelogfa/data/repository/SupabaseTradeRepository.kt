package com.tradelogfa.data.repository

import com.tradelogfa.data.local.TradeImageStager
import com.tradelogfa.data.remote.SupabaseTradeImages
import com.tradelogfa.data.remote.SupabaseTradeSession
import com.tradelogfa.data.remote.TRADE_DATE_COLUMN
import com.tradelogfa.data.remote.TRADE_ID_COLUMN
import com.tradelogfa.data.remote.TRADE_IMAGES_COLUMN
import com.tradelogfa.data.remote.TRADE_OWNER_COLUMN
import com.tradelogfa.data.remote.TradeImageObject
import com.tradelogfa.data.remote.toSavedTrade
import com.tradelogfa.data.remote.toStorageImageIds
import com.tradelogfa.data.remote.toSupabaseValues
import com.tradelogfa.data.remote.tradeIdFor
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.repository.TradeImageSource
import com.tradelogfa.domain.repository.TradeImageWriteException
import com.tradelogfa.domain.repository.TradeRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.PostgrestFilterBuilder
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal class SupabaseTradeRepository(
    private val client: SupabaseClient,
    private val session: SupabaseTradeSession,
    private val stager: TradeImageStager,
) : TradeRepository {
    private val owner = session.accountId
    private val table = client.postgrest.from("completed_trades")
    private val images = SupabaseTradeImages(client, owner)
    private val changes = MutableStateFlow(0L)
    private val mutations = Mutex()
    private val pendingImageDeletes = linkedSetOf<TradeImageObject>()

    override fun observeTrades(): Flow<List<SavedTrade>> = observeRows(order = NEWEST_DAY_FIRST)

    override fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>> = observeRows {
        eq(TRADE_DATE_COLUMN, date.value.toEpochDay())
    }

    override fun observeTrades(month: YearMonth): Flow<List<SavedTrade>> {
        val range = month.toEpochDayRange()
        return observeRows(order = OLDEST_DAY_FIRST) {
            // The pinned SDK drops repeated top-level predicates on one column; keep both bounds in one group.
            and {
                gte(TRADE_DATE_COLUMN, range.startInclusive)
                lt(TRADE_DATE_COLUMN, range.endExclusive)
            }
        }
    }

    override suspend fun getTrade(id: TradeId): SavedTrade? = withActiveSession {
        val rows = table.select {
            filter { ownedTrade(id) }
            limit(2)
        }.decodeList<JsonObject>()
        check(rows.size <= 1) { "Expected at most one trade for the requested ID." }
        rows.singleOrNull()?.toSavedTrade(owner)?.also { check(it.id == id) }
    }

    override suspend fun createTrade(trade: CompletedTrade): TradeId = createTrade(trade, emptyList())

    override suspend fun createTrade(trade: CompletedTrade, imagesToCopy: List<TradeImageSource>): TradeId =
        mutations.withLock {
            require(trade.details.imageIds.isEmpty()) { "New trades cannot reuse a saved image ID." }
            val id = if (imagesToCopy.isEmpty()) {
                withActiveSession {
                    val rows = table.insert(trade.toSupabaseValues(includeDate = true)) {
                        // Supabase assigns id and user_id from the identity and auth.uid() defaults.
                        defaultToNull = false
                        select(TRADE_IDENTITY)
                    }.decodeList<JsonObject>()
                    checkNotNull(rows.singleOrNull()?.tradeIdFor(owner)) { "Creating a trade must return exactly one row." }
                }
            } else {
                saveWithNewImages(trade, imagesToCopy, existing = null)
            }
            invalidate()
            flushImageDeletes()
            id
        }

    override suspend fun updateTrade(trade: SavedTrade) = updateTrade(trade, emptyList())

    override suspend fun updateTrade(trade: SavedTrade, imagesToCopy: List<TradeImageSource>) {
        mutations.withLock {
            val existing = checkNotNull(getTrade(trade.id)) { "Cannot update missing trade ${trade.id.value}." }
            require(existing.trade.journalDate == trade.trade.journalDate) { "A saved trade's journal date cannot change." }
            require(trade.trade.details.imageIds.all { it in existing.trade.details.imageIds }) {
                "A trade can only retain its own saved images."
            }
            val previousImages = existing.trade.details.imageIds
            if (imagesToCopy.isEmpty()) {
                withActiveSession {
                    val rows = table.update(trade.trade.toSupabaseValues(includeDate = false)) {
                        filter {
                            ownedTrade(trade.id)
                            // An editor on a second device may have changed the attachments since the read.
                            val expected = previousImages.toStorageImageIds()
                            if (expected == null) exact(TRADE_IMAGES_COLUMN, null) else eq(TRADE_IMAGES_COLUMN, expected)
                        }
                        select(TRADE_IDENTITY)
                    }.decodeList<JsonObject>()
                    check(rows.singleOrNull()?.tradeIdFor(owner) == trade.id) {
                        "The trade is missing or its images changed. Reload before editing."
                    }
                }
            } else {
                saveWithNewImages(trade.trade, imagesToCopy, existing)
            }
            invalidate()
            removeUnlinkedImages(trade.id, previousImages - trade.trade.details.imageIds.toSet())
        }
    }

    override suspend fun deleteTrade(id: TradeId) {
        mutations.withLock {
            val removedImages = withActiveSession {
                val rows = table.delete {
                    filter { ownedTrade(id) }
                    select(Columns.list(TRADE_ID_COLUMN, TRADE_OWNER_COLUMN, TRADE_IMAGES_COLUMN))
                }.decodeList<JsonObject>()
                val row = checkNotNull(rows.singleOrNull()) { "Deleting a trade must affect exactly one row." }
                check(row.tradeIdFor(owner) == id)
                row[TRADE_IMAGES_COLUMN]?.jsonPrimitive?.contentOrNull?.split(',').orEmpty().map(::TradeImageId)
            }
            invalidate()
            removeUnlinkedImages(id, removedImages)
        }
    }

    private suspend fun saveWithNewImages(
        trade: CompletedTrade,
        sources: List<TradeImageSource>,
        existing: SavedTrade?,
    ): TradeId {
        require(trade.details.imageIds.size + sources.size <= TradeDetails.MAX_IMAGES)
        try {
            return stager.withStagedImages(sources) { staged ->
                val newIds = staged.map { it.id }
                val reservation = withActiveSession { images.begin(existing?.id, newIds) }
                try {
                    staged.forEach { image -> withActiveSession { images.upload(reservation.tradeId, image) } }
                    val previousImages = existing?.trade?.details?.imageIds
                    val publish: suspend () -> TradeId = {
                        withActiveSession { images.publish(reservation, trade, previousImages) }
                    }
                    // Only the publish operation is idempotent. Retry a lost response with the same reservation.
                    try {
                        publish()
                    } catch (_: HttpRequestTimeoutException) {
                        publish()
                    } catch (_: HttpRequestException) {
                        publish()
                    }
                } catch (error: Exception) {
                    withContext(NonCancellable) {
                        val aborted = runCatching { withActiveSession { images.abort(reservation) } }.getOrDefault(false)
                        if (aborted) removeUnlinkedImages(reservation.tradeId, newIds)
                    }
                    throw error
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw TradeImageWriteException(error)
        }
    }

    private suspend fun removeUnlinkedImages(id: TradeId, ids: List<TradeImageId>) {
        ids.mapTo(pendingImageDeletes) { TradeImageObject(id, it) }
        flushImageDeletes()
    }

    private suspend fun flushImageDeletes() {
        if (pendingImageDeletes.isEmpty()) return
        try {
            withActiveSession { images.delete(pendingImageDeletes) }
            pendingImageDeletes.clear()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // The trade write is already confirmed. Retry file cleanup on the next write in this session.
        }
    }

    override suspend fun <T> readTradeImage(
        tradeId: TradeId,
        imageId: TradeImageId,
        read: (TradeImageSource) -> T,
    ): T? {
        val trade = getTrade(tradeId) ?: return null
        if (imageId !in trade.trade.details.imageIds) return null
        val bytes = try {
            withActiveSession {
                images.download(TradeImageObject(tradeId, imageId))
            }
        } catch (error: RestException) {
            if (error.statusCode == 404) return null
            throw error
        }
        return withContext(Dispatchers.IO) {
            session.requireAccessToken()
            read(TradeImageSource { bytes.inputStream() })
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeRows(
        order: Comparator<SavedTrade>? = null,
        dateFilter: PostgrestFilterBuilder.() -> Unit = {},
    ): Flow<List<SavedTrade>> = changes.mapLatest {
        val rows = loadRows(dateFilter)
        if (order == null) rows else rows.sortedWith(order)
    }.distinctUntilChanged()

    private suspend fun loadRows(dateFilter: PostgrestFilterBuilder.() -> Unit): List<SavedTrade> {
        val trades = mutableListOf<SavedTrade>()
        var lastId = 0L
        while (true) {
            val page = withActiveSession {
                table.select {
                    filter {
                        eq(TRADE_OWNER_COLUMN, owner.value)
                        gt(TRADE_ID_COLUMN, lastId)
                        dateFilter()
                    }
                    order(TRADE_ID_COLUMN, Order.ASCENDING)
                    limit(PAGE_SIZE)
                }.decodeList<JsonObject>().map { it.toSavedTrade(owner) }
            }
            // A server row cap may be smaller than PAGE_SIZE; only an empty page ends the scan.
            if (page.isEmpty()) return trades
            page.forEach { trade ->
                check(trade.id.value > lastId) { "Invalid order in a page of trades." }
                lastId = trade.id.value
                trades += trade
            }
        }
    }

    private fun PostgrestFilterBuilder.ownedTrade(id: TradeId) {
        eq(TRADE_OWNER_COLUMN, owner.value)
        eq(TRADE_ID_COLUMN, id.value)
    }

    private fun invalidate() = changes.update { it + 1L }

    private suspend fun <T> withActiveSession(request: suspend () -> T): T {
        session.requireAccessToken()
        return request().also { session.requireAccessToken() }
    }

    private companion object {
        const val PAGE_SIZE = 250L
        val TRADE_IDENTITY = Columns.list(TRADE_ID_COLUMN, TRADE_OWNER_COLUMN)
        val NEWEST_DAY_FIRST = compareByDescending<SavedTrade> { it.trade.journalDate.value }.thenBy { it.id.value }
        val OLDEST_DAY_FIRST = compareBy<SavedTrade> { it.trade.journalDate.value }.thenBy { it.id.value }
    }
}
