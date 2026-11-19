package com.tradelogfa.data.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.tradelogfa.R

enum class BiometricAvailability {
    AVAILABLE,
    NOT_ENROLLED,
    UNAVAILABLE,
}

sealed interface BiometricAuthenticationResult {
    data object Success : BiometricAuthenticationResult

    data object Cancelled : BiometricAuthenticationResult

    data object Failed : BiometricAuthenticationResult

    data object Error : BiometricAuthenticationResult
}

class AndroidBiometricAuthenticator(context: Context) {
    private val applicationContext = context.applicationContext
    private var activePrompt: BiometricPrompt? = null
    private var activeRequestId: Long = 0L

    fun availability(): BiometricAvailability = when (
        BiometricManager.from(applicationContext).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG,
        )
    ) {
        BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
        else -> BiometricAvailability.UNAVAILABLE
    }

    fun authenticate(
        activity: FragmentActivity,
        onResult: (BiometricAuthenticationResult) -> Unit,
    ) {
        if (availability() != BiometricAvailability.AVAILABLE) {
            onResult(BiometricAuthenticationResult.Error)
            return
        }
        val requestId = ++activeRequestId
        activePrompt?.cancelAuthentication()
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult,
                ) {
                    if (requestId != activeRequestId) return
                    activePrompt = null
                    onResult(BiometricAuthenticationResult.Success)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (requestId != activeRequestId) return
                    activePrompt = null
                    onResult(mapBiometricError(errorCode))
                }

                override fun onAuthenticationFailed() {
                    if (requestId != activeRequestId) return
                    onResult(BiometricAuthenticationResult.Failed)
                }
            },
        )
        activePrompt = prompt
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(applicationContext.getString(R.string.app_lock_biometric_title))
                .setSubtitle(applicationContext.getString(R.string.app_lock_biometric_subtitle))
                .setNegativeButtonText(
                    applicationContext.getString(R.string.app_lock_use_pin),
                )
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .build(),
        )
    }

    fun cancel() {
        activeRequestId += 1L
        activePrompt?.cancelAuthentication()
        activePrompt = null
    }
}

internal fun mapBiometricError(errorCode: Int): BiometricAuthenticationResult = when (errorCode) {
    BiometricPrompt.ERROR_CANCELED,
    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
    BiometricPrompt.ERROR_USER_CANCELED,
    -> BiometricAuthenticationResult.Cancelled

    else -> BiometricAuthenticationResult.Error
}
