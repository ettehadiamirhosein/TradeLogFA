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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface AccountTradeStore : Closeable {
    val accountId: AuthUserId
    val tradeRepository: TradeRepository
    val onlineJournal: OnlineJournalController? get() = null
}

fun interface AccountTradeStoreFactory {
    suspend fun open(accountId: AuthUserId): AccountTradeStore
}

class AccountSessionSafetyLatch {
    private val safe = AtomicBoolean(true)

    fun isSafe(): Boolean = safe.get()

    fun markUnsafe() {
        safe.set(false)
    }
}

sealed interface AccountTradeSessionState {
    data object ResolvingAuth : AccountTradeSessionState

    data object SignedOut : AccountTradeSessionState

    data class AwaitingEmailVerification(
        val accountId: AuthUserId,
    ) : AccountTradeSessionState

    data class Opening(val accountId: AuthUserId) : AccountTradeSessionState

    data class Active(
        val accountId: AuthUserId,
        val tradeRepository: TradeRepository,
        val onlineJournal: OnlineJournalController? = null,
    ) : AccountTradeSessionState

    data class Failed(val accountId: AuthUserId?) : AccountTradeSessionState

    data object Closed : AccountTradeSessionState
}

class AccountTradeSessionManager(
    authRepository: AuthRepository,
    private val storeFactory: AccountTradeStoreFactory,
    scope: CoroutineScope,
    private val beforeStoreClose: suspend (AuthUserId) -> Unit = {},
    private val safetyLatch: AccountSessionSafetyLatch = AccountSessionSafetyLatch(),
) : Closeable {
    private val lock = Any()
    private val closed = AtomicBoolean(false)
    private val transitionMutex = Mutex()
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
        closeActiveStoreImmediately()
    }

    suspend fun suspendAccess(): Boolean = transitionMutex.withLock {
        updateState(AccountTradeSessionState.SignedOut)
        !closeActiveStoreForTransition()
    }

    private suspend fun transitionTo(target: AccountTarget) = transitionMutex.withLock {
        updateState(target.transitionState())
        val closeFailed = closeActiveStoreForTransition()
        if (closeFailed || closed.get()) {
            updateState(AccountTradeSessionState.Failed(target.accountIdOrNull()))
            return
        }

        when (target) {
            AccountTarget.Resolving,
            AccountTarget.SignedOut,
            is AccountTarget.Unverified,
            -> Unit

            is AccountTarget.SignedIn -> openStore(target.accountId)
        }
    }

    private suspend fun openStore(accountId: AuthUserId) {
        if (!safetyLatch.isSafe()) {
            updateState(AccountTradeSessionState.Failed(accountId))
            return
        }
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
                        onlineJournal = storeToInstall.onlineJournal,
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
                safetyLatch.markUnsafe()
                updateState(AccountTradeSessionState.Failed(accountId))
            }
        }
    }

    private suspend fun closeActiveStoreForTransition(): Boolean {
        val store = synchronized(lock) {
            activeStore
        }
        var consumerCloseFailed = false
        if (store != null) {
            try {
                beforeStoreClose(store.accountId)
            } catch (_: Exception) {
                consumerCloseFailed = true
            }
        }
        val storeClosed = try {
            store?.close()
            true
        } catch (_: Exception) {
            false
        }
        if (storeClosed) {
            synchronized(lock) {
                if (activeStore === store) activeStore = null
            }
        }
        val failed = consumerCloseFailed || !storeClosed
        if (failed) safetyLatch.markUnsafe()
        return failed
    }

    private fun closeActiveStoreImmediately() {
        val store = synchronized(lock) {
            activeStore.also { activeStore = null }
        }
        try {
            store?.close()
        } catch (_: Exception) {
            safetyLatch.markUnsafe()
            // Closing is best-effort during final manager disposal; no new store is opened.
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

    data class Unverified(val accountId: AuthUserId) : AccountTarget

    data class SignedIn(val accountId: AuthUserId) : AccountTarget
}

private fun AuthSession.toAccountTarget(): AccountTarget = when (this) {
    AuthSession.Resolving -> AccountTarget.Resolving
    AuthSession.SignedOut -> AccountTarget.SignedOut
    is AuthSession.SignedIn -> if (user.isEmailVerified) {
        AccountTarget.SignedIn(user.id)
    } else {
        AccountTarget.Unverified(user.id)
    }
}

private fun AccountTarget.accountIdOrNull(): AuthUserId? = when (this) {
    AccountTarget.Resolving,
    AccountTarget.SignedOut,
    -> null

    is AccountTarget.Unverified -> accountId
    is AccountTarget.SignedIn -> accountId
}

private fun AccountTarget.transitionState(): AccountTradeSessionState = when (this) {
    AccountTarget.Resolving -> AccountTradeSessionState.ResolvingAuth
    AccountTarget.SignedOut -> AccountTradeSessionState.SignedOut
    is AccountTarget.Unverified ->
        AccountTradeSessionState.AwaitingEmailVerification(accountId)

    is AccountTarget.SignedIn -> AccountTradeSessionState.Opening(accountId)
}
