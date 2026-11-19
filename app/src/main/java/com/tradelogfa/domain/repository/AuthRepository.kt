package com.tradelogfa.domain.repository

import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUser
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    val session: StateFlow<AuthSession>

    suspend fun signUpWithEmail(email: String, password: String): AuthResult<AuthUser>

    suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser>

    suspend fun signInWithGoogleIdToken(idToken: String): AuthResult<AuthUser>

    suspend fun sendEmailVerification(): AuthResult<Unit>

    suspend fun refreshCurrentUser(): AuthResult<AuthUser>

    suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit>

    suspend fun signOut(): AuthResult<Unit>
}
