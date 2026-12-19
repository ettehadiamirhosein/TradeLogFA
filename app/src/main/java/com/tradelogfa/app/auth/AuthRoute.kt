package com.tradelogfa.app.auth

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tradelogfa.BuildConfig
import com.tradelogfa.data.auth.GoogleCredentialAuthAdapter
import com.tradelogfa.presentation.auth.AuthScreen
import com.tradelogfa.presentation.auth.AuthViewModel

@Composable
fun AuthRoute(
    activity: Activity,
    viewModel: AuthViewModel,
    googleCredentialAuthAdapter: GoogleCredentialAuthAdapter,
    onReturnToLocal: (() -> Unit)?,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val serverClientId = BuildConfig.SUPABASE_GOOGLE_WEB_CLIENT_ID

    AuthScreen(
        state = state,
        onRememberLoginChanged = viewModel::setRememberLogin,
        onEmailChanged = viewModel::updateEmail,
        onPasswordChanged = viewModel::updatePassword,
        onPasswordConfirmationChanged = viewModel::updatePasswordConfirmation,
        onRecoveryCodeChanged = viewModel::updateRecoveryCode,
        onSignIn = viewModel::signInWithEmail,
        onRegister = viewModel::registerWithEmail,
        onGoogleSignIn = if (serverClientId.isEmpty()) null else {
            {
                viewModel.signInWithGoogle {
                    googleCredentialAuthAdapter.signIn(activity, serverClientId)
                }
            }
        },
        onSendPasswordReset = viewModel::sendPasswordReset,
        onResetPassword = viewModel::resetPassword,
        onSendEmailVerification = viewModel::sendEmailVerification,
        onRefreshVerification = viewModel::refreshVerificationStatus,
        onSignOut = viewModel::signOut,
        onShowLogin = viewModel::showLogin,
        onShowRegister = viewModel::showRegister,
        onShowForgotPassword = viewModel::showForgotPassword,
        onReturnToLocal = onReturnToLocal,
    )
}
