package com.tradelogfa.data.repository

import com.tradelogfa.data.local.TradeDao
import com.tradelogfa.data.local.TradeImageFiles
import com.tradelogfa.data.local.toDomain
import com.tradelogfa.data.local.toEntity
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.repository.TradeImageSource
import com.tradelogfa.domain.repository.TradeImageWriteException
import com.tradelogfa.domain.repository.TradeRepository
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class RoomTradeRepository(
    private val tradeDao: TradeDao,
    private val imageFiles: TradeImageFiles? = null,
) : TradeRepository {
    private val mutations = Mutex()

    override fun observeTrades(): Flow<List<SavedTrade>> =
        tradeDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>> =
        tradeDao.observeByDate(date.value.toEpochDay())
            .map { entities -> entities.map { it.toDomain() } }

    override fun observeTrades(month: YearMonth): Flow<List<SavedTrade>> {
        val range = month.toEpochDayRange()
        return tradeDao.observeByEpochDayRange(
            startEpochDay = range.startInclusive,
            endExclusiveEpochDay = range.endExclusive,
        ).map { entities -> entities.map { it.toDomain() } }
    }

    override suspend fun getTrade(id: TradeId): SavedTrade? =
        tradeDao.getById(id.value)?.toDomain()

    override suspend fun createTrade(trade: CompletedTrade): TradeId = createTrade(trade, emptyList())

    override suspend fun createTrade(trade: CompletedTrade, imagesToCopy: List<TradeImageSource>): TradeId =
        mutations.withLock {
            require(trade.details.imageIds.isEmpty()) { "New trades cannot reuse a saved image ID." }
            saveWithImages(trade.details, imagesToCopy) { details ->
                TradeId(tradeDao.insert(trade.copy(details = details).toEntity()))
            }
        }

    override suspend fun updateTrade(trade: SavedTrade) = updateTrade(trade, emptyList())

    override suspend fun updateTrade(trade: SavedTrade, imagesToCopy: List<TradeImageSource>) {
        mutations.withLock {
            val existing = checkNotNull(getTrade(trade.id)) { "Cannot update missing trade ${trade.id.value}." }
            val previousImages = existing.trade.details.imageIds
            val retainedIds = trade.trade.details.imageIds
            require(retainedIds.all { it in previousImages }) { "A trade can only retain its own saved images." }
            saveWithImages(trade.trade.details, imagesToCopy) { details ->
                val updated = trade.copy(trade = trade.trade.copy(details = details))
                check(tradeDao.update(updated.toEntity()) == 1) {
                    "Cannot update missing trade ${trade.id.value}."
                }
            }
            deleteImages(previousImages - retainedIds.toSet())
        }
    }

    override suspend fun deleteTrade(id: TradeId) {
        mutations.withLock {
            val previousImages = if (imageFiles != null) getTrade(id)?.trade?.details?.imageIds.orEmpty() else emptyList()
            check(tradeDao.deleteById(id.value) == 1) { "Cannot delete missing trade ${id.value}." }
            deleteImages(previousImages)
        }
    }

    override suspend fun <T> readTradeImage(
        tradeId: TradeId,
        imageId: TradeImageId,
        read: (TradeImageSource) -> T,
    ): T? {
        val files = imageFiles ?: return null
        val trade = getTrade(tradeId) ?: return null
        if (imageId !in trade.trade.details.imageIds) return null
        return withContext(Dispatchers.IO) { read(files.source(imageId)) }
    }

    private suspend fun <T> saveWithImages(
        details: TradeDetails,
        imagesToCopy: List<TradeImageSource>,
        write: suspend (TradeDetails) -> T,
    ): T {
        if (imagesToCopy.isEmpty()) return write(details)
        require(details.imageIds.size + imagesToCopy.size <= TradeDetails.MAX_IMAGES)
        val files = checkNotNull(imageFiles) { "No private image directory is configured." }
        val copied = mutableListOf<TradeImageId>()
        var writeStarted = false
        try {
            withContext(Dispatchers.IO) {
                val context = currentCoroutineContext()
                imagesToCopy.forEach { source ->
                    try {
                        copied += files.copy(source, context::ensureActive)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        throw TradeImageWriteException(error)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            writeStarted = true
            return write(details.copy(imageIds = details.imageIds + copied))
        } catch (error: Exception) {
            // A cancelled Room call might already have committed. In that case retain the files,
            // even if unreferenced, rather than endanger a saved trade.
            if (!writeStarted || error !is CancellationException) deleteImages(copied)
            throw error
        }
    }

    private suspend fun deleteImages(ids: List<TradeImageId>) {
        val files = imageFiles ?: return
        if (ids.isNotEmpty()) withContext(NonCancellable + Dispatchers.IO) {
            ids.forEach(files::deleteIfPresent)
        }
    }
}

internal data class MonthEpochDayRange(
    val startInclusive: Long,
    val endExclusive: Long,
)

internal fun YearMonth.toEpochDayRange(): MonthEpochDayRange = MonthEpochDayRange(
    startInclusive = atDay(1).toEpochDay(),
    // The exclusive epoch-day boundary is valid even after YearMonth's last representable month.
    endExclusive = atEndOfMonth().toEpochDay() + 1L,
)
