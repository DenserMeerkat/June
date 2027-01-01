package com.denser.june.presentation.screens.editor.components

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.tags.*
import com.denser.june.presentation.utils.rememberJuneHaptics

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
    suggestedTags: List<Tag> = emptyList(),
    onTagSuggestionClick: ((String) -> Unit)? = null,
    isReadMode: Boolean = false,
    showEmoji: Boolean = true,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val resolvedTags = rememberResolvedTags(tags, availableTags)
    val interactive = enabled && !isReadMode
    val haptics = rememberJuneHaptics()
    val visibleSuggestions = if (interactive && onTagSuggestionClick != null) suggestedTags else emptyList()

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
            visible = resolvedTags.isNotEmpty() || visibleSuggestions.isNotEmpty(),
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
                chipContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                trailingContent = if (visibleSuggestions.isNotEmpty()) {
                    {
                        val dashColor = MaterialTheme.colorScheme.outlineVariant
                        visibleSuggestions.forEach { tag ->
                            JunePill(
                                label = tag.name,
                                enabled = interactive,
                                height = 32.dp,
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                borderWidth = 0.dp,
                                contentPadding = PaddingValues(start = 8.dp, end = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                leadingIcon = painterResource(R.drawable.add_24px),
                                leadingIconSize = 15.dp,
                                leadingIconTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                tooltipText = stringResource(R.string.add_tag),
                                onClick = {
                                    haptics.tick()
                                    onTagSuggestionClick?.invoke(tag.name)
                                },
                                modifier = Modifier.drawBehind {
                                    val strokePx = 1.dp.toPx()
                                    val inset = strokePx / 2f
                                    val radius = (size.height - strokePx) / 2f
                                    drawRoundRect(
                                        color = dashColor,
                                        topLeft = Offset(inset, inset),
                                        size = Size(size.width - strokePx, size.height - strokePx),
                                        cornerRadius = CornerRadius(radius, radius),
                                        style = Stroke(
                                            width = strokePx,
                                            pathEffect = PathEffect.dashPathEffect(
                                                floatArrayOf(4.dp.toPx(), 3.dp.toPx())
                                            )
                                        )
                                    )
                                }
                            )
                        }
                    }
                } else null
            )
        }
    }
}
