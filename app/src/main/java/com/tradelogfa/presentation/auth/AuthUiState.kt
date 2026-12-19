package com.tradelogfa.presentation.auth

import com.tradelogfa.domain.model.AuthError
import com.tradelogfa.domain.model.AuthSession

enum class AuthPage {
    LOGIN,
    REGISTER,
    FORGOT_PASSWORD,
    RESET_PASSWORD,
}

enum class AuthUiError {
    REMEMBER_LOGIN_FAILED,
    INVALID_EMAIL,
    EMAIL_NOT_CONFIRMED,
    WEAK_PASSWORD,
    PASSWORD_MISMATCH,
    INVALID_CREDENTIALS,
    INVALID_RECOVERY_CODE,
    EMAIL_ALREADY_IN_USE,
    USER_DISABLED,
    TOO_MANY_REQUESTS,
    NETWORK_UNAVAILABLE,
    NO_CURRENT_USER,
    CREDENTIAL_CANCELLED,
    CREDENTIAL_UNAVAILABLE,
    PROVIDER_CONFIGURATION,
    OPERATION_NOT_ALLOWED,
    RECENT_LOGIN_REQUIRED,
    UNKNOWN,
}

enum class AuthUiNotice {
    PASSWORD_RESET_SENT,
    PASSWORD_UPDATED,
    VERIFICATION_EMAIL_SENT,
    VERIFICATION_STATUS_REFRESHED,
}

data class AuthUiState(
    val session: AuthSession = AuthSession.Resolving,
    val page: AuthPage = AuthPage.LOGIN,
    val emailInput: String = "",
    val passwordInput: String = "",
    val rememberLogin: Boolean = false,
    val passwordConfirmationInput: String = "",
    val recoveryCodeInput: String = "",
    val isSubmitting: Boolean = false,
    val error: AuthUiError? = null,
    val notice: AuthUiNotice? = null,
)

internal fun AuthError.toUiError(): AuthUiError = when (this) {
    AuthError.INVALID_EMAIL -> AuthUiError.INVALID_EMAIL
    AuthError.EMAIL_NOT_CONFIRMED -> AuthUiError.EMAIL_NOT_CONFIRMED
    AuthError.WEAK_PASSWORD -> AuthUiError.WEAK_PASSWORD
    AuthError.INVALID_CREDENTIALS -> AuthUiError.INVALID_CREDENTIALS
    AuthError.INVALID_RECOVERY_CODE -> AuthUiError.INVALID_RECOVERY_CODE
    AuthError.EMAIL_ALREADY_IN_USE -> AuthUiError.EMAIL_ALREADY_IN_USE
    AuthError.USER_DISABLED -> AuthUiError.USER_DISABLED
    AuthError.TOO_MANY_REQUESTS -> AuthUiError.TOO_MANY_REQUESTS
    AuthError.NETWORK_UNAVAILABLE -> AuthUiError.NETWORK_UNAVAILABLE
    AuthError.NO_CURRENT_USER -> AuthUiError.NO_CURRENT_USER
    AuthError.CREDENTIAL_CANCELLED -> AuthUiError.CREDENTIAL_CANCELLED
    AuthError.CREDENTIAL_UNAVAILABLE -> AuthUiError.CREDENTIAL_UNAVAILABLE
    AuthError.PROVIDER_CONFIGURATION -> AuthUiError.PROVIDER_CONFIGURATION
    AuthError.OPERATION_NOT_ALLOWED -> AuthUiError.OPERATION_NOT_ALLOWED
    AuthError.RECENT_LOGIN_REQUIRED -> AuthUiError.RECENT_LOGIN_REQUIRED
    AuthError.UNKNOWN -> AuthUiError.UNKNOWN
}
