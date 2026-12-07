package com.denser.june.presentation.screens.editor.components.tags

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyHorizontalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.presentation.components.tags.TagPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveTagsRegion(
    activeTags: List<Tag>,
    useFlowLayout: Boolean,
    onRemove: (String) -> Unit,
    onCustomize: (Tag) -> Unit,
    modifier: Modifier = Modifier
) {
    if (useFlowLayout) {
        Box(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            contentAlignment = if (activeTags.isEmpty()) Alignment.Center else Alignment.TopStart
        ) {
            if (activeTags.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_tags_selected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeTags.forEach { tag ->
                        key(tag.name) {
                            ActiveRemovableTagPill(
                                tag = tag,
                                onRemove = { onRemove(tag.name) },
                                onCustomize = { onCustomize(tag) }
                            )
                        }
                    }
                }
            }
        }
    } else {
        Box(
            modifier = modifier
                .padding(top = 2.dp, bottom = 4.dp)
                .height(72.dp),
            contentAlignment = Alignment.Center
        ) {
            if (activeTags.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_tags_selected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            } else {
                LazyHorizontalStaggeredGrid(
                    rows = StaggeredGridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalItemSpacing = 8.dp,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    staggeredItems(activeTags, key = { it.name }) { tag ->
                        ActiveRemovableTagPill(
                            tag = tag,
                            onRemove = { onRemove(tag.name) },
                            onCustomize = { onCustomize(tag) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveRemovableTagPill(
    tag: Tag,
    onRemove: () -> Unit,
    onCustomize: () -> Unit
) {
    TagPill(
        tag = tag,
        onClick = onRemove,
        onLongClick = onCustomize,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        trailingContent = {
            Icon(
                painter = painterResource(R.drawable.close_24px),
                contentDescription = stringResource(R.string.action_remove),
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    )
}
