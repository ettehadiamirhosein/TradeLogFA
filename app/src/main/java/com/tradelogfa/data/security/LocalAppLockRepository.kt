package com.tradelogfa.data.security

import com.tradelogfa.domain.model.AppLockOperationResult
import com.tradelogfa.domain.model.PinCredentialState
import com.tradelogfa.domain.repository.AppLockRepository
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class LocalAppLockRepository internal constructor(
    private val credentialStore: PinCredentialStore,
    private val pinKdf: PinKdf = Pbkdf2PinKdf(),
    private val clock: LockClock = SystemLockClock,
    private val saltGenerator: SaltGenerator = SecureSaltGenerator,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AppLockRepository {
    private val operationMutex = Mutex()
    private val mutableCredentialState = MutableStateFlow(credentialStore.load().toDomainState())

    override val credentialState: StateFlow<PinCredentialState> =
        mutableCredentialState.asStateFlow()

    override suspend fun setupPin(pin: CharArray): AppLockOperationResult {
        val normalizedPin = normalizePin(pin)
            ?: return AppLockOperationResult.InvalidPinFormat.also { pin.fill('\u0000') }
        return try {
            withContext(ioDispatcher) {
                operationMutex.withLock {
                    when (credentialStore.load()) {
                        StoredPinCredentialResult.Missing -> createCredential(normalizedPin)
                        is StoredPinCredentialResult.Present ->
                            AppLockOperationResult.AlreadyConfigured

                        StoredPinCredentialResult.Corrupted ->
                            AppLockOperationResult.RecoveryRequired
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            storageFailure()
        } finally {
            normalizedPin.fill('\u0000')
            pin.fill('\u0000')
        }
    }

    override suspend fun verifyPin(pin: CharArray): AppLockOperationResult {
        val normalizedPin = normalizePin(pin)
            ?: return AppLockOperationResult.InvalidPinFormat.also { pin.fill('\u0000') }
        return try {
            withContext(ioDispatcher) {
                operationMutex.withLock {
                    when (val stored = credentialStore.load()) {
                        StoredPinCredentialResult.Missing -> AppLockOperationResult.NotConfigured
                        StoredPinCredentialResult.Corrupted ->
                            AppLockOperationResult.RecoveryRequired

                        is StoredPinCredentialResult.Present -> verify(normalizedPin, stored.credential)
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            storageFailure()
        } finally {
            normalizedPin.fill('\u0000')
            pin.fill('\u0000')
        }
    }

    override suspend fun removePin(currentPin: CharArray): AppLockOperationResult {
        val normalizedPin = normalizePin(currentPin)
            ?: return AppLockOperationResult.InvalidPinFormat.also {
                currentPin.fill('\u0000')
            }
        return try {
            withContext(ioDispatcher) {
                operationMutex.withLock {
                    val verification = when (val stored = credentialStore.load()) {
                        StoredPinCredentialResult.Missing -> AppLockOperationResult.NotConfigured
                        StoredPinCredentialResult.Corrupted ->
                            AppLockOperationResult.RecoveryRequired

                        is StoredPinCredentialResult.Present ->
                            verify(normalizedPin, stored.credential)
                    }
                    if (verification != AppLockOperationResult.Success) {
                        verification
                    } else if (credentialStore.clear()) {
                        mutableCredentialState.value = PinCredentialState.Unconfigured
                        AppLockOperationResult.Success
                    } else {
                        storageFailure()
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            storageFailure()
        } finally {
            normalizedPin.fill('\u0000')
            currentPin.fill('\u0000')
        }
    }

    override suspend fun changePin(
        currentPin: CharArray,
        newPin: CharArray,
    ): AppLockOperationResult {
        val normalizedCurrentPin = normalizePin(currentPin)
        val normalizedNewPin = normalizePin(newPin)
        if (normalizedCurrentPin == null || normalizedNewPin == null) {
            normalizedCurrentPin?.fill('\u0000')
            normalizedNewPin?.fill('\u0000')
            currentPin.fill('\u0000')
            newPin.fill('\u0000')
            return AppLockOperationResult.InvalidPinFormat
        }
        return try {
            withContext(ioDispatcher) {
                operationMutex.withLock {
                    when (val stored = credentialStore.load()) {
                        StoredPinCredentialResult.Missing -> AppLockOperationResult.NotConfigured
                        StoredPinCredentialResult.Corrupted ->
                            AppLockOperationResult.RecoveryRequired

                        is StoredPinCredentialResult.Present -> {
                            val verification = verify(normalizedCurrentPin, stored.credential)
                            if (verification == AppLockOperationResult.Success) {
                                createCredential(normalizedNewPin)
                            } else {
                                verification
                            }
                        }
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            storageFailure()
        } finally {
            normalizedCurrentPin.fill('\u0000')
            normalizedNewPin.fill('\u0000')
            currentPin.fill('\u0000')
            newPin.fill('\u0000')
        }
    }

    private fun createCredential(pin: CharArray): AppLockOperationResult {
        val salt = saltGenerator.create(SALT_BYTES)
        val verifier = pinKdf.derive(pin, salt, pinKdf.defaultIterations)
        val credential = StoredPinCredential(
            salt = salt,
            verifier = verifier,
            iterations = pinKdf.defaultIterations,
            failedAttempts = 0,
            retryAtEpochMillis = 0L,
        )
        return if (credentialStore.save(credential)) {
            mutableCredentialState.value = credential.toDomainState()
            AppLockOperationResult.Success
        } else {
            storageFailure()
        }
    }

    private fun verify(
        pin: CharArray,
        credential: StoredPinCredential,
    ): AppLockOperationResult {
        val now = clock.nowEpochMillis()
        if (now < credential.retryAtEpochMillis) {
            mutableCredentialState.value = credential.toDomainState()
            return AppLockOperationResult.Throttled(credential.retryAtEpochMillis)
        }

        val candidate = pinKdf.derive(pin, credential.salt, credential.iterations)
        val matches = try {
            MessageDigest.isEqual(credential.verifier, candidate)
        } finally {
            candidate.fill(0)
        }
        if (matches) {
            val resetCredential = credential.copy(failedAttempts = 0, retryAtEpochMillis = 0L)
            return if (credentialStore.save(resetCredential)) {
                mutableCredentialState.value = resetCredential.toDomainState()
                AppLockOperationResult.Success
            } else {
                storageFailure()
            }
        }

        val failedAttempts = (credential.failedAttempts + 1).coerceAtMost(MAX_TRACKED_ATTEMPTS)
        val retryAt = safeAdd(now, retryDelayMillis(failedAttempts))
        val failedCredential = credential.copy(
            failedAttempts = failedAttempts,
            retryAtEpochMillis = retryAt,
        )
        return if (credentialStore.save(failedCredential)) {
            mutableCredentialState.value = failedCredential.toDomainState()
            AppLockOperationResult.IncorrectPin
        } else {
            storageFailure()
        }
    }

    private fun storageFailure(): AppLockOperationResult {
        mutableCredentialState.value = PinCredentialState.RecoveryRequired
        return AppLockOperationResult.StorageFailure
    }
}

internal interface PinKdf {
    val defaultIterations: Int

    fun derive(pin: CharArray, salt: ByteArray, iterations: Int): ByteArray
}

internal class Pbkdf2PinKdf(
    override val defaultIterations: Int = DEFAULT_KDF_ITERATIONS,
) : PinKdf {
    init {
        require(defaultIterations in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS)
    }

    override fun derive(pin: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        require(iterations in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS)
        val keySpec = PBEKeySpec(pin, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(keySpec)
                .encoded
        } finally {
            keySpec.clearPassword()
        }
    }
}

internal fun interface LockClock {
    fun nowEpochMillis(): Long
}

internal fun interface SaltGenerator {
    fun create(size: Int): ByteArray
}

private object SystemLockClock : LockClock {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()
}

private object SecureSaltGenerator : SaltGenerator {
    private val secureRandom = SecureRandom()

    override fun create(size: Int): ByteArray = ByteArray(size).also(secureRandom::nextBytes)
}

private fun StoredPinCredentialResult.toDomainState(): PinCredentialState = when (this) {
    StoredPinCredentialResult.Missing -> PinCredentialState.Unconfigured
    StoredPinCredentialResult.Corrupted -> PinCredentialState.RecoveryRequired
    is StoredPinCredentialResult.Present -> credential.toDomainState()
}

private fun StoredPinCredential.toDomainState(): PinCredentialState =
    PinCredentialState.Configured(failedAttempts, retryAtEpochMillis)

private fun normalizePin(pin: CharArray): CharArray? {
    if (pin.size !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) return null
    val normalized = CharArray(pin.size)
    pin.indices.forEach { index ->
        normalized[index] = when (val character = pin[index]) {
            in '0'..'9' -> character
            in '۰'..'۹' -> '0' + (character - '۰')
            in '٠'..'٩' -> '0' + (character - '٠')
            else -> return null
        }
    }
    return normalized
}

private fun retryDelayMillis(failedAttempts: Int): Long {
    val exponent = (failedAttempts - 1).coerceIn(0, MAX_BACKOFF_EXPONENT)
    return (INITIAL_RETRY_MILLIS shl exponent).coerceAtMost(MAX_RETRY_MILLIS)
}

private fun safeAdd(value: Long, increment: Long): Long =
    if (Long.MAX_VALUE - value < increment) Long.MAX_VALUE else value + increment

private const val MIN_PIN_LENGTH = 6
private const val MAX_PIN_LENGTH = 12
private const val SALT_BYTES = 32
private const val KEY_LENGTH_BITS = 256
private const val DEFAULT_KDF_ITERATIONS = 210_000
private const val MIN_KDF_ITERATIONS = 10_000
private const val MAX_KDF_ITERATIONS = 2_000_000
private const val MAX_TRACKED_ATTEMPTS = 1_000
private const val INITIAL_RETRY_MILLIS = 1_000L
private const val MAX_RETRY_MILLIS = 300_000L
private const val MAX_BACKOFF_EXPONENT = 8
