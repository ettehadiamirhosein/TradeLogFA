package com.tradelogfa.data.account

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.TradeFinalResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountDatabaseIsolationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val firstAccount = AuthUserId("integration-account-a")
    private val secondAccount = AuthUserId("integration-account-b")
    private val firstVault = AccountVaultId("10000000-0000-0000-0000-000000000001")
    private val secondVault = AccountVaultId("20000000-0000-0000-0000-000000000002")
    private val registry = FixedAccountVaultRegistry(
        mapOf(firstAccount to firstVault, secondAccount to secondVault),
    )

    @Before
    fun setUp() {
        deleteTestDatabases()
    }

    @After
    fun tearDown() {
        deleteTestDatabases()
    }

    @Test
    fun accountStoresRemainIsolatedAcrossCloseAndReopen() = runTest {
        val factory = RoomAccountTradeStoreFactory(context, registry)
        val firstStore = factory.open(firstAccount)
        firstStore.tradeRepository.createTrade(
            CompletedTrade(
                journalDate = GregorianJournalDate.of(2026, 11, 19),
                finalResult = TradeFinalResult.takeProfit(2),
            ),
        )
        firstStore.close()

        val secondStore = factory.open(secondAccount)
        assertTrue(secondStore.tradeRepository.observeTrades().first().isEmpty())
        secondStore.close()

        val reopenedFirstStore = factory.open(firstAccount)
        val firstAccountTrades = reopenedFirstStore.tradeRepository.observeTrades().first()
        reopenedFirstStore.close()

        assertEquals(1, firstAccountTrades.size)
        assertEquals(2L, firstAccountTrades.single().trade.finalResult.score)
    }

    private fun deleteTestDatabases() {
        context.deleteDatabase(accountDatabaseName(firstVault))
        context.deleteDatabase(accountDatabaseName(secondVault))
    }
}

internal class FixedAccountVaultRegistry(
    private val vaults: Map<AuthUserId, AccountVaultId>,
) : AccountVaultRegistry {
    override fun getOrCreate(accountId: AuthUserId): AccountVaultId =
        checkNotNull(vaults[accountId]) { "No test vault configured for $accountId" }
}
