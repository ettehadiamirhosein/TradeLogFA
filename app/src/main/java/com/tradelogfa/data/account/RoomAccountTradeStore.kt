package com.tradelogfa.data.account

import android.content.Context
import androidx.room.Room
import com.tradelogfa.app.account.AccountTradeStore
import com.tradelogfa.app.account.AccountTradeStoreFactory
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.data.repository.RoomTradeRepository
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.repository.TradeRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RoomAccountTradeStoreFactory(
    context: Context,
    private val vaultRegistry: AccountVaultRegistry,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AccountTradeStoreFactory {
    private val applicationContext = context.applicationContext

    override suspend fun open(accountId: AuthUserId): AccountTradeStore =
        withContext(ioDispatcher) {
            val vaultId = vaultRegistry.getOrCreate(accountId)
            val database = openAccountDatabase(applicationContext, vaultId)
            RoomAccountTradeStore(
                accountId = accountId,
                database = database,
            )
        }
}

private class RoomAccountTradeStore(
    override val accountId: AuthUserId,
    private val database: TradeLogDatabase,
) : AccountTradeStore {
    override val tradeRepository: TradeRepository = RoomTradeRepository(database.tradeDao())

    override fun close() {
        database.close()
    }
}

internal fun openAccountDatabase(
    context: Context,
    vaultId: AccountVaultId,
): TradeLogDatabase = Room.databaseBuilder(
    context.applicationContext,
    TradeLogDatabase::class.java,
    accountDatabaseName(vaultId),
).build()

internal fun accountDatabaseName(vaultId: AccountVaultId): String =
    "trade_log_account_${vaultId.value}.db"
