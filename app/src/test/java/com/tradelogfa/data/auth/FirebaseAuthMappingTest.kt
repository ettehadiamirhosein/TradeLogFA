package com.tradelogfa.data.auth

import com.tradelogfa.domain.model.AuthError
import com.tradelogfa.domain.model.AuthProvider
import com.tradelogfa.domain.model.AuthUserId
import org.junit.Assert.assertEquals
import org.junit.Test

class FirebaseAuthMappingTest {
    @Test
    fun `Firebase user snapshot maps only supported providers`() {
        val user = mapFirebaseUser(
            uid = "firebase-user-78",
            email = "user@example.com",
            displayName = "Trader",
            isEmailVerified = true,
            providerIds = listOf("firebase", "password", "google.com", "unknown"),
        )

        assertEquals(AuthUserId("firebase-user-78"), user.id)
        assertEquals(setOf(AuthProvider.EMAIL_PASSWORD, AuthProvider.GOOGLE), user.providers)
        assertEquals(true, user.isEmailVerified)
    }

    @Test
    fun `Firebase credential errors map without exposing provider exceptions`() {
        val credentialCodes = listOf(
            "ERROR_WRONG_PASSWORD",
            "ERROR_USER_NOT_FOUND",
            "ERROR_INVALID_CREDENTIAL",
            "ERROR_INVALID_IDP_RESPONSE",
        )

        credentialCodes.forEach { code ->
            assertEquals(AuthError.INVALID_CREDENTIALS, mapFirebaseAuthErrorCode(code))
        }
    }

    @Test
    fun `Firebase operational errors map to stable Domain errors`() {
        val expectedErrors = mapOf(
            "ERROR_INVALID_EMAIL" to AuthError.INVALID_EMAIL,
            "ERROR_WEAK_PASSWORD" to AuthError.WEAK_PASSWORD,
            "ERROR_EMAIL_ALREADY_IN_USE" to AuthError.EMAIL_ALREADY_IN_USE,
            "ERROR_USER_DISABLED" to AuthError.USER_DISABLED,
            "ERROR_TOO_MANY_REQUESTS" to AuthError.TOO_MANY_REQUESTS,
            "ERROR_NETWORK_REQUEST_FAILED" to AuthError.NETWORK_UNAVAILABLE,
            "ERROR_OPERATION_NOT_ALLOWED" to AuthError.OPERATION_NOT_ALLOWED,
            "ERROR_REQUIRES_RECENT_LOGIN" to AuthError.RECENT_LOGIN_REQUIRED,
        )

        expectedErrors.forEach { (code, error) ->
            assertEquals(error, mapFirebaseAuthErrorCode(code))
        }
    }

    @Test
    fun `unknown Firebase errors remain typed as unknown`() {
        assertEquals(AuthError.UNKNOWN, mapFirebaseAuthErrorCode("ERROR_FUTURE_CODE"))
    }
}
