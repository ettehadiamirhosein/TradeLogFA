package com.tradelogfa.presentation.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tradelogfa.app.security.AppLockController
import com.tradelogfa.data.security.BiometricAuthenticationResult
import com.tradelogfa.domain.model.AppLockOperationResult
import com.tradelogfa.domain.model.AppLockState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppLockViewModel(
    private val controller: AppLockController,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        AppLockUiState(lockState = controller.state.value),
    )

    val uiState: StateFlow<AppLockUiState> = mutableState.asStateFlow()

    init {
        controller.state
            .onEach { lockState ->
                mutableState.update { it.copy(lockState = lockState) }
            }
            .launchIn(viewModelScope)
    }

    fun updatePin(value: String) {
        mutableState.update {
            it.copy(pinInput = value.normalizedPinInput(), error = null, retryAfterSeconds = 0L)
        }
    }

    fun updateConfirmation(value: String) {
        mutableState.update {
            it.copy(
                confirmationInput = value.normalizedPinInput(),
                error = null,
                retryAfterSeconds = 0L,
            )
        }
    }

    fun updateNewPin(value: String) {
        mutableState.update {
            it.copy(newPinInput = value.normalizedPinInput(), error = null, retryAfterSeconds = 0L)
        }
    }

    fun setupPin() {
        val state = mutableState.value
        if (state.isOperationInProgress) return
        when {
            state.pinInput.length < MIN_PIN_LENGTH -> showError(AppLockUiError.PIN_TOO_SHORT)
            state.pinInput != state.confirmationInput -> showError(AppLockUiError.PIN_MISMATCH)
            else -> launchOperation(
                operation = { controller.setupPin(state.pinInput.toCharArray()) },
                onSuccess = {
                    mutableState.update { it.copy(pinDisabledConfirmation = false) }
                },
            )
        }
    }

    fun unlockWithPin() {
        val state = mutableState.value
        if (state.isOperationInProgress) return
        val pin = state.pinInput
        if (pin.length < MIN_PIN_LENGTH) {
            showError(AppLockUiError.PIN_TOO_SHORT)
            return
        }
        launchOperation(operation = { controller.unlockWithPin(pin.toCharArray()) })
    }

    fun beginBiometricUnlock(): Boolean {
        if (mutableState.value.isOperationInProgress) return false
        val started = controller.beginBiometricUnlock()
        if (started) {
            mutableState.update { it.copy(isOperationInProgress = true, error = null) }
        } else {
            showError(AppLockUiError.BIOMETRIC_UNAVAILABLE)
        }
        return started
    }

    fun handleBiometricResult(result: BiometricAuthenticationResult) {
        when (result) {
            BiometricAuthenticationResult.Success -> {
                mutableState.update { it.copy(isOperationInProgress = false) }
                if (!controller.unlockAfterBiometricSuccess()) {
                    showError(AppLockUiError.BIOMETRIC_UNAVAILABLE)
                } else {
                    mutableState.update { it.copy(error = null) }
                }
            }

            BiometricAuthenticationResult.Cancelled -> {
                controller.biometricCancelled()
                mutableState.update { it.copy(error = null, isOperationInProgress = false) }
            }

            BiometricAuthenticationResult.Failed -> showError(AppLockUiError.BIOMETRIC_FAILED)
            BiometricAuthenticationResult.Error -> {
                controller.biometricCancelled()
                mutableState.update { it.copy(isOperationInProgress = false) }
                showError(AppLockUiError.BIOMETRIC_UNAVAILABLE)
            }
        }
    }

    fun cancelEntry() {
        clearPinInputs()
        controller.biometricCancelled()
        mutableState.update { it.copy(isOperationInProgress = false) }
    }

    fun showRecoveryInformation() {
        clearPinInputs()
        mutableState.update { it.copy(showRecoveryInformation = true, error = null) }
    }

    fun dismissRecoveryInformation() {
        mutableState.update { it.copy(showRecoveryInformation = false, error = null) }
    }

    fun lockNow() {
        clearPinInputs()
        controller.lock()
    }

    fun showChangePin() {
        if (mutableState.value.isOperationInProgress) return
        clearPinInputs()
        mutableState.update {
            it.copy(managementPage = AppLockManagementPage.CHANGE_PIN, error = null)
        }
    }

    fun showDisablePin() {
        if (mutableState.value.isOperationInProgress) return
        clearPinInputs()
        mutableState.update {
            it.copy(managementPage = AppLockManagementPage.DISABLE_PIN, error = null)
        }
    }

    fun showLockStatus() {
        if (mutableState.value.isOperationInProgress) return
        clearPinInputs()
        mutableState.update {
            it.copy(managementPage = AppLockManagementPage.STATUS, error = null)
        }
    }

    fun changePin() {
        val state = mutableState.value
        if (state.isOperationInProgress) return
        when {
            state.pinInput.length < MIN_PIN_LENGTH || state.newPinInput.length < MIN_PIN_LENGTH ->
                showError(AppLockUiError.PIN_TOO_SHORT)

            state.newPinInput != state.confirmationInput ->
                showError(AppLockUiError.PIN_MISMATCH)

            else -> launchOperation(
                operation = {
                    controller.changePin(
                        currentPin = state.pinInput.toCharArray(),
                        newPin = state.newPinInput.toCharArray(),
                    )
                },
            )
        }
    }

    fun disablePin() {
        val state = mutableState.value
        if (state.isOperationInProgress) return
        if (state.pinInput.length < MIN_PIN_LENGTH) {
            showError(AppLockUiError.PIN_TOO_SHORT)
            return
        }
        launchOperation(
            operation = { controller.disablePin(state.pinInput.toCharArray()) },
            onSuccess = {
                mutableState.update { it.copy(pinDisabledConfirmation = true) }
            },
        )
    }

    override fun onCleared() {
        controller.close()
    }

    private fun applyResult(result: AppLockOperationResult) {
        when (result) {
            AppLockOperationResult.Success -> mutableState.update {
                it.copy(error = null, managementPage = AppLockManagementPage.STATUS)
            }
            AppLockOperationResult.InvalidPinFormat -> showError(AppLockUiError.PIN_TOO_SHORT)
            AppLockOperationResult.IncorrectPin -> {
                val retryAt = (controller.state.value as? AppLockState.Locked)
                    ?.retryAtEpochMillis ?: 0L
                showError(AppLockUiError.INCORRECT_PIN, retryAt)
            }

            is AppLockOperationResult.Throttled ->
                showError(AppLockUiError.THROTTLED, result.retryAtEpochMillis)

            AppLockOperationResult.AlreadyConfigured ->
                showError(AppLockUiError.ALREADY_CONFIGURED)

            AppLockOperationResult.NotConfigured -> showError(AppLockUiError.NOT_CONFIGURED)
            AppLockOperationResult.RecoveryRequired ->
                showError(AppLockUiError.RECOVERY_REQUIRED)

            AppLockOperationResult.StorageFailure -> showError(AppLockUiError.STORAGE_FAILURE)
        }
    }

    private fun launchOperation(
        operation: suspend () -> AppLockOperationResult,
        onSuccess: () -> Unit = {},
    ) {
        mutableState.update { it.copy(isOperationInProgress = true, error = null) }
        viewModelScope.launch {
            try {
                val result = operation()
                applyResult(result)
                if (result == AppLockOperationResult.Success) onSuccess()
            } finally {
                clearPinInputs()
                mutableState.update { it.copy(isOperationInProgress = false) }
            }
        }
    }

    private fun showError(error: AppLockUiError, retryAtEpochMillis: Long = 0L) {
        val retryAfterSeconds = if (retryAtEpochMillis <= 0L) {
            0L
        } else {
            ((retryAtEpochMillis - nowEpochMillis()).coerceAtLeast(0L) + 999L) / 1_000L
        }
        mutableState.update {
            it.copy(error = error, retryAfterSeconds = retryAfterSeconds)
        }
    }

    private fun clearPinInputs() {
        mutableState.update {
            it.copy(pinInput = "", newPinInput = "", confirmationInput = "")
        }
    }
}

class AppLockViewModelFactory(
    private val controller: AppLockController,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(AppLockViewModel::class.java)) {
            "Unsupported ViewModel class: ${modelClass.name}"
        }
        return AppLockViewModel(controller) as T
    }
}

private fun String.normalizedPinInput(): String = buildString {
    this@normalizedPinInput.forEach { character ->
        val normalized = when (character) {
            in '0'..'9' -> character
            in '۰'..'۹' -> '0' + (character - '۰')
            in '٠'..'٩' -> '0' + (character - '٠')
            else -> null
        }
        if (normalized != null && length < MAX_PIN_LENGTH) append(normalized)
    }
}

private const val MIN_PIN_LENGTH = 6
private const val MAX_PIN_LENGTH = 12
