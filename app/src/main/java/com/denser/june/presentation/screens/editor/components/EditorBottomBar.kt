package com.denser.june.presentation.screens.editor.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import com.denser.hyphen.state.HyphenTextState
import com.denser.june.core.R
import com.denser.june.presentation.components.*
import com.denser.june.presentation.screens.editor.*
import com.denser.june.presentation.screens.editor.components.toolbar.*
import com.denser.june.presentation.utils.rememberJuneHaptics

private enum class BottomBarMode { Idle, Typing }
private enum class TypingSubMode { Format, Tools, Tags }

private val BarHeight = 52.dp
private val PillRadius = 26.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditorBottomBar(
    state: EditorState,
    hyphenState: HyphenTextState,
    isCustomizing: Boolean,
    isImeVisible: Boolean,
    isImeDocked: Boolean,
    isBodyFocused: Boolean,
    showAddItemSheet: Boolean,
    onAttachClick: () -> Unit,
    onTagsClick: () -> Unit,
    onStyleClick: (EditorStylePanel) -> Unit,
    onEditToolbarClick: () -> Unit,
    onHideKeyboard: () -> Unit,
    onTagSelect: (String) -> Unit,
    onFormatAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberJuneHaptics()
    val density = LocalDensity.current
    val isReadMode = state.isReadMode
    val activeTrigger = hyphenState.activeTrigger
    val triggerPrefix = activeTrigger?.config?.trigger
    val isTagMode = triggerPrefix == "@" || triggerPrefix == "#"
    var showToolsWhileTyping by remember { mutableStateOf(false) }

    LaunchedEffect(isImeVisible, isBodyFocused, isTagMode) {
        if (!isImeVisible || !isBodyFocused || isTagMode) {
            showToolsWhileTyping = false
        }
    }

    val imeInsets = WindowInsets.ime
    val navInsets = WindowInsets.navigationBars
    val navBottom = with(density) { navInsets.getBottom(this).toDp() }
    val dockThresholdPx = with(density) { 64.dp.toPx() }
    val floatingMarginPx = with(density) { 16.dp.toPx() }

    val defaultSpatial = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
    val defaultSpatialSize = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val defaultSpatialOffset = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fastSpatialOffset = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()

    val cornerRadius by animateDpAsState(if (isImeDocked) 0.dp else PillRadius, defaultSpatial, label = "barRadius")
    val horizPad by animateDpAsState(if (isImeDocked) 0.dp else 16.dp, defaultSpatial, label = "barHorizPad")
    val shadowElev by animateDpAsState(if (isImeDocked) 0.dp else 8.dp, defaultSpatial, label = "barShadow")
    val safeCornerRadius = cornerRadius.coerceAtLeast(0.dp)
    val safeHorizPad = horizPad.coerceAtLeast(0.dp)
    val safeShadowElev = shadowElev.coerceAtLeast(0.dp)
    val barBg by animateColorAsState(
        targetValue = if (isImeDocked) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = colorSpec,
        label = "barBg"
    )
    val dockBackdropAlpha by animateFloatAsState(if (isImeDocked) 1f else 0f, fastEffects, label = "dockBackdropAlpha")
    val scrimAlpha by animateFloatAsState(
        targetValue = when {
            isCustomizing || isImeDocked -> 0f
            isReadMode && !state.showBottomEntryNav -> 0.65f
            isReadMode -> 0.9f
            else -> 1f
        },
        animationSpec = fastEffects,
        label = "bottomScrimAlpha"
    )

    val barMode = if (isImeDocked || isTagMode) BottomBarMode.Typing else BottomBarMode.Idle
    val shouldShowBar = !isReadMode && !isCustomizing
    val surfaceColor = MaterialTheme.colorScheme.surface
    val scrimBrush = remember(surfaceColor) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.55f to surfaceColor.copy(alpha = 0.78f),
            1f to surfaceColor
        )
    }
    val scrimHeight = if (isReadMode && !state.showBottomEntryNav) navBottom + 28.dp else navBottom + 92.dp

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        if (!isCustomizing && scrimAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(scrimHeight)
                    .graphicsLayer { alpha = scrimAlpha.coerceIn(0f, 1f) }
                    .background(scrimBrush)
            )
        }

        AnimatedVisibility(
            visible = shouldShowBar,
            enter = slideInVertically(fastSpatialOffset) { it + 32 } +
                scaleIn(fastSpatial, initialScale = 0.88f) +
                fadeIn(fastEffects),
            exit = slideOutVertically(fastSpatialOffset) { it + 32 } +
                scaleOut(fastSpatial, targetScale = 0.88f) +
                fadeOut(fastEffects)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawRect(barBg.copy(alpha = dockBackdropAlpha.coerceIn(0f, 1f)))
                    }
                    .layout { measurable, constraints ->
                        val imePx = imeInsets.getBottom(this)
                        val navPx = navInsets.getBottom(this)
                        val frac = if (isReadMode) 0f else ((imePx - navPx).toFloat() / dockThresholdPx).coerceIn(0f, 1f)
                        val bottomGapPx = if (isReadMode) {
                            (navPx + floatingMarginPx).toInt()
                        } else {
                            (navPx - imePx).coerceAtLeast(0) + (floatingMarginPx * (1f - frac)).toInt()
                        }
                        val hPadPx = safeHorizPad.roundToPx()
                        val innerMaxW = (constraints.maxWidth - hPadPx * 2).coerceAtLeast(0)
                        val innerMaxH = (constraints.maxHeight - bottomGapPx).coerceAtLeast(0)
                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = 0,
                                maxWidth = innerMaxW,
                                minHeight = 0,
                                maxHeight = innerMaxH
                            )
                        )
                        val width = constraints.maxWidth.coerceAtLeast(placeable.width + hPadPx * 2)
                        val height = (placeable.height + bottomGapPx).coerceAtLeast(0)
                        layout(width, height) {
                            val x = ((width - placeable.width) / 2).coerceAtLeast(hPadPx)
                            placeable.placeRelative(x, 0)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(safeCornerRadius),
                    color = barBg,
                    shadowElevation = safeShadowElev,
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .height(BarHeight)
                ) {
                    AnimatedContent(
                        targetState = barMode,
                        transitionSpec = {
                            val transform = if (targetState == BottomBarMode.Typing) {
                                (fadeIn(fastEffects) + slideInVertically(defaultSpatialOffset) { it / 2 }) togetherWith
                                    (fadeOut(fastEffects) + slideOutVertically(fastSpatialOffset) { -it / 3 })
                            } else {
                                (fadeIn(fastEffects) + slideInVertically(defaultSpatialOffset) { -it / 3 }) togetherWith
                                    (fadeOut(fastEffects) + slideOutVertically(fastSpatialOffset) { it / 2 })
                            }
                            transform using SizeTransform(clip = true) { _, _ -> defaultSpatialSize }
                        },
                        contentAlignment = Alignment.Center,
                        label = "editorBarMode"
                    ) { mode ->
                        when (mode) {
                            BottomBarMode.Idle -> Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ToolRowButtons(
                                    state = state,
                                    showAddItemSheet = showAddItemSheet,
                                    onAttachClick = onAttachClick,
                                    onTagsClick = onTagsClick,
                                    onStyleClick = onStyleClick
                                )
                            }
                            BottomBarMode.Typing -> TypingBarContent(
                                state = state,
                                hyphenState = hyphenState,
                                isDocked = isImeDocked,
                                isBodyFocused = isBodyFocused,
                                isTagMode = isTagMode,
                                showToolsWhileTyping = showToolsWhileTyping,
                                showAddItemSheet = showAddItemSheet,
                                onToggleTools = {
                                    haptics.toggle(!showToolsWhileTyping)
                                    showToolsWhileTyping = !showToolsWhileTyping
                                },
                                onAttachClick = onAttachClick,
                                onTagsClick = onTagsClick,
                                onStyleClick = onStyleClick,
                                onEditToolbarClick = onEditToolbarClick,
                                onHideKeyboard = onHideKeyboard,
                                onTagSelect = onTagSelect,
                                onFormatAction = onFormatAction
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TypingBarContent(
    state: EditorState,
    hyphenState: HyphenTextState,
    isDocked: Boolean,
    isBodyFocused: Boolean,
    isTagMode: Boolean,
    showToolsWhileTyping: Boolean,
    showAddItemSheet: Boolean,
    onToggleTools: () -> Unit,
    onAttachClick: () -> Unit,
    onTagsClick: () -> Unit,
    onStyleClick: (EditorStylePanel) -> Unit,
    onEditToolbarClick: () -> Unit,
    onHideKeyboard: () -> Unit,
    onTagSelect: (String) -> Unit,
    onFormatAction: () -> Unit
) {
    val canFormat = isBodyFocused && state.isMarkdownEnabled
    val subMode = when {
        isTagMode -> TypingSubMode.Tags
        canFormat && !showToolsWhileTyping -> TypingSubMode.Format
        else -> TypingSubMode.Tools
    }
    val sections = remember(state.editorToolbarConfig) { state.editorToolbarConfig.enabledSections() }
    val fastSpatialSize = MaterialTheme.motionScheme.fastSpatialSpec<IntSize>()
    val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val haptics = rememberJuneHaptics()

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedVisibility(
            visible = !isTagMode && canFormat,
            enter = fadeIn(fastEffects) + expandHorizontally(fastSpatialSize, expandFrom = Alignment.Start),
            exit = fadeOut(fastEffects) + shrinkHorizontally(fastSpatialSize, shrinkTowards = Alignment.Start)
        ) {
            val toggleDesc = stringResource(if (showToolsWhileTyping) R.string.formatting else R.string.action_close)
            Row(verticalAlignment = Alignment.CenterVertically) {
                JuneTooltip(text = toggleDesc) {
                    FilledIconToggleButton(
                        checked = showToolsWhileTyping,
                        onCheckedChange = { onToggleTools() },
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconToggleButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier
                            .size(40.dp)
                            .focusProperties { canFocus = false }
                    ) {
                        AnimatedContent(
                            targetState = showToolsWhileTyping,
                            transitionSpec = {
                                (fadeIn(fastEffects) + scaleIn(fastEffects, initialScale = 0.85f)) togetherWith
                                    (fadeOut(fastEffects) + scaleOut(fastEffects, targetScale = 0.85f))
                            },
                            label = "flipIcon"
                        ) { toolsActive ->
                            Icon(
                                painterResource(if (toolsActive) R.drawable.format_size_24px else R.drawable.close_24px),
                                contentDescription = toggleDesc,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                VerticalDivider(
                    modifier = Modifier
                        .height(20.dp)
                        .padding(horizontal = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }

        AnimatedContent(
            targetState = subMode,
            transitionSpec = { fadeIn(fastEffects) togetherWith fadeOut(fastEffects) },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.CenterStart,
            label = "typingSubMode"
        ) { currentSubMode ->
            when (currentSubMode) {
                TypingSubMode.Tags -> hyphenState.activeTrigger?.let { trigger ->
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                        TagChipsContent(
                            trigger = trigger,
                            tagSuggestions = state.tagSuggestions,
                            currentTags = state.tags,
                            availableTags = state.availableTags,
                            hyphenState = hyphenState,
                            onTagSelect = onTagSelect
                        )
                    }
                }
                TypingSubMode.Format -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (sections.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .focusProperties { canFocus = false }
                                .clickable {
                                    haptics.tick()
                                    onEditToolbarClick()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                painterResource(R.drawable.settings_24px),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.edit_toolbar),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        ToolbarSectionItems(
                            sections = sections,
                            trailingContent = {
                                JuneTooltip(text = stringResource(R.string.edit_toolbar)) {
                                    IconButton(
                                        onClick = {
                                            haptics.tick()
                                            onEditToolbarClick()
                                        },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .focusProperties { canFocus = false }
                                    ) {
                                        Icon(
                                            painterResource(R.drawable.settings_24px),
                                            contentDescription = stringResource(R.string.edit_toolbar),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        ) { item ->
                            EditorToolbarItemButton(
                                state = hyphenState,
                                item = item,
                                onFormatAction = onFormatAction
                            )
                        }
                    }
                }
                TypingSubMode.Tools -> Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolRowButtons(
                        state = state,
                        showAddItemSheet = showAddItemSheet,
                        onAttachClick = onAttachClick,
                        onTagsClick = onTagsClick,
                        onStyleClick = onStyleClick
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isDocked,
            enter = fadeIn(fastEffects) + expandHorizontally(fastSpatialSize, expandFrom = Alignment.End),
            exit = fadeOut(fastEffects) + shrinkHorizontally(fastSpatialSize, shrinkTowards = Alignment.End)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VerticalDivider(
                    modifier = Modifier
                        .height(20.dp)
                        .padding(horizontal = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                JuneTooltip(text = stringResource(R.string.hide_keyboard)) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onHideKeyboard()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .focusProperties { canFocus = false }
                    ) {
                        Icon(
                            painterResource(R.drawable.keyboard_arrow_down_24px),
                            contentDescription = stringResource(R.string.hide_keyboard),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolRowButtons(
    state: EditorState,
    showAddItemSheet: Boolean,
    onAttachClick: () -> Unit,
    onTagsClick: () -> Unit,
    onStyleClick: (EditorStylePanel) -> Unit
) {
    val hasTags = state.tags.isNotEmpty()
    val hasCustomFont = state.font != null || state.fontVariation != null
    val hasCustomTheme = state.theme != null

    ToolActionButton(
        active = showAddItemSheet,
        iconRes = if (showAddItemSheet) R.drawable.add_circle_24px_fill else R.drawable.add_circle_24px,
        contentDescription = stringResource(R.string.add_attachment),
        onClick = onAttachClick
    )

    ToolActionButton(
        active = hasTags,
        iconRes = if (hasTags) R.drawable.sell_24px_fill else R.drawable.sell_24px,
        contentDescription = stringResource(R.string.tags),
        onClick = onTagsClick
    )

    ToolActionButton(
        active = hasCustomFont,
        iconRes = R.drawable.brand_family_24px,
        contentDescription = stringResource(R.string.journal_font),
        onClick = { onStyleClick(EditorStylePanel.Font) }
    )

    ToolActionButton(
        active = hasCustomTheme,
        iconRes = R.drawable.format_paint_24px,
        contentDescription = stringResource(R.string.journal_theme),
        onClick = { onStyleClick(EditorStylePanel.Theme) }
    )
}

@Composable
private fun ToolActionButton(
    active: Boolean,
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit
) {
    val haptics = rememberJuneHaptics()
    JuneTooltip(text = contentDescription) {
        IconButton(
            onClick = {
                haptics.tick()
                onClick()
            },
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier
                .size(40.dp)
                .focusProperties { canFocus = false }
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
