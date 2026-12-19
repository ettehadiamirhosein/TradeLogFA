package com.tradelogfa.app.routing

import com.tradelogfa.app.account.AccountTradeSessionState
import com.tradelogfa.domain.model.AppLockState
import com.tradelogfa.domain.model.AuthProvider
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUser
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.repository.FakePsychologyJournalRepository
import com.tradelogfa.domain.repository.TradeRepository
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureRoutingTest {
    @Test
    fun `a debug request shows consent and must be confirmed to open account mode`() {
        val local = JournalEntry.LOCAL
        assertEquals(local, local.after(JournalEntryAction.CONFIRM_ACCOUNT, isDebuggable = true))

        val consent = local.after(JournalEntryAction.REQUEST_ACCOUNT, isDebuggable = true)
        assertEquals(JournalEntry.ACCOUNT_CONSENT, consent)
        assertEquals(
            JournalEntry.ACCOUNT,
            consent.after(JournalEntryAction.CONFIRM_ACCOUNT, isDebuggable = true),
        )
    }

    @Test
    fun `release stays local even when account mode is requested or confirmed`() {
        for (entry in JournalEntry.entries) {
            for (action in JournalEntryAction.entries) {
                assertEquals(JournalEntry.LOCAL, entry.after(action, isDebuggable = false))
            }
        }
    }

    @Test
    fun `canceling consent or leaving an account requires reopening consent`() {
        for (entry in listOf(JournalEntry.ACCOUNT_CONSENT, JournalEntry.ACCOUNT)) {
            val local = entry.after(JournalEntryAction.RETURN_TO_LOCAL, isDebuggable = true)
            assertEquals(JournalEntry.LOCAL, local)
            assertEquals(local, local.after(JournalEntryAction.CONFIRM_ACCOUNT, isDebuggable = true))
            assertEquals(
                JournalEntry.ACCOUNT_CONSENT,
                local.after(JournalEntryAction.REQUEST_ACCOUNT, isDebuggable = true),
            )
        }
    }

    @Test
    fun `signed out and unverified sessions can never reach journal`() {
        assertEquals(
            SecureAccountRoute.Authentication,
            resolveSecureAccountRoute(
                AuthSession.SignedOut,
                AccountTradeSessionState.SignedOut,
                logoutPending = false,
            ),
        )
        val user = authUser("account-a", verified = false)
        assertEquals(
            SecureAccountRoute.Authentication,
            resolveSecureAccountRoute(
                AuthSession.SignedIn(user),
                activeAccount(user.id),
                logoutPending = false,
            ),
        )
    }

    @Test
    fun `account mismatch fails closed instead of exposing active repository`() {
        val signedInUser = authUser("account-a")

        assertEquals(
            SecureAccountRoute.FailedClosed,
            resolveSecureAccountRoute(
                AuthSession.SignedIn(signedInUser),
                activeAccount(AuthUserId("account-b")),
                logoutPending = false,
            ),
        )
    }

    @Test
    fun `matching verified account routes directly to the account journal`() {
        val user = authUser("account-a")

        assertEquals(
            SecureAccountRoute.Journal(user.id),
            resolveSecureAccountRoute(
                AuthSession.SignedIn(user),
                activeAccount(user.id),
                logoutPending = false,
            ),
        )
    }

    @Test
    fun `logout request removes journal before auth session callback`() {
        val user = authUser("account-a")

        assertEquals(
            SecureAccountRoute.Loading,
            resolveSecureAccountRoute(
                AuthSession.SignedIn(user),
                activeAccount(user.id),
                logoutPending = true,
            ),
        )
    }

    @Test
    fun `background lock policy uses explicit five second boundary and fails closed on clock rollback`() {
        val policy = BackgroundLockPolicy(timeoutMillis = 5_000L)
        assertFalse(policy.shouldLockOnForeground(1_000L))

        policy.onBackground(10_000L)
        assertFalse(policy.shouldLockOnForeground(14_999L))

        policy.onBackground(20_000L)
        assertTrue(policy.shouldLockOnForeground(25_000L))

        policy.onBackground(30_000L)
        assertTrue(policy.shouldLockOnForeground(29_000L))
    }

    @Test
    fun `configured local lock blocks the local journal until unlock`() {
        assertEquals(
            LocalJournalAccess.REQUIRES_UNLOCK,
            resolveLocalJournalAccess(AppLockState.Locked()),
        )
        assertEquals(
            LocalJournalAccess.REQUIRES_UNLOCK,
            resolveLocalJournalAccess(AppLockState.RecoveryRequired),
        )
        assertEquals(
            LocalJournalAccess.REQUIRES_UNLOCK,
            resolveLocalJournalAccess(AppLockState.Unlocking),
        )
        assertEquals(
            LocalJournalAccess.FAILED_CLOSED,
            resolveLocalJournalAccess(AppLockState.Closed),
        )
        assertEquals(
            LocalJournalAccess.ALLOWED,
            resolveLocalJournalAccess(AppLockState.Unlocked),
        )
        assertEquals(
            LocalJournalAccess.ALLOWED,
            resolveLocalJournalAccess(AppLockState.Unconfigured),
        )
    }

    @Test
    fun `local journal releases the secure window on unlock and protects PIN settings and relock`() {
        fun requiresSecureWindow(lock: AppLockState, settings: Boolean = false) =
            resolveLocalJournalAccess(lock).requiresSecureWindow(settings)

        assertFalse(requiresSecureWindow(AppLockState.Unconfigured))
        assertTrue(requiresSecureWindow(AppLockState.Unconfigured, settings = true))
        assertTrue(requiresSecureWindow(AppLockState.Locked()))
        assertTrue(requiresSecureWindow(AppLockState.Unlocking))
        assertFalse(requiresSecureWindow(AppLockState.Unlocked))
        assertTrue(requiresSecureWindow(AppLockState.Unlocked, settings = true))
        assertFalse(requiresSecureWindow(AppLockState.Unlocked))
        assertTrue(requiresSecureWindow(AppLockState.Locked()))
        assertTrue(requiresSecureWindow(AppLockState.RecoveryRequired))
        assertFalse(requiresSecureWindow(AppLockState.Closed, settings = true))
    }

    @Test
    fun `logout and account changes rotate navigation generation`() {
        val generation = AccountNavigationGeneration()
        val accountA = AuthSession.SignedIn(authUser("account-a"))

        val firstAccountGeneration = generation.onSession(accountA)
        assertEquals(firstAccountGeneration, generation.onSession(accountA))

        val signedOutGeneration = generation.onSession(AuthSession.SignedOut)
        assertTrue(signedOutGeneration > firstAccountGeneration)

        val reloginGeneration = generation.onSession(accountA)
        assertTrue(reloginGeneration > signedOutGeneration)

        val switchedGeneration = generation.onSession(AuthSession.SignedIn(authUser("account-b")))
        assertTrue(switchedGeneration > reloginGeneration)
    }
}

private fun activeAccount(id: AuthUserId) = AccountTradeSessionState.Active(
    id, EmptyRoutingTradeRepository, FakePsychologyJournalRepository(),
)

private fun authUser(id: String, verified: Boolean = true): AuthUser = AuthUser(
    id = AuthUserId(id),
    email = "$id@example.com",
    displayName = null,
    isEmailVerified = verified,
    providers = setOf(AuthProvider.EMAIL_PASSWORD),
)

private object EmptyRoutingTradeRepository : TradeRepository {
    override fun observeTrades(): Flow<List<SavedTrade>> = flowOf(emptyList())

    override fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>> =
        flowOf(emptyList())

    override fun observeTrades(month: YearMonth): Flow<List<SavedTrade>> = flowOf(emptyList())

    override suspend fun getTrade(id: TradeId): SavedTrade? = null

    override suspend fun createTrade(trade: CompletedTrade): TradeId = error("Not used")

    override suspend fun updateTrade(trade: SavedTrade) = error("Not used")

    override suspend fun deleteTrade(id: TradeId) = error("Not used")
}
