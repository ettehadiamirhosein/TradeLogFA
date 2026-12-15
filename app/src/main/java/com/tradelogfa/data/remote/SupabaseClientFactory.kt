package com.tradelogfa.data.remote

import android.content.Context
import com.tradelogfa.BuildConfig
import com.tradelogfa.data.auth.AndroidSupabaseSessionManager
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.SupabaseClientBuilder
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.minimalSettings
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.http.HttpHeaders

internal fun createConfiguredSupabaseClient(context: Context): SupabaseClient? = configuredClient {
    install(Auth) {
        sessionManager = AndroidSupabaseSessionManager(context, BuildConfig.SUPABASE_URL)
        codeVerifierCache = MemoryCodeVerifierCache()
        // Restore once per process. Re-loading on every foreground event can race a local sign-out.
        enableLifecycleCallbacks = false
    }
    install(Postgrest)
    install(Storage)
}

internal fun createRecoverySupabaseClient(): SupabaseClient = checkNotNull(configuredClient {
    install(Auth) { minimalSettings() }
})

private fun configuredClient(configure: SupabaseClientBuilder.() -> Unit): SupabaseClient? {
    val url = BuildConfig.SUPABASE_URL
    val publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    if (url.isEmpty() || publishableKey.isEmpty()) return null

    return createSupabaseClient(supabaseUrl = url, supabaseKey = publishableKey) {
        defaultLogLevel = LogLevel.NONE
        httpEngine = OkHttp.create {
            // SDK 3.1.4 can fall back to the API key as a bearer token before sign-in.
            // Publishable keys belong in apikey; actual session JWTs keep their bearer header.
            addInterceptor { chain ->
                val request = chain.request()
                val outgoing = if (request.header(HttpHeaders.Authorization) == "Bearer $publishableKey") {
                    request.newBuilder().removeHeader(HttpHeaders.Authorization).build()
                } else {
                    request
                }
                chain.proceed(outgoing)
            }
        }
        configure()
    }
}
