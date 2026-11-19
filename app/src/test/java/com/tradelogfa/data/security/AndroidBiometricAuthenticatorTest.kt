package com.tradelogfa.data.security

import androidx.biometric.BiometricPrompt
import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidBiometricAuthenticatorTest {
    @Test
    fun `user cancellation and PIN fallback remain cancellation results`() {
        val cancellationCodes = listOf(
            BiometricPrompt.ERROR_CANCELED,
            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            BiometricPrompt.ERROR_USER_CANCELED,
        )

        cancellationCodes.forEach { errorCode ->
            assertEquals(
                BiometricAuthenticationResult.Cancelled,
                mapBiometricError(errorCode),
            )
        }
    }

    @Test
    fun `terminal biometric errors never unlock`() {
        assertEquals(
            BiometricAuthenticationResult.Error,
            mapBiometricError(BiometricPrompt.ERROR_HW_UNAVAILABLE),
        )
    }
}
