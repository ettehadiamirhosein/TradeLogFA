package com.tradelogfa.app.auth

import android.app.Activity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
    DisposableEffect(activity) {
        val wasSecure = activity.window.attributes.flags and
            WindowManager.LayoutParams.FLAG_SECURE != 0
        if (!wasSecure) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (!wasSecure) {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    AuthScreen(
        state = state,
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
