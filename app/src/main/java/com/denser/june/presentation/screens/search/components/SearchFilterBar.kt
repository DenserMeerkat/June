package com.denser.june.presentation.screens.search.components

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.search.*
import com.denser.june.core.utils.formatCompactDateRange
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.tags.TagPill
import com.denser.june.presentation.screens.search.*

@Composable
fun SearchFilterButton(
    activeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = activeCount > 0
    JuneTooltip(text = stringResource(R.string.filter), modifier = modifier) {
        BadgedBox(
            badge = {
                if (isActive) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Text(activeCount.toString())
                    }
                }
            }
        ) {
            FilledIconButton(
                onClick = onClick,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    contentColor = if (isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    }
                )
            ) {
                Icon(
                    painter = painterResource(R.drawable.tune_24px),
                    contentDescription = stringResource(R.string.filter)
                )
            }
        }
    }
}

@Composable
fun SearchFilterStrip(
    suggestions: List<SearchSuggestion>,
    filters: JournalSearchFilters,
    tagMetadataMap: Map<String, Tag>,
    onApplySuggestion: (SearchSuggestion) -> Unit,
    onRemoveFilter: (ActiveFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFilters = remember(filters) { filters.toActiveFilters() }
    val nonTagFilters = remember(activeFilters) {
        activeFilters.filter { it !is ActiveFilter.Tag }
    }
    val tagFilters = remember(activeFilters) {
        activeFilters.filterIsInstance<ActiveFilter.Tag>()
    }
    val isVisible = suggestions.isNotEmpty() || activeFilters.isNotEmpty()

    AnimatedVisibility(
        visible = isVisible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        val addPainter = painterResource(R.drawable.add_24px)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(
                items = suggestions,
                key = {
                    when (it) {
                        is SearchSuggestion.Filter -> "sug_f_${it.type.name}"
                        is SearchSuggestion.Tag -> "sug_t_${it.tagName}"
                        is SearchSuggestion.Emoji -> "sug_e_${it.emoji}"
                    }
                }
            ) { suggestion ->
                when (suggestion) {
                    is SearchSuggestion.Tag -> {
                        val tag = tagMetadataMap[suggestion.tagName] ?: Tag(name = suggestion.tagName)
                        TagPill(
                            tag = tag,
                            labelMaxWidth = 140.dp,
                            onClick = { onApplySuggestion(suggestion) },
                            trailingIcon = addPainter,
                            trailingIconSize = 16.dp
                        )
                    }
                    is SearchSuggestion.Filter -> {
                        JunePill(
                            label = searchToggleLabel(suggestion.type),
                            onClick = { onApplySuggestion(suggestion) },
                            leadingIcon = painterResource(suggestion.type.iconRes()),
                            leadingIconTint = MaterialTheme.colorScheme.primary,
                            trailingIcon = addPainter,
                            trailingIconSize = 16.dp
                        )
                    }
                    is SearchSuggestion.Emoji -> {
                        JunePill(
                            label = suggestion.label,
                            onClick = { onApplySuggestion(suggestion) },
                            leadingContent = { Text(text = suggestion.emoji, fontSize = 15.sp) },
                            trailingIcon = addPainter,
                            trailingIconSize = 16.dp
                        )
                    }
                }
            }

            items(nonTagFilters, key = { it.key }) { chip ->
                SearchChip(
                    filter = chip,
                    tagMetadataMap = tagMetadataMap,
                    showToggleLabel = false,
                    onRemove = { onRemoveFilter(chip) },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    borderWidth = 0.dp
                )
            }

            items(tagFilters, key = { it.key }) { chip ->
                SearchChip(
                    filter = chip,
                    tagMetadataMap = tagMetadataMap,
                    onRemove = { onRemoveFilter(chip) },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    borderWidth = 1.dp
                )
            }
        }
    }
}

