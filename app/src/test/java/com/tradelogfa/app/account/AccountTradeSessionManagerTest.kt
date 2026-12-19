package com.tradelogfa.app.account

import com.tradelogfa.domain.model.AuthProvider
import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUser
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.PsychologyEntry
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.repository.FakeAuthRepository
import com.tradelogfa.domain.repository.FakePsychologyJournalRepository
import com.tradelogfa.domain.repository.TradeRepository
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountTradeSessionManagerTest {
    @Test
    fun `sign in opens account store and sign out closes it`() = runTest {
        val authRepository = authRepository(AuthSession.Resolving)
        val storeFactory = RecordingStoreFactory()
        val manager = AccountTradeSessionManager(authRepository, storeFactory, backgroundScope)

        runCurrent()
        authRepository.emitSession(AuthSession.SignedIn(authUser("account-a")))
        runCurrent()

        val active = manager.state.value
        assertTrue(active is AccountTradeSessionState.Active)
        assertEquals(AuthUserId("account-a"), (active as AccountTradeSessionState.Active).accountId)

        authRepository.emitSession(AuthSession.SignedOut)
        runCurrent()

        assertEquals(AccountTradeSessionState.SignedOut, manager.state.value)
        assertEquals(listOf("open:account-a", "close:account-a"), storeFactory.events)
        manager.close()
    }

    @Test
    fun `account switch closes old store before opening new store`() = runTest {
        val authRepository = authRepository(AuthSession.SignedOut)
        val storeFactory = RecordingStoreFactory()
        val manager = AccountTradeSessionManager(authRepository, storeFactory, backgroundScope)

        runCurrent()
        authRepository.emitSession(AuthSession.SignedIn(authUser("account-a")))
        runCurrent()
        val oldRepository = (manager.state.value as AccountTradeSessionState.Active).psychologyRepository
        oldRepository.save(PsychologyEntry(LocalDate.of(2026, 12, 1), notes = "حساب الف"), null)
        authRepository.emitSession(AuthSession.SignedIn(authUser("account-b")))
        runCurrent()

        assertEquals(
            listOf("open:account-a", "close:account-a", "open:account-b"),
            storeFactory.events,
        )
        val active = manager.state.value as AccountTradeSessionState.Active
        assertEquals(AuthUserId("account-b"), active.accountId)
        assertNotSame(oldRepository, active.psychologyRepository)
        assertTrue(active.psychologyRepository.observeEntries().first().isEmpty())
        manager.close()
    }

    @Test
    fun `profile refresh for same account does not reopen database`() = runTest {
        val accountId = AuthUserId("account-a")
        val authRepository = authRepository(AuthSession.SignedOut)
        val storeFactory = RecordingStoreFactory()
        val manager = AccountTradeSessionManager(authRepository, storeFactory, backgroundScope)

        runCurrent()
        authRepository.emitSession(AuthSession.SignedIn(authUser(accountId.value, verified = false)))
        runCurrent()
        authRepository.emitSession(AuthSession.SignedIn(authUser(accountId.value, verified = true)))
        runCurrent()

        assertEquals(listOf("open:account-a"), storeFactory.events)
        manager.close()
    }

    @Test
    fun `failed account switch never exposes old repository`() = runTest {
        val authRepository = authRepository(AuthSession.SignedOut)
        val storeFactory = RecordingStoreFactory()
        val manager = AccountTradeSessionManager(authRepository, storeFactory, backgroundScope)

        runCurrent()
        authRepository.emitSession(AuthSession.SignedIn(authUser("account-a")))
        runCurrent()
        storeFactory.failFor = AuthUserId("account-b")
        authRepository.emitSession(AuthSession.SignedIn(authUser("account-b")))
        runCurrent()

        assertEquals(
            listOf("open:account-a", "close:account-a", "open:account-b"),
            storeFactory.events,
        )
        assertEquals(
            AccountTradeSessionState.Failed(AuthUserId("account-b")),
            manager.state.value,
        )
        manager.close()
    }

    @Test
    fun `unverified account never opens an account database`() = runTest {
        val unverifiedUser = authUser("account-a", verified = false)
        val authRepository = authRepository(AuthSession.SignedIn(unverifiedUser))
        val storeFactory = RecordingStoreFactory()
        val manager = AccountTradeSessionManager(authRepository, storeFactory, backgroundScope)

        runCurrent()

        assertEquals(
            AccountTradeSessionState.AwaitingEmailVerification(unverifiedUser.id),
            manager.state.value,
        )
        assertTrue(storeFactory.events.isEmpty())
        manager.close()
    }

    @Test
    fun `account consumers close before old database and new database open`() = runTest {
        val authRepository = authRepository(AuthSession.SignedOut)
        val storeFactory = RecordingStoreFactory()
        val manager = AccountTradeSessionManager(
            authRepository = authRepository,
            storeFactory = storeFactory,
            scope = backgroundScope,
            beforeStoreClose = { accountId ->
                storeFactory.events += "consumers:${accountId.value}"
            },
        )
        runCurrent()

        authRepository.emitSession(AuthSession.SignedIn(authUser("account-a")))
        runCurrent()
        authRepository.emitSession(AuthSession.SignedIn(authUser("account-b")))
        runCurrent()

        assertEquals(
            listOf(
                "open:account-a",
                "consumers:account-a",
                "close:account-a",
                "open:account-b",
            ),
            storeFactory.events,
        )
        manager.close()
    }

    @Test
    fun `failed close during logout does not lock the account and next sign in opens a new store`() = runTest {
        val authRepository = authRepository(AuthSession.SignedOut)
        val storeFactory = RecordingStoreFactory()
        val manager = AccountTradeSessionManager(
            authRepository,
            storeFactory,
            backgroundScope,
        )
        runCurrent()
        authRepository.emitSession(AuthSession.SignedIn(authUser("account-a")))
        runCurrent()
        storeFactory.closeFailuresRemaining[AuthUserId("account-a")] = 1

        manager.suspendAccess()
        assertEquals(AccountTradeSessionState.SignedOut, manager.state.value)
        authRepository.emitSession(AuthSession.SignedOut)
        runCurrent()
        assertEquals(AccountTradeSessionState.SignedOut, manager.state.value)

        assertEquals(
            listOf("open:account-a", "close:account-a", "close:account-a"),
            storeFactory.events,
        )
        manager.close()

        val nextManager = AccountTradeSessionManager(
            authRepository,
            storeFactory,
            backgroundScope,
        )
        authRepository.emitSession(AuthSession.SignedIn(authUser("account-b")))
        runCurrent()
        assertTrue(nextManager.state.value is AccountTradeSessionState.Active)
        assertEquals(AuthUserId("account-b"), (nextManager.state.value as AccountTradeSessionState.Active).accountId)
        nextManager.close()
    }

    @Test
    fun `failed consumer close is retried without blocking logout`() = runTest {
        val authRepository = authRepository(AuthSession.SignedOut)
        val storeFactory = RecordingStoreFactory()
        var consumerAttempts = 0
        val manager = AccountTradeSessionManager(
            authRepository = authRepository,
            storeFactory = storeFactory,
            scope = backgroundScope,
            beforeStoreClose = {
                consumerAttempts += 1
                if (consumerAttempts == 1) error("Configured consumer close failure")
            },
        )
        runCurrent()
        authRepository.emitSession(AuthSession.SignedIn(authUser("account-a")))
        runCurrent()

        manager.suspendAccess()
        assertEquals(AccountTradeSessionState.SignedOut, manager.state.value)
        assertEquals(2, consumerAttempts)
        assertEquals(
            listOf("open:account-a", "close:account-a", "close:account-a"),
            storeFactory.events,
        )
        manager.close()
    }
}

