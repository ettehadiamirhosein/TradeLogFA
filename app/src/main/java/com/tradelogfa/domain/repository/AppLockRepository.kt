package com.tradelogfa.domain.repository

import com.tradelogfa.domain.model.AppLockOperationResult
import com.tradelogfa.domain.model.PinCredentialState
import kotlinx.coroutines.flow.StateFlow

interface AppLockRepository {
    val credentialState: StateFlow<PinCredentialState>

    suspend fun setupPin(pin: CharArray): AppLockOperationResult

    suspend fun verifyPin(pin: CharArray): AppLockOperationResult

    suspend fun changePin(
        currentPin: CharArray,
        newPin: CharArray,
    ): AppLockOperationResult

    suspend fun removePin(currentPin: CharArray): AppLockOperationResult
}
