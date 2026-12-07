package com.denser.june.presentation.screens.home.tags.components

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.tags.TagActionMenuItems
import com.denser.june.presentation.components.tags.TagAvatar
import com.denser.june.presentation.components.tags.TagPill
import com.denser.june.presentation.utils.TagUiUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagDetailTopBar(
    activeTags: List<String>,
    tagMetadataMap: Map<String, Tag>,
    isMultiTagMode: Boolean,
    onNavigateBack: () -> Unit,
    onRemoveActiveTag: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClearFilters: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    JuneTopAppBar(
        type = JuneAppBarType.Small,
        title = {
            AnimatedVisibility(
                visible = isMultiTagMode,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally()
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(end = 8.dp)
                ) {
                    items(activeTags.distinct(), key = { it }) { tagName ->
                        val tagMeta = tagMetadataMap[tagName] ?: Tag(name = tagName)
                        ActiveTagPill(
                            tag = tagMeta,
                            onRemove = { onRemoveActiveTag(tagName) }
                        )
                    }
                }
            }
        },
        navigationIcon = {
            JuneBackButton(onClick = onNavigateBack)
        },
        actions = {
            Box {
                JuneMoreOptionsButton(onClick = { showMenu = true })
                JuneDropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    if (isMultiTagMode) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(R.string.action_remove)) },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.delete_24px),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onClearFilters()
                            }
                        )
                    } else {
                        TagActionMenuItems(
                            onDismiss = { showMenu = false },
                            onEdit = onEdit,
                            onDelete = onDelete
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun ActiveTagPill(
    tag: Tag,
    onRemove: () -> Unit
) {
    Surface(
        onClick = onRemove,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TagAvatar(tag = tag, size = 24.dp)
            Icon(
                painter = painterResource(R.drawable.close_24px),
                contentDescription = stringResource(R.string.action_remove),
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun CoTagActionBar(
    availableTags: List<String>,
    tagMetadataMap: Map<String, Tag>,
    onAddTag: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(availableTags.distinct(), key = { it }) { tagName ->
            val tagMeta = tagMetadataMap[tagName] ?: Tag(name = tagName)
            TagPill(
                tag = tagMeta,
                labelMaxWidth = 120.dp,
                onClick = { onAddTag(tagName) },
                trailingContent = {
                    Icon(
                        painter = painterResource(R.drawable.add_24px),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
    }
}

@Composable
fun TagDetailHeroHeader(
    tag: Tag,
    categorySpec: TagUiUtils.CategoryUiSpec,
    entryCount: Int,
    onAvatarClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onAvatarClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TagAvatar(
            tag = tag,
            size = 84.dp
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = tag.effectiveLabel,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = tag.name,
                style = MaterialTheme.typography.bodyMedium,
                color = categorySpec.color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = pluralStringResource(R.plurals.entries_count, entryCount, entryCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TagDetailEmptyPlaceholder(
    categorySpec: TagUiUtils.CategoryUiSpec,
    isFiltered: Boolean,
    onCreateJournal: () -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    JunePlaceholderPage(
        modifier = modifier,
        icon = R.drawable.auto_stories_off_24px,
        title = stringResource(R.string.no_entries),
        subtitle = stringResource(
            if (isFiltered) R.string.no_entries_filter_desc else R.string.tag_detail_empty_desc
        ),
        action = {
            if (isFiltered) {
                OutlinedButton(
                    onClick = onClearFilters,
                    shape = CircleShape
                ) {
                    Text(stringResource(R.string.clear_filters))
                }
            } else {
                Button(
                    onClick = onCreateJournal,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = categorySpec.containerColor,
                        contentColor = categorySpec.color
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.add_2_24px),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.new_journal))
                }
            }
        }
    )
}
