package com.tradelogfa.domain.model

sealed interface AuthSession {
    data object Resolving : AuthSession

    data object SignedOut : AuthSession

    data class SignedIn(val user: AuthUser) : AuthSession
}
