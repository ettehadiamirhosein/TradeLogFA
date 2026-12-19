package com.tradelogfa.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

class TradeLogMigrationContractTest {
    @Test
    fun `v1 to v2 issues only nullable column additions`() {
        assertEquals(1, MIGRATION_1_2.startVersion)
        assertEquals(2, MIGRATION_1_2.endVersion)

        val columns = listOf(
            "symbol TEXT", "direction TEXT", "timeframe_minutes INTEGER", "session TEXT", "setups TEXT",
            "market_conditions TEXT", "entry_reason TEXT", "mistakes TEXT", "strengths TEXT", "lesson TEXT",
            "description TEXT", "image_ids TEXT",
        )
        assertEquals(columns.map { "ALTER TABLE completed_trades ADD COLUMN $it" }, statementsOf(MIGRATION_1_2))
    }

    @Test
    fun `v2 to v3 only creates a separate table keyed by Gregorian epoch day`() {
        assertEquals(2, MIGRATION_2_3.startVersion)
        assertEquals(3, MIGRATION_2_3.endVersion)
        val sql = statementsOf(MIGRATION_2_3).single().replace(Regex("\\s+"), " ").replace("`", "")
        assertEquals(
            "CREATE TABLE IF NOT EXISTS psychology_entries ( journal_date_epoch_day INTEGER NOT NULL, " +
                "pre_trade_mood TEXT, post_trade_mood TEXT, discipline INTEGER, emotions TEXT NOT NULL, " +
                "triggers TEXT NOT NULL, mistakes TEXT NOT NULL, strengths TEXT NOT NULL, lessons TEXT NOT NULL, " +
                "next_day_intention TEXT NOT NULL, notes TEXT NOT NULL, PRIMARY KEY(journal_date_epoch_day) )",
            sql,
        )
    }

    private fun statementsOf(migration: Migration): List<String> {
        val statements = mutableListOf<String>()
        val api = SupportSQLiteDatabase::class.java
        val database = Proxy.newProxyInstance(api.classLoader, arrayOf(api)) { _, method, args ->
            check(method.name == "execSQL" && args?.size == 1) { "Unexpected call during migration" }
            statements += args.single() as String
            null
        } as SupportSQLiteDatabase
        migration.migrate(database)
        return statements
    }
}
