package com.tradelogfa.data.account

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tradelogfa.app.account.LegacyImportConsent
import com.tradelogfa.app.account.LegacyImportResult
import com.tradelogfa.data.local.TradeEntity
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.data.repository.RoomTradeRepository
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.TradeFinalResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LegacyImportIntegrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val accountId = AuthUserId("integration-import-account")
    private val accountVault = AccountVaultId("30000000-0000-0000-0000-000000000003")
    private val legacyTestDatabaseName = "milestone_79_legacy_import_test.db"
    private val registry = FixedAccountVaultRegistry(mapOf(accountId to accountVault))
    private lateinit var legacyDatabase: TradeLogDatabase

    @Before
    fun setUp() {
        deleteTestDatabases()
        legacyDatabase = Room.databaseBuilder(
            context,
            TradeLogDatabase::class.java,
            legacyTestDatabaseName,
        ).build()
    }

    @After
    fun tearDown() {
        legacyDatabase.close()
        deleteTestDatabases()
    }

    @Test
    fun importPreservesSourceIdsAndIsSafeToRetryAfterCommit() = runTest {
        val legacyRepository = RoomTradeRepository(legacyDatabase.tradeDao())
        legacyRepository.createTrade(
            CompletedTrade(
                journalDate = GregorianJournalDate.of(2026, 11, 18),
                finalResult = TradeFinalResult.takeProfit(2),
            ),
        )
        legacyRepository.createTrade(
            CompletedTrade(
                journalDate = GregorianJournalDate.of(2026, 11, 19),
                finalResult = TradeFinalResult.stopLoss(1),
            ),
        )
        val importer = RoomLegacyTradeImporter(context, legacyDatabase, registry)
        val preview = importer.preview()
        val consent = LegacyImportConsent.afterExplicitUserConfirmation(accountId, preview)

        assertEquals(LegacyImportResult.Imported(2), importer.import(consent))
        assertEquals(LegacyImportResult.AlreadyImported(2), importer.import(consent))

        val legacySnapshot = snapshot(legacyDatabase)
        val accountDatabase = openAccountDatabase(context, accountVault)
        val accountSnapshot = try {
            snapshot(accountDatabase)
        } finally {
            accountDatabase.close()
        }

        assertEquals(listOf(1L, 2L), legacySnapshot.map { it.id })
        assertEquals(legacySnapshot, accountSnapshot)
    }

    private suspend fun snapshot(database: TradeLogDatabase): List<TradeEntity> =
        withContext(Dispatchers.IO) {
            database.tradeDao().snapshotForImport()
        }

    private fun deleteTestDatabases() {
        context.deleteDatabase(legacyTestDatabaseName)
        context.deleteDatabase(accountDatabaseName(accountVault))
    }
}
