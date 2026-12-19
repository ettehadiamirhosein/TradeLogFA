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
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal class SupabaseAccountTradeStoreFactory(
    private val localStoreFactory: AccountTradeStoreFactory,
    private val authClient: SupabaseClient,
    private val applicationScope: CoroutineScope,
    private val imageStager: TradeImageStager,
    private val connected: StateFlow<Boolean>,
) : AccountTradeStoreFactory {
    override suspend fun open(accountId: AuthUserId): AccountTradeStore {
        val session = SupabaseTradeSession(accountId, authClient.auth::currentSessionOrNull)
        session.requireAccessToken()
        val local = localStoreFactory.open(accountId)
        try {
            return onlineStore(session, local)
        } catch (failure: Throwable) {
            local.close()
            throw failure
        }
    }

    private fun onlineStore(session: SupabaseTradeSession, local: AccountTradeStore): AccountTradeStore {
        val client = createSupabaseTradeClient(authClient.supabaseHttpUrl, authClient.supabaseKey, session)
        val online = OnlineTradeRepository(SupabaseTradeRepository(client, session, imageStager), connected, applicationScope)
        return object : AccountTradeStore {
            override val accountId = session.accountId
            override val tradeRepository = online
            override val psychologyRepository = local.psychologyRepository
            override val onlineJournal = online
            private val onlineClosed = AtomicBoolean(false)
            private val localClosed = AtomicBoolean(false)
            private val clientClosed = AtomicBoolean(false)

            override fun close() {
                session.close()
                var failure: Exception? = null
                fun record(error: Exception) {
                    val existing = failure
                    if (existing == null) failure = error else existing.addSuppressed(error)
                }
                if (onlineClosed.compareAndSet(false, true)) {
                    try {
                        online.close()
                    } catch (error: Exception) {
                        onlineClosed.set(false)
                        record(error)
                    }
                }
                if (localClosed.compareAndSet(false, true)) {
                    try {
                        local.close()
                    } catch (error: Exception) {
                        localClosed.set(false)
                        record(error)
                    }
                }
                if (clientClosed.compareAndSet(false, true)) {
                    try {
                        applicationScope.launch { client.close() }
                    } catch (error: Exception) {
                        clientClosed.set(false)
                        record(error)
                    }
                }
                failure?.let { throw it }
            }
        }
    }
}
