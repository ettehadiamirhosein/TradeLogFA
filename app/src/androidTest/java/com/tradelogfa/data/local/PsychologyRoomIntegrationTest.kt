package com.tradelogfa.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tradelogfa.data.account.AccountVaultId
import com.tradelogfa.data.account.FixedAccountVaultRegistry
import com.tradelogfa.data.account.RoomAccountTradeStoreFactory
import com.tradelogfa.data.account.accountDatabaseName
import com.tradelogfa.data.repository.RoomPsychologyJournalRepository
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.PsychologyEmotion
import com.tradelogfa.domain.model.PsychologyEntry
import com.tradelogfa.domain.model.PsychologyMood
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.repository.PsychologyEntryConflictException
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PsychologyRoomIntegrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val fixtures = mutableSetOf<String>()
    private val leapDay = LocalDate.of(2024, 2, 29)
    private val trade = TradeEntity(
        id = 37, journalDateEpochDay = leapDay.toEpochDay(), resultType = FinalResultType.TAKE_PROFIT,
        resultLevel = 3, symbol = "XAUUSD", direction = "SELL", timeframeMinutes = 5, session = "NEW_YORK",
        setups = "MTR,ORIGIN_BREAKOUT", marketConditions = "روند", entryReason = "شکست",
        mistakes = "عجله", strengths = "مکث", lesson = "صبر", description = "خط اول\nخط دوم",
        imageIds = "11111111-2222-3333-4444-555555555555",
    )

    @After
    fun removeFixtures() {
        fixtures.forEach { context.deleteDatabase(it) }
    }

    @Test
    fun localV2UpgradePreservesTradeColumnsIndexAndSequence() = runTest {
        val name = localFixture()
        createV2(name)

        withDatabase(name) { database ->
            assertTrue(RoomPsychologyJournalRepository(database).observeEntries().first().isEmpty())
            assertEquals(trade, database.tradeDao().getById(trade.id))
            withContext(Dispatchers.IO) {
                val sqlite = database.openHelper.readableDatabase
                assertEquals(3, sqlite.version)
                sqlite.query("PRAGMA index_info(index_completed_trades_journal_date)").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("journal_date_epoch_day", cursor.getString(cursor.getColumnIndexOrThrow("name")))
                }
            }
            assertEquals(101L, database.tradeDao().insert(trade.copy(id = 0)))
        }
    }

    @Test
    fun accountV2UpgradeAndPsychologyEntriesStayInTheirOwnFixtures() = runTest {
        val accountA = AuthUserId("psychology-a")
        val accountB = AuthUserId("psychology-b")
        val vaultA = AccountVaultId(UUID.randomUUID().toString())
        val vaultB = AccountVaultId(UUID.randomUUID().toString())
        val nameA = accountDatabaseName(vaultA).also(fixtures::add)
        fixtures.add(accountDatabaseName(vaultB))
        createV2(nameA)
        val factory = RoomAccountTradeStoreFactory(
            context, FixedAccountVaultRegistry(mapOf(accountA to vaultA, accountB to vaultB)),
        )
        val localName = localFixture()
        val localEntry = PsychologyEntry(leapDay, notes = "محلی")
        val entryA = PsychologyEntry(leapDay, notes = "حساب الف")
        val entryB = PsychologyEntry(leapDay, notes = "حساب ب")

        withDatabase(localName) { RoomPsychologyJournalRepository(it).save(localEntry, null) }
        factory.open(accountA).use { store ->
            assertEquals(trade.toDomain(), store.tradeRepository.getTrade(TradeId(trade.id)))
            assertTrue(store.psychologyRepository.observeEntries().first().isEmpty())
            store.psychologyRepository.save(entryA, null)
        }
        factory.open(accountB).use { store ->
            assertTrue(store.tradeRepository.observeTrades().first().isEmpty())
            assertTrue(store.psychologyRepository.observeEntries().first().isEmpty())
            store.psychologyRepository.save(entryB, null)
        }
        withDatabase(localName) { database ->
            assertEquals(listOf(localEntry), RoomPsychologyJournalRepository(database).observeEntries().first())
        }
        factory.open(accountA).use { store ->
            assertEquals(listOf(entryA), store.psychologyRepository.observeEntries().first())
            store.psychologyRepository.delete(entryA)
        }
        factory.open(accountB).use { store ->
            assertEquals(listOf(entryB), store.psychologyRepository.observeEntries().first())
        }
    }

    @Test
    fun dailyCrudPersistsAllFieldsAndProtectsAgainstStaleEditsAndDeletes() = runTest {
        val name = localFixture()
        val entry = PsychologyEntry(
            leapDay, PsychologyMood.TENSE, PsychologyMood.CALM, 3,
            setOf(PsychologyEmotion.FOMO, PsychologyEmotion.RELIEF),
            triggers = "شتاب بازار", mistakes = "عجله", strengths = "مکث", lessons = "بازخوانی برنامه",
            nextDayIntention = "ثبت دلیل", notes = "یادداشت؛ خط ۱\nخط ۲ 🙂",
        )
        val next = PsychologyEntry(leapDay.plusDays(1), discipline = 1)
        val edited = entry.copy(postTradeMood = null, discipline = 5, emotions = emptySet(), notes = "ویرایش شد")
        withDatabase(name) { database ->
            database.tradeDao().insert(trade)
            assertTrue(database.tradeDao().observeByDate(next.date.toEpochDay()).first().isEmpty())
            val repository = RoomPsychologyJournalRepository(database)
            repository.save(entry, null)
            repository.save(entry, null) // Retrying an identical create is safe.
            repository.save(next, null)
            assertEquals(listOf(next, entry), repository.observeEntries().first())
            expectConflict { repository.save(edited, null) }
            repository.save(edited, entry)
            expectConflict { repository.save(entry.copy(discipline = 2), entry) }
            expectConflict { repository.delete(entry) }
        }
        withDatabase(name) { database ->
            val repository = RoomPsychologyJournalRepository(database)
            assertEquals(listOf(next, edited), repository.observeEntries().first())
            repository.delete(edited)
            assertEquals(listOf(next), repository.observeEntries().first())
            expectConflict { repository.delete(edited) }
            assertEquals(listOf(trade), database.tradeDao().observeAll().first())
        }
    }

    @Test
    fun twoDifferentCreatesForOneDayCannotBothWin() = runTest {
        withDatabase(localFixture()) { database ->
            val repository = RoomPsychologyJournalRepository(database)
            val entries = listOf(PsychologyEntry(leapDay, notes = "الف"), PsychologyEntry(leapDay, notes = "ب"))
            val attempts = entries.map { entry ->
                async {
                    try {
                        repository.save(entry, null)
                        entry
                    } catch (_: PsychologyEntryConflictException) {
                        null
                    }
                }
            }

            val saved = attempts.mapNotNull { it.await() }.single()
            assertEquals(listOf(saved), repository.observeEntries().first())
        }
    }

    private suspend fun expectConflict(action: suspend () -> Unit) {
        try {
            action()
            fail("Expected a stale entry conflict")
        } catch (_: PsychologyEntryConflictException) {
            // The write must not touch the newer row.
        }
    }

    private fun localFixture(): String = "trade_log_psychology_${UUID.randomUUID()}.db".also(fixtures::add)

    private suspend fun withDatabase(name: String, action: suspend (TradeLogDatabase) -> Unit) {
        val database = TradeLogDatabase.open(context, name)
        try {
            action(database)
        } finally {
            database.close()
        }
    }

    private suspend fun createV2(name: String) = withContext(Dispatchers.IO) {
        check(name in fixtures)
        val file = context.getDatabasePath(name)
        check(!file.exists())
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            // The committed v2 schema, populated before Room opens the fixture.
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `completed_trades` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`journal_date_epoch_day` INTEGER NOT NULL, `result_type` TEXT NOT NULL, `result_level` INTEGER, " +
                    "`symbol` TEXT, `direction` TEXT, `timeframe_minutes` INTEGER, `session` TEXT, `setups` TEXT, " +
                    "`market_conditions` TEXT, `entry_reason` TEXT, `mistakes` TEXT, `strengths` TEXT, `lesson` TEXT, " +
                    "`description` TEXT, `image_ids` TEXT)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_completed_trades_journal_date` ON `completed_trades` (`journal_date_epoch_day`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table VALUES (42, 'a20d0f77f25b1345f5ad05564b03722e')")
            db.execSQL(
                "INSERT INTO completed_trades VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    trade.id, trade.journalDateEpochDay, "TP", trade.resultLevel, trade.symbol, trade.direction,
                    trade.timeframeMinutes, trade.session, trade.setups, trade.marketConditions, trade.entryReason,
                    trade.mistakes, trade.strengths, trade.lesson, trade.description, trade.imageIds,
                ),
            )
            db.execSQL("UPDATE sqlite_sequence SET seq = 100 WHERE name = 'completed_trades'")
            db.version = 2
        }
    }
}
