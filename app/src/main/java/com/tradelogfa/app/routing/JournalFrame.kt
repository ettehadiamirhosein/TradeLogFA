package com.tradelogfa.app.routing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.presentation.components.KianexBrandHeader

@Composable
internal fun JournalFrame(
    selectedTab: JournalTab,
    onSelectTab: (JournalTab) -> Unit,
    navigationEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bottomInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    val navColor = colors.surfaceContainerLow
    Column(
        Modifier.fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
    ) {
        KianexBrandHeader()
        Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(bottomInsets)) {
            content()
        }
        Column(
            modifier = Modifier.fillMaxWidth().background(navColor),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(color = colors.outlineVariant)
            NavigationBar(
                modifier = Modifier.widthIn(max = 576.dp).fillMaxWidth(),
                containerColor = navColor,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            ) {
                JournalTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    val (label, icon) = when (tab) {
                        JournalTab.DASHBOARD -> R.string.nav_dashboard to R.drawable.ic_journal_dashboard
                        JournalTab.CALENDAR -> R.string.nav_calendar to R.drawable.ic_journal_calendar
                        JournalTab.JOURNAL -> R.string.nav_journal to R.drawable.ic_journal_book
                        JournalTab.PSYCHOLOGY -> R.string.nav_psychology to R.drawable.ic_journal_psychology
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { onSelectTab(tab) },
                        enabled = navigationEnabled,
                        icon = { Icon(painterResource(icon), contentDescription = null) },
                        label = {
                            Text(
                                text = stringResource(label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = colors.primaryContainer,
                            selectedIconColor = colors.onPrimaryContainer,
                            selectedTextColor = colors.primary,
                            unselectedIconColor = colors.onSurfaceVariant,
                            unselectedTextColor = colors.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
    }
}
