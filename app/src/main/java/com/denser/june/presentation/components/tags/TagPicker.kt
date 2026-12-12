package com.denser.june.presentation.components.tags

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.presentation.components.AdaptiveRowGrid
import com.denser.june.presentation.utils.TagUiUtils

val TagCategoryOrder = listOf(
    TagCategory.People,
    TagCategory.Topics,
    TagCategory.Spaces
)

enum class TagPickerTab(val category: TagCategory? = null) {
    ALL(null),
    PEOPLE(TagCategory.People),
    TOPICS(TagCategory.Topics),
    SPACES(TagCategory.Spaces);

    fun defaultCreateCategory(): TagCategory = category ?: TagCategory.People
}

fun TagCategory.toPickerTab(): TagPickerTab = when (this) {
    TagCategory.People -> TagPickerTab.PEOPLE
    TagCategory.Topics -> TagPickerTab.TOPICS
    TagCategory.Spaces -> TagPickerTab.SPACES
}

@Composable
fun TagPickerSections(
    sections: List<Pair<TagCategory, List<Tag>>>,
    isAllOverview: Boolean,
    showHeaders: Boolean,
    selectedTagNames: Set<String>,
    onToggleTag: (String) -> Unit,
    onCategoryHeaderClick: (TagCategory) -> Unit,
    onCustomizeTag: ((Tag) -> Unit)? = null
) {
    sections.forEach { (category, items) ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (showHeaders) {
                TagPickerSectionHeader(
                    category = category,
                    showChevron = isAllOverview,
                    onClick = if (isAllOverview) {
                        { onCategoryHeaderClick(category) }
                    } else null
                )
            }

            TagPickerSectionContent(
                category = category,
                items = items,
                isAllOverview = isAllOverview,
                selectedTagNames = selectedTagNames,
                onToggleTag = onToggleTag,
                onCustomizeTag = onCustomizeTag
            )
        }
    }
}

@Composable
fun TagPickerSectionHeader(
    category: TagCategory,
    showChevron: Boolean,
    onClick: (() -> Unit)?
) {
    val spec = TagUiUtils.getCategoryUiSpec(category)
    Row(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            painter = painterResource(spec.filledIconRes),
            contentDescription = null,
            tint = spec.color,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = category.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (showChevron) {
            Icon(
                painter = painterResource(R.drawable.chevron_right_24px),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun TagPickerSectionContent(
    category: TagCategory,
    items: List<Tag>,
    isAllOverview: Boolean,
    selectedTagNames: Set<String>,
    onToggleTag: (String) -> Unit,
    onCustomizeTag: ((Tag) -> Unit)? = null
) {
    if (isAllOverview) {
        when (category) {
            TagCategory.People -> PeopleHorizontalRow(
                items = items,
                selectedTagNames = selectedTagNames,
                onToggleTag = onToggleTag,
                onCustomizeTag = onCustomizeTag
            )
            TagCategory.Topics -> TopicsHorizontalStrip(
                items = items,
                selectedTagNames = selectedTagNames,
                onToggleTag = onToggleTag,
                onCustomizeTag = onCustomizeTag
            )
            TagCategory.Spaces -> SpacesHorizontalRow(
                items = items,
                selectedTagNames = selectedTagNames,
                onToggleTag = onToggleTag,
                onCustomizeTag = onCustomizeTag
            )
        }
    } else {
        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            when (category) {
                TagCategory.People -> AdaptiveRowGrid(
                    items = items,
                    key = { it.name },
                    columnsForWidth = { maxWidth -> (maxWidth / 80.dp).toInt().coerceIn(3, 5) }
                ) { person, itemModifier ->
                    SelectablePersonTile(
                        tag = person,
                        isSelected = person.name in selectedTagNames,
                        onToggle = { onToggleTag(person.name) },
                        onCustomize = { onCustomizeTag?.invoke(person) },
                        modifier = itemModifier
                    )
                }
                TagCategory.Topics -> TopicsSelectionFlow(
                    items = items,
                    selectedTagNames = selectedTagNames,
                    onToggleTag = onToggleTag,
                    onCustomizeTag = onCustomizeTag
                )
                TagCategory.Spaces -> AdaptiveRowGrid(
                    items = items,
                    key = { it.name },
                    columnsForWidth = { maxWidth -> if (maxWidth >= 520.dp) 3 else 2 },
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 8.dp
                ) { space, itemModifier ->
                    SelectableSpaceCard(
                        tag = space,
                        isSelected = space.name in selectedTagNames,
                        onToggle = { onToggleTag(space.name) },
                        onCustomize = { onCustomizeTag?.invoke(space) },
                        modifier = itemModifier
                    )
                }
            }
        }
    }
}

@Composable
private fun PeopleHorizontalRow(
    items: List<Tag>,
    selectedTagNames: Set<String>,
    onToggleTag: (String) -> Unit,
    onCustomizeTag: ((Tag) -> Unit)?
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(items, key = { it.name }) { person ->
            SelectablePersonTile(
                tag = person,
                isSelected = person.name in selectedTagNames,
                onToggle = { onToggleTag(person.name) },
                onCustomize = { onCustomizeTag?.invoke(person) },
                modifier = Modifier.width(76.dp)
            )
        }
    }
}

@Composable
private fun TopicsHorizontalStrip(
    items: List<Tag>,
    selectedTagNames: Set<String>,
    onToggleTag: (String) -> Unit,
    onCustomizeTag: ((Tag) -> Unit)?
) {
    if (items.size <= 4) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(items, key = { it.name }) { topic ->
                SelectableTopicPill(
                    topic = topic,
                    isSelected = topic.name in selectedTagNames,
                    onToggle = { onToggleTag(topic.name) },
                    onCustomize = { onCustomizeTag?.invoke(topic) }
                )
            }
        }
    } else {
        LazyHorizontalStaggeredGrid(
            rows = StaggeredGridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalItemSpacing = 8.dp,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            staggeredItems(items, key = { it.name }) { topic ->
                SelectableTopicPill(
                    topic = topic,
                    isSelected = topic.name in selectedTagNames,
                    onToggle = { onToggleTag(topic.name) },
                    onCustomize = { onCustomizeTag?.invoke(topic) }
                )
            }
        }
    }
}

