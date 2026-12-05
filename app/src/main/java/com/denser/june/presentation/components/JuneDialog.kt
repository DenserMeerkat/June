package com.denser.june.presentation.components

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.denser.june.presentation.components.overlay.PaneOverlay
import com.denser.june.presentation.utils.UiUtils
import com.denser.june.presentation.utils.safeHorizontalInsetsPadding

@Composable
fun JuneDialog(
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    PaneOverlay(
        visible = true,
        dismissOnBackPress = properties.dismissOnBackPress,
        onDismiss = onDismissRequest
    ) { isVisible, requestDismiss ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeHorizontalInsetsPadding()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .then(
                            if (properties.dismissOnClickOutside) {
                                Modifier.pointerInput(Unit) {
                                    detectTapGestures { requestDismiss() }
                                }
                            } else {
                                Modifier
                            }
                        )
                )
            }

            AnimatedVisibility(
                visible = isVisible,
                enter = scaleIn(initialScale = 0.92f, animationSpec = tween(200)) +
                    fadeIn(tween(180)),
                exit = scaleOut(targetScale = 0.92f, animationSpec = tween(150)) +
                    fadeOut(tween(150))
            ) {
                Surface(
                    modifier = modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(min = 280.dp, max = UiUtils.DIALOG_MAX_WIDTH)
                        .pointerInput(Unit) { detectTapGestures { } },
                    shape = AlertDialogDefaults.shape,
                    color = AlertDialogDefaults.containerColor,
                    tonalElevation = AlertDialogDefaults.TonalElevation
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp)
                        ) {
                            if (icon != null) {
                                Icon(
                                    painter = painterResource(icon),
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                color = AlertDialogDefaults.titleContentColor
                            )
                        }

                        if (text != null) {
                            CompositionLocalProvider(
                                LocalContentColor provides AlertDialogDefaults.textContentColor
                            ) {
                                ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .padding(bottom = 24.dp)
                                    ) {
                                        text()
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (dismissButton != null) {
                                dismissButton()
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            confirmButton()
                        }
                    }
                }
            }
        }
    }
}
