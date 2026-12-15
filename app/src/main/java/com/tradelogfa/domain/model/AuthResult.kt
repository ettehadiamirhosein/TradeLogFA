package com.tradelogfa.domain.model

sealed interface AuthResult<out T> {
    data class Success<T>(val value: T) : AuthResult<T>

    data class Failure(val error: AuthError) : AuthResult<Nothing>
}

enum class AuthRegistrationStatus {
    SIGNED_IN,
    CONFIRMATION_REQUIRED,
}

enum class AuthError {
    INVALID_EMAIL,
    EMAIL_NOT_CONFIRMED,
    WEAK_PASSWORD,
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
