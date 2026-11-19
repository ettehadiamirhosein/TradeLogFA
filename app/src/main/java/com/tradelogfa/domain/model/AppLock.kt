package com.tradelogfa.domain.model

sealed interface PinCredentialState {
    data object Unconfigured : PinCredentialState

    data class Configured(
        val failedAttempts: Int,
        val retryAtEpochMillis: Long,
    ) : PinCredentialState

    data object RecoveryRequired : PinCredentialState
}

sealed interface AppLockOperationResult {
    data object Success : AppLockOperationResult

    data object InvalidPinFormat : AppLockOperationResult

    data object IncorrectPin : AppLockOperationResult

    data class Throttled(val retryAtEpochMillis: Long) : AppLockOperationResult

    data object AlreadyConfigured : AppLockOperationResult

    data object NotConfigured : AppLockOperationResult

    data object RecoveryRequired : AppLockOperationResult

    data object StorageFailure : AppLockOperationResult
}

sealed interface AppLockState {
    data object Unconfigured : AppLockState

    data class Locked(
        val failedAttempts: Int = 0,
        val retryAtEpochMillis: Long = 0L,
    ) : AppLockState

    data object Unlocking : AppLockState

    data object Unlocked : AppLockState

    data object RecoveryRequired : AppLockState

    data object Closed : AppLockState
}
