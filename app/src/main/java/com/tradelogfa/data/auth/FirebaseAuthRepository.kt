package com.tradelogfa.data.auth

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.tradelogfa.domain.model.AuthError
import com.tradelogfa.domain.model.AuthProvider
import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUser
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.repository.AuthRepository
import java.io.Closeable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

class FirebaseAuthRepository(
    private val firebaseAuth: FirebaseAuth,
    private val credentialStateClearer: CredentialStateClearer,
) : AuthRepository, Closeable {
    private val mutableSession = MutableStateFlow<AuthSession>(AuthSession.Resolving)
    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        mutableSession.value = auth.currentUser?.let { user ->
            AuthSession.SignedIn(user.toDomainAuthUser())
        } ?: AuthSession.SignedOut
    }

    override val session: StateFlow<AuthSession> = mutableSession.asStateFlow()

    init {
        firebaseAuth.addAuthStateListener(authStateListener)
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
    ): AuthResult<AuthUser> = userOperation {
        firebaseAuth.createUserWithEmailAndPassword(email, password).await().user
    }

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ): AuthResult<AuthUser> = userOperation {
        firebaseAuth.signInWithEmailAndPassword(email, password).await().user
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): AuthResult<AuthUser> {
        if (idToken.isBlank()) return AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        return userOperation {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            firebaseAuth.signInWithCredential(credential).await().user
        }
    }

    override suspend fun sendEmailVerification(): AuthResult<Unit> {
        val user = firebaseAuth.currentUser
            ?: return AuthResult.Failure(AuthError.NO_CURRENT_USER)
        return unitOperation {
            user.sendEmailVerification().await()
        }
    }

    override suspend fun refreshCurrentUser(): AuthResult<AuthUser> {
        val user = firebaseAuth.currentUser
            ?: return AuthResult.Failure(AuthError.NO_CURRENT_USER)
        return userOperation {
            user.reload().await()
            firebaseAuth.currentUser
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit> =
        unitOperation {
            firebaseAuth.sendPasswordResetEmail(email).await()
        }

    override suspend fun signOut(): AuthResult<Unit> {
        try {
            firebaseAuth.signOut()
            mutableSession.value = AuthSession.SignedOut
        } catch (error: Exception) {
            return AuthResult.Failure(error.toAuthError())
        }

        return try {
            credentialStateClearer.clear()
            AuthResult.Success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            AuthResult.Failure(AuthError.CREDENTIAL_UNAVAILABLE)
        }
    }

    override fun close() {
        firebaseAuth.removeAuthStateListener(authStateListener)
    }

    private suspend fun userOperation(
        operation: suspend () -> FirebaseUser?,
    ): AuthResult<AuthUser> = try {
        val user = operation()
            ?: return AuthResult.Failure(AuthError.UNKNOWN)
        val domainUser = user.toDomainAuthUser()
        mutableSession.value = AuthSession.SignedIn(domainUser)
        AuthResult.Success(domainUser)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        AuthResult.Failure(error.toAuthError())
    }

    private suspend fun unitOperation(operation: suspend () -> Unit): AuthResult<Unit> = try {
        operation()
        AuthResult.Success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        AuthResult.Failure(error.toAuthError())
    }
}

fun interface CredentialStateClearer {
    suspend fun clear()
}

private fun FirebaseUser.toDomainAuthUser(): AuthUser = mapFirebaseUser(
    uid = uid,
    email = email,
    displayName = displayName,
    isEmailVerified = isEmailVerified,
    providerIds = providerData.map { it.providerId },
)

internal fun mapFirebaseUser(
    uid: String,
    email: String?,
    displayName: String?,
    isEmailVerified: Boolean,
    providerIds: Iterable<String>,
): AuthUser = AuthUser(
    id = AuthUserId(uid),
    email = email,
    displayName = displayName,
    isEmailVerified = isEmailVerified,
    providers = providerIds.mapNotNullTo(mutableSetOf()) { providerId ->
        when (providerId) {
            EmailAuthProvider.PROVIDER_ID -> AuthProvider.EMAIL_PASSWORD
            GoogleAuthProvider.PROVIDER_ID -> AuthProvider.GOOGLE
            else -> null
        }
    },
)

private fun Throwable.toAuthError(): AuthError = when (this) {
    is FirebaseNetworkException -> AuthError.NETWORK_UNAVAILABLE
    is FirebaseTooManyRequestsException -> AuthError.TOO_MANY_REQUESTS
    is FirebaseAuthException -> mapFirebaseAuthErrorCode(errorCode)
    else -> AuthError.UNKNOWN
}

internal fun mapFirebaseAuthErrorCode(errorCode: String): AuthError = when (errorCode) {
    "ERROR_INVALID_EMAIL" -> AuthError.INVALID_EMAIL
    "ERROR_WEAK_PASSWORD" -> AuthError.WEAK_PASSWORD
    "ERROR_WRONG_PASSWORD",
    "ERROR_USER_NOT_FOUND",
    "ERROR_INVALID_CREDENTIAL",
    "ERROR_INVALID_IDP_RESPONSE",
    -> AuthError.INVALID_CREDENTIALS

    "ERROR_EMAIL_ALREADY_IN_USE",
    "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL",
    "ERROR_CREDENTIAL_ALREADY_IN_USE",
    -> AuthError.EMAIL_ALREADY_IN_USE

    "ERROR_USER_DISABLED" -> AuthError.USER_DISABLED
    "ERROR_TOO_MANY_REQUESTS" -> AuthError.TOO_MANY_REQUESTS
    "ERROR_NETWORK_REQUEST_FAILED" -> AuthError.NETWORK_UNAVAILABLE
    "ERROR_OPERATION_NOT_ALLOWED" -> AuthError.OPERATION_NOT_ALLOWED
    "ERROR_REQUIRES_RECENT_LOGIN" -> AuthError.RECENT_LOGIN_REQUIRED
    else -> AuthError.UNKNOWN
}
