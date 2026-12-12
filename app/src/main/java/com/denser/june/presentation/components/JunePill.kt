package com.denser.june.presentation.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JunePill(
    modifier: Modifier = Modifier,
    label: String? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    height: Dp = 32.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    borderWidth: Dp = 1.dp,
    labelFontWeight: FontWeight = FontWeight.Medium,
    labelMaxWidth: Dp = Dp.Unspecified,
    contentPadding: PaddingValues = PaddingValues(
        start = if (label == null) 9.dp else 10.dp,
        end = if (label == null) 7.dp else 10.dp
    ),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(6.dp),
    tooltipText: String? = null,
    leadingIcon: Painter? = null,
    leadingIconSize: Dp = 16.dp,
    leadingIconTint: Color = LocalContentColor.current,
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
    trailingIcon: Painter? = null,
    trailingIconDescription: String? = null,
    trailingIconSize: Dp = 14.dp,
    trailingIconTint: Color = contentColor.copy(alpha = 0.75f),
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        PillRowContent(
            label = label,
            labelFontWeight = labelFontWeight,
            labelMaxWidth = labelMaxWidth,
            contentPadding = contentPadding,
            horizontalArrangement = horizontalArrangement,
            leadingIcon = leadingIcon,
            leadingIconSize = leadingIconSize,
            leadingIconTint = leadingIconTint,
            leadingContent = leadingContent,
            trailingIcon = trailingIcon,
            trailingIconDescription = trailingIconDescription,
            trailingIconSize = trailingIconSize,
            trailingIconTint = trailingIconTint,
            trailingIconRotation = 0f,
            trailingContent = trailingContent,
            modifier = Modifier.fillMaxHeight()
        )
    }

    val border = if (borderWidth > 0.dp && borderColor.alpha > 0f) {
        BorderStroke(borderWidth, borderColor)
    } else null

    val surface: @Composable (Modifier) -> Unit = { surfaceModifier ->
        when {
            onLongClick != null -> Surface(
                modifier = surfaceModifier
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
            onClick != null -> Surface(
                onClick = onClick,
                enabled = enabled,
                modifier = surfaceModifier.height(height),
                shape = CircleShape,
                color = containerColor,
                contentColor = contentColor,
                border = border,
                content = content
            )
            else -> Surface(
                modifier = surfaceModifier.height(height),
                shape = CircleShape,
                color = containerColor,
                contentColor = contentColor,
                border = border,
                content = content
            )
        }
    }

    if (tooltipText != null) {
        JuneTooltip(text = tooltipText, modifier = modifier) {
            surface(Modifier)
        }
    } else {
        surface(modifier)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JunePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: Painter? = null,
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
    trailingIcon: Painter? = null,
    trailingIconDescription: String? = null,
    trailingIconRotation: Float = 0f,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    contentPadding: PaddingValues = PaddingValues(
        start = 16.dp,
        end = if (trailingIcon != null) 12.dp else 16.dp
    )
) {
    val haptic = LocalHapticFeedback.current

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        ToggleButton(
            checked = selected,
            onCheckedChange = {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            },
            enabled = enabled,
            shapes = ToggleButtonDefaults.shapes(
                shape = RoundedCornerShape(10.dp),
                pressedShape = RoundedCornerShape(18.dp),
                checkedShape = CircleShape
            ),
            colors = ToggleButtonDefaults.toggleButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                checkedContainerColor = selectedContainerColor,
                checkedContentColor = selectedContentColor
            ),
            contentPadding = contentPadding,
            modifier = modifier
                .height(36.dp)
                .widthIn(min = 48.dp)
        ) {
            PillRowContent(
                label = label,
                labelFontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                labelMaxWidth = Dp.Unspecified,
                contentPadding = PaddingValues(0.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                leadingIcon = leadingIcon,
                leadingIconSize = 18.dp,
                leadingIconTint = LocalContentColor.current,
                leadingContent = leadingContent,
                trailingIcon = trailingIcon,
                trailingIconDescription = trailingIconDescription,
                trailingIconSize = 16.dp,
                trailingIconTint = LocalContentColor.current,
                trailingIconRotation = trailingIconRotation,
                trailingContent = null
            )
        }
    }
}

@Composable
private fun PillRowContent(
    label: String?,
    labelFontWeight: FontWeight,
    labelMaxWidth: Dp,
    contentPadding: PaddingValues,
    horizontalArrangement: Arrangement.Horizontal,
    leadingIcon: Painter?,
    leadingIconSize: Dp,
    leadingIconTint: Color,
    leadingContent: (@Composable RowScope.() -> Unit)?,
    trailingIcon: Painter?,
    trailingIconDescription: String?,
    trailingIconSize: Dp,
    trailingIconTint: Color,
    trailingIconRotation: Float,
    trailingContent: (@Composable RowScope.() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = horizontalArrangement
    ) {
        if (leadingContent != null) {
            leadingContent()
        } else if (leadingIcon != null) {
            Icon(
                painter = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(leadingIconSize),
                tint = leadingIconTint
            )
        }
        if (label != null) {
            Text(
                text = label,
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
        }
        if (trailingContent != null) {
            trailingContent()
        } else if (trailingIcon != null) {
            Icon(
                painter = trailingIcon,
                contentDescription = trailingIconDescription,
                modifier = Modifier
                    .size(trailingIconSize)
                    .then(
                        if (trailingIconRotation != 0f) {
                            Modifier.graphicsLayer { rotationZ = trailingIconRotation }
                        } else {
                            Modifier
                        }
                    ),
                tint = trailingIconTint
            )
        }
    }
}
