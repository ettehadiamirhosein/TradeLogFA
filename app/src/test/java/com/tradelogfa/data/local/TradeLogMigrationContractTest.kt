package com.tradelogfa.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

class TradeLogMigrationContractTest {
    @Test
    fun `v1 to v2 issues only nullable column additions`() {
        val statements = mutableListOf<String>()
        val api = SupportSQLiteDatabase::class.java
        val database = Proxy.newProxyInstance(api.classLoader, arrayOf(api)) { _, method, args ->
            check(method.name == "execSQL" && args?.size == 1) { "Unexpected call during v1 to v2 migration" }
            statements += args.single() as String
            null
        } as SupportSQLiteDatabase

        assertEquals(1, MIGRATION_1_2.startVersion)
        assertEquals(2, MIGRATION_1_2.endVersion)
        MIGRATION_1_2.migrate(database)

        val columns = listOf(
            "symbol TEXT", "direction TEXT", "timeframe_minutes INTEGER", "session TEXT", "setups TEXT",
            "market_conditions TEXT", "entry_reason TEXT", "mistakes TEXT", "strengths TEXT", "lesson TEXT",
            "description TEXT", "image_ids TEXT",
        )
        assertEquals(columns.map { "ALTER TABLE completed_trades ADD COLUMN $it" }, statements)
    }
}
