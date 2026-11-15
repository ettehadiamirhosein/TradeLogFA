package com.tradelogfa.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [TradeEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(FinalResultTypeConverter::class)
abstract class TradeLogDatabase : RoomDatabase() {
    abstract fun tradeDao(): TradeDao

    companion object {
        private const val DATABASE_NAME = "trade_log.db"

        @Volatile
        private var instance: TradeLogDatabase? = null

        fun getInstance(context: Context): TradeLogDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TradeLogDatabase::class.java,
                    DATABASE_NAME,
                ).build().also { instance = it }
            }
    }
}
