package com.tradelogfa.domain.repository

import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakeAuthRepository(
    initialSession: AuthSession = AuthSession.SignedOut,
) : AuthRepository {
    private val mutableSession = MutableStateFlow(initialSession)

    override val session: StateFlow<AuthSession> = mutableSession.asStateFlow()

    lateinit var nextUserResult: AuthResult<AuthUser>
    var nextUnitResult: AuthResult<Unit> = AuthResult.Success(Unit)
    var emailSignInAttempts: Int = 0
        private set
    var googleSignInAttempts: Int = 0
        private set

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
    ): AuthResult<AuthUser> = applyUserResult(nextUserResult)

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ): AuthResult<AuthUser> {
        emailSignInAttempts += 1
        return applyUserResult(nextUserResult)
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): AuthResult<AuthUser> {
        googleSignInAttempts += 1
        return applyUserResult(nextUserResult)
    }

    override suspend fun sendEmailVerification(): AuthResult<Unit> = nextUnitResult

    override suspend fun refreshCurrentUser(): AuthResult<AuthUser> =
        applyUserResult(nextUserResult)

    override suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit> = nextUnitResult

    override suspend fun signOut(): AuthResult<Unit> = nextUnitResult.also { result ->
        if (result is AuthResult.Success) mutableSession.value = AuthSession.SignedOut
    }

    private fun applyUserResult(result: AuthResult<AuthUser>): AuthResult<AuthUser> =
        result.also { authResult ->
            if (authResult is AuthResult.Success) {
                mutableSession.value = AuthSession.SignedIn(authResult.value)
            }
        }
}
