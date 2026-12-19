package com.tradelogfa.data.account

import android.content.Context
import com.tradelogfa.app.account.AccountTradeStore
import com.tradelogfa.app.account.AccountTradeStoreFactory
import com.tradelogfa.data.local.TradeImageFiles
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.data.repository.RoomPsychologyJournalRepository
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
                imageFiles = TradeImageFiles.forDatabase(applicationContext, accountDatabaseName(vaultId)),
            )
        }
}

private class RoomAccountTradeStore(
    override val accountId: AuthUserId,
    private val database: TradeLogDatabase,
    imageFiles: TradeImageFiles,
) : AccountTradeStore {
    override val tradeRepository: TradeRepository = RoomTradeRepository(database.tradeDao(), imageFiles)
    override val psychologyRepository = RoomPsychologyJournalRepository(database)

    override fun close() {
        database.close()
    }
}

internal fun openAccountDatabase(
    context: Context,
    vaultId: AccountVaultId,
): TradeLogDatabase = TradeLogDatabase.open(context, accountDatabaseName(vaultId))

internal fun accountDatabaseName(vaultId: AccountVaultId): String =
    "trade_log_account_${vaultId.value}.db"
