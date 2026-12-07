package com.denser.june.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun <T> JuneTabbedPanel(
    tabs: List<T>,
    selectedTab: T,
    onTabSelect: (T) -> Unit,
    tabLabel: @Composable (T) -> String,
    tabIcon: @Composable (tab: T, isSelected: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    tabEnabled: (T) -> Boolean = { true },
    showTabIcon: (tab: T, isSelected: Boolean) -> Boolean = { _, isSelected -> isSelected },
    panelShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    floatingBarContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    applyNavigationBarsPadding: Boolean = true,
    floatingBarBottomPadding: Dp = 8.dp,
    floatingBarBaseClearance: Dp = 76.dp,
    content: @Composable (tab: T, bottomClearance: Dp) -> Unit
) {
    val navBottomPadding = if (applyNavigationBarsPadding) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    } else 0.dp
    val bottomClearance = floatingBarBaseClearance + navBottomPadding

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = panelShape,
            color = containerColor
        ) {
            content(selectedTab, bottomClearance)
        }

        JuneFloatingActionBar(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(if (applyNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
                .padding(bottom = floatingBarBottomPadding),
            containerColor = floatingBarContainerColor
        ) {
            tabs.forEach { tab ->
                val isSelected = selectedTab == tab
                val isEnabled = tabEnabled(tab)
                JuneFloatingAction(
                    selected = isSelected,
                    enabled = isEnabled,
                    onClick = { if (isEnabled) onTabSelect(tab) },
                    label = tabLabel(tab),
                    icon = if (showTabIcon(tab, isSelected)) {
                        { tabIcon(tab, isSelected) }
                    } else null
                )
            }
        }
    }
}
