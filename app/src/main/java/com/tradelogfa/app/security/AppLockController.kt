package com.tradelogfa.app.security

import com.tradelogfa.domain.model.AppLockOperationResult
import com.tradelogfa.domain.model.AppLockState
import com.tradelogfa.domain.model.PinCredentialState
import com.tradelogfa.domain.repository.AppLockRepository
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class AppLockController(
    private val repository: AppLockRepository,
    scope: CoroutineScope,
) : Closeable {
    private val closed = AtomicBoolean(false)
    private val lockGeneration = AtomicLong(0L)
    private var biometricGeneration: Long? = null
    private val mutableState = MutableStateFlow(repository.credentialState.value.toLockState())
    private val credentialJob: Job = scope.launch {
        repository.credentialState.collect(::applyCredentialState)
    }

    val state: StateFlow<AppLockState> = mutableState.asStateFlow()

    suspend fun setupPin(pin: CharArray): AppLockOperationResult = withClearedPin(pin) {
        val operationGeneration = lockGeneration.get()
        mutableState.value = AppLockState.Unlocking
        repository.setupPin(pin).also { result ->
            mutableState.value = if (closed.get()) {
                AppLockState.Closed
            } else if (
                result == AppLockOperationResult.Success &&
                operationGeneration == lockGeneration.get()
            ) {
                AppLockState.Unlocked
            } else {
                repository.credentialState.value.toLockState()
            }
        }
    }

    suspend fun unlockWithPin(pin: CharArray): AppLockOperationResult = withClearedPin(pin) {
        val operationGeneration = lockGeneration.get()
        mutableState.value = AppLockState.Unlocking
        repository.verifyPin(pin).also { result ->
            mutableState.value = if (closed.get()) {
                AppLockState.Closed
            } else if (
                result == AppLockOperationResult.Success &&
                operationGeneration == lockGeneration.get()
            ) {
                AppLockState.Unlocked
            } else {
                repository.credentialState.value.toLockState()
            }
        }
    }

    suspend fun changePin(
        currentPin: CharArray,
        newPin: CharArray,
    ): AppLockOperationResult = withClearedPins(currentPin, newPin) {
        val operationGeneration = lockGeneration.get()
        mutableState.value = AppLockState.Unlocking
        repository.changePin(currentPin, newPin).also { result ->
            mutableState.value = if (closed.get()) {
                AppLockState.Closed
            } else if (
                result == AppLockOperationResult.Success &&
                operationGeneration == lockGeneration.get()
            ) {
                AppLockState.Unlocked
            } else {
                repository.credentialState.value.toLockState()
            }
        }
    }

    suspend fun disablePin(currentPin: CharArray): AppLockOperationResult = withClearedPin(currentPin) {
        mutableState.value = AppLockState.Unlocking
        repository.removePin(currentPin).also { result ->
            mutableState.value = if (closed.get()) {
                AppLockState.Closed
            } else {
                repository.credentialState.value.toLockState()
            }
        }
    }

    fun unlockAfterBiometricSuccess(): Boolean {
        if (
            repository.credentialState.value !is PinCredentialState.Configured ||
            mutableState.value != AppLockState.Unlocking ||
            biometricGeneration != lockGeneration.get() ||
            closed.get()
        ) {
            return false
        }
        biometricGeneration = null
        mutableState.value = AppLockState.Unlocked
        return true
    }

    fun beginBiometricUnlock(): Boolean {
        if (repository.credentialState.value !is PinCredentialState.Configured || closed.get()) {
            return false
        }
        biometricGeneration = lockGeneration.get()
        mutableState.value = AppLockState.Unlocking
        return true
    }

    fun biometricCancelled() {
        if (mutableState.value == AppLockState.Unlocking) {
            biometricGeneration = null
            mutableState.value = repository.credentialState.value.toLockState()
        }
    }

    fun lock() {
        if (closed.get()) return
        lockGeneration.incrementAndGet()
        biometricGeneration = null
        mutableState.value = repository.credentialState.value.toLockState()
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        lockGeneration.incrementAndGet()
        biometricGeneration = null
        credentialJob.cancel()
        mutableState.value = AppLockState.Closed
    }

    private fun applyCredentialState(credentialState: PinCredentialState) {
        if (
            closed.get() ||
            mutableState.value == AppLockState.Unlocked &&
            credentialState is PinCredentialState.Configured
        ) {
            return
        }
        mutableState.value = credentialState.toLockState()
    }

    private suspend fun withClearedPin(
        pin: CharArray,
        operation: suspend () -> AppLockOperationResult,
    ): AppLockOperationResult = try {
        operation()
    } finally {
        pin.fill('\u0000')
    }

    private suspend fun withClearedPins(
        firstPin: CharArray,
        secondPin: CharArray,
        operation: suspend () -> AppLockOperationResult,
    ): AppLockOperationResult = try {
        operation()
    } finally {
        firstPin.fill('\u0000')
        secondPin.fill('\u0000')
    }
}

private fun PinCredentialState.toLockState(): AppLockState = when (this) {
    PinCredentialState.Unconfigured -> AppLockState.Unconfigured
    PinCredentialState.RecoveryRequired -> AppLockState.RecoveryRequired
    is PinCredentialState.Configured -> AppLockState.Locked(
        failedAttempts = failedAttempts,
        retryAtEpochMillis = retryAtEpochMillis,
    )
}