private fun authRepository(initialSession: AuthSession): FakeAuthRepository =
    FakeAuthRepository(initialSession).apply {
        nextUserResult = AuthResult.Success(authUser("configured-user"))
    }

private fun authUser(id: String, verified: Boolean = true): AuthUser = AuthUser(
    id = AuthUserId(id),
    email = "$id@example.com",
    displayName = null,
    isEmailVerified = verified,
    providers = setOf(AuthProvider.EMAIL_PASSWORD),
)

private class RecordingStoreFactory : AccountTradeStoreFactory {
    val events = mutableListOf<String>()
    var failFor: AuthUserId? = null
    val closeFailuresRemaining = mutableMapOf<AuthUserId, Int>()

    override suspend fun open(accountId: AuthUserId): AccountTradeStore {
        events += "open:${accountId.value}"
        if (accountId == failFor) error("Configured account open failure")
        return RecordingStore(
            accountId = accountId,
            events = events,
            shouldFailClose = {
                val remaining = closeFailuresRemaining[accountId] ?: 0
                if (remaining > 0) {
                    closeFailuresRemaining[accountId] = remaining - 1
                    true
                } else {
                    false
                }
            },
        )
    }
}

private class RecordingStore(
    override val accountId: AuthUserId,
    private val events: MutableList<String>,
    private val shouldFailClose: () -> Boolean,
) : AccountTradeStore {
    override val tradeRepository: TradeRepository = EmptyTradeRepository
    override val psychologyRepository = FakePsychologyJournalRepository()

    override fun close() {
        events += "close:${accountId.value}"
        if (shouldFailClose()) error("Configured close failure")
    }
}

private object EmptyTradeRepository : TradeRepository {
    override fun observeTrades(): Flow<List<SavedTrade>> = flowOf(emptyList())

    override fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>> =
        flowOf(emptyList())

    override fun observeTrades(month: YearMonth): Flow<List<SavedTrade>> = flowOf(emptyList())

    override suspend fun getTrade(id: TradeId): SavedTrade? = null

    override suspend fun createTrade(trade: CompletedTrade): TradeId = error("Not used")

    override suspend fun updateTrade(trade: SavedTrade) = error("Not used")

    override suspend fun deleteTrade(id: TradeId) = error("Not used")
}
