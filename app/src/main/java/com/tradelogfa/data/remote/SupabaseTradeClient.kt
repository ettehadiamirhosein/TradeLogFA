package com.tradelogfa.data.remote

import com.tradelogfa.domain.model.AuthUserId
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.resumable.MemoryResumableCache
import io.ktor.client.engine.HttpClientEngine
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

internal class SupabaseTradeSessionException(message: String) : IllegalStateException(message)

internal class SupabaseTradeSession(
    val accountId: AuthUserId,
    private val currentSession: () -> UserSession?,
) {
    private val closed = AtomicBoolean(false)

    init {
        require(UUID.fromString(accountId.value).toString() == accountId.value) { "Invalid Supabase account ID." }
    }

    fun requireAccessToken(): String {
        if (closed.get()) throw SupabaseTradeSessionException("This account journal is closed.")
        val session = currentSession()
        val user = session?.user
        if (session == null || user == null || user.id != accountId.value ||
            user.emailConfirmedAt == null || session.accessToken.isBlank()) {
            throw SupabaseTradeSessionException("A verified session for this account journal is required.")
        }
        return session.accessToken
    }

    fun close(): Boolean = closed.compareAndSet(false, true)
}

internal fun createSupabaseTradeClient(
    url: String,
    publishableKey: String,
    session: SupabaseTradeSession,
    engine: HttpClientEngine? = null,
) = createSupabaseClient(url, publishableKey) {
    defaultLogLevel = LogLevel.NONE
    httpEngine = engine
    // Resolve identity and token together for every request. No fallback to a different user or the publishable key.
    accessToken = { session.requireAccessToken() }
    install(Postgrest)
    install(Storage) {
        // Keep any transfer state scoped to this signed-in client.
        resumable { cache = MemoryResumableCache() }
    }
}
