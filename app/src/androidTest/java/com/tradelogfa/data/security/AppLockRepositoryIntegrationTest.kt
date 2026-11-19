package com.tradelogfa.data.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tradelogfa.domain.model.AppLockOperationResult
import com.tradelogfa.domain.model.PinCredentialState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLockRepositoryIntegrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferencesName = "milestone_81_app_lock_test"

    @Before
    fun setUp() {
        clearTestPreferences()
    }

    @After
    fun tearDown() {
        clearTestPreferences()
    }

    @Test
    fun verifierAndThrottleSurviveRepositoryRecreation() = runTest {
        val clock = InstrumentedLockClock(10_000L)
        val firstRepository = repository(clock)

        assertEquals(
            AppLockOperationResult.Success,
            firstRepository.setupPin("123456".toCharArray()),
        )
        assertEquals(
            AppLockOperationResult.IncorrectPin,
            firstRepository.verifyPin("654321".toCharArray()),
        )

        val recreatedRepository = repository(clock)
        assertEquals(PinCredentialState.Configured(1, 11_000L), recreatedRepository.credentialState.value)
        assertEquals(
            AppLockOperationResult.Throttled(11_000L),
            recreatedRepository.verifyPin("123456".toCharArray()),
        )

        clock.now = 11_000L
        assertEquals(
            AppLockOperationResult.Success,
            recreatedRepository.verifyPin("123456".toCharArray()),
        )
    }

    @Test
    fun partialCredentialStorageFailsClosedAsRecoveryRequired() {
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
            .edit()
            .putString("salt", "orphaned-partial-value")
            .commit()

        val repository = repository(InstrumentedLockClock(0L))

        assertEquals(PinCredentialState.RecoveryRequired, repository.credentialState.value)
    }

    private fun repository(clock: LockClock): LocalAppLockRepository = LocalAppLockRepository(
        credentialStore = SharedPreferencesPinCredentialStore(context, preferencesName),
        pinKdf = Pbkdf2PinKdf(defaultIterations = 10_000),
        clock = clock,
        saltGenerator = SaltGenerator { size -> ByteArray(size) { index -> index.toByte() } },
        ioDispatcher = Dispatchers.IO,
    )

    private fun clearTestPreferences() {
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE).edit().clear().commit()
    }
}

private class InstrumentedLockClock(var now: Long) : LockClock {
    override fun nowEpochMillis(): Long = now
}
