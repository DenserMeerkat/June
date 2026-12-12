package com.denser.june.presentation.screens.editor.components.tags

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.presentation.components.pickers.PickerEmptyState
import com.denser.june.presentation.components.tags.TagCategoryOrder
import com.denser.june.presentation.components.tags.TagPickerSections
import com.denser.june.presentation.components.tags.TagPickerTab

@Composable
internal fun TagLibraryBody(
    selectedTab: TagPickerTab,
    isSearching: Boolean,
    filteredLibrary: List<Tag>,
    selectedTagNames: Set<String>,
    onToggleTag: (String) -> Unit,
    onCustomizeTag: (Tag) -> Unit,
    onCategoryHeaderClick: (TagCategory) -> Unit,
    bottomClearance: Dp,
    modifier: Modifier = Modifier
) {
    val visibleCategories = remember(selectedTab, isSearching) {
        if (isSearching || selectedTab == TagPickerTab.ALL) {
            TagCategoryOrder
        } else {
            listOfNotNull(selectedTab.category)
        }
    }
    val sections = remember(filteredLibrary, visibleCategories) {
        visibleCategories.mapNotNull { category ->
            val items = filteredLibrary.filter { it.category == category }
            if (items.isEmpty()) null else category to items
        }
    }

    if (sections.isEmpty()) {
        val emptyMessage = if (isSearching) {
            stringResource(R.string.no_matches_found)
        } else {
            val label = selectedTab.category?.label ?: stringResource(R.string.tags)
            stringResource(R.string.no_tag_category_yet, label.lowercase())
        }
        val emptyIcon = when {
            isSearching -> R.drawable.search_24px
            selectedTab.category != null -> selectedTab.category.iconRes
            else -> R.drawable.sell_24px
        }
        Box(
            modifier = modifier.padding(bottom = bottomClearance),
            contentAlignment = Alignment.Center
        ) {
            PickerEmptyState(message = emptyMessage, iconRes = emptyIcon)
        }
        return
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(top = if (isSearching) 14.dp else 6.dp, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        TagPickerSections(
            sections = sections,
            isAllOverview = !isSearching && selectedTab == TagPickerTab.ALL,
            showHeaders = isSearching || selectedTab == TagPickerTab.ALL,
            selectedTagNames = selectedTagNames,
            onToggleTag = onToggleTag,
            onCategoryHeaderClick = onCategoryHeaderClick,
            onCustomizeTag = onCustomizeTag
        )
    }
}
