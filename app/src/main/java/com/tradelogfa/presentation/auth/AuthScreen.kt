package com.tradelogfa.presentation.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.AuthSession

@Composable
fun AuthScreen(
    state: AuthUiState,
    onRememberLoginChanged: (Boolean) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onPasswordConfirmationChanged: (String) -> Unit,
    onRecoveryCodeChanged: (String) -> Unit,
    onSignIn: () -> Unit,
    onRegister: () -> Unit,
    onGoogleSignIn: (() -> Unit)?,
    onSendPasswordReset: () -> Unit,
    onResetPassword: () -> Unit,
    onSendEmailVerification: () -> Unit,
    onRefreshVerification: () -> Unit,
    onSignOut: () -> Unit,
    onShowLogin: () -> Unit,
    onShowRegister: () -> Unit,
    onShowForgotPassword: () -> Unit,
    onReturnToLocal: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 480.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (onReturnToLocal != null) {
                        TextButton(
                            onClick = onReturnToLocal,
                            modifier = Modifier.align(Alignment.Start),
                            enabled = !state.isSubmitting,
                        ) {
                            Text(stringResource(R.string.app_lock_return_to_journal))
                        }
                    }
                    AuthBrandHeader()
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        border = CardDefaults.outlinedCardBorder(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            AuthContent(
                                state = state,
                                onRememberLoginChanged = onRememberLoginChanged,
                                onEmailChanged = onEmailChanged,
                                onPasswordChanged = onPasswordChanged,
                                onPasswordConfirmationChanged = onPasswordConfirmationChanged,
                                onRecoveryCodeChanged = onRecoveryCodeChanged,
                                onSignIn = onSignIn,
                                onRegister = onRegister,
                                onGoogleSignIn = onGoogleSignIn,
                                onSendPasswordReset = onSendPasswordReset,
                                onResetPassword = onResetPassword,
                                onSendEmailVerification = onSendEmailVerification,
                                onRefreshVerification = onRefreshVerification,
                                onSignOut = onSignOut,
                                onShowLogin = onShowLogin,
                                onShowRegister = onShowRegister,
                                onShowForgotPassword = onShowForgotPassword,
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.auth_security_note),
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthBrandHeader() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.size(64.dp),
            shape = MaterialTheme.shapes.large,
            color = colorResource(R.color.kianex_black),
        ) {
            Image(painterResource(R.drawable.kianex_symbol), contentDescription = null)
        }
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.auth_brand_subtitle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AuthContent(
    state: AuthUiState,
    onRememberLoginChanged: (Boolean) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onPasswordConfirmationChanged: (String) -> Unit,
    onRecoveryCodeChanged: (String) -> Unit,
    onSignIn: () -> Unit,
    onRegister: () -> Unit,
    onGoogleSignIn: (() -> Unit)?,
    onSendPasswordReset: () -> Unit,
    onResetPassword: () -> Unit,
    onSendEmailVerification: () -> Unit,
    onRefreshVerification: () -> Unit,
    onSignOut: () -> Unit,
    onShowLogin: () -> Unit,
    onShowRegister: () -> Unit,
    onShowForgotPassword: () -> Unit,
) {
    when (val session = state.session) {
        AuthSession.Resolving -> AuthLoadingContent()
        AuthSession.SignedOut -> when (state.page) {
            AuthPage.LOGIN -> LoginContent(
                state,
                onRememberLoginChanged,
                onEmailChanged,
                onPasswordChanged,
                onSignIn,
                onGoogleSignIn,
                onSendEmailVerification,
                onShowRegister,
                onShowForgotPassword,
            )

            AuthPage.REGISTER -> RegisterContent(
                state,
                onEmailChanged,
                onPasswordChanged,
                onPasswordConfirmationChanged,
                onRegister,
                onGoogleSignIn,
                onShowLogin,
            )

            AuthPage.FORGOT_PASSWORD -> ForgotPasswordContent(
                state,
                onEmailChanged,
                onSendPasswordReset,
                onShowLogin,
            )

            AuthPage.RESET_PASSWORD -> ResetPasswordContent(
                state,
                onRecoveryCodeChanged,
                onPasswordChanged,
                onPasswordConfirmationChanged,
                onResetPassword,
                onSendPasswordReset,
                onShowLogin,
            )
        }

        is AuthSession.SignedIn -> if (session.user.isEmailVerified) {
            AuthenticatedContent(
                email = session.user.email,
                isSubmitting = state.isSubmitting,
                error = state.error,
                onSignOut = onSignOut,
            )
        } else {
            VerificationContent(
                email = session.user.email,
                state = state,
                onSendEmailVerification = onSendEmailVerification,
                onRefreshVerification = onRefreshVerification,
                onSignOut = onSignOut,
            )
        }
    }
}

@Composable
private fun LoginContent(
    state: AuthUiState,
    onRememberLoginChanged: (Boolean) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onSignIn: () -> Unit,
    onGoogleSignIn: (() -> Unit)?,
    onSendEmailVerification: () -> Unit,
    onShowRegister: () -> Unit,
    onShowForgotPassword: () -> Unit,
) {
    AuthTitle(R.string.auth_login_title, R.string.auth_login_subtitle)
    AuthMessages(state)
    EmailField(state.emailInput, state.isSubmitting, onEmailChanged)
    PasswordField(
        value = state.passwordInput,
        label = stringResource(R.string.auth_password),
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Done,
        onValueChanged = onPasswordChanged,
    )
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(
            value = state.rememberLogin, enabled = !state.isSubmitting,
            role = Role.Checkbox, onValueChange = onRememberLoginChanged,
        ).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked = state.rememberLogin, onCheckedChange = null, enabled = !state.isSubmitting)
        Text(stringResource(R.string.auth_remember_login))
    }
    AuthPrimaryButton(
        label = stringResource(R.string.auth_login_action),
        isSubmitting = state.isSubmitting,
        onClick = onSignIn,
    )
    if (state.error == AuthUiError.EMAIL_NOT_CONFIRMED || state.notice == AuthUiNotice.VERIFICATION_EMAIL_SENT) {
        TextButton(
            onClick = onSendEmailVerification,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSubmitting,
        ) {
            Text(stringResource(R.string.auth_resend_verification))
        }
    }
    if (onGoogleSignIn != null) {
        GoogleDivider()
        GoogleButton(state.isSubmitting, onGoogleSignIn)
    }
    TextButton(
        onClick = onShowForgotPassword,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSubmitting,
    ) {
        Text(stringResource(R.string.auth_open_forgot))
    }
    TextButton(
        onClick = onShowRegister,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSubmitting,
    ) {
        Text(stringResource(R.string.auth_open_register))
    }
}

