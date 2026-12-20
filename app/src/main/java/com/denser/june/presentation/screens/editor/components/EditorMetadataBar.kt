package com.denser.june.presentation.screens.editor.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.tags.TagStrip
import com.denser.june.presentation.components.tags.rememberResolvedTags

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditorMetadataBar(
    emoji: String?,
    formattedDate: String?,
    compactFormattedDate: String? = null,
    formattedTime: String?,
    tags: List<String>,
    availableTags: List<Tag>,
    onEmojiClick: () -> Unit,
    onDatePickerOpen: () -> Unit,
    onTimePickerOpen: () -> Unit,
    onTagsClick: () -> Unit,
    suggestedTags: List<String> = emptyList(),
    onTagSuggestionClick: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val resolvedTags = rememberResolvedTags(tags, availableTags)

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
                JuneConnectedActionBar(
                    actions = listOf(
                        ConnectedBarAction(
                            label = displayDate,
                            enabled = enabled,
                            onClick = onDatePickerOpen
                        ),
                        ConnectedBarAction(
                            iconRes = if (formattedTime == null) R.drawable.schedule_24px else null,
                            label = formattedTime,
                            contentDescriptionRes = R.string.time_format,
                            enabled = enabled,
                            onClick = onTimePickerOpen
                        )
                    ),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    checkedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    buttonHeight = buttonHeight,
                    iconOnlyWidth = iconWidth
                )

                Spacer(modifier = Modifier.weight(1f))

                JuneConnectedActionBar(
                    actions = listOf(
                        ConnectedBarAction(
                            iconRes = if (emoji == null) R.drawable.mood_24px else null,
                            customContent = if (emoji != null) {
                                { Text(text = emoji, fontSize = 16.sp) }
                            } else null,
                            contentDescriptionRes = R.string.add_emoji,
                            enabled = enabled,
                            onClick = onEmojiClick,
                            isActive = emoji != null,
                            activeContainerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f),
                            activeContentColor = MaterialTheme.colorScheme.tertiary
                        ),
                        ConnectedBarAction(
                            iconRes = if (resolvedTags.isEmpty()) R.drawable.sell_24px else R.drawable.sell_24px_fill,
                            contentDescriptionRes = R.string.tags,
                            enabled = enabled,
                            onClick = onTagsClick,
                            isActive = resolvedTags.isNotEmpty(),
                            activeContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                            activeContentColor = MaterialTheme.colorScheme.secondary
                        )
                    ),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    buttonHeight = buttonHeight,
                    iconOnlyWidth = iconWidth
                )
            }
        }

        AnimatedVisibility(
            visible = resolvedTags.isNotEmpty() || suggestedTags.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            TagStrip(
                tags = resolvedTags,
                suggestedTags = suggestedTags,
                onSuggestionClick = onTagSuggestionClick,
                enabled = enabled,
                onLongClick = onTagsClick,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                avatarBorderColor = MaterialTheme.colorScheme.surface,
                chipContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        }
    }
}
