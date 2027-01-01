package com.denser.june.presentation.screens.editor.components

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import com.denser.june.core.R
import com.denser.june.presentation.components.*
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.screens.editor.*
import com.denser.june.presentation.utils.UiUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditorTopAppBar(
    state: EditorState,
    activeStylePanel: EditorStylePanel?,
    showCloseButton: Boolean,
    onCloseClick: () -> Unit,
    onOptionsClick: () -> Unit,
    onSaveClick: () -> Unit,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val isPlus = LocalIsPlus.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val surfaceColor = MaterialTheme.colorScheme.surface
    val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fastSpatialOffset = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val iconColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to surfaceColor,
                    0.38f to surfaceColor,
                    1f to Color.Transparent
                )
            )
            .padding(bottom = 16.dp)
    ) {
        JuneTopAppBar(
            title = {},
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            ),
            navigationIcon = {
                if (showCloseButton) {
                    JuneCloseButton(
                        onClick = onCloseClick,
                        colors = iconColors
                    )
                }
            },
            actions = {
                when {
                    activeStylePanel != null -> {
                        val isFont = activeStylePanel == EditorStylePanel.Font
                        StyleModeActions(
                            isDirty = if (isFont) state.isFontDirty else state.isThemeDirty,
                            resetContentDescriptionRes = if (isFont) R.string.reset_font else R.string.reset_theme,
                            iconColors = iconColors,
                            onReset = {
                                if (isFont) {
                                    onAction(EditorAction.SetJournalFont(state.initialFont, state.initialFontVariation))
                                } else {
                                    onAction(EditorAction.SetJournalTheme(state.initialTheme))
                                }
                            },
                            onDone = onCloseClick
                        )
                    }
                    state.isReadMode -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!state.isDeleted) {
                                val bookmarkDesc = stringResource(
                                    if (state.isBookmarked) R.string.remove_bookmark else R.string.bookmark
                                )
                                JuneTooltip(text = bookmarkDesc) {
                                    FilledIconButton(
                                        onClick = { onAction(EditorAction.ToggleBookmark) },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = if (state.isBookmarked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                            contentColor = if (state.isBookmarked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    ) {
                                        Icon(
                                            painterResource(if (state.isBookmarked) R.drawable.bookmark_added_24px_fill else R.drawable.bookmark_24px),
                                            contentDescription = bookmarkDesc
                                        )
                                    }
                                }
                            }
                            JuneMoreOptionsButton(
                                onClick = onOptionsClick,
                                colors = iconColors
                            )
                        }
                    }
                    else -> {
                        val slideDir = if (isRtl) -1 else 1
                        val originX = if (isRtl) 0f else 1f
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnimatedVisibility(
                                visible = state.showSaveButton,
                                enter = fadeIn(fastEffects) +
                                    scaleIn(fastSpatial, initialScale = 0.82f, transformOrigin = TransformOrigin(originX, 0.5f)) +
                                    slideInHorizontally(fastSpatialOffset) { slideDir * it / 3 },
                                exit = fadeOut(fastEffects) +
                                    scaleOut(fastSpatial, targetScale = 0.82f, transformOrigin = TransformOrigin(originX, 0.5f)) +
                                    slideOutHorizontally(fastSpatialOffset) { slideDir * it / 3 }
                            ) {
                                Button(
                                    enabled = !state.isLoading,
                                    onClick = onSaveClick,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier.height(40.dp)
                                ) {
                                    if (state.isPlusStylingActive && !isPlus) {
                                        Icon(
                                            painter = painterResource(UiUtils.PLUS_ICON_RES),
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = stringResource(R.string.action_save),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            AnimatedContent(
                                targetState = state.showEditDoneButton,
                                transitionSpec = {
                                    (fadeIn(fastEffects) + scaleIn(fastSpatial, initialScale = 0.92f)) togetherWith
                                        (fadeOut(fastEffects) + scaleOut(fastSpatial, targetScale = 0.92f))
                                },
                                label = "editorTopRightAction"
                            ) { showDone ->
                                if (showDone) {
                                    OutlinedButton(
                                        onClick = { onAction(EditorAction.ExitEditToRead) },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                        modifier = Modifier.height(40.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.check_24px),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.action_done),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                } else {
                                    EditorUndoRedoBar(
                                        canUndo = state.canUndo,
                                        canRedo = state.canRedo,
                                        onUndoClick = { onAction(EditorAction.Undo) },
                                        onRedoClick = { onAction(EditorAction.Redo) }
                                    )
                                }
                            }

                            JuneMoreOptionsButton(
                                onClick = onOptionsClick,
                                colors = iconColors
                            )
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun StyleModeActions(
    isDirty: Boolean,
    resetContentDescriptionRes: Int,
    iconColors: IconButtonColors,
    onReset: () -> Unit,
    onDone: () -> Unit
) {
    if (isDirty) {
        val resetDesc = stringResource(resetContentDescriptionRes)
        JuneTooltip(text = resetDesc) {
            FilledIconButton(onClick = onReset, colors = iconColors) {
                Icon(painterResource(R.drawable.replay_24px), resetDesc)
            }
        }
    }
    val doneDesc = stringResource(R.string.action_done)
    JuneTooltip(text = doneDesc) {
        FilledIconButton(
            onClick = onDone,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(painterResource(R.drawable.check_24px), doneDesc)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EditorUndoRedoBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndoClick: () -> Unit,
    onRedoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    JuneConnectedActionBar(
        modifier = modifier,
        actions = listOf(
            ConnectedBarAction(
                iconRes = R.drawable.undo_24px,
                contentDescriptionRes = R.string.action_undo,
                enabled = canUndo,
                onClick = onUndoClick
            ),
            ConnectedBarAction(
                iconRes = R.drawable.redo_24px,
                contentDescriptionRes = R.string.action_redo,
                enabled = canRedo,
                onClick = onRedoClick
            )
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
        buttonHeight = 40.dp,
        iconOnlyWidth = 48.dp,
        iconSize = 20.dp
    )
}
