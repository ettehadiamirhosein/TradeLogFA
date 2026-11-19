package com.tradelogfa.app.account

import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.repository.AuthRepository
import com.tradelogfa.domain.repository.TradeRepository
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

interface AccountTradeStore : Closeable {
    val accountId: AuthUserId
    val tradeRepository: TradeRepository
}

fun interface AccountTradeStoreFactory {
    suspend fun open(accountId: AuthUserId): AccountTradeStore
}

sealed interface AccountTradeSessionState {
    data object ResolvingAuth : AccountTradeSessionState

    data object SignedOut : AccountTradeSessionState

    data class Opening(val accountId: AuthUserId) : AccountTradeSessionState

    data class Active(
        val accountId: AuthUserId,
        val tradeRepository: TradeRepository,
    ) : AccountTradeSessionState

    data class Failed(val accountId: AuthUserId?) : AccountTradeSessionState

    data object Closed : AccountTradeSessionState
}

class AccountTradeSessionManager(
    authRepository: AuthRepository,
    private val storeFactory: AccountTradeStoreFactory,
    scope: CoroutineScope,
) : Closeable {
    private val lock = Any()
    private val closed = AtomicBoolean(false)
    private val mutableState = MutableStateFlow<AccountTradeSessionState>(
        AccountTradeSessionState.ResolvingAuth,
    )
    private var activeStore: AccountTradeStore? = null
    private val sessionJob: Job = scope.launch {
        authRepository.session
            .map(AuthSession::toAccountTarget)
            .distinctUntilChanged()
            .collectLatest(::transitionTo)
    }

    val state: StateFlow<AccountTradeSessionState> = mutableState.asStateFlow()

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        sessionJob.cancel()
        synchronized(lock) {
            mutableState.value = AccountTradeSessionState.Closed
        }
        closeActiveStore()
    }

    private suspend fun transitionTo(target: AccountTarget) {
        updateState(target.transitionState())
        val closeFailed = closeActiveStore()
        if (closeFailed || closed.get()) {
            updateState(AccountTradeSessionState.Failed(target.accountIdOrNull()))
            return
        }

        when (target) {
            AccountTarget.Resolving,
            AccountTarget.SignedOut,
            -> Unit

            is AccountTarget.SignedIn -> openStore(target.accountId)
        }
    }

    private suspend fun openStore(accountId: AuthUserId) {
        updateState(AccountTradeSessionState.Opening(accountId))
        var pendingStore: AccountTradeStore? = null
        try {
            pendingStore = storeFactory.open(accountId)
            currentCoroutineContext().ensureActive()
            val storeToInstall = pendingStore
            val installed = synchronized(lock) {
                if (closed.get()) {
                    false
                } else {
                    activeStore = storeToInstall
                    mutableState.value = AccountTradeSessionState.Active(
                        accountId = accountId,
                        tradeRepository = storeToInstall.tradeRepository,
                    )
                    true
                }
            }
            if (installed) pendingStore = null
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            updateState(AccountTradeSessionState.Failed(accountId))
        } finally {
            try {
                pendingStore?.close()
            } catch (_: Exception) {
                updateState(AccountTradeSessionState.Failed(accountId))
            }
        }
    }

    private fun closeActiveStore(): Boolean {
        val store = synchronized(lock) {
            activeStore.also { activeStore = null }
        }
        return try {
            store?.close()
            false
        } catch (_: Exception) {
            true
        }
    }

    private fun updateState(newState: AccountTradeSessionState) {
        synchronized(lock) {
            if (!closed.get()) mutableState.value = newState
        }
    }
}

private sealed interface AccountTarget {
    data object Resolving : AccountTarget

    data object SignedOut : AccountTarget

    data class SignedIn(val accountId: AuthUserId) : AccountTarget
}

private fun AuthSession.toAccountTarget(): AccountTarget = when (this) {
    AuthSession.Resolving -> AccountTarget.Resolving
    AuthSession.SignedOut -> AccountTarget.SignedOut
    is AuthSession.SignedIn -> AccountTarget.SignedIn(user.id)
}

private fun AccountTarget.accountIdOrNull(): AuthUserId? = when (this) {
    AccountTarget.Resolving,
    AccountTarget.SignedOut,
    -> null

    is AccountTarget.SignedIn -> accountId
}

private fun AccountTarget.transitionState(): AccountTradeSessionState = when (this) {
    AccountTarget.Resolving -> AccountTradeSessionState.ResolvingAuth
    AccountTarget.SignedOut -> AccountTradeSessionState.SignedOut
    is AccountTarget.SignedIn -> AccountTradeSessionState.Opening(accountId)
}
