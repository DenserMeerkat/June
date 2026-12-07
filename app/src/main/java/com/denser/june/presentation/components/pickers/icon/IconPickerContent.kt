package com.denser.june.presentation.components.pickers.icon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.presentation.components.pickers.*
import com.denser.june.presentation.components.plus.PlusBadge
import com.denser.june.presentation.components.plus.PlusDivider
import kotlinx.coroutines.*

private val IconTileShape = RoundedCornerShape(10.dp)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IconPickerTabContent(
    selectedIconId: String?,
    assets: IconAssets?,
    recentIconIds: List<String>,
    isPlus: Boolean,
    onIconSelect: (String?) -> Unit,
    onRemoveRecentIcon: (String) -> Unit,
    onPlusClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    accentContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    bottomContentPadding: Dp = 80.dp,
    dividerBackgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest
) {
    val recentIcons = remember(recentIconIds, assets) {
        val loaded = assets ?: return@remember emptyList()
        recentIconIds.mapNotNull { loaded.byId[it] }
    }

    val visibleCategories = remember(recentIcons.isNotEmpty()) {
        if (recentIcons.isNotEmpty()) IconCategory.entries
        else IconCategory.entries.filter { it != IconCategory.RECENT }
    }

    var selectedCategoryKey by rememberSaveable { mutableStateOf(IconCategory.ACTIVITIES.key) }
    val categoryScrollState = rememberScrollState()
    val gridState = rememberLazyGridState()

    LaunchedEffect(assets, recentIcons.isEmpty(), selectedCategoryKey) {
        val isUnknown = IconCategory.entries.none { it.key == selectedCategoryKey }
        val isEmptyRecent = assets != null &&
            selectedCategoryKey == IconCategory.RECENT.key &&
            recentIcons.isEmpty()
        if (isUnknown || isEmptyRecent) {
            selectedCategoryKey = IconCategory.ACTIVITIES.key
        }
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    val debouncedQuery = rememberDebouncedQuery(searchQuery, delayMillis = 180L)

    LaunchedEffect(selectedCategoryKey, debouncedQuery) {
        gridState.scrollToItem(0)
    }

    LaunchedEffect(assets) {
        val loaded = assets ?: return@LaunchedEffect
        delay(120L)
        withContext(Dispatchers.Default) {
            loaded.searchCorpus
        }
    }

    val categoryIcons = remember(assets, selectedCategoryKey, recentIcons) {
        val loaded = assets ?: return@remember emptyList()
        if (selectedCategoryKey == IconCategory.RECENT.key) {
            recentIcons
        } else {
            loaded.byCategory[selectedCategoryKey]
                ?: loaded.byCategory[IconCategory.ACTIVITIES.key]
                ?: emptyList()
        }
    }

    val searchResults by produceState<List<BundledIcon>>(
        initialValue = emptyList(),
        assets,
        debouncedQuery
    ) {
        val loaded = assets
        value = if (loaded == null || debouncedQuery.isEmpty()) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                IconCatalog.searchIcons(
                    assets = loaded,
                    rawQuery = debouncedQuery
                )
            }
        }
    }

    val displayedIcons = if (debouncedQuery.isNotEmpty()) searchResults else categoryIcons

    LaunchedEffect(displayedIcons) {
        if (displayedIcons.isNotEmpty()) {
            IconCatalog.prefetchPaths(displayedIcons.take(120))
            if (displayedIcons.size > 120) {
                IconCatalog.prefetchPaths(displayedIcons)
            }
        }
    }

    val currentSelectedIconId by rememberUpdatedState(selectedIconId)
    val currentOnIconSelect by rememberUpdatedState(onIconSelect)
    val currentOnRemoveRecentIcon by rememberUpdatedState(onRemoveRecentIcon)
    val onTileClick = remember<(String) -> Unit> {
        { iconId ->
            currentOnIconSelect(if (iconId == currentSelectedIconId) null else iconId)
        }
    }
    val onTileRemoveFromRecents = remember<(String) -> Unit> {
        { iconId ->
            currentOnRemoveRecentIcon(iconId)
            if (currentSelectedIconId == iconId) currentOnIconSelect(null)
        }
    }

    val isRecentTab = debouncedQuery.isEmpty() && selectedCategoryKey == IconCategory.RECENT.key
    val splitSections = remember(displayedIcons, isPlus, isRecentTab) {
        if (isPlus || isRecentTab) {
            displayedIcons to emptyList()
        } else {
            displayedIcons.partition { it.isStarter }
        }
    }
    val freeSection = splitSections.first
    val plusSection = splitSections.second

    val stagedEntry = remember(selectedIconId, assets) {
        selectedIconId?.let { assets?.byId?.get(it) }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PickerSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder = stringResource(R.string.search),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        if (debouncedQuery.isEmpty()) {
            PickerCategoryBar(
                categories = visibleCategories,
                selectedCategoryKey = selectedCategoryKey,
                categoryKey = { it.key },
                iconRes = { cat, isSelected -> if (isSelected) cat.iconFilledRes else cat.iconRes },
                label = { stringResource(it.labelRes) },
                onCategoryClick = { selectedCategoryKey = it.key },
                scrollState = categoryScrollState
            )
        }

        if (stagedEntry != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stagedEntry.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!isPlus && !stagedEntry.isStarter) {
                    PlusBadge()
                }
            }
        }

        if (assets == null) {
            PickerLoadingBox(modifier = Modifier.weight(1f))
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 44.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                contentPadding = PaddingValues(
                    start = 2.dp,
                    end = 2.dp,
                    top = 6.dp,
                    bottom = bottomContentPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (freeSection.isEmpty() && plusSection.isEmpty()) {
                    item(
                        span = { GridItemSpan(maxLineSpan) },
                        key = "empty_placeholder",
                        contentType = "empty_placeholder"
                    ) {
                        PickerEmptyState(message = stringResource(R.string.no_matches_found))
                    }
                } else {
                    items(
                        items = freeSection,
                        key = { "free_${it.id}" },
                        contentType = { "icon_tile" }
                    ) { icon ->
                        IconTile(
                            icon = icon,
                            selected = icon.id == selectedIconId,
                            accentColor = accentColor,
                            accentContainerColor = accentContainerColor,
                            onClick = onTileClick,
                            onRemoveFromRecents = if (isRecentTab) onTileRemoveFromRecents else null
                        )
                    }

                    if (!isPlus && plusSection.isNotEmpty()) {
                        item(
                            span = { GridItemSpan(maxLineSpan) },
                            key = "plus_divider",
                            contentType = "plus_divider"
                        ) {
                            PlusDivider(
                                backgroundColor = dividerBackgroundColor,
                                onClick = onPlusClick
                            )
                        }
                        items(
                            items = plusSection,
                            key = { "plus_${it.id}" },
                            contentType = { "icon_tile" }
                        ) { icon ->
                            IconTile(
                                icon = icon,
                                selected = icon.id == selectedIconId,
                                accentColor = accentColor,
                                accentContainerColor = accentContainerColor,
                                onClick = onTileClick,
                                onRemoveFromRecents = null
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IconTile(
    icon: BundledIcon,
    selected: Boolean,
    accentColor: Color,
    accentContainerColor: Color,
    onClick: (String) -> Unit,
    onRemoveFromRecents: ((String) -> Unit)? = null
) {
    val paths by produceState(
        initialValue = IconCatalog.getCachedPaths(icon.id),
        icon.id
    ) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                IconCatalog.resolvePaths(icon)
            }
        }
    }
    var showRemoveMenu by remember { mutableStateOf(false) }
    val haptic = if (onRemoveFromRecents != null) LocalHapticFeedback.current else null

    val clickModifier = if (onRemoveFromRecents != null) {
        Modifier.combinedClickable(
            onClick = { onClick(icon.id) },
            onLongClick = {
                haptic?.performHapticFeedback(HapticFeedbackType.LongPress)
                showRemoveMenu = true
            }
        )
    } else {
        Modifier.clickable { onClick(icon.id) }
    }

    val backgroundModifier = if (selected) {
        Modifier
            .background(accentContainerColor, IconTileShape)
            .border(1.5.dp, accentColor, IconTileShape)
    } else {
        Modifier
    }

    val iconTint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(IconTileShape)
            .then(backgroundModifier)
            .then(clickModifier),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(26.dp)
                .semantics {
                    contentDescription = icon.name
                    role = Role.Image
                }
        ) {
            val resolved = paths ?: return@Canvas
            val sx = size.width / 960f
            val sy = size.height / 960f
            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                for (i in resolved.indices) {
                    drawPath(resolved[i], color = iconTint)
                }
            }
        }

        if (showRemoveMenu && onRemoveFromRecents != null) {
            PickerRemoveRecentMenu(
                expanded = true,
                onDismissRequest = { showRemoveMenu = false },
                onRemove = { onRemoveFromRecents(icon.id) }
            )
        }
    }
}
