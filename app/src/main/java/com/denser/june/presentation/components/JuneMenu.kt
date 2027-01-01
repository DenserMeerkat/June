package com.denser.june.presentation.components

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.PopupProperties
import com.denser.june.presentation.utils.rememberJuneHaptics

val JuneMenuShape = RoundedCornerShape(24.dp)
val JuneMenuItemShape = RoundedCornerShape(16.dp)

@Composable
fun JuneDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    shape: Shape = JuneMenuShape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation: Dp = 3.dp,
    shadowElevation: Dp = 3.dp,
    border: BorderStroke? = null,
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.padding(horizontal = 8.dp),
        offset = offset,
        shape = shape,
        containerColor = containerColor,
        tonalElevation = tonalElevation,
        shadowElevation = shadowElevation,
        border = border,
        properties = properties,
        content = content
    )
}

@Composable
fun JuneDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = JuneMenuItemShape,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    colors: MenuItemColors = MenuDefaults.itemColors(),
    contentPadding: PaddingValues = MenuDefaults.DropdownMenuItemContentPadding,
    interactionSource: MutableInteractionSource? = null,
) {
    DropdownMenuItem(
        text = text,
        onClick = onClick,
        modifier = modifier.clip(shape),
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        enabled = enabled,
        colors = colors,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
    )
}

@Composable
fun ContextMenuBox(
    modifier: Modifier = Modifier,
    captureTouch: Boolean = true,
    overlayTouch: Boolean = true,
    onTap: (() -> Unit)? = null,
    menuEnabled: Boolean = true,
    onLongPressFallback: (() -> Unit)? = null,
    menuContent: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val haptics = rememberJuneHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    var showMenu by remember { mutableStateOf(false) }
    var pressOffset by remember { mutableStateOf(DpOffset.Zero) }
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnLongPressFallback by rememberUpdatedState(onLongPressFallback)

    val touchModifier = if (captureTouch) {
        Modifier
            .indication(interactionSource, LocalIndication.current)
            .pointerInput(menuEnabled) {
                detectTapGestures(
                    onTap = { latestOnTap?.invoke() },
                    onLongPress = { offset ->
                        if (menuEnabled) {
                            haptics.longPress()
                            pressOffset = DpOffset(offset.x.toDp(), offset.y.toDp())
                            showMenu = true
                        } else if (latestOnLongPressFallback != null) {
                            haptics.longPress()
                            latestOnLongPressFallback?.invoke()
                        }
                    },
                    onPress = { offset ->
                        val press = PressInteraction.Press(offset)
                        interactionSource.emit(press)
                        tryAwaitRelease()
                        interactionSource.emit(PressInteraction.Release(press))
                    }
                )
            }
    } else {
        Modifier
    }

    Box(modifier = if (!overlayTouch) modifier.then(touchModifier) else modifier) {
        content()
        if (overlayTouch && captureTouch) {
            Box(modifier = Modifier.fillMaxSize().then(touchModifier))
        }
        if (showMenu && menuEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .wrapContentSize(align = Alignment.TopStart)
                    .offset(x = pressOffset.x, y = pressOffset.y)
                    .size(1.dp)
            ) {
                JuneDropdownMenu(
                    modifier = Modifier.defaultMinSize(minWidth = 180.dp),
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                ) {
                    menuContent { showMenu = false }
                }
            }
        }
    }
}
