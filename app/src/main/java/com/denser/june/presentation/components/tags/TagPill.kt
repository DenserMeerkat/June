package com.denser.june.presentation.components.tags

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.domain.model.Tag

@Composable
fun rememberResolvedTags(
    tagNames: List<String>,
    availableTags: List<Tag>
): List<Tag> = remember(tagNames, availableTags) {
    val byName = availableTags.associateBy { it.name }
    tagNames.map { byName[it] ?: Tag(name = it) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TagPill(
    tag: Tag,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    height: Dp = 32.dp,
    avatarSize: Dp = 20.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    borderWidth: Dp = 1.dp,
    labelFontWeight: FontWeight = FontWeight.Medium,
    labelMaxWidth: Dp = Dp.Unspecified,
    contentPadding: PaddingValues = PaddingValues(start = 6.dp, end = 10.dp),
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TagAvatar(tag = tag, size = avatarSize)
            Text(
                text = tag.effectiveLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = labelFontWeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (labelMaxWidth != Dp.Unspecified) {
                    Modifier.widthIn(max = labelMaxWidth)
                } else {
                    Modifier
                }
            )
            trailingContent?.invoke(this)
        }
    }

    val border = if (borderWidth > 0.dp && borderColor.alpha > 0f) {
        BorderStroke(borderWidth, borderColor)
    } else null

    if (onLongClick != null) {
        Surface(
            modifier = modifier
                .height(height)
                .clip(CircleShape)
                .combinedClickable(
                    enabled = enabled,
                    onClick = { onClick?.invoke() },
                    onLongClick = onLongClick
                ),
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            content = content
        )
    } else if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(height),
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            content = content
        )
    } else {
        Surface(
            modifier = modifier.height(height),
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            content = content
        )
    }
}
