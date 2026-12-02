package com.tradelogfa.app.account

import com.tradelogfa.domain.model.AuthUserId
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountConsumerRegistryTest {
    @Test
    fun `closing one account never closes another account consumer`() {
        val registry = AccountConsumerRegistry()
        val events = mutableListOf<String>()
        registry.register(AuthUserId("account-a")) { events += "a" }
        registry.register(AuthUserId("account-b")) { events += "b" }

        registry.closeConsumers(AuthUserId("account-a"))

        assertEquals(listOf("a"), events)
        registry.closeAll()
        assertEquals(listOf("a", "b"), events)
    }

    @Test
    fun `consumer registration closes exactly once`() {
        val registry = AccountConsumerRegistry()
        var closeCount = 0
        val registration = registry.register(AuthUserId("account-a")) { closeCount += 1 }

        registration.close()
        registration.close()
        registry.closeAll()

        assertEquals(1, closeCount)
    }
}
