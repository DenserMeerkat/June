package com.denser.june.presentation.screens.editor.components

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.tags.*

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditorMetadataBar(
    emoji: String?,
    formattedDate: String?,
    compactFormattedDate: String? = null,
    formattedTime: String?,
    tags: List<String>,
    availableTags: List<Tag>,
    onEmojiClick: (() -> Unit)? = null,
    onDatePickerOpen: () -> Unit,
    onTimePickerOpen: () -> Unit,
    onTagsClick: () -> Unit,
    onTagClick: ((Tag) -> Unit)? = null,
    isReadMode: Boolean = false,
    showEmoji: Boolean = true,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val resolvedTags = rememberResolvedTags(tags, availableTags)
    val interactive = enabled && !isReadMode

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            val isNarrow = maxWidth < 380.dp
            val displayDate = if (isNarrow && compactFormattedDate != null) compactFormattedDate else formattedDate
            val buttonHeight = 32.dp
            val iconWidth = if (isNarrow) 34.dp else 38.dp

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val dateBg = MaterialTheme.colorScheme.surfaceContainerLow
                val dateFg = MaterialTheme.colorScheme.onSurfaceVariant
                JuneConnectedActionBar(
                    actions = listOf(
                        ConnectedBarAction(
                            label = displayDate,
                            enabled = interactive,
                            onClick = onDatePickerOpen
                        ),
                        ConnectedBarAction(
                            iconRes = if (formattedTime == null) R.drawable.schedule_24px else null,
                            label = formattedTime,
                            contentDescriptionRes = R.string.pick_time,
                            enabled = interactive,
                            onClick = onTimePickerOpen
                        )
                    ),
                    containerColor = dateBg,
                    checkedContainerColor = dateBg,
                    contentColor = dateFg,
                    disabledContainerColor = dateBg,
                    disabledContentColor = dateFg,
                    buttonHeight = buttonHeight,
                    iconOnlyWidth = iconWidth
                )

                Spacer(modifier = Modifier.weight(1f))

                if (showEmoji && (!isReadMode || emoji != null)) {
                    EditorEmojiPill(
                        emoji = emoji,
                        isReadMode = isReadMode,
                        enabled = enabled,
                        onClick = onEmojiClick
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = resolvedTags.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            TagStrip(
                tags = resolvedTags,
                enabled = enabled,
                onTagClick = onTagClick,
                onLongClick = if (isReadMode) null else onTagsClick,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                avatarBorderColor = MaterialTheme.colorScheme.surface,
                chipContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        }
    }
}
