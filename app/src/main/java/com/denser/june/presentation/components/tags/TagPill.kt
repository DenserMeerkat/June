package com.denser.june.presentation.components.tags

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.domain.model.Tag
import com.denser.june.presentation.components.JunePill

@Composable
fun rememberResolvedTags(
    tagNames: List<String>,
    availableTags: List<Tag>
): List<Tag> = remember(tagNames, availableTags) {
    val byName = availableTags.associateBy { it.name }
    tagNames.map { byName[it] ?: Tag(name = it) }
}

@Composable
fun TagPill(
    tag: Tag,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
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
    contentPadding: PaddingValues = PaddingValues(
        start = if (showLabel) 6.dp else 4.dp,
        end = if (showLabel) 10.dp else 8.dp
    ),
    tooltipText: String? = null,
    trailingIcon: Painter? = null,
    trailingIconDescription: String? = null,
    trailingIconSize: Dp = 14.dp,
    trailingIconTint: Color = contentColor.copy(alpha = 0.75f),
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    JunePill(
        modifier = modifier,
        label = if (showLabel) tag.effectiveLabel else null,
        onClick = onClick,
        onLongClick = onLongClick,
        enabled = enabled,
        height = height,
        containerColor = containerColor,
        contentColor = contentColor,
        borderColor = borderColor,
        borderWidth = borderWidth,
        labelFontWeight = labelFontWeight,
        labelMaxWidth = labelMaxWidth,
        contentPadding = contentPadding,
        tooltipText = tooltipText,
        leadingContent = { TagAvatar(tag = tag, size = avatarSize) },
        trailingIcon = trailingIcon,
        trailingIconDescription = trailingIconDescription,
        trailingIconSize = trailingIconSize,
        trailingIconTint = trailingIconTint,
        trailingContent = trailingContent
    )
}
