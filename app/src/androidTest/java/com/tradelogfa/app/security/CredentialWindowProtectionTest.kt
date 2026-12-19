package com.tradelogfa.app.security

import android.app.Dialog
import android.content.Context
import android.view.Window
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tradelogfa.app.routing.LocalJournalAccess
import com.tradelogfa.app.routing.requiresSecureWindow
import com.tradelogfa.app.routing.resolveLocalJournalAccess
import com.tradelogfa.domain.model.AppLockState
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CredentialWindowProtectionTest {
    @Test
    fun windowFlagFollowsCredentialScreensAndClearsOnDisposal() = runTest {
        withContext(Dispatchers.Main) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val window = checkNotNull(Dialog(context).window)
            window.addFlags(FLAG_KEEP_SCREEN_ON)
            val recomposer = Recomposer(EmptyCoroutineContext)
            val composition = Composition(UnitApplier(), recomposer)
            try {
                fun showCredentialScreen(required: Boolean) {
                    composition.setContent { CredentialWindowProtection(window, required) }
                }

                showCredentialScreen(LocalJournalAccess.ALLOWED.requiresSecureWindow(false))
                assertFalse(window.hasFlag(FLAG_SECURE))

                showCredentialScreen(resolveLocalJournalAccess(AppLockState.Locked()).requiresSecureWindow(false))
                assertTrue(window.hasFlag(FLAG_SECURE))

                showCredentialScreen(resolveLocalJournalAccess(AppLockState.Unlocked).requiresSecureWindow(false))
                assertFalse(window.hasFlag(FLAG_SECURE))

                showCredentialScreen(LocalJournalAccess.ALLOWED.requiresSecureWindow(true))
                assertTrue(window.hasFlag(FLAG_SECURE))
            } finally {
                composition.dispose()
                recomposer.cancel()
            }
            assertFalse(window.hasFlag(FLAG_SECURE))
            assertTrue(window.hasFlag(FLAG_KEEP_SCREEN_ON))
        }
    }
}

private fun Window.hasFlag(flag: Int): Boolean = attributes.flags and flag != 0

private class UnitApplier : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(index: Int, instance: Unit) = Unit
    override fun insertBottomUp(index: Int, instance: Unit) = Unit
    override fun remove(index: Int, count: Int) = Unit
    override fun move(from: Int, to: Int, count: Int) = Unit
    override fun onClear() = Unit
}
