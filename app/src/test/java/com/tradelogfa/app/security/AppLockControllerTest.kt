package com.tradelogfa.app.security

import com.tradelogfa.domain.model.AppLockOperationResult
import com.tradelogfa.domain.model.AppLockState
import com.tradelogfa.domain.model.PinCredentialState
import com.tradelogfa.domain.repository.AppLockRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppLockControllerTest {
    @Test
    fun `successful PIN unlock clears caller buffer and unlocks runtime state`() = runTest {
        val repository = FakeAppLockRepository(PinCredentialState.Configured(0, 0L))
        val controller = AppLockController(repository, backgroundScope)
        val pin = "123456".toCharArray()
        runCurrent()

        assertEquals(AppLockOperationResult.Success, controller.unlockWithPin(pin))

        assertEquals(AppLockState.Unlocked, controller.state.value)
        assertTrue(pin.all { it == '\u0000' })
        controller.close()
    }

    @Test
    fun `biometric cancellation remains locked while success unlocks`() = runTest {
        val repository = FakeAppLockRepository(PinCredentialState.Configured(0, 0L))
        val controller = AppLockController(repository, backgroundScope)
        runCurrent()

        assertFalse(controller.unlockAfterBiometricSuccess())
        assertTrue(controller.beginBiometricUnlock())
        controller.biometricCancelled()
        assertTrue(controller.state.value is AppLockState.Locked)

        assertTrue(controller.beginBiometricUnlock())
        assertTrue(controller.unlockAfterBiometricSuccess())
        assertEquals(AppLockState.Unlocked, controller.state.value)
        controller.close()
    }

    @Test
    fun `biometric cannot bypass unconfigured or corrupted credentials`() = runTest {
        val repository = FakeAppLockRepository(PinCredentialState.Unconfigured)
        val controller = AppLockController(repository, backgroundScope)
        runCurrent()

        assertFalse(controller.beginBiometricUnlock())
        assertFalse(controller.unlockAfterBiometricSuccess())

        repository.state.value = PinCredentialState.RecoveryRequired
        runCurrent()
        assertFalse(controller.beginBiometricUnlock())
        assertEquals(AppLockState.RecoveryRequired, controller.state.value)
        controller.close()
    }

    @Test
    fun `background lock invalidates an in flight successful PIN verification`() = runTest {
        val repository = FakeAppLockRepository(PinCredentialState.Configured(0, 0L)).apply {
            verifyGate = CompletableDeferred()
        }
        val controller = AppLockController(repository, backgroundScope)
        runCurrent()

        val verification = backgroundScope.async {
            controller.unlockWithPin("123456".toCharArray())
        }
        runCurrent()
        assertEquals(AppLockState.Unlocking, controller.state.value)

        controller.lock()
        repository.verifyGate?.complete(Unit)
        runCurrent()

        assertEquals(AppLockOperationResult.Success, verification.await())
        assertTrue(controller.state.value is AppLockState.Locked)
        controller.close()
    }
}

private class FakeAppLockRepository(initialState: PinCredentialState) : AppLockRepository {
    val state = MutableStateFlow(initialState)
    override val credentialState: StateFlow<PinCredentialState> = state
    var setupResult: AppLockOperationResult = AppLockOperationResult.Success
    var verifyResult: AppLockOperationResult = AppLockOperationResult.Success
    var verifyGate: CompletableDeferred<Unit>? = null

    override suspend fun setupPin(pin: CharArray): AppLockOperationResult = setupResult.also {
        if (it == AppLockOperationResult.Success) {
            state.value = PinCredentialState.Configured(0, 0L)
        }
    }

    override suspend fun verifyPin(pin: CharArray): AppLockOperationResult {
        verifyGate?.await()
        return verifyResult
    }

    override suspend fun changePin(
        currentPin: CharArray,
        newPin: CharArray,
    ): AppLockOperationResult = AppLockOperationResult.Success

    override suspend fun removePin(currentPin: CharArray): AppLockOperationResult =
        AppLockOperationResult.NotConfigured
}
