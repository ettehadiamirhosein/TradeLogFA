package com.tradelogfa.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Only nullable additions: retain every original row, index, and sqlite_sequence entry.
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN symbol TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN direction TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN timeframe_minutes INTEGER")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN session TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN setups TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN market_conditions TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN entry_reason TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN mistakes TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN strengths TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN lesson TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN description TEXT")
        db.execSQL("ALTER TABLE completed_trades ADD COLUMN image_ids TEXT")
    }
}

internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `psychology_entries` (
                `journal_date_epoch_day` INTEGER NOT NULL,
                `pre_trade_mood` TEXT,
                `post_trade_mood` TEXT,
                `discipline` INTEGER,
                `emotions` TEXT NOT NULL,
                `triggers` TEXT NOT NULL,
                `mistakes` TEXT NOT NULL,
                `strengths` TEXT NOT NULL,
                `lessons` TEXT NOT NULL,
                `next_day_intention` TEXT NOT NULL,
                `notes` TEXT NOT NULL,
                PRIMARY KEY(`journal_date_epoch_day`)
            )
            """.trimIndent(),
        )
    }
}
