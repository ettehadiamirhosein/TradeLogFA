package com.tradelogfa.data.security

import android.content.Context
import java.util.Base64

internal data class StoredPinCredential(
    val salt: ByteArray,
    val verifier: ByteArray,
    val iterations: Int,
    val failedAttempts: Int,
    val retryAtEpochMillis: Long,
)

internal sealed interface StoredPinCredentialResult {
    data object Missing : StoredPinCredentialResult

    data class Present(val credential: StoredPinCredential) : StoredPinCredentialResult

    data object Corrupted : StoredPinCredentialResult
}

internal interface PinCredentialStore {
    fun load(): StoredPinCredentialResult

    fun save(credential: StoredPinCredential): Boolean

    fun clear(): Boolean
}

internal class SharedPreferencesPinCredentialStore(
    context: Context,
    preferencesName: String = DEFAULT_PREFERENCES_NAME,
) : PinCredentialStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        preferencesName,
        Context.MODE_PRIVATE,
    )

    override fun load(): StoredPinCredentialResult {
        if (!preferences.contains(KEY_VERSION)) {
            return if (preferences.all.keys.any { it in CREDENTIAL_KEYS }) {
                StoredPinCredentialResult.Corrupted
            } else {
                StoredPinCredentialResult.Missing
            }
        }
        return try {
            val version = preferences.getInt(KEY_VERSION, -1)
            val salt = Base64.getDecoder().decode(preferences.getString(KEY_SALT, null))
            val verifier = Base64.getDecoder().decode(preferences.getString(KEY_VERIFIER, null))
            val iterations = preferences.getInt(KEY_ITERATIONS, -1)
            val failedAttempts = preferences.getInt(KEY_FAILED_ATTEMPTS, -1)
            val retryAtEpochMillis = preferences.getLong(KEY_RETRY_AT, -1L)
            if (
                version != STORAGE_VERSION ||
                salt.size < MIN_SALT_BYTES ||
                verifier.size != VERIFIER_BYTES ||
                iterations !in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS ||
                failedAttempts !in 0..MAX_TRACKED_ATTEMPTS ||
                retryAtEpochMillis < 0L
            ) {
                StoredPinCredentialResult.Corrupted
            } else {
                StoredPinCredentialResult.Present(
                    StoredPinCredential(
                        salt = salt,
                        verifier = verifier,
                        iterations = iterations,
                        failedAttempts = failedAttempts,
                        retryAtEpochMillis = retryAtEpochMillis,
                    ),
                )
            }
        } catch (_: Exception) {
            StoredPinCredentialResult.Corrupted
        }
    }

    override fun save(credential: StoredPinCredential): Boolean = preferences.edit()
        .putInt(KEY_VERSION, STORAGE_VERSION)
        .putString(KEY_SALT, Base64.getEncoder().encodeToString(credential.salt))
        .putString(KEY_VERIFIER, Base64.getEncoder().encodeToString(credential.verifier))
        .putInt(KEY_ITERATIONS, credential.iterations)
        .putInt(KEY_FAILED_ATTEMPTS, credential.failedAttempts)
        .putLong(KEY_RETRY_AT, credential.retryAtEpochMillis)
        .commit()

    override fun clear(): Boolean = preferences.edit().clear().commit()

    private companion object {
        const val DEFAULT_PREFERENCES_NAME = "app_lock_pin_v1"
        const val STORAGE_VERSION = 1
        const val MIN_SALT_BYTES = 16
        const val VERIFIER_BYTES = 32
        const val MIN_KDF_ITERATIONS = 10_000
        const val MAX_KDF_ITERATIONS = 2_000_000
        const val MAX_TRACKED_ATTEMPTS = 1_000
        const val KEY_VERSION = "version"
        const val KEY_SALT = "salt"
        const val KEY_VERIFIER = "verifier"
        const val KEY_ITERATIONS = "iterations"
        const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        const val KEY_RETRY_AT = "retry_at_epoch_millis"
        val CREDENTIAL_KEYS = setOf(
            KEY_VERSION,
            KEY_SALT,
            KEY_VERIFIER,
            KEY_ITERATIONS,
            KEY_FAILED_ATTEMPTS,
            KEY_RETRY_AT,
        )
    }
}
