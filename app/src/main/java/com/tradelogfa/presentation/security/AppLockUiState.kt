package com.tradelogfa.presentation.security

import com.tradelogfa.domain.model.AppLockState

enum class AppLockUiError {
    PIN_TOO_SHORT,
    PIN_MISMATCH,
    INCORRECT_PIN,
    THROTTLED,
    ALREADY_CONFIGURED,
    NOT_CONFIGURED,
    RECOVERY_REQUIRED,
    STORAGE_FAILURE,
    BIOMETRIC_FAILED,
    BIOMETRIC_UNAVAILABLE,
}

enum class AppLockManagementPage {
    STATUS,
    CHANGE_PIN,
    DISABLE_PIN,
}

data class AppLockUiState(
    val lockState: AppLockState = AppLockState.Unconfigured,
    val pinInput: String = "",
    val newPinInput: String = "",
    val confirmationInput: String = "",
    val error: AppLockUiError? = null,
    val retryAfterSeconds: Long = 0L,
    val showRecoveryInformation: Boolean = false,
    val isOperationInProgress: Boolean = false,
    val managementPage: AppLockManagementPage = AppLockManagementPage.STATUS,
    val pinDisabledConfirmation: Boolean = false,
)
