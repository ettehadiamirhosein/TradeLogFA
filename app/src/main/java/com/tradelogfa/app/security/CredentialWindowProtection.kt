package com.tradelogfa.app.security

import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

@Composable
internal fun CredentialWindowProtection(window: Window, required: Boolean) {
    if (required) {
        DisposableEffect(window) {
            val flag = WindowManager.LayoutParams.FLAG_SECURE
            val wasSecure = window.attributes.flags and flag != 0
            if (!wasSecure) window.addFlags(flag)
            onDispose { if (!wasSecure) window.clearFlags(flag) }
        }
    }
}
