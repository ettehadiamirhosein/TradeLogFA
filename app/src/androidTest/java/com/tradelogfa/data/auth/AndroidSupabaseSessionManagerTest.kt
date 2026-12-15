package com.tradelogfa.data.auth

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jan.supabase.auth.user.UserSession
import java.util.UUID
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidSupabaseSessionManagerTest {
    @Test
    fun restoresSessionWithNewManagerAndDeletesItOnSignOut() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val project = "https://${UUID.randomUUID()}.example"
        val manager = AndroidSupabaseSessionManager(context, project)
        val session = Json.decodeFromString(
            UserSession.serializer(),
            """
                {"access_token":"fixture-access","refresh_token":"fixture-refresh","provider_token":"unused-provider-token",
                 "token_type":"bearer","expires_in":3600,
                 "user":{"id":"fixture-user","aud":"authenticated"}}
            """.trimIndent(),
        )
        try {
            manager.saveSession(session)

            val reopened = AndroidSupabaseSessionManager(context, project)
            val restored = reopened.loadSession()
            assertEquals("fixture-access", restored?.accessToken)
            assertEquals("fixture-refresh", restored?.refreshToken)
            assertEquals(session.expiresAt, restored?.expiresAt)
            assertNull(restored?.providerToken)
            assertNull(AndroidSupabaseSessionManager(context, "https://${UUID.randomUUID()}.example").loadSession())

            reopened.deleteSession()
            assertNull(AndroidSupabaseSessionManager(context, project).loadSession())
        } finally {
            manager.deleteSession()
        }
    }
}
