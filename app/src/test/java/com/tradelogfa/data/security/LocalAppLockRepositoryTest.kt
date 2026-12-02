package com.tradelogfa.data.security

import com.tradelogfa.domain.model.AppLockOperationResult
import com.tradelogfa.domain.model.PinCredentialState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAppLockRepositoryTest {
    @Test
    fun `Persian digit PIN is normalized and verified without storing plaintext`() = runTest {
        val store = InMemoryPinCredentialStore()
        val repository = repository(store)
        val persianPin = "۱۲۳۴۵۶".toCharArray()

        assertEquals(
            AppLockOperationResult.Success,
            repository.setupPin(persianPin),
        )
        assertTrue(persianPin.all { it == '\u0000' })
        assertEquals(
            AppLockOperationResult.Success,
            repository.verifyPin("123456".toCharArray()),
        )

        val stored = (store.load() as StoredPinCredentialResult.Present).credential
        assertEquals(32, stored.salt.size)
        assertEquals(32, stored.verifier.size)
        assertFalse(stored.verifier.contentEquals("123456".toByteArray()))
    }

    @Test
    fun `short and nondigit PIN values are rejected before storage`() = runTest {
        val store = InMemoryPinCredentialStore()
        val repository = repository(store)

        assertEquals(
            AppLockOperationResult.InvalidPinFormat,
            repository.setupPin("12345".toCharArray()),
        )
        assertEquals(
            AppLockOperationResult.InvalidPinFormat,
            repository.setupPin("12345x".toCharArray()),
        )
        assertEquals(StoredPinCredentialResult.Missing, store.load())
    }

    @Test
    fun `failed attempt throttles immediate retry and success resets counters`() = runTest {
        val clock = MutableLockClock(10_000L)
        val store = InMemoryPinCredentialStore()
        val repository = repository(store, clock)
        repository.setupPin("123456".toCharArray())

        assertEquals(
            AppLockOperationResult.IncorrectPin,
            repository.verifyPin("654321".toCharArray()),
        )
        assertEquals(
            AppLockOperationResult.Throttled(11_000L),
            repository.verifyPin("123456".toCharArray()),
        )

        clock.now = 11_000L
        assertEquals(
            AppLockOperationResult.Success,
            repository.verifyPin("123456".toCharArray()),
        )
        assertEquals(PinCredentialState.Configured(0, 0L), repository.credentialState.value)
    }

    @Test
    fun `throttle survives repository recreation`() = runTest {
        val clock = MutableLockClock(50_000L)
        val store = InMemoryPinCredentialStore()
        repository(store, clock).apply {
            setupPin("123456".toCharArray())
            verifyPin("000000".toCharArray())
        }

        val recreatedRepository = repository(store, clock)

        assertEquals(PinCredentialState.Configured(1, 51_000L), recreatedRepository.credentialState.value)
        assertEquals(
            AppLockOperationResult.Throttled(51_000L),
            recreatedRepository.verifyPin("123456".toCharArray()),
        )
    }

    @Test
    fun `second setup cannot overwrite an existing PIN`() = runTest {
        val clock = MutableLockClock(1_000L)
        val store = InMemoryPinCredentialStore()
        val repository = repository(store, clock)
        repository.setupPin("123456".toCharArray())

        assertEquals(
            AppLockOperationResult.AlreadyConfigured,
            repository.setupPin("654321".toCharArray()),
        )
        assertEquals(
            AppLockOperationResult.Success,
            repository.verifyPin("123456".toCharArray()),
        )
    }

    @Test
    fun `corrupted verifier requires recovery and never becomes unconfigured`() = runTest {
        val store = InMemoryPinCredentialStore(StoredPinCredentialResult.Corrupted)
        val repository = repository(store)

        assertEquals(PinCredentialState.RecoveryRequired, repository.credentialState.value)
        assertEquals(
            AppLockOperationResult.RecoveryRequired,
            repository.verifyPin("123456".toCharArray()),
        )
        assertEquals(
            AppLockOperationResult.RecoveryRequired,
            repository.setupPin("123456".toCharArray()),
        )
    }

    @Test
    fun `removing PIN requires successful verification and clears only lock material`() = runTest {
        val clock = MutableLockClock(100L)
        val store = InMemoryPinCredentialStore()
        val repository = repository(store, clock)
        repository.setupPin("123456".toCharArray())

        assertEquals(
            AppLockOperationResult.IncorrectPin,
            repository.removePin("654321".toCharArray()),
        )
        assertTrue(store.load() is StoredPinCredentialResult.Present)

        clock.now = 1_100L
        assertEquals(
            AppLockOperationResult.Success,
            repository.removePin("123456".toCharArray()),
        )
        assertEquals(StoredPinCredentialResult.Missing, store.load())
    }

    @Test
    fun `changing PIN requires current PIN and replaces verifier`() = runTest {
        val clock = MutableLockClock(1_000L)
        val store = InMemoryPinCredentialStore()
        val repository = repository(store, clock)
        repository.setupPin("123456".toCharArray())

        assertEquals(
            AppLockOperationResult.Success,
            repository.changePin("123456".toCharArray(), "654321".toCharArray()),
        )
        assertEquals(
            AppLockOperationResult.IncorrectPin,
            repository.verifyPin("123456".toCharArray()),
        )
        clock.now = 2_000L
        assertEquals(
            AppLockOperationResult.Success,
            repository.verifyPin("654321".toCharArray()),
        )
    }
}

private fun repository(
    store: PinCredentialStore,
    clock: LockClock = MutableLockClock(0L),
): LocalAppLockRepository = LocalAppLockRepository(
    credentialStore = store,
    pinKdf = Pbkdf2PinKdf(defaultIterations = 10_000),
    clock = clock,
    saltGenerator = SaltGenerator { size -> ByteArray(size) { index -> (index + 1).toByte() } },
    ioDispatcher = Dispatchers.Unconfined,
)

private class MutableLockClock(var now: Long) : LockClock {
    override fun nowEpochMillis(): Long = now
}

private class InMemoryPinCredentialStore(
    initial: StoredPinCredentialResult = StoredPinCredentialResult.Missing,
) : PinCredentialStore {
    private var value = initial.deepCopy()

    override fun load(): StoredPinCredentialResult = value.deepCopy()

    override fun save(credential: StoredPinCredential): Boolean {
        value = StoredPinCredentialResult.Present(credential.deepCopy())
        return true
    }

    override fun clear(): Boolean {
        value = StoredPinCredentialResult.Missing
        return true
    }
}

private fun StoredPinCredentialResult.deepCopy(): StoredPinCredentialResult = when (this) {
    StoredPinCredentialResult.Missing -> this
    StoredPinCredentialResult.Corrupted -> this
    is StoredPinCredentialResult.Present -> StoredPinCredentialResult.Present(credential.deepCopy())
}

private fun StoredPinCredential.deepCopy(): StoredPinCredential = copy(
    salt = salt.copyOf(),
    verifier = verifier.copyOf(),
)
