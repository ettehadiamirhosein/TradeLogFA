package com.tradelogfa.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tradelogfa.app.account.LegacyImportConsent
import com.tradelogfa.app.account.LegacyImportResult
import com.tradelogfa.data.account.AccountVaultId
import com.tradelogfa.data.account.FixedAccountVaultRegistry
import com.tradelogfa.data.account.RoomAccountTradeStoreFactory
import com.tradelogfa.data.account.RoomLegacyTradeImporter
import com.tradelogfa.data.account.accountDatabaseName
import com.tradelogfa.data.repository.RoomTradeRepository
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeDirection
import com.tradelogfa.domain.model.TradeFinalResult
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.model.TradeSession
import com.tradelogfa.domain.model.TradeSetup
import com.tradelogfa.domain.repository.TradeImageSource
import com.tradelogfa.domain.repository.TradeImageWriteException
import com.tradelogfa.domain.repository.TradeRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TradeLogV2IntegrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val fixtures = mutableSetOf<String>()
    private val firstDay = GregorianJournalDate.of(2026, 11, 30)
    private val nextDay = GregorianJournalDate.of(2026, 12, 1)
    private val v1Trades = listOf(
        SavedTrade(TradeId(11), CompletedTrade(firstDay, TradeFinalResult.takeProfit(3))),
        SavedTrade(TradeId(37), CompletedTrade(firstDay, TradeFinalResult.stopLoss(2))),
        SavedTrade(TradeId(42), CompletedTrade(nextDay, TradeFinalResult.breakEven())),
        SavedTrade(TradeId(81), CompletedTrade(nextDay, TradeFinalResult.manualClose())),
    )

    @After
    fun removeTestFixtures() {
        fixtures.forEach { name ->
            context.deleteDatabase(name)
            imageDirectory(name).let { directory ->
                directory.listFiles()?.forEach { it.delete() }
                directory.delete()
            }
        }
    }

    @Test
    fun legacyV1MigrationPreservesRowsScoreIndexAndSequenceWithNullNewColumns() = runTest {
        val name = newLocalName()
        createV1(name)
        withLocalDatabase(name) { database, repository ->
            assertMigratedTrades(repository)
            withContext(Dispatchers.IO) {
                val db = database.openHelper.readableDatabase
                assertEquals(2, db.version)
                db.query(
                    "SELECT symbol, direction, timeframe_minutes, session, setups, market_conditions, " +
                        "entry_reason, mistakes, strengths, lesson, description, image_ids FROM completed_trades",
                ).use { cursor ->
                    assertEquals(4, cursor.count)
                    while (cursor.moveToNext()) {
                        assertTrue((0 until cursor.columnCount).all(cursor::isNull))
                    }
                }
                db.query("PRAGMA index_info(index_completed_trades_journal_date)").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("journal_date_epoch_day", cursor.getString(cursor.getColumnIndexOrThrow("name")))
                }
            }
            assertEquals(151L, repository.createTrade(CompletedTrade(firstDay, TradeFinalResult.breakEven())).value)
        }
        withLocalDatabase(name) { _, repository -> assertMigratedTrades(repository, afterInsert = true) }
    }

    @Test
    fun accountV1MigratesThroughTheRealVaultFactoryWithoutTouchingAnotherVault() = runTest {
        val oldVault = newAccount()
        val otherVault = newAccount()
        createV1(oldVault.name)
        val factory = RoomAccountTradeStoreFactory(
            context, FixedAccountVaultRegistry(mapOf(oldVault.id to oldVault.vault, otherVault.id to otherVault.vault)),
        )

        val oldStore = factory.open(oldVault.id)
        try {
            assertMigratedTrades(oldStore.tradeRepository)
            assertEquals(151L, oldStore.tradeRepository.createTrade(CompletedTrade(nextDay, TradeFinalResult.manualClose())).value)
        } finally {
            oldStore.close()
        }
        val otherStore = factory.open(otherVault.id)
        try {
            assertTrue(otherStore.tradeRepository.observeTrades().first().isEmpty())
        } finally {
            otherStore.close()
        }
    }

    @Test
    fun advancedFieldsAndPrivateImagesSurviveReopenAndSupportSafeUpdateAndDelete() = runTest {
        val name = newLocalName()
        val red = png(Color.RED)
        val blue = png(Color.BLUE)
        val green = png(Color.GREEN)
        val details = TradeDetails(
            symbol = "US30.cash", direction = TradeDirection.SELL, timeframeMinutes = 1,
            session = TradeSession.NEW_YORK, setups = TradeSetup.entries.toSet(), marketConditions = "بازار خنثی",
            entryReason = "شکست مبدأ", mistakes = "زود وارد شدم", strengths = "مدیریت خروج",
            lesson = "صبر", description = "خط اول\nخط دوم|",
        )
        val trade = CompletedTrade(firstDay, TradeFinalResult.takeProfit(3), details)
        val id = withLocalDatabase(name) { _, repository ->
            repository.createTrade(trade, listOf(red.source(), blue.source()))
        }

        val updated = withLocalDatabase(name) { _, repository ->
            val loaded = checkNotNull(repository.getTrade(id))
            val images = loaded.trade.details.imageIds
            assertEquals(2, images.size)
            assertEquals(trade.copy(details = details.copy(imageIds = images)), loaded.trade)
            assertArrayEquals(red, repository.readBytes(id, images[0]))
            assertArrayEquals(blue, repository.readBytes(id, images[1]))

            val newTrade = loaded.trade.copy(
                finalResult = TradeFinalResult.stopLoss(2),
                details = details.copy(mistakes = null, imageIds = images.drop(1)),
            )
            var copyFailed = false
            try {
                repository.updateTrade(
                    SavedTrade(id, newTrade),
                    listOf(green.source(), TradeImageSource { throw IOException("Unavailable picker image") }),
                )
            } catch (_: TradeImageWriteException) {
                copyFailed = true
            }
            assertTrue(copyFailed)
            assertEquals(loaded, repository.getTrade(id))
            assertEquals(images.map { it.value }.toSet(), imageDirectory(name).list().orEmpty().toSet())

            repository.updateTrade(SavedTrade(id, newTrade), listOf(green.source()))
            assertNull(repository.readBytes(id, images[0]))
            val saved = checkNotNull(repository.getTrade(id))
            assertEquals(-2L, saved.trade.finalResult.score)
            assertEquals(images[1], saved.trade.details.imageIds.first())
            assertNull(saved.trade.details.mistakes)
            assertArrayEquals(green, repository.readBytes(id, saved.trade.details.imageIds.last()))
            assertEquals(saved.trade.details.imageIds.map { it.value }.toSet(), imageDirectory(name).list().orEmpty().toSet())
            saved
        }

        withLocalDatabase(name) { _, repository ->
            assertEquals(updated, repository.observeTrades(firstDay).first().single())
            val unrelated = repository.createTrade(CompletedTrade(firstDay, TradeFinalResult.manualClose()))
            assertNull(repository.readBytes(unrelated, updated.trade.details.imageIds.first()))
            repository.deleteTrade(id)
            assertNull(repository.getTrade(id))
            assertEquals(listOf(unrelated), repository.observeTrades(firstDay).first().map { it.id })
            assertTrue(imageDirectory(name).list().orEmpty().isEmpty())
        }
    }

    @Test
    fun explicitLegacyImportCopiesPhotosWithoutSharingFilesAcrossJournals() = runTest {
        val sourceName = newLocalName()
        val destination = newAccount()
        val registry = FixedAccountVaultRegistry(mapOf(destination.id to destination.vault))
        val bytes = png(Color.GREEN)
        withLocalDatabase(sourceName) { database, source ->
            val id = source.createTrade(
                CompletedTrade(nextDay, TradeFinalResult.manualClose(), TradeDetails(symbol = "XAUUSD", description = "توضیحات")),
                listOf(bytes.source()),
            )
            val saved = checkNotNull(source.getTrade(id))
            val image = saved.trade.details.imageIds.single()
            val importer = RoomLegacyTradeImporter(context, database, registry)
            val consent = LegacyImportConsent.afterExplicitUserConfirmation(destination.id, importer.preview())
            assertEquals(LegacyImportResult.Imported(1), importer.import(consent))
            assertEquals(LegacyImportResult.AlreadyImported(1), importer.import(consent))

            val store = RoomAccountTradeStoreFactory(context, registry).open(destination.id)
            try {
                assertEquals(saved, store.tradeRepository.getTrade(id))
                assertArrayEquals(bytes, store.tradeRepository.readBytes(id, image))
                source.deleteTrade(id)
                assertTrue(imageDirectory(sourceName).list().orEmpty().isEmpty())
                assertArrayEquals(bytes, store.tradeRepository.readBytes(id, image))
            } finally {
                store.close()
            }
        }
    }

    private suspend fun assertMigratedTrades(repository: TradeRepository, afterInsert: Boolean = false) {
        val observed = v1Trades.map { checkNotNull(repository.getTrade(it.id)) }
        assertEquals(v1Trades, observed)
        assertEquals(listOf(3L, -2L, 0L, 0L), observed.map { it.trade.finalResult.score })
        assertEquals(
            v1Trades.take(2).map { it.id } + if (afterInsert) listOf(TradeId(151)) else emptyList(),
            repository.observeTrades(YearMonth.of(2026, 11)).first().map { it.id },
        )
    }

    private suspend fun createV1(name: String) = withContext(Dispatchers.IO) {
        check(name in fixtures)
        val file = context.getDatabasePath(name)
        check(!file.exists())
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            // Exact table, index and Room identity from the committed 1.json fixture.
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `completed_trades` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`journal_date_epoch_day` INTEGER NOT NULL, `result_type` TEXT NOT NULL, `result_level` INTEGER)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_completed_trades_journal_date` ON `completed_trades` (`journal_date_epoch_day`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '61ab1751d3fd9492c0c6ba4e8edd087e')")
            v1Trades.zip(listOf("TP", "SL", "BE", "MC")).forEach { (saved, code) ->
                db.execSQL(
                    "INSERT INTO completed_trades (id,journal_date_epoch_day,result_type,result_level) VALUES(?,?,?,?)",
                    arrayOf<Any?>(saved.id.value, saved.trade.journalDate.value.toEpochDay(), code, saved.trade.finalResult.level),
                )
            }
            db.execSQL("UPDATE sqlite_sequence SET seq = 150 WHERE name = 'completed_trades'")
            db.version = 1
        }
    }

    private suspend fun <T> withLocalDatabase(
        name: String,
        run: suspend (TradeLogDatabase, TradeRepository) -> T,
    ): T {
        val database = TradeLogDatabase.open(context, name)
        return try {
            run(database, RoomTradeRepository(database.tradeDao(), TradeImageFiles.forDatabase(context, name)))
        } finally {
            database.close()
        }
    }

    private fun newLocalName() = "m86_fixture_${UUID.randomUUID()}.db".also { fixtures += it }

    private fun newAccount(): TestAccount {
        val uid = "m86-fixture-${UUID.randomUUID()}"
        return TestAccount(AuthUserId(uid), AccountVaultId(UUID.randomUUID().toString())).also { fixtures += it.name }
    }

    private fun imageDirectory(name: String) = File(context.noBackupFilesDir, "trade-images/$name")

    private data class TestAccount(val id: AuthUserId, val vault: AccountVaultId) {
        val name get() = accountDatabaseName(vault)
    }
}

private fun ByteArray.source() = TradeImageSource { inputStream() }

private suspend fun TradeRepository.readBytes(id: TradeId, image: TradeImageId): ByteArray? =
    readTradeImage(id, image) { source -> source.open().use { it.readBytes() } }

private fun png(color: Int): ByteArray {
    val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    return try {
        bitmap.eraseColor(color)
        ByteArrayOutputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            it.toByteArray()
        }
    } finally {
        bitmap.recycle()
    }
}