@Composable
private fun SpacesHorizontalRow(
    items: List<Tag>,
    selectedTagNames: Set<String>,
    onToggleTag: (String) -> Unit,
    onCustomizeTag: ((Tag) -> Unit)?
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(items, key = { it.name }) { space ->
            SelectableSpaceCard(
                tag = space,
                isSelected = space.name in selectedTagNames,
                onToggle = { onToggleTag(space.name) },
                onCustomize = { onCustomizeTag?.invoke(space) },
                modifier = Modifier.width(148.dp)
            )
        }
    }
}

@Composable
fun SelectablePersonTile(
    tag: Tag,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onCustomize: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val spec = TagUiUtils.getCategoryUiSpec(tag.category)

    TagPersonTile(
        tag = tag,
        onClick = onToggle,
        onLongClick = onCustomize,
        modifier = modifier,
        avatarSize = 56.dp,
        avatarBorderWidth = if (isSelected) 2.5.dp else 0.dp,
        avatarBorderColor = if (isSelected) spec.color else MaterialTheme.colorScheme.surface,
        clipShape = RoundedCornerShape(16.dp),
        labelStyle = MaterialTheme.typography.labelMedium,
        labelFontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
        labelColor = if (isSelected) spec.color else MaterialTheme.colorScheme.onSurface,
        avatarOverlayContent = if (isSelected) {
            {
                TagSelectionBadge(
                    color = spec.color,
                    contentColor = spec.containerColor,
                    size = 20.dp,
                    iconSize = 12.dp
                )
            }
        } else null
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicsSelectionFlow(
    items: List<Tag>,
    selectedTagNames: Set<String>,
    onToggleTag: (String) -> Unit,
    onCustomizeTag: ((Tag) -> Unit)?
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { topic ->
            key(topic.name) {
                SelectableTopicPill(
                    topic = topic,
                    isSelected = topic.name in selectedTagNames,
                    onToggle = { onToggleTag(topic.name) },
                    onCustomize = { onCustomizeTag?.invoke(topic) }
                )
            }
        }
    }
}

@Composable
fun SelectableTopicPill(
    topic: Tag,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onCustomize: () -> Unit = {}
) {
    val spec = TagUiUtils.getCategoryUiSpec(topic.category)

    TagPill(
        tag = topic,
        height = 36.dp,
        avatarSize = 22.dp,
        onClick = onToggle,
        onLongClick = onCustomize,
        containerColor = if (isSelected) {
            spec.containerColor.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (isSelected) spec.color else MaterialTheme.colorScheme.onSurface,
        borderColor = if (isSelected) spec.color else Color.Transparent,
        borderWidth = if (isSelected) 1.5.dp else 0.dp,
        labelFontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
        trailingIcon = if (isSelected) painterResource(R.drawable.check_24px) else null,
        trailingIconSize = 15.dp,
        trailingIconTint = spec.color
    )
}

@Composable
fun SelectableSpaceCard(
    tag: Tag,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onCustomize: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val spec = TagUiUtils.getCategoryUiSpec(tag.category)

    TagSpaceCard(
        tag = tag,
        onClick = onToggle,
        onLongClick = onCustomize,
        modifier = modifier,
        avatarSize = 44.dp,
        shape = RoundedCornerShape(20.dp),
        containerColor = if (isSelected) {
            spec.containerColor.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (isSelected) BorderStroke(1.5.dp, spec.color) else null,
        labelStyle = MaterialTheme.typography.titleSmall,
        labelFontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
        labelColor = if (isSelected) spec.color else MaterialTheme.colorScheme.onSurface,
        topTrailingContent = if (isSelected) {
            {
                TagSelectionBadge(
                    color = spec.color,
                    contentColor = spec.containerColor,
                    size = 22.dp,
                    iconSize = 14.dp
                )
            }
        } else null
    )
}