@Composable
private fun RegisterContent(
    state: AuthUiState,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onPasswordConfirmationChanged: (String) -> Unit,
    onRegister: () -> Unit,
    onGoogleSignIn: (() -> Unit)?,
    onShowLogin: () -> Unit,
) {
    AuthTitle(R.string.auth_register_title, R.string.auth_register_subtitle)
    AuthMessages(state)
    EmailField(state.emailInput, state.isSubmitting, onEmailChanged)
    PasswordField(
        value = state.passwordInput,
        label = stringResource(R.string.auth_password),
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Next,
        onValueChanged = onPasswordChanged,
    )
    PasswordField(
        value = state.passwordConfirmationInput,
        label = stringResource(R.string.auth_password_confirmation),
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Done,
        onValueChanged = onPasswordConfirmationChanged,
    )
    AuthPrimaryButton(
        label = stringResource(R.string.auth_register_action),
        isSubmitting = state.isSubmitting,
        onClick = onRegister,
    )
    if (onGoogleSignIn != null) {
        GoogleDivider()
        GoogleButton(state.isSubmitting, onGoogleSignIn)
    }
    TextButton(
        onClick = onShowLogin,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSubmitting,
    ) {
        Text(stringResource(R.string.auth_open_login))
    }
}

@Composable
private fun ForgotPasswordContent(
    state: AuthUiState,
    onEmailChanged: (String) -> Unit,
    onSendPasswordReset: () -> Unit,
    onShowLogin: () -> Unit,
) {
    AuthTitle(R.string.auth_forgot_title, R.string.auth_forgot_subtitle)
    AuthMessages(state)
    EmailField(state.emailInput, state.isSubmitting, onEmailChanged)
    AuthPrimaryButton(
        label = stringResource(R.string.auth_forgot_action),
        isSubmitting = state.isSubmitting,
        onClick = onSendPasswordReset,
    )
    TextButton(
        onClick = onShowLogin,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSubmitting,
    ) {
        Text(stringResource(R.string.auth_back_to_login))
    }
}

