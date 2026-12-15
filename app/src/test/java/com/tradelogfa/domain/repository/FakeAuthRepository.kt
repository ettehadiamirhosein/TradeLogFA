package com.tradelogfa.domain.repository

import com.tradelogfa.domain.model.AuthRegistrationStatus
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
    var nextRegistrationResult: AuthResult<AuthRegistrationStatus> =
        AuthResult.Success(AuthRegistrationStatus.CONFIRMATION_REQUIRED)
    var nextUnitResult: AuthResult<Unit> = AuthResult.Success(Unit)
    var emailSignInAttempts: Int = 0
        private set
    var emailSignUpAttempts: Int = 0
        private set
    var googleSignInAttempts: Int = 0
        private set
    var verificationEmailAttempts: Int = 0
        private set
    var passwordResetAttempts: Int = 0
        private set
    var passwordRecoveryAttempts: Int = 0
        private set
    var signOutAttempts: Int = 0
        private set

    fun emitSession(session: AuthSession) {
        mutableSession.value = session
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
    ): AuthResult<AuthRegistrationStatus> {
        emailSignUpAttempts += 1
        return nextRegistrationResult
    }

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ): AuthResult<AuthUser> {
        emailSignInAttempts += 1
        return applyUserResult(nextUserResult)
    }

    override suspend fun signInWithGoogleIdToken(idToken: String, nonce: String): AuthResult<AuthUser> {
        googleSignInAttempts += 1
        return applyUserResult(nextUserResult)
    }

    override suspend fun sendEmailVerification(email: String): AuthResult<Unit> {
        verificationEmailAttempts += 1
        return nextUnitResult
    }

    override suspend fun refreshCurrentUser(): AuthResult<AuthUser> =
        applyUserResult(nextUserResult)

    override suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit> {
        passwordResetAttempts += 1
        return nextUnitResult
    }

    override suspend fun completePasswordRecovery(email: String, code: String, newPassword: String): AuthResult<Unit> {
        passwordRecoveryAttempts += 1
        return nextUnitResult
    }

    override suspend fun signOut(): AuthResult<Unit> {
        signOutAttempts += 1
        return nextUnitResult.also { result ->
            if (result is AuthResult.Success) mutableSession.value = AuthSession.SignedOut
        }
    }

    private fun applyUserResult(result: AuthResult<AuthUser>): AuthResult<AuthUser> =
        result.also { authResult ->
            if (authResult is AuthResult.Success) {
                mutableSession.value = AuthSession.SignedIn(authResult.value)
            }
        }
}
