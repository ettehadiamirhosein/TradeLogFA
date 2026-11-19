package com.tradelogfa.presentation.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.data.security.BiometricAvailability
import com.tradelogfa.domain.model.AppLockState

@Composable
fun AppLockScreen(
    state: AppLockUiState,
    biometricAvailability: BiometricAvailability,
    onPinChanged: (String) -> Unit,
    onConfirmationChanged: (String) -> Unit,
    onSetupPin: () -> Unit,
    onUnlockWithPin: () -> Unit,
    onUnlockWithBiometric: () -> Unit,
    onShowRecovery: () -> Unit,
    onDismissRecovery: () -> Unit,
    onLockNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    LockBrand()
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        border = CardDefaults.outlinedCardBorder(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (state.showRecoveryInformation) {
                                RecoveryContent(onDismissRecovery)
                            } else {
                                LockContent(
                                    state = state,
                                    biometricAvailability = biometricAvailability,
                                    onPinChanged = onPinChanged,
                                    onConfirmationChanged = onConfirmationChanged,
                                    onSetupPin = onSetupPin,
                                    onUnlockWithPin = onUnlockWithPin,
                                    onUnlockWithBiometric = onUnlockWithBiometric,
                                    onShowRecovery = onShowRecovery,
                                    onLockNow = onLockNow,
                                    onCancel = onCancel,
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.app_lock_not_encryption),
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun LockBrand() {
    Surface(
        modifier = Modifier.size(64.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "••",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
            )
        }
    }
    Text(
        text = stringResource(R.string.app_lock_brand),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun LockContent(
    state: AppLockUiState,
    biometricAvailability: BiometricAvailability,
    onPinChanged: (String) -> Unit,
    onConfirmationChanged: (String) -> Unit,
    onSetupPin: () -> Unit,
    onUnlockWithPin: () -> Unit,
    onUnlockWithBiometric: () -> Unit,
    onShowRecovery: () -> Unit,
    onLockNow: () -> Unit,
    onCancel: () -> Unit,
) {
    when (state.lockState) {
        AppLockState.Unconfigured -> SetupContent(
            state,
            onPinChanged,
            onConfirmationChanged,
            onSetupPin,
            onCancel,
        )

        is AppLockState.Locked,
        AppLockState.Unlocking,
        -> UnlockContent(
            state,
            biometricAvailability,
            onPinChanged,
            onUnlockWithPin,
            onUnlockWithBiometric,
            onShowRecovery,
            onCancel,
        )

        AppLockState.Unlocked -> UnlockedContent(onLockNow)
        AppLockState.RecoveryRequired -> CorruptedLockContent(onShowRecovery, onCancel)
        AppLockState.Closed -> Text(stringResource(R.string.app_lock_processing))
    }
}

@Composable
private fun SetupContent(
    state: AppLockUiState,
    onPinChanged: (String) -> Unit,
    onConfirmationChanged: (String) -> Unit,
    onSetupPin: () -> Unit,
    onCancel: () -> Unit,
) {
    val isProcessing = state.isOperationInProgress
    LockTitle(R.string.app_lock_setup_title, R.string.app_lock_setup_subtitle)
    LockError(state)
    PinField(state.pinInput, R.string.app_lock_pin, !isProcessing, onPinChanged)
    PinField(
        state.confirmationInput,
        R.string.app_lock_pin_confirmation,
        !isProcessing,
        onConfirmationChanged,
    )
    LockPrimaryButton(R.string.app_lock_setup_action, isProcessing, onSetupPin)
    CancelButton(onCancel, enabled = !isProcessing)
}

@Composable
private fun UnlockContent(
    state: AppLockUiState,
    biometricAvailability: BiometricAvailability,
    onPinChanged: (String) -> Unit,
    onUnlockWithPin: () -> Unit,
    onUnlockWithBiometric: () -> Unit,
    onShowRecovery: () -> Unit,
    onCancel: () -> Unit,
) {
    val isUnlocking = state.isOperationInProgress || state.lockState == AppLockState.Unlocking
    LockTitle(R.string.app_lock_unlock_title, R.string.app_lock_unlock_subtitle)
    LockError(state)
    PinField(state.pinInput, R.string.app_lock_pin, !isUnlocking, onPinChanged)
    LockPrimaryButton(R.string.app_lock_unlock_action, isUnlocking, onUnlockWithPin)
    OutlinedButton(
        onClick = onUnlockWithBiometric,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = !isUnlocking && biometricAvailability == BiometricAvailability.AVAILABLE,
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(stringResource(R.string.app_lock_biometric_action))
    }
    if (biometricAvailability == BiometricAvailability.NOT_ENROLLED) {
        Text(
            text = stringResource(R.string.app_lock_biometric_not_enrolled),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    TextButton(
        onClick = onShowRecovery,
        modifier = Modifier.fillMaxWidth(),
        enabled = !isUnlocking,
    ) {
        Text(stringResource(R.string.app_lock_forgot_pin))
    }
    CancelButton(onCancel, enabled = !isUnlocking)
}

@Composable
private fun UnlockedContent(onLockNow: () -> Unit) {
    LockTitle(R.string.app_lock_unlocked_title, R.string.app_lock_unlocked_subtitle)
    OutlinedButton(
        onClick = onLockNow,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(stringResource(R.string.app_lock_lock_now))
    }
}

@Composable
private fun RecoveryContent(onDismissRecovery: () -> Unit) {
    LockTitle(R.string.app_lock_recovery_title, R.string.app_lock_recovery_message)
    Button(
        onClick = onDismissRecovery,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(stringResource(R.string.app_lock_understood))
    }
}

@Composable
private fun CorruptedLockContent(onShowRecovery: () -> Unit, onCancel: () -> Unit) {
    LockTitle(R.string.app_lock_corrupted_title, R.string.app_lock_corrupted_message)
    Button(
        onClick = onShowRecovery,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(stringResource(R.string.app_lock_recovery_title))
    }
    CancelButton(onCancel)
}

@Composable
private fun LockTitle(titleResource: Int, subtitleResource: Int) {
    Text(
        text = stringResource(titleResource),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(subtitleResource),
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun PinField(
    value: String,
    labelResource: Int,
    enabled: Boolean,
    onValueChanged: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChanged,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(stringResource(labelResource)) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center),
        singleLine = true,
    )
}

@Composable
private fun LockPrimaryButton(labelResource: Int, isProcessing: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = !isProcessing,
        shape = RoundedCornerShape(12.dp),
    ) {
        if (isProcessing) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
            )
            Text(
                text = stringResource(R.string.app_lock_processing),
                modifier = Modifier.padding(start = 8.dp),
            )
        } else {
            Text(stringResource(labelResource))
        }
    }
}

@Composable
private fun CancelButton(onCancel: () -> Unit, enabled: Boolean = true) {
    TextButton(
        onClick = onCancel,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
    ) {
        Text(stringResource(R.string.app_lock_cancel))
    }
}

@Composable
private fun LockError(state: AppLockUiState) {
    state.error?.let { error ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ) {
            Text(
                text = appLockErrorMessage(error, state.retryAfterSeconds),
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun appLockErrorMessage(error: AppLockUiError, retryAfterSeconds: Long): String =
    when {
        error == AppLockUiError.THROTTLED ||
            error == AppLockUiError.INCORRECT_PIN && retryAfterSeconds > 0L ->
            stringResource(R.string.app_lock_error_throttled, retryAfterSeconds)

        else -> stringResource(
            when (error) {
                AppLockUiError.PIN_TOO_SHORT -> R.string.app_lock_error_pin_short
                AppLockUiError.PIN_MISMATCH -> R.string.app_lock_error_pin_mismatch
                AppLockUiError.INCORRECT_PIN -> R.string.app_lock_error_incorrect_pin
                AppLockUiError.ALREADY_CONFIGURED -> R.string.app_lock_error_already_configured
                AppLockUiError.NOT_CONFIGURED -> R.string.app_lock_error_not_configured
                AppLockUiError.RECOVERY_REQUIRED -> R.string.app_lock_error_recovery_required
                AppLockUiError.STORAGE_FAILURE -> R.string.app_lock_error_storage
                AppLockUiError.BIOMETRIC_FAILED -> R.string.app_lock_error_biometric_failed
                AppLockUiError.BIOMETRIC_UNAVAILABLE ->
                    R.string.app_lock_error_biometric_unavailable

                AppLockUiError.THROTTLED -> error("Handled above")
            },
        )
    }
