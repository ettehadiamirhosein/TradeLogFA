package com.tradelogfa.data.account

import android.content.Context
import com.tradelogfa.app.account.LegacyImportConsent
import com.tradelogfa.app.account.LegacyImportDecision
import com.tradelogfa.app.account.LegacyImportPreview
import com.tradelogfa.app.account.LegacyImportResult
import com.tradelogfa.app.account.LegacyTradeImporter
import com.tradelogfa.app.account.canonicalOrder
import com.tradelogfa.app.account.decideLegacyImport
import com.tradelogfa.app.account.legacyImportPreview
import com.tradelogfa.data.local.TradeEntity
import com.tradelogfa.data.local.TradeImageFiles
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.data.local.toDomain
import com.tradelogfa.domain.model.TradeImageId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RoomLegacyTradeImporter(
    context: Context,
    private val legacyDatabase: TradeLogDatabase,
    private val vaultRegistry: AccountVaultRegistry,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LegacyTradeImporter {
    private val applicationContext = context.applicationContext

    override suspend fun preview(): LegacyImportPreview = withContext(ioDispatcher) {
        val entities = legacyDatabase.runInTransaction<List<TradeEntity>> {
            legacyDatabase.tradeDao().snapshotForImport()
        }
        legacyImportPreview(entities.map(TradeEntity::toDomain))
    }

    override suspend fun import(consent: LegacyImportConsent): LegacyImportResult =
        withContext(ioDispatcher) {
            try {
                legacyDatabase.runInTransaction<LegacyImportResult> {
                    importWhileLegacyIsStable(consent)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: ImportVerificationException) {
                LegacyImportResult.VerificationFailed
            } catch (_: Exception) {
                LegacyImportResult.StorageFailure
            }
        }

    private fun importWhileLegacyIsStable(consent: LegacyImportConsent): LegacyImportResult {
        val sourceEntities = legacyDatabase.tradeDao().snapshotForImport()
        val sourceTrades = sourceEntities.map(TradeEntity::toDomain).canonicalOrder()
        if (legacyImportPreview(sourceTrades) != consent.preview) {
            return LegacyImportResult.SourceChanged
        }
        if (sourceTrades.isEmpty()) return LegacyImportResult.NoLegacyTrades

        val vaultId = vaultRegistry.getOrCreate(consent.accountId)
        val imageIds = sourceTrades.flatMap { it.trade.details.imageIds }.distinct()
        val sourceFiles by lazy {
            TradeImageFiles.forDatabase(applicationContext, checkNotNull(legacyDatabase.openHelper.databaseName))
        }
        val destinationFiles by lazy {
            TradeImageFiles.forDatabase(applicationContext, accountDatabaseName(vaultId))
        }
        val destinationDatabase = openAccountDatabase(applicationContext, vaultId)
        val newImages = mutableListOf<TradeImageId>()
        var readyToCommit = false
        return try {
            destinationDatabase.runInTransaction<LegacyImportResult> {
                val destinationDao = destinationDatabase.tradeDao()
                val destinationTrades = destinationDao.snapshotForImport()
                    .map(TradeEntity::toDomain)
                    .canonicalOrder()
                when (val decision = decideLegacyImport(consent, sourceTrades, destinationTrades)) {
                    LegacyImportDecision.Copy -> {
                        imageIds.forEach { id ->
                            if (destinationFiles.copyFrom(sourceFiles, id)) newImages += id
                        }
                        sourceEntities.forEach { entity ->
                            if (destinationDao.insertForImport(entity) != entity.id) {
                                throw ImportVerificationException()
                            }
                        }
                        val verifiedEntities = destinationDao.snapshotForImport()
                        if (verifiedEntities != sourceEntities) {
                            throw ImportVerificationException()
                        }
                        readyToCommit = true
                        LegacyImportResult.Imported(sourceEntities.size)
                    }

                    LegacyImportDecision.AlreadyImported -> {
                        if (imageIds.any { !destinationFiles.matches(sourceFiles, it) }) {
                            throw ImportVerificationException()
                        }
                        LegacyImportResult.AlreadyImported(sourceEntities.size)
                    }

                    LegacyImportDecision.NoLegacyTrades -> LegacyImportResult.NoLegacyTrades
                    LegacyImportDecision.SourceChanged -> LegacyImportResult.SourceChanged
                    is LegacyImportDecision.DestinationConflict ->
                        LegacyImportResult.DestinationConflict(decision.existingTradeCount)
                }
            }
        } catch (error: Exception) {
            // On an ambiguous commit failure prefer an unreferenced copy to a broken attachment.
            if (!readyToCommit) newImages.forEach { destinationFiles.deleteIfPresent(it) }
            throw error
        } finally {
            destinationDatabase.close()
        }
    }
}

private class ImportVerificationException : IllegalStateException()
