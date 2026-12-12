package com.denser.june.presentation.screens.editor.components.tags

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.core.utils.TagUtils
import com.denser.june.presentation.components.JuneConnectedButtonGroup
import com.denser.june.presentation.components.pickers.PickerSearchBar
import com.denser.june.presentation.components.tags.TagCategoryOrder
import com.denser.june.presentation.components.tags.TagPickerTab
import com.denser.june.presentation.components.tags.toPickerTab
import com.denser.june.presentation.utils.TagUiUtils

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TagLibraryPanel(
    selectedTab: TagPickerTab,
    onTabSelect: (TagPickerTab) -> Unit,
    query: String,
    cleanQuery: String,
    isSearching: Boolean,
    filteredLibrary: List<Tag>,
    selectedTagNames: Set<String>,
    existingTagNames: Set<String>,
    onQueryChange: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    onCustomizeTag: (Tag) -> Unit,
    onCreateCategory: (TagCategory) -> Unit,
    panelShape: Shape,
    applyNavigationBarsPadding: Boolean,
    modifier: Modifier = Modifier
) {
    val activeCategorySpec = selectedTab.category?.let { TagUiUtils.getCategoryUiSpec(it) }
    val targetCreateContainer = activeCategorySpec?.containerColor ?: MaterialTheme.colorScheme.primary
    val targetCreateContent = activeCategorySpec?.color ?: MaterialTheme.colorScheme.onPrimary

    val createContainerColor by animateColorAsState(
        targetValue = targetCreateContainer,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "tag_new_fab_container"
    )
    val createContentColor by animateColorAsState(
        targetValue = targetCreateContent,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "tag_new_fab_content"
    )

    Surface(
        modifier = modifier,
        shape = panelShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = !isSearching,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                JuneConnectedButtonGroup(
                    options = TagPickerTab.entries,
                    selected = { it == selectedTab },
                    onSelect = onTabSelect,
                    equalWeight = true,
                    label = { tab ->
                        tab.category?.label ?: stringResource(R.string.all)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 16.dp, bottom = 8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    buttonModifier = Modifier.height(36.dp),
                    colors = ToggleButtonDefaults.toggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = activeCategorySpec?.containerColor
                            ?: MaterialTheme.colorScheme.primary,
                        checkedContentColor = activeCategorySpec?.color
                            ?: MaterialTheme.colorScheme.onPrimary
                    )
                )
            }

            TagLibraryBody(
                selectedTab = selectedTab,
                isSearching = isSearching,
                filteredLibrary = filteredLibrary,
                selectedTagNames = selectedTagNames,
                onToggleTag = onToggleTag,
                onCustomizeTag = onCustomizeTag,
                onCategoryHeaderClick = { target -> onTabSelect(target.toPickerTab()) },
                bottomClearance = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            TagLibraryBottomBar(
                query = query,
                cleanQuery = cleanQuery,
                existingTagNames = existingTagNames,
                defaultCreateCategory = selectedTab.defaultCreateCategory(),
                createContainerColor = createContainerColor,
                createContentColor = createContentColor,
                applyNavigationBarsPadding = applyNavigationBarsPadding,
                onQueryChange = onQueryChange,
                onCreateCategory = onCreateCategory
            )
        }
    }
}

@Composable
private fun TagLibraryBottomBar(
    query: String,
    cleanQuery: String,
    existingTagNames: Set<String>,
    defaultCreateCategory: TagCategory,
    createContainerColor: Color,
    createContentColor: Color,
    applyNavigationBarsPadding: Boolean,
    onQueryChange: (String) -> Unit,
    onCreateCategory: (TagCategory) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (applyNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
        ) {
            AnimatedVisibility(
                visible = cleanQuery.isNotBlank(),
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                Column {
                    QuickCreateSuggestionsRow(
                        cleanQuery = cleanQuery,
                        existingTagNames = existingTagNames,
                        onCreateCategory = onCreateCategory
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PickerSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = stringResource(R.string.search_or_create),
                    modifier = Modifier.weight(1f),
                    height = 48.dp,
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )

                FloatingActionButton(
                    onClick = { onCreateCategory(defaultCreateCategory) },
                    shape = MaterialTheme.shapes.large,
                    containerColor = createContainerColor,
                    contentColor = createContentColor,
                    elevation = FloatingActionButtonDefaults.bottomAppBarFabElevation(),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.add_2_24px),
                        contentDescription = stringResource(
                            R.string.new_param,
                            defaultCreateCategory.singularLabel
                        ),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickCreateSuggestionsRow(
    cleanQuery: String,
    existingTagNames: Set<String>,
    onCreateCategory: (TagCategory) -> Unit
) {
    val creatable = remember(cleanQuery, existingTagNames) {
        TagCategoryOrder.mapNotNull { category ->
            val canonical = TagUtils.buildCanonicalName(cleanQuery, category) ?: return@mapNotNull null
            val exists = existingTagNames.any { it.equals(canonical, ignoreCase = true) }
            if (exists) null else category to canonical
        }
    }
    if (creatable.isEmpty()) return

    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(creatable, key = { it.second }) { (category, canonical) ->
            val spec = TagUiUtils.getCategoryUiSpec(category)
            Surface(
                shape = CircleShape,
                color = spec.containerColor,
                contentColor = spec.color,
                modifier = Modifier
                    .height(30.dp)
                    .clip(CircleShape)
                    .clickable { onCreateCategory(category) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        painter = painterResource(spec.filledIconRes),
                        contentDescription = category.singularLabel,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = canonical,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