@Composable
private fun ResetPasswordContent(
    state: AuthUiState,
    onRecoveryCodeChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onPasswordConfirmationChanged: (String) -> Unit,
    onResetPassword: () -> Unit,
    onResendCode: () -> Unit,
    onShowLogin: () -> Unit,
) {
    AuthTitle(R.string.auth_reset_title, R.string.auth_reset_subtitle)
    AccountEmail(state.emailInput.trim())
    AuthMessages(state)
    OutlinedTextField(
        value = state.recoveryCodeInput,
        onValueChange = onRecoveryCodeChanged,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSubmitting,
        label = { Text(stringResource(R.string.auth_recovery_code)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
    )
    PasswordField(
        value = state.passwordInput,
        label = stringResource(R.string.auth_new_password),
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Next,
        onValueChanged = onPasswordChanged,
    )
    PasswordField(
        value = state.passwordConfirmationInput,
        label = stringResource(R.string.auth_password_confirmation),
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Done,
        onValueChanged = onPasswordConfirmationChanged,
    )
    AuthPrimaryButton(stringResource(R.string.auth_reset_action), state.isSubmitting, onResetPassword)
    TextButton(onClick = onResendCode, modifier = Modifier.fillMaxWidth(), enabled = !state.isSubmitting) {
        Text(stringResource(R.string.auth_resend_recovery_code))
    }
    TextButton(onClick = onShowLogin, modifier = Modifier.fillMaxWidth(), enabled = !state.isSubmitting) {
        Text(stringResource(R.string.auth_back_to_login))
    }
}

@Composable
private fun VerificationContent(
    email: String?,
    state: AuthUiState,
    onSendEmailVerification: () -> Unit,
    onRefreshVerification: () -> Unit,
    onSignOut: () -> Unit,
) {
    AuthTitle(R.string.auth_verify_title, R.string.auth_verify_subtitle)
    email?.let { AccountEmail(it) }
    AuthMessages(state)
    AuthPrimaryButton(
        label = stringResource(R.string.auth_refresh_verification),
        isSubmitting = state.isSubmitting,
        onClick = onRefreshVerification,
    )
    OutlinedButton(
        onClick = onSendEmailVerification,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = !state.isSubmitting,
    ) {
        Text(stringResource(R.string.auth_resend_verification))
    }
    TextButton(
        onClick = onSignOut,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSubmitting,
    ) {
        Text(stringResource(R.string.auth_sign_out))
    }
}

@Composable
private fun AuthenticatedContent(
    email: String?,
    isSubmitting: Boolean,
    error: AuthUiError?,
    onSignOut: () -> Unit,
) {
    AuthTitle(R.string.auth_verified_title, R.string.auth_verified_subtitle)
    email?.let { AccountEmail(it) }
    error?.let { ErrorBanner(it) }
    TextButton(
        onClick = onSignOut,
        modifier = Modifier.fillMaxWidth(),
        enabled = !isSubmitting,
    ) {
        Text(stringResource(R.string.auth_sign_out))
    }
}

@Composable
private fun AuthLoadingContent() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator()
        Text(
            text = stringResource(R.string.auth_loading),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun AuthTitle(titleResource: Int, subtitleResource: Int) {
    Text(
        text = stringResource(titleResource),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(subtitleResource),
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun EmailField(value: String, isSubmitting: Boolean, onValueChanged: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChanged,
        modifier = Modifier.fillMaxWidth(),
        enabled = !isSubmitting,
        label = { Text(stringResource(R.string.auth_email)) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Left),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
        ),
        singleLine = true,
    )
}

@Composable
private fun PasswordField(
    value: String,
    label: String,
    enabled: Boolean,
    imeAction: ImeAction,
    onValueChanged: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChanged,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = imeAction,
        ),
        singleLine = true,
    )
}

@Composable
private fun AuthPrimaryButton(label: String, isSubmitting: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = !isSubmitting,
        shape = RoundedCornerShape(12.dp),
    ) {
        if (isSubmitting) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(stringResource(R.string.auth_processing))
        } else {
            Text(label)
        }
    }
}

