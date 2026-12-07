package com.denser.june.presentation.components.font

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import com.denser.june.core.R
import com.denser.june.core.domain.model.FontVariationConfig
import com.denser.june.core.utils.FontUtils
import com.denser.june.presentation.components.JuneTabbedPanel
import com.denser.june.presentation.components.plus.PlusLeadingIconContainer
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.utils.UiUtils

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FontPanel(
    selectedFontName: String?,
    currentVariation: FontVariationConfig?,
    onFontSelect: (String?) -> Unit,
    onVariationChange: (FontVariationConfig?) -> Unit,
    modifier: Modifier = Modifier,
    showAppDefault: Boolean = false,
    contentHeight: Dp = 380.dp,
    initialTab: FontTab = FontTab.FONTS
) {
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val totalHeight = contentHeight + 16.dp + navBottomPadding
    val isPlus = LocalIsPlus.current

    val isVariableFont = FontUtils.isVariableFont(selectedFontName)

    LaunchedEffect(isVariableFont) {
        if (!isVariableFont && selectedTab == FontTab.STYLE) {
            selectedTab = FontTab.FONTS
        }
    }

    JuneTabbedPanel(
        tabs = FontTab.entries,
        selectedTab = selectedTab,
        onTabSelect = { selectedTab = it },
        tabEnabled = { tab -> tab == FontTab.FONTS || isVariableFont },
        showTabIcon = { tab, isSelected -> (tab == FontTab.STYLE && !isPlus) || isSelected },
        tabLabel = { tab ->
            when (tab) {
                FontTab.FONTS -> stringResource(R.string.fonts)
                FontTab.STYLE -> stringResource(R.string.style)
            }
        },
        tabIcon = { tab, _ ->
            val iconRes = when (tab) {
                FontTab.FONTS -> R.drawable.format_size_24px
                FontTab.STYLE -> R.drawable.tune_24px
            }
            if (tab == FontTab.STYLE && !isPlus) {
                PlusLeadingIconContainer(size = 24.dp) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = UiUtils.plusContentColor
                    )
                }
            } else {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        },
        floatingBarBottomPadding = 8.dp,
        floatingBarBaseClearance = 64.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
    ) { tab, bottomClearance ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp)
        ) {
            when (tab) {
                FontTab.FONTS -> {
                    FontListTab(
                        selectedFontName = selectedFontName,
                        onFontSelect = onFontSelect,
                        showAppDefault = showAppDefault,
                        modifier = Modifier.fillMaxSize(),
                        bottomPadding = bottomClearance
                    )
                }
                FontTab.STYLE -> {
                    FontAxesTab(
                        fontName = selectedFontName ?: "",
                        currentVariation = currentVariation,
                        onVariationChange = onVariationChange,
                        modifier = Modifier.fillMaxSize(),
                        bottomPadding = bottomClearance
                    )
                }
            }
        }
    }
}

