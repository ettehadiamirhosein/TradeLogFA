package com.tradelogfa.domain.model

@JvmInline
value class AuthUserId(val value: String) {
    init {
        require(value.isNotBlank()) { "An authentication user ID must not be blank." }
    }
}

enum class AuthProvider {
    EMAIL_PASSWORD,
    GOOGLE,
}

data class AuthUser(
    val id: AuthUserId,
    val email: String?,
    val displayName: String?,
    val isEmailVerified: Boolean,
    val providers: Set<AuthProvider>,
)
