package com.tradelogfa.data.auth

import android.app.Activity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.tradelogfa.domain.model.AuthError
import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthUser
import com.tradelogfa.domain.repository.AuthRepository
import kotlinx.coroutines.CancellationException

class GoogleCredentialAuthAdapter(
    private val credentialManager: CredentialManager,
    private val authRepository: AuthRepository,
) {
    suspend fun signIn(
        activity: Activity,
        serverClientId: String,
    ): AuthResult<AuthUser> {
        if (serverClientId.isBlank()) {
            return AuthResult.Failure(AuthError.PROVIDER_CONFIGURATION)
        }

        return try {
            val credential = try {
                getCredential(activity, serverClientId, filterByAuthorizedAccounts = true)
            } catch (_: NoCredentialException) {
                getCredential(activity, serverClientId, filterByAuthorizedAccounts = false)
            }
            if (
                credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                return AuthResult.Failure(AuthError.CREDENTIAL_UNAVAILABLE)
            }
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            authRepository.signInWithGoogleIdToken(idToken)
        } catch (error: CancellationException) {
            throw error
        } catch (_: GetCredentialCancellationException) {
            AuthResult.Failure(AuthError.CREDENTIAL_CANCELLED)
        } catch (_: NoCredentialException) {
            AuthResult.Failure(AuthError.CREDENTIAL_UNAVAILABLE)
        } catch (_: GoogleIdTokenParsingException) {
            AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        } catch (_: GetCredentialException) {
            AuthResult.Failure(AuthError.CREDENTIAL_UNAVAILABLE)
        }
    }

    private suspend fun getCredential(
        activity: Activity,
        serverClientId: String,
        filterByAuthorizedAccounts: Boolean,
    ) = credentialManager.getCredential(
        context = activity,
        request = GetCredentialRequest.Builder()
            .addCredentialOption(
                GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
                    .setServerClientId(serverClientId)
                    .setAutoSelectEnabled(filterByAuthorizedAccounts)
                    .build(),
            )
            .build(),
    ).credential
}

class CredentialManagerStateClearer(
    private val credentialManager: CredentialManager,
) : CredentialStateClearer {
    override suspend fun clear() {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
    }
}
