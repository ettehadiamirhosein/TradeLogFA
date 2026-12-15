package com.tradelogfa.data.auth

import com.tradelogfa.domain.model.AuthError
import com.tradelogfa.domain.model.AuthProvider
import com.tradelogfa.domain.model.AuthRegistrationStatus
import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthSession
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.minimalSettings
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.logging.LogLevel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseAuthRepositoryTest {
    @Test
    fun `registration requiring email confirmation does not authorize the journal`() = runTest {
        withTestAuth { request ->
            assertEquals("/auth/v1/signup", request.url.encodedPath)
            assertEquals("trader@example.com", request.jsonField("email"))
            respondJson("""{"id":"pending-user","aud":"authenticated","email":"trader@example.com"}""")
        }.use { backend ->
            val repository = repository(backend.auth)

            assertEquals(
                AuthResult.Success(AuthRegistrationStatus.CONFIRMATION_REQUIRED),
                repository.signUpWithEmail("trader@example.com", "new-password"),
            )
            assertEquals(AuthSession.SignedOut, repository.session.value)
        }
    }

    @Test
    fun `email session is restored in a new client and local logout still clears it offline`() = runTest {
        val sessions = MemorySessionManager()
        var pickerCleared = false
        withTestAuth(sessions, persist = true) { request ->
            assertEquals("password", request.url.parameters["grant_type"])
            assertEquals("trader@example.com", request.jsonField("email"))
            respondJson(sessionJson())
        }.use { backend ->
            val repository = repository(backend.auth)
            assertTrue(repository.signInWithEmail("trader@example.com", "password") is AuthResult.Success)
            val status = repository.session.first { it is AuthSession.SignedIn } as AuthSession.SignedIn
            assertEquals("test-user", status.user.id.value)
            assertTrue(status.user.isEmailVerified)
            assertEquals("test-refresh", sessions.loadSession()?.refreshToken)
        }

        withTestAuth(sessions, persist = true, restore = true) { request ->
            assertEquals("/auth/v1/logout", request.url.encodedPath)
            throw java.io.IOException("offline")
        }.use { backend ->
            val repository = repository(backend.auth, clearer = { pickerCleared = true })
            val restored = repository.session.first { it is AuthSession.SignedIn } as AuthSession.SignedIn
            assertEquals("test-user", restored.user.id.value)
            assertEquals(AuthResult.Success(Unit), repository.signOut())
            repository.session.first { it == AuthSession.SignedOut }
            assertNull(sessions.loadSession())
            assertTrue(pickerCleared)
        }
    }

    @Test
    fun `recovery verifies an email code and changes the password without signing into the journal`() = runTest {
        val sessions = MemorySessionManager()
        val calls = mutableListOf<String>()
        withTestAuth(sessions, persist = true) { error("Unexpected primary auth request") }.use { primary ->
            withTestAuth { request ->
                val endpoint = request.url.encodedPath.substringAfterLast('/')
                calls += endpoint
                when (endpoint) {
                    "recover" -> {
                        assertEquals("trader@example.com", request.jsonField("email"))
                        respondJson("{}")
                    }
                    "verify" -> {
                        assertEquals("recovery", request.jsonField("type"))
                        assertEquals("123456", request.jsonField("token"))
                        respondJson(sessionJson(accessToken = "recovery-token"))
                    }
                    "user" -> {
                        assertEquals(HttpMethod.Put, request.method)
                        assertEquals("Bearer recovery-token", request.headers[HttpHeaders.Authorization])
                        assertEquals("new-password", request.jsonField("password"))
                        respondJson(userJson())
                    }
                    "logout" -> {
                        assertEquals("Bearer recovery-token", request.headers[HttpHeaders.Authorization])
                        respond("", HttpStatusCode.NoContent)
                    }
                    else -> error("Unexpected recovery endpoint: $endpoint")
                }
            }.use { recovery ->
                val repository = repository(primary.auth, recovery = { recovery.auth })
                assertEquals(AuthResult.Success(Unit), repository.sendPasswordResetEmail("trader@example.com"))
                assertEquals(
                    AuthResult.Success(Unit),
                    repository.completePasswordRecovery("trader@example.com", "123456", "new-password"),
                )
                assertEquals(listOf("recover", "verify", "user", "logout"), calls)
                assertEquals(AuthSession.SignedOut, repository.session.value)
                assertNull(sessions.loadSession())
                assertNull(recovery.auth.currentSessionOrNull())
                assertNull(recovery.auth.sessionManager.loadSession())
            }
        }
    }

    @Test
    fun `expired recovery code is typed and never sends a password update`() = runTest {
        withTestAuth { error("Unexpected primary auth request") }.use { primary ->
            withTestAuth { request ->
                assertEquals("/auth/v1/verify", request.url.encodedPath)
                respondJson("""{"code":403,"error_code":"otp_expired","msg":"Token expired"}""", HttpStatusCode.Forbidden)
            }.use { recovery ->
                val repository = repository(primary.auth, recovery = { recovery.auth })
                assertEquals(
                    AuthResult.Failure(AuthError.INVALID_RECOVERY_CODE),
                    repository.completePasswordRecovery("trader@example.com", "123456", "new-password"),
                )
                assertEquals(AuthSession.SignedOut, repository.session.value)
            }
        }
    }

    @Test
    fun `Google ID token exchange sends the provider and original nonce to Supabase`() = runTest {
        withTestAuth { request ->
            assertEquals("id_token", request.url.parameters["grant_type"])
            assertEquals("google", request.jsonField("provider"))
            assertEquals("google-test-token", request.jsonField("id_token"))
            assertEquals("original-nonce", request.jsonField("nonce"))
            respondJson(sessionJson(provider = "google"))
        }.use { backend ->
            val repository = repository(backend.auth)
            val result = repository.signInWithGoogleIdToken("google-test-token", "original-nonce")
            assertTrue(result is AuthResult.Success)
            val session = repository.session.first { it is AuthSession.SignedIn } as AuthSession.SignedIn
            assertEquals(setOf(AuthProvider.GOOGLE), session.user.providers)
        }
    }

    private fun TestScope.repository(
        auth: Auth,
        recovery: () -> Auth = { error("Recovery auth was not expected") },
        clearer: CredentialStateClearer = CredentialStateClearer {},
    ) = SupabaseAuthRepository(auth, recovery, clearer, backgroundScope)

    private fun TestScope.withTestAuth(
        sessions: MemorySessionManager = MemorySessionManager(),
        persist: Boolean = false,
        restore: Boolean = false,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): TestAuth {
        val engine = MockEngine(handler)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val client = createSupabaseClient("https://tradelog-test.example", "sb_publishable_test") {
            defaultLogLevel = LogLevel.NONE
            httpEngine = engine
            install(Auth) {
                minimalSettings(autoLoadFromStorage = restore, autoSaveToStorage = persist, sessionManager = sessions)
                coroutineDispatcher = dispatcher
            }
        }
        return TestAuth(client, engine)
    }

    private class TestAuth(private val client: SupabaseClient, private val engine: MockEngine) {
        val auth: Auth get() = client.auth

        suspend fun use(block: suspend (TestAuth) -> Unit) {
            try {
                block(this)
            } finally {
                client.close()
                engine.close()
            }
        }
    }
}

private fun HttpRequestData.jsonField(name: String): String? = Json.parseToJsonElement(
    (body as OutgoingContent.ByteArrayContent).bytes().decodeToString(),
).jsonObject[name]?.jsonPrimitive?.contentOrNull

private fun MockRequestHandleScope.respondJson(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
    respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))

private fun sessionJson(accessToken: String = "test-access", provider: String = "email") = """
    {"access_token":"$accessToken","refresh_token":"test-refresh","token_type":"bearer",
     "expires_in":3600,"user":${userJson(provider)}}
""".trimIndent()

private fun userJson(provider: String = "email") = """
    {"id":"test-user","aud":"authenticated","email":"trader@example.com",
     "email_confirmed_at":"2026-12-11T00:00:00Z","app_metadata":{"provider":"$provider"}}
""".trimIndent()
