package com.denser.june.presentation.screens.editor.components.tags

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.presentation.components.JuneChipGroup
import com.denser.june.presentation.components.tags.TagPill

@Composable
internal fun ActiveTagsRegion(
    activeTags: List<Tag>,
    useFlowLayout: Boolean,
    onRemove: (String) -> Unit,
    onCustomize: (Tag) -> Unit,
    modifier: Modifier = Modifier
) {
    JuneChipGroup(
        items = activeTags,
        key = { it.name },
        emptyText = stringResource(R.string.no_tags_selected),
        useFlowLayout = useFlowLayout,
        modifier = modifier
    ) { tag ->
        TagPill(
            tag = tag,
            onClick = { onRemove(tag.name) },
            onLongClick = { onCustomize(tag) },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            trailingIcon = painterResource(R.drawable.close_24px),
            trailingIconDescription = stringResource(R.string.action_remove)
        )
    }
}
