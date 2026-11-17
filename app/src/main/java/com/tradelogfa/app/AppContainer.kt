package com.tradelogfa.app

import android.content.Context
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.data.repository.RoomTradeRepository
import com.tradelogfa.domain.repository.TradeRepository

class AppContainer(context: Context) {
    private val applicationContext = context.applicationContext

    private val database: TradeLogDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        TradeLogDatabase.getInstance(applicationContext)
    }

    val tradeRepository: TradeRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        RoomTradeRepository(database.tradeDao())
    }
}
