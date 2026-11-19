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
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.data.local.toDomain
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
        val destinationDatabase = openAccountDatabase(applicationContext, vaultId)
        return try {
            destinationDatabase.runInTransaction<LegacyImportResult> {
                val destinationDao = destinationDatabase.tradeDao()
                val destinationTrades = destinationDao.snapshotForImport()
                    .map(TradeEntity::toDomain)
                    .canonicalOrder()
                when (val decision = decideLegacyImport(consent, sourceTrades, destinationTrades)) {
                    LegacyImportDecision.Copy -> {
                        sourceEntities.forEach { entity ->
                            if (destinationDao.insertForImport(entity) != entity.id) {
                                throw ImportVerificationException()
                            }
                        }
                        val verifiedEntities = destinationDao.snapshotForImport()
                        if (verifiedEntities != sourceEntities) {
                            throw ImportVerificationException()
                        }
                        LegacyImportResult.Imported(sourceEntities.size)
                    }

                    LegacyImportDecision.AlreadyImported ->
                        LegacyImportResult.AlreadyImported(sourceEntities.size)

                    LegacyImportDecision.NoLegacyTrades -> LegacyImportResult.NoLegacyTrades
                    LegacyImportDecision.SourceChanged -> LegacyImportResult.SourceChanged
                    is LegacyImportDecision.DestinationConflict ->
                        LegacyImportResult.DestinationConflict(decision.existingTradeCount)
                }
            }
        } finally {
            destinationDatabase.close()
        }
    }
}

private class ImportVerificationException : IllegalStateException()
