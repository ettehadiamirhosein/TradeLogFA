package com.tradelogfa.app.security

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tradelogfa.data.security.AndroidBiometricAuthenticator
import com.tradelogfa.data.security.BiometricAvailability
import com.tradelogfa.presentation.security.AppLockScreen
import com.tradelogfa.presentation.security.AppLockViewModel

@Composable
fun AppLockRoute(
    activity: FragmentActivity,
    viewModel: AppLockViewModel,
    biometricAuthenticator: AndroidBiometricAuthenticator,
    onCancel: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val biometricAvailability = biometricAuthenticator.availability()

    DisposableEffect(activity, biometricAuthenticator) {
        onDispose(biometricAuthenticator::cancel)
    }

    BackHandler {
        if (!state.isOperationInProgress) {
            viewModel.cancelEntry()
            onCancel()
        }
    }

    AppLockScreen(
        state = state,
        biometricAvailability = biometricAvailability,
        onPinChanged = viewModel::updatePin,
        onNewPinChanged = viewModel::updateNewPin,
        onConfirmationChanged = viewModel::updateConfirmation,
        onSetupPin = viewModel::setupPin,
        onUnlockWithPin = viewModel::unlockWithPin,
        onUnlockWithBiometric = {
            if (biometricAvailability == BiometricAvailability.AVAILABLE &&
                viewModel.beginBiometricUnlock()
            ) {
                biometricAuthenticator.authenticate(activity, viewModel::handleBiometricResult)
            }
        },
        onShowRecovery = viewModel::showRecoveryInformation,
        onDismissRecovery = viewModel::dismissRecoveryInformation,
        onLockNow = viewModel::lockNow,
        onShowChangePin = viewModel::showChangePin,
        onShowDisablePin = viewModel::showDisablePin,
        onShowLockStatus = viewModel::showLockStatus,
        onChangePin = viewModel::changePin,
        onDisablePin = viewModel::disablePin,
        onCancel = {
            viewModel.cancelEntry()
            onCancel()
        },
    )
}
