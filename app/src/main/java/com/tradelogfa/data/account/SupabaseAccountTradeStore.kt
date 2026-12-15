package com.tradelogfa.data.account

import com.tradelogfa.app.account.AccountTradeStore
import com.tradelogfa.app.account.AccountTradeStoreFactory
import com.tradelogfa.data.local.TradeImageStager
import com.tradelogfa.data.remote.SupabaseTradeSession
import com.tradelogfa.data.remote.createSupabaseTradeClient
import com.tradelogfa.data.repository.OnlineTradeRepository
import com.tradelogfa.data.repository.SupabaseTradeRepository
import com.tradelogfa.domain.model.AuthUserId
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal class SupabaseAccountTradeStoreFactory(
    private val authClient: SupabaseClient,
    private val applicationScope: CoroutineScope,
    private val imageStager: TradeImageStager,
    private val connected: StateFlow<Boolean>,
) : AccountTradeStoreFactory {
    override suspend fun open(accountId: AuthUserId): AccountTradeStore {
        val session = SupabaseTradeSession(accountId, authClient.auth::currentSessionOrNull)
        session.requireAccessToken()
        val client = createSupabaseTradeClient(authClient.supabaseHttpUrl, authClient.supabaseKey, session)
        val online = OnlineTradeRepository(SupabaseTradeRepository(client, session, imageStager), connected, applicationScope)
        return object : AccountTradeStore {
            override val accountId = session.accountId
            override val tradeRepository = online
            override val onlineJournal = online

            override fun close() {
                if (session.close()) {
                    online.close()
                    applicationScope.launch { client.close() }
                }
            }
        }
    }
}
