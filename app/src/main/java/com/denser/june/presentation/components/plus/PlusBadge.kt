package com.denser.june.presentation.components.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import com.denser.june.core.R
import com.denser.june.presentation.components.JuneConnectedItem
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.utils.UiUtils
import com.denser.june.presentation.utils.rememberJuneHaptics

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlusBadge(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    iconSize: Dp = 14.dp,
    shape: Shape = UiUtils.plusShape,
    containerColor: Color = UiUtils.plusContainerColor,
    contentColor: Color = UiUtils.plusContentColor
) {
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.size(size)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(UiUtils.PLUS_ICON_RES),
                contentDescription = stringResource(R.string.june_plus),
                modifier = Modifier.size(iconSize),
                tint = contentColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlusLeadingIconContainer(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    shape: Shape = UiUtils.plusShape,
    containerColor: Color = UiUtils.plusContainerColor,
    contentColor: Color = UiUtils.plusContentColor,
    content: @Composable () -> Unit
) {
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.size(size)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlusDivider(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerLow
) {
    val resolvedLabel = label ?: stringResource(R.string.june_plus)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.clip(CircleShape),
            thickness = 3.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
        Button(
            onClick = onClick,
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.buttonColors(
                containerColor = UiUtils.plusContainerColor,
                contentColor = UiUtils.plusContentColor
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier
                .background(backgroundColor)
                .padding(horizontal = 8.dp)
        ) {
            Icon(
                painter = painterResource(UiUtils.PLUS_ICON_RES),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(text = resolvedLabel, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun PlusFeatureSwitchTile(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showPlusLeading: Boolean = !LocalIsPlus.current,
    defaultStartPadding: Dp = 24.dp
) {
    val haptics = rememberJuneHaptics()
    val handleCheckedChange: (Boolean) -> Unit = { newChecked ->
        haptics.toggle(newChecked)
        onCheckedChange(newChecked)
    }
    JuneConnectedItem(
        title = title,
        shape = CircleShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(
            start = if (showPlusLeading) 16.dp else defaultStartPadding,
            end = 16.dp,
            top = 6.dp,
            bottom = 6.dp
        ),
        modifier = modifier,
        leadingContent = if (showPlusLeading) {
            {
                PlusLeadingIconContainer {
                    Icon(
                        painter = painterResource(UiUtils.PLUS_ICON_RES),
                        contentDescription = null,
                        tint = UiUtils.plusContentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else null,
        onClick = { handleCheckedChange(!checked) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = handleCheckedChange
            )
        }
    )
}
