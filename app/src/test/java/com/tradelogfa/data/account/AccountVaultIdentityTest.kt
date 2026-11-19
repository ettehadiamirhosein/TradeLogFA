package com.tradelogfa.data.account

import com.tradelogfa.domain.model.AuthUserId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountVaultIdentityTest {
    @Test
    fun `registry key is stable opaque and account specific`() {
        val firstAccount = AuthUserId("firebase-uid-a")
        val secondAccount = AuthUserId("firebase-uid-b")

        val firstKey = accountRegistryKey(firstAccount)

        assertEquals(firstKey, accountRegistryKey(firstAccount))
        assertNotEquals(firstKey, accountRegistryKey(secondAccount))
        assertFalse(firstKey.contains(firstAccount.value))
        assertTrue(firstKey.matches(Regex("account_[0-9a-f]{64}")))
    }

    @Test
    fun `database filename uses only canonical opaque vault id`() {
        val vaultId = AccountVaultId("123e4567-e89b-12d3-a456-426614174000")
        val databaseName = accountDatabaseName(vaultId)

        assertEquals("trade_log_account_123e4567-e89b-12d3-a456-426614174000.db", databaseName)
        assertFalse(databaseName.contains("firebase"))
        assertNotEquals("trade_log.db", databaseName)
    }

    @Test
    fun `invalid persisted vault id is rejected instead of silently remapped`() {
        assertThrows(IllegalArgumentException::class.java) {
            AccountVaultId("not-a-vault-id")
        }
    }
}
