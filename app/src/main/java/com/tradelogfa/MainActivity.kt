package com.tradelogfa

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.fragment.app.FragmentActivity
import com.tradelogfa.app.TradeLogApplication
import com.tradelogfa.app.routing.TradeLogRoot
import com.tradelogfa.presentation.theme.TradeLogTheme

class MainActivity : FragmentActivity() {
    private val appContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        (application as TradeLogApplication).container
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_TradeLogFA)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                TradeLogTheme {
                    TradeLogRoot(
                        activity = this,
                        appContainer = appContainer,
                    )
                }
            }
        }
    }
}
