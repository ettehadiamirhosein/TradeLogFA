package com.tradelogfa.presentation.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.tradelogfa.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountProfileSheet(
    email: String?,
    onDismiss: () -> Unit,
    onLogout: () -> Unit,
    onChangeMode: (() -> Unit)?,
    syncStatus: @Composable () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.account_profile), style = MaterialTheme.typography.headlineSmall)
            if (!email.isNullOrBlank()) {
                Text(email, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr))
            }
            HorizontalDivider()
            syncStatus()
            if (onChangeMode != null) {
                TextButton(onClick = onChangeMode) { Text(stringResource(R.string.debug_change_mode)) }
            }
            TextButton(onClick = onLogout) {
                Text(stringResource(R.string.account_sign_out), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
