package com.denser.june.presentation.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JuneSelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: Painter? = null,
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
            if (leadingIcon != null) {
                Icon(
                    painter = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
            if (trailingIcon != null) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    painter = trailingIcon,
                    contentDescription = trailingIconDescription,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = trailingIconRotation }
                )
            }
        }
    }
}