@Composable
private fun GoogleDivider() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.auth_or),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
        HorizontalDivider(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun GoogleButton(isSubmitting: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = !isSubmitting,
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(stringResource(R.string.auth_google_action))
    }
}

@Composable
private fun AuthMessages(state: AuthUiState) {
    state.error?.let { ErrorBanner(it) }
    state.notice?.let { NoticeBanner(it) }
}

@Composable
private fun ErrorBanner(error: AuthUiError) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(
            text = authErrorMessage(error),
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun NoticeBanner(notice: AuthUiNotice) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = authNoticeMessage(notice),
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun AccountEmail(email: String) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = email,
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun authErrorMessage(error: AuthUiError): String = stringResource(
    when (error) {
        AuthUiError.INVALID_EMAIL -> R.string.auth_error_invalid_email
        AuthUiError.EMAIL_NOT_CONFIRMED -> R.string.auth_error_email_not_confirmed
        AuthUiError.WEAK_PASSWORD -> R.string.auth_error_weak_password
        AuthUiError.PASSWORD_MISMATCH -> R.string.auth_error_password_mismatch
        AuthUiError.INVALID_CREDENTIALS -> R.string.auth_error_invalid_credentials
        AuthUiError.INVALID_RECOVERY_CODE -> R.string.auth_error_invalid_recovery_code
        AuthUiError.EMAIL_ALREADY_IN_USE -> R.string.auth_error_email_in_use
        AuthUiError.USER_DISABLED -> R.string.auth_error_user_disabled
        AuthUiError.TOO_MANY_REQUESTS -> R.string.auth_error_too_many_requests
        AuthUiError.NETWORK_UNAVAILABLE -> R.string.auth_error_network
        AuthUiError.NO_CURRENT_USER -> R.string.auth_error_no_user
        AuthUiError.CREDENTIAL_CANCELLED -> R.string.auth_error_cancelled
        AuthUiError.CREDENTIAL_UNAVAILABLE -> R.string.auth_error_credential_unavailable
        AuthUiError.PROVIDER_CONFIGURATION -> R.string.auth_error_provider_config
        AuthUiError.OPERATION_NOT_ALLOWED -> R.string.auth_error_operation_disabled
        AuthUiError.RECENT_LOGIN_REQUIRED -> R.string.auth_error_recent_login
        AuthUiError.UNKNOWN -> R.string.auth_error_unknown
        AuthUiError.REMEMBER_LOGIN_FAILED -> R.string.auth_remember_login_failed
    },
)

@Composable
private fun authNoticeMessage(notice: AuthUiNotice): String = stringResource(
    when (notice) {
        AuthUiNotice.PASSWORD_RESET_SENT -> R.string.auth_notice_reset_sent
        AuthUiNotice.PASSWORD_UPDATED -> R.string.auth_notice_password_updated
        AuthUiNotice.VERIFICATION_EMAIL_SENT -> R.string.auth_notice_verification_sent
        AuthUiNotice.VERIFICATION_STATUS_REFRESHED -> R.string.auth_notice_verification_pending
    },
)
