package com.tradelogfa.app.routing

import com.tradelogfa.app.account.AccountTradeSessionState
import com.tradelogfa.domain.model.AppLockState
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUserId

internal enum class JournalEntry {
    LOCAL,
    ACCOUNT_CONSENT,
    ACCOUNT,
}

internal enum class JournalEntryAction {
    REQUEST_ACCOUNT,
    CONFIRM_ACCOUNT,
    RETURN_TO_LOCAL,
}

internal fun JournalEntry.after(action: JournalEntryAction, isDebuggable: Boolean): JournalEntry {
    if (!isDebuggable) return JournalEntry.LOCAL
    return when (action) {
        JournalEntryAction.REQUEST_ACCOUNT ->
            if (this == JournalEntry.LOCAL) JournalEntry.ACCOUNT_CONSENT else this

        JournalEntryAction.CONFIRM_ACCOUNT ->
            if (this == JournalEntry.ACCOUNT_CONSENT) JournalEntry.ACCOUNT else this

        JournalEntryAction.RETURN_TO_LOCAL -> JournalEntry.LOCAL
    }
}

sealed interface SecureAccountRoute {
    data object Authentication : SecureAccountRoute

    data object Loading : SecureAccountRoute

    data class LocalLock(val accountId: AuthUserId) : SecureAccountRoute

    data class Journal(val accountId: AuthUserId) : SecureAccountRoute

    data object FailedClosed : SecureAccountRoute
}

enum class LocalJournalAccess {
    ALLOWED,
    REQUIRES_UNLOCK,
    FAILED_CLOSED,
}

fun resolveLocalJournalAccess(appLockState: AppLockState): LocalJournalAccess =
    when (appLockState) {
        AppLockState.Unconfigured,
        AppLockState.Unlocked,
        -> LocalJournalAccess.ALLOWED

        is AppLockState.Locked,
        AppLockState.Unlocking,
        AppLockState.RecoveryRequired,
        -> LocalJournalAccess.REQUIRES_UNLOCK

        AppLockState.Closed -> LocalJournalAccess.FAILED_CLOSED
    }

fun resolveSecureAccountRoute(
    authSession: AuthSession,
    accountSessionState: AccountTradeSessionState,
    appLockState: AppLockState,
    logoutPending: Boolean,
): SecureAccountRoute {
    if (logoutPending) return SecureAccountRoute.Loading
    return when (authSession) {
        AuthSession.Resolving -> SecureAccountRoute.Loading
        AuthSession.SignedOut -> SecureAccountRoute.Authentication
        is AuthSession.SignedIn -> {
            if (!authSession.user.isEmailVerified) {
                SecureAccountRoute.Authentication
            } else {
                resolveVerifiedAccount(
                    accountId = authSession.user.id,
                    accountSessionState = accountSessionState,
                    appLockState = appLockState,
                )
            }
        }
    }
}

private fun resolveVerifiedAccount(
    accountId: AuthUserId,
    accountSessionState: AccountTradeSessionState,
    appLockState: AppLockState,
): SecureAccountRoute = when (accountSessionState) {
    is AccountTradeSessionState.Active -> {
        if (accountSessionState.accountId != accountId) {
            SecureAccountRoute.FailedClosed
        } else {
            when (resolveLocalJournalAccess(appLockState)) {
                LocalJournalAccess.ALLOWED -> SecureAccountRoute.Journal(accountId)
                LocalJournalAccess.REQUIRES_UNLOCK -> SecureAccountRoute.LocalLock(accountId)
                LocalJournalAccess.FAILED_CLOSED -> SecureAccountRoute.FailedClosed
            }
        }
    }

    AccountTradeSessionState.ResolvingAuth,
    AccountTradeSessionState.SignedOut,
    is AccountTradeSessionState.AwaitingEmailVerification,
    is AccountTradeSessionState.Opening,
    -> SecureAccountRoute.Loading

    is AccountTradeSessionState.Failed,
    AccountTradeSessionState.Closed,
    -> SecureAccountRoute.FailedClosed
}

class BackgroundLockPolicy(
    val timeoutMillis: Long = DEFAULT_BACKGROUND_LOCK_TIMEOUT_MILLIS,
) {
    private var backgroundedAtMillis: Long? = null

    init {
        require(timeoutMillis >= 0L)
    }

    fun onBackground(nowMillis: Long) {
        backgroundedAtMillis = nowMillis
    }

    fun shouldLockOnForeground(nowMillis: Long): Boolean {
        val backgroundedAt = backgroundedAtMillis ?: return false
        backgroundedAtMillis = null
        if (nowMillis < backgroundedAt) return true
        return nowMillis - backgroundedAt >= timeoutMillis
    }

    companion object {
        const val DEFAULT_BACKGROUND_LOCK_TIMEOUT_MILLIS = 5_000L
    }
}

class SessionLockPolicy {
    private var lastSignedInAccountId: AuthUserId? = null

    fun shouldLock(session: AuthSession): Boolean = when (session) {
        AuthSession.Resolving -> false
        AuthSession.SignedOut -> {
            lastSignedInAccountId = null
            true
        }

        is AuthSession.SignedIn -> {
            val previousAccountId = lastSignedInAccountId
            lastSignedInAccountId = session.user.id
            previousAccountId != null && previousAccountId != session.user.id
        }
    }
}

class AccountNavigationGeneration {
    private var accountId: AuthUserId? = null
    var value: Int = 0
        private set

    fun onSession(session: AuthSession): Int {
        when (session) {
            AuthSession.Resolving -> Unit
            AuthSession.SignedOut -> if (accountId != null) {
                accountId = null
                value += 1
            }

            is AuthSession.SignedIn -> if (accountId != session.user.id) {
                accountId = session.user.id
                value += 1
            }
        }
        return value
    }
}
