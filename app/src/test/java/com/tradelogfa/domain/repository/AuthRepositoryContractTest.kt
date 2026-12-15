package com.tradelogfa.domain.repository

import com.tradelogfa.domain.model.AuthError
import com.tradelogfa.domain.model.AuthProvider
import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUser
import com.tradelogfa.domain.model.AuthUserId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AuthRepositoryContractTest {
    @Test
    fun `auth user id rejects blank values`() {
        assertThrows(IllegalArgumentException::class.java) {
            AuthUserId("   ")
        }
    }

    @Test
    fun `auth user preserves provider and verification identity`() {
        val user = verifiedUser()

        assertEquals(AuthUserId("user-77"), user.id)
        assertEquals(setOf(AuthProvider.EMAIL_PASSWORD, AuthProvider.GOOGLE), user.providers)
        assertEquals(true, user.isEmailVerified)
    }

    @Test
    fun `successful email sign in updates observable session`() = runTest {
        val user = verifiedUser()
        val repository = FakeAuthRepository().apply {
            nextUserResult = AuthResult.Success(user)
        }

        assertEquals(AuthResult.Success(user), repository.signInWithEmail("user@example.com", "discarded"))
        assertEquals(AuthSession.SignedIn(user), repository.session.value)
        assertEquals(1, repository.emailSignInAttempts)
    }

    @Test
    fun `failed Google sign in leaves signed out session unchanged`() = runTest {
        val repository = FakeAuthRepository().apply {
            nextUserResult = AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        }

        assertEquals(
            AuthResult.Failure(AuthError.INVALID_CREDENTIALS),
            repository.signInWithGoogleIdToken("discarded", "nonce"),
        )
        assertEquals(AuthSession.SignedOut, repository.session.value)
        assertEquals(1, repository.googleSignInAttempts)
    }

    @Test
    fun `successful sign out clears signed in fake session`() = runTest {
        val user = verifiedUser()
        val repository = FakeAuthRepository(AuthSession.SignedIn(user)).apply {
            nextUserResult = AuthResult.Success(user)
        }

        assertEquals(AuthResult.Success(Unit), repository.signOut())
        assertEquals(AuthSession.SignedOut, repository.session.value)
    }

    @Test
    fun `verification and reset failures are typed and do not alter session`() = runTest {
        val failure = AuthResult.Failure(AuthError.NETWORK_UNAVAILABLE)
        val repository = FakeAuthRepository().apply {
            nextUserResult = AuthResult.Success(verifiedUser())
            nextUnitResult = failure
        }

        assertEquals(failure, repository.sendEmailVerification("user@example.com"))
        assertEquals(failure, repository.sendPasswordResetEmail("user@example.com"))
        assertEquals(AuthSession.SignedOut, repository.session.value)
    }
}

private fun verifiedUser(): AuthUser = AuthUser(
    id = AuthUserId("user-77"),
    email = "user@example.com",
    displayName = "Trader",
    isEmailVerified = true,
    providers = setOf(AuthProvider.EMAIL_PASSWORD, AuthProvider.GOOGLE),
)