@Composable
fun SearchChip(
    filter: ActiveFilter,
    tagMetadataMap: Map<String, Tag>,
    onRemove: () -> Unit,
    showToggleLabel: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderWidth: Dp = 1.dp
) {
    val removePainter = painterResource(R.drawable.close_24px)
    val removeDesc = stringResource(R.string.action_remove)

    if (filter is ActiveFilter.Tag) {
        val tag = tagMetadataMap[filter.tagName] ?: Tag(name = filter.tagName)
        TagPill(
            tag = tag,
            onClick = onRemove,
            containerColor = containerColor,
            contentColor = contentColor,
            borderWidth = borderWidth,
            trailingIcon = removePainter,
            trailingIconDescription = removeDesc
        )
    } else {
        val label = activeFilterLabel(filter)
        val hideLabel = filter is ActiveFilter.Toggle && !showToggleLabel
        JunePill(
            label = if (hideLabel) null else label,
            onClick = onRemove,
            containerColor = containerColor,
            contentColor = contentColor,
            borderWidth = borderWidth,
            tooltipText = if (hideLabel) label else null,
            leadingIcon = if (filter !is ActiveFilter.Emoji) painterResource(activeFilterIconRes(filter)) else null,
            leadingIconSize = if (hideLabel) 16.dp else 15.dp,
            trailingIcon = removePainter,
            trailingIconDescription = removeDesc
        )
    }
}

private fun activeFilterIconRes(filter: ActiveFilter): Int = when (filter) {
    is ActiveFilter.Toggle -> filter.type.iconRes()
    is ActiveFilter.Emoji -> R.drawable.mood_24px
    is ActiveFilter.Tag -> R.drawable.sell_24px
    is ActiveFilter.DateRange -> R.drawable.today_24px
}

@Composable
private fun activeFilterLabel(filter: ActiveFilter): String = when (filter) {
    is ActiveFilter.Toggle -> searchToggleLabel(filter.type)
    is ActiveFilter.Emoji -> filter.emoji
    is ActiveFilter.Tag -> filter.tagName
    is ActiveFilter.DateRange -> when (filter.preset) {
        DatePreset.LAST_7_DAYS -> stringResource(R.string.last_7_days)
        DatePreset.THIS_MONTH -> stringResource(R.string.this_month)
        DatePreset.LAST_30_DAYS -> stringResource(R.string.last_30_days)
        DatePreset.THIS_YEAR -> stringResource(R.string.this_year)
        DatePreset.LAST_YEAR -> stringResource(R.string.last_year)
        DatePreset.CUSTOM, null -> formatCompactDateRange(
            startDateMillis = filter.startDateMillis,
            endDateMillis = filter.endDateMillis,
            fallback = stringResource(R.string.date)
        )
    }
}

internal fun SearchToggle.iconRes(isActive: Boolean = true): Int = when (this) {
    SearchToggle.BOOKMARKED -> if (isActive) R.drawable.bookmark_added_24px_fill else R.drawable.bookmark_24px
    SearchToggle.DRAFT -> R.drawable.edit_24px_fill
    SearchToggle.PHOTOS -> R.drawable.photo_24px
    SearchToggle.VIDEOS -> R.drawable.videocam_24px
    SearchToggle.AUDIO -> R.drawable.mic_24px
    SearchToggle.MUSIC -> R.drawable.music_note_24px
    SearchToggle.LOCATION -> R.drawable.location_on_24px
    SearchToggle.HAS_EMOJI -> R.drawable.mood_24px
    SearchToggle.SYNCED -> R.drawable.cloud_done_24px
    SearchToggle.LOCAL_ONLY -> R.drawable.devices_24px
}

@Composable
internal fun searchToggleLabel(type: SearchToggle): String = when (type) {
    SearchToggle.BOOKMARKED -> stringResource(R.string.bookmarked)
    SearchToggle.DRAFT -> stringResource(R.string.draft)
    SearchToggle.PHOTOS -> stringResource(R.string.photos)
    SearchToggle.VIDEOS -> stringResource(R.string.videos)
    SearchToggle.AUDIO -> stringResource(R.string.audios)
    SearchToggle.MUSIC -> stringResource(R.string.music)
    SearchToggle.LOCATION -> stringResource(R.string.location)
    SearchToggle.HAS_EMOJI -> stringResource(R.string.emoji)
    SearchToggle.SYNCED -> stringResource(R.string.synced)
    SearchToggle.LOCAL_ONLY -> stringResource(R.string.local)
}
