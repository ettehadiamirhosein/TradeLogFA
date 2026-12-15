package com.tradelogfa.data.auth

import com.tradelogfa.domain.model.AuthError
import com.tradelogfa.domain.model.AuthProvider
import com.tradelogfa.domain.model.AuthRegistrationStatus
import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUser
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.repository.AuthRepository
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal class SupabaseAuthRepository(
    private val auth: Auth,
    private val recoveryAuth: () -> Auth,
    private val credentialStateClearer: CredentialStateClearer,
    scope: CoroutineScope,
) : AuthRepository {
    private val operations = Mutex()

    override val session: StateFlow<AuthSession> = auth.sessionStatus
        .map(SessionStatus::toDomainSession)
        .stateIn(scope, SharingStarted.Eagerly, auth.sessionStatus.value.toDomainSession())

    override suspend fun signUpWithEmail(email: String, password: String): AuthResult<AuthRegistrationStatus> =
        authOperation {
            val pendingUser = auth.signUpWith(Email, redirectUrl = null) {
                this.email = email
                this.password = password
            }
            when {
                pendingUser != null -> AuthResult.Success(AuthRegistrationStatus.CONFIRMATION_REQUIRED)
                auth.currentUserOrNull() != null -> AuthResult.Success(AuthRegistrationStatus.SIGNED_IN)
                else -> AuthResult.Failure(AuthError.NO_CURRENT_USER)
            }
        }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> = authOperation {
        auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
        auth.currentUserOrNull().toUserResult()
    }

    override suspend fun signInWithGoogleIdToken(idToken: String, nonce: String): AuthResult<AuthUser> = authOperation {
        if (idToken.isBlank() || nonce.isBlank()) return@authOperation AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        auth.signInWith(IDToken) {
            this.idToken = idToken
            this.nonce = nonce
            provider = Google
        }
        auth.currentUserOrNull().toUserResult()
    }

    override suspend fun sendEmailVerification(email: String): AuthResult<Unit> = authOperation {
        auth.resendEmail(OtpType.Email.SIGNUP, email)
        AuthResult.Success(Unit)
    }

    override suspend fun refreshCurrentUser(): AuthResult<AuthUser> = authOperation {
        if (auth.currentSessionOrNull() == null) return@authOperation AuthResult.Failure(AuthError.NO_CURRENT_USER)
        auth.retrieveUserForCurrentSession(updateSession = true).toUserResult()
    }

    override suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit> = authOperation {
        recoveryAuth().resetPasswordForEmail(email, redirectUrl = null)
        AuthResult.Success(Unit)
    }

    override suspend fun completePasswordRecovery(email: String, code: String, newPassword: String): AuthResult<Unit> =
        authOperation {
            if (auth.currentSessionOrNull() != null) {
                return@authOperation AuthResult.Failure(AuthError.OPERATION_NOT_ALLOWED)
            }
            // A recovery grant is never published as an account session or written to disk.
            val recovery = recoveryAuth()
            try {
                try {
                    recovery.verifyEmailOtp(OtpType.Email.RECOVERY, email, code)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    val mapped = error.toDomainAuthError()
                    return@authOperation AuthResult.Failure(
                        if (mapped == AuthError.INVALID_CREDENTIALS) AuthError.INVALID_RECOVERY_CODE else mapped,
                    )
                }
                recovery.updateUser(updateCurrentUser = false, redirectUrl = null) { password = newPassword }
                AuthResult.Success(Unit)
            } finally {
                recovery.signOutLocally()
            }
        }

    override suspend fun signOut(): AuthResult<Unit> = authOperation {
        auth.signOutLocally()
        try {
            credentialStateClearer.clear()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Android's account picker may be unavailable after the Supabase session has been cleared.
        }
        AuthResult.Success(Unit)
    }

    private suspend fun <T> authOperation(action: suspend () -> AuthResult<T>): AuthResult<T> = operations.withLock {
        try {
            auth.awaitInitialization()
            action()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AuthResult.Failure(error.toDomainAuthError())
        }
    }
}

private suspend fun Auth.signOutLocally() {
    stopAutoRefreshForCurrentSession()
    try {
        signOut()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        // Revocation can fail offline. The local session must still be removed.
    } finally {
        withContext(NonCancellable) { clearSession() }
    }
}

private fun SessionStatus.toDomainSession(): AuthSession = when (this) {
    SessionStatus.Initializing, is SessionStatus.RefreshFailure -> AuthSession.Resolving
    is SessionStatus.NotAuthenticated -> AuthSession.SignedOut
    is SessionStatus.Authenticated -> session.user?.toDomainUser()?.let(AuthSession::SignedIn) ?: AuthSession.SignedOut
}

private fun UserInfo?.toUserResult(): AuthResult<AuthUser> =
    this?.toDomainUser()?.let { AuthResult.Success(it) } ?: AuthResult.Failure(AuthError.NO_CURRENT_USER)

private fun UserInfo.toDomainUser(): AuthUser? {
    val userId = id.takeIf(String::isNotBlank) ?: return null
    val providerCodes = identities.orEmpty().map { it.provider } + listOfNotNull(appMetadata?.text("provider"))
    return AuthUser(
        id = AuthUserId(userId),
        email = email,
        displayName = userMetadata?.text("full_name") ?: userMetadata?.text("name"),
        isEmailVerified = emailConfirmedAt != null,
        providers = providerCodes.mapNotNullTo(mutableSetOf()) { code ->
            when (code) {
                "email" -> AuthProvider.EMAIL_PASSWORD
                "google" -> AuthProvider.GOOGLE
                else -> null
            }
        },
    )
}

private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull

private fun Throwable.toDomainAuthError(): AuthError = when (this) {
    is HttpRequestException, is HttpRequestTimeoutException -> AuthError.NETWORK_UNAVAILABLE
    is AuthWeakPasswordException -> AuthError.WEAK_PASSWORD
    is AuthRestException -> mapSupabaseAuthError(error, statusCode)
    is RestException -> mapSupabaseAuthError(null, statusCode)
    else -> AuthError.UNKNOWN
}

internal fun mapSupabaseAuthError(code: String?, status: Int): AuthError = when (code) {
    "email_address_invalid", "email_address_not_authorized" -> AuthError.INVALID_EMAIL
    "email_not_confirmed" -> AuthError.EMAIL_NOT_CONFIRMED
    "weak_password" -> AuthError.WEAK_PASSWORD
    "invalid_credentials", "user_not_found", "bad_jwt" -> AuthError.INVALID_CREDENTIALS
    "otp_expired" -> AuthError.INVALID_RECOVERY_CODE
    "email_exists", "user_already_exists" -> AuthError.EMAIL_ALREADY_IN_USE
    "user_banned" -> AuthError.USER_DISABLED
    "over_email_send_rate_limit", "over_request_rate_limit" -> AuthError.TOO_MANY_REQUESTS
    "session_not_found", "session_expired", "refresh_token_not_found" -> AuthError.NO_CURRENT_USER
    "unexpected_audience" -> AuthError.PROVIDER_CONFIGURATION
    "provider_disabled", "signup_disabled", "email_provider_disabled", "otp_disabled" -> AuthError.OPERATION_NOT_ALLOWED
    "reauthentication_needed", "reauthentication_not_valid" -> AuthError.RECENT_LOGIN_REQUIRED
    else -> when (status) {
        401 -> AuthError.INVALID_CREDENTIALS
        429 -> AuthError.TOO_MANY_REQUESTS
        in 500..599 -> AuthError.NETWORK_UNAVAILABLE
        else -> AuthError.UNKNOWN
    }
}
