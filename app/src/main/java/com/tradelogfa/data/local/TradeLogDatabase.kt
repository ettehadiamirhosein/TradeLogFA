package com.tradelogfa.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [TradeEntity::class, PsychologyEntryEntity::class],
    version = 3,
    exportSchema = true,
)
@TypeConverters(FinalResultTypeConverter::class)
abstract class TradeLogDatabase : RoomDatabase() {
    abstract fun tradeDao(): TradeDao
    abstract fun psychologyEntryDao(): PsychologyEntryDao

    companion object {
        internal const val LEGACY_DATABASE_NAME = "trade_log.db"

        @Volatile
        private var instance: TradeLogDatabase? = null

        fun getInstance(context: Context): TradeLogDatabase =
            instance ?: synchronized(this) {
                instance ?: open(context, LEGACY_DATABASE_NAME).also { instance = it }
            }

        internal fun open(context: Context, databaseName: String): TradeLogDatabase =
            Room.databaseBuilder(context.applicationContext, TradeLogDatabase::class.java, databaseName)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
