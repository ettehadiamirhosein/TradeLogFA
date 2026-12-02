package com.tradelogfa.presentation.security

import com.tradelogfa.app.security.AppLockController
import com.tradelogfa.data.security.BiometricAuthenticationResult
import com.tradelogfa.domain.model.AppLockOperationResult
import com.tradelogfa.domain.model.AppLockState
import com.tradelogfa.domain.model.PinCredentialState
import com.tradelogfa.domain.repository.AppLockRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppLockViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `setup normalizes Persian digits and clears draft after success`() = runTest(dispatcher) {
        val repository = ViewModelAppLockRepository(PinCredentialState.Unconfigured)
        val controller = AppLockController(repository, backgroundScope)
        val viewModel = AppLockViewModel(controller)
        runCurrent()

        viewModel.updatePin("۱۲۳۴۵۶")
        viewModel.updateConfirmation("١٢٣٤٥٦")
        assertEquals("123456", viewModel.uiState.value.pinInput)
        assertEquals("123456", viewModel.uiState.value.confirmationInput)

        viewModel.setupPin()
        runCurrent()

        assertEquals(1, repository.setupAttempts)
        assertEquals(AppLockState.Unlocked, viewModel.uiState.value.lockState)
        assertEquals("", viewModel.uiState.value.pinInput)
        assertEquals("", viewModel.uiState.value.confirmationInput)
        controller.close()
    }

    @Test
    fun `mismatched setup PIN never reaches repository`() = runTest(dispatcher) {
        val repository = ViewModelAppLockRepository(PinCredentialState.Unconfigured)
        val controller = AppLockController(repository, backgroundScope)
        val viewModel = AppLockViewModel(controller)
        runCurrent()

        viewModel.updatePin("123456")
        viewModel.updateConfirmation("654321")
        viewModel.setupPin()

        assertEquals(AppLockUiError.PIN_MISMATCH, viewModel.uiState.value.error)
        assertEquals(0, repository.setupAttempts)
        controller.close()
    }

    @Test
    fun `duplicate setup taps start only one credential operation`() = runTest(dispatcher) {
        val repository = ViewModelAppLockRepository(PinCredentialState.Unconfigured)
        val controller = AppLockController(repository, backgroundScope)
        val viewModel = AppLockViewModel(controller)
        runCurrent()
        viewModel.updatePin("123456")
        viewModel.updateConfirmation("123456")

        viewModel.setupPin()
        viewModel.setupPin()
        runCurrent()

        assertEquals(1, repository.setupAttempts)
        controller.close()
    }

    @Test
    fun `biometric cancellation keeps lock closed without destructive recovery`() =
        runTest(dispatcher) {
            val repository = ViewModelAppLockRepository(PinCredentialState.Configured(0, 0L))
            val controller = AppLockController(repository, backgroundScope)
            val viewModel = AppLockViewModel(controller)
            runCurrent()

            assertTrue(viewModel.beginBiometricUnlock())
            viewModel.handleBiometricResult(BiometricAuthenticationResult.Cancelled)

            assertTrue(viewModel.uiState.value.lockState is AppLockState.Locked)
            assertEquals(null, viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.showRecoveryInformation)
            controller.close()
        }

    @Test
    fun `forgot PIN only presents recovery information`() = runTest(dispatcher) {
        val repository = ViewModelAppLockRepository(PinCredentialState.Configured(0, 0L))
        val controller = AppLockController(repository, backgroundScope)
        val viewModel = AppLockViewModel(controller)
        runCurrent()

        viewModel.showRecoveryInformation()

        assertTrue(viewModel.uiState.value.showRecoveryInformation)
        assertEquals(0, repository.removeAttempts)
        assertTrue(controller.state.value is AppLockState.Locked)
        controller.close()
    }

    @Test
    fun `change PIN validates confirmation before repository operation`() = runTest(dispatcher) {
        val repository = ViewModelAppLockRepository(PinCredentialState.Configured(0, 0L))
        val controller = AppLockController(repository, backgroundScope)
        val viewModel = AppLockViewModel(controller)
        runCurrent()
        controller.beginBiometricUnlock()
        controller.unlockAfterBiometricSuccess()
        runCurrent()

        viewModel.showChangePin()
        viewModel.updatePin("123456")
        viewModel.updateNewPin("654321")
        viewModel.updateConfirmation("654320")
        viewModel.changePin()

        assertEquals(AppLockUiError.PIN_MISMATCH, viewModel.uiState.value.error)
        assertEquals(0, repository.changeAttempts)
        controller.close()
    }

    @Test
    fun `disable PIN requires verification and returns to unconfigured state`() = runTest(dispatcher) {
        val repository = ViewModelAppLockRepository(PinCredentialState.Configured(0, 0L))
        val controller = AppLockController(repository, backgroundScope)
        val viewModel = AppLockViewModel(controller)
        runCurrent()
        controller.beginBiometricUnlock()
        controller.unlockAfterBiometricSuccess()
        runCurrent()

        viewModel.showDisablePin()
        viewModel.updatePin("123456")
        viewModel.disablePin()
        runCurrent()

        assertEquals(1, repository.removeAttempts)
        assertEquals(AppLockState.Unconfigured, viewModel.uiState.value.lockState)
        controller.close()
    }
}

private class ViewModelAppLockRepository(initialState: PinCredentialState) : AppLockRepository {
    private val mutableCredentialState = MutableStateFlow(initialState)
    override val credentialState: StateFlow<PinCredentialState> = mutableCredentialState
    var setupAttempts = 0
        private set
    var removeAttempts = 0
        private set
    var changeAttempts = 0
        private set

    override suspend fun setupPin(pin: CharArray): AppLockOperationResult {
        setupAttempts += 1
        mutableCredentialState.value = PinCredentialState.Configured(0, 0L)
        return AppLockOperationResult.Success
    }

    override suspend fun verifyPin(pin: CharArray): AppLockOperationResult =
        AppLockOperationResult.Success

    override suspend fun changePin(
        currentPin: CharArray,
        newPin: CharArray,
    ): AppLockOperationResult {
        changeAttempts += 1
        return AppLockOperationResult.Success
    }

    override suspend fun removePin(currentPin: CharArray): AppLockOperationResult {
        removeAttempts += 1
        mutableCredentialState.value = PinCredentialState.Unconfigured
        return AppLockOperationResult.Success
    }
}
