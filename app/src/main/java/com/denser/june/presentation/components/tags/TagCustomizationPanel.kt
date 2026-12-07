package com.denser.june.presentation.components.tags

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.TagShape
import com.denser.june.presentation.components.JuneTabbedPanel
import com.denser.june.presentation.components.pickers.icon.IconAssets
import com.denser.june.presentation.components.pickers.icon.IconPickerTabContent
import com.denser.june.presentation.components.pickers.shape.ShapePickerGrid

@Composable
fun TagCustomizationPanel(
    activeTab: TagEditorTab,
    onTabSelect: (TagEditorTab) -> Unit,
    selectedShape: TagShape,
    onShapeSelect: (TagShape) -> Unit,
    selectedIconId: String?,
    onIconSelect: (String?) -> Unit,
    iconAssets: IconAssets?,
    recentIconIds: List<String>,
    onRemoveRecentIcon: (String) -> Unit,
    accentColor: Color,
    accentContainerColor: Color,
    isPlus: Boolean,
    onPlusClick: () -> Unit,
    panelShape: Shape,
    applyNavigationBarsPadding: Boolean,
    modifier: Modifier = Modifier
) {
    val panelBackground = MaterialTheme.colorScheme.surfaceContainerLowest

    JuneTabbedPanel(
        tabs = TagEditorTab.entries,
        selectedTab = activeTab,
        onTabSelect = onTabSelect,
        tabLabel = { tab ->
            when (tab) {
                TagEditorTab.SHAPE -> stringResource(R.string.shape)
                TagEditorTab.ICON -> stringResource(R.string.icon)
            }
        },
        tabIcon = { tab, _ ->
            val iconRes = when (tab) {
                TagEditorTab.SHAPE -> R.drawable.category_24px
                TagEditorTab.ICON -> R.drawable.mood_24px
            }
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        },
        panelShape = panelShape,
        containerColor = panelBackground,
        applyNavigationBarsPadding = applyNavigationBarsPadding,
        floatingBarBottomPadding = 12.dp,
        modifier = modifier
    ) { tab, bottomClearance ->
        when (tab) {
            TagEditorTab.SHAPE -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = 16.dp, bottom = bottomClearance)
                ) {
                    ShapePickerGrid(
                        selectedShape = selectedShape,
                        isPlus = isPlus,
                        dividerBackgroundColor = panelBackground,
                        onShapeSelect = onShapeSelect,
                        onPlusClick = onPlusClick
                    )
                }
            }
            TagEditorTab.ICON -> {
                IconPickerTabContent(
                    selectedIconId = selectedIconId,
                    assets = iconAssets,
                    recentIconIds = recentIconIds,
                    isPlus = isPlus,
                    accentColor = accentColor,
                    accentContainerColor = accentContainerColor,
                    onIconSelect = onIconSelect,
                    onRemoveRecentIcon = onRemoveRecentIcon,
                    onPlusClick = onPlusClick,
                    bottomContentPadding = bottomClearance,
                    dividerBackgroundColor = panelBackground,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 14.dp)
                )
            }
        }
    }
}
