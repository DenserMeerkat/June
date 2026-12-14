package com.denser.june.presentation.screens.home.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.presentation.screens.home.HomeTab
import com.denser.june.presentation.utils.*
import kotlinx.coroutines.launch

private data class HomeFabConfig(
    val badgeIconRes: Int?,
    val badgeColor: Color,
    val containerColor: Color,
    val contentColor: Color,
    val contentDescription: String,
)

@Composable
private fun rememberHomeFabConfig(
    currentTab: HomeTab,
    selectedCategory: TagCategory
): HomeFabConfig {
    val activeCategory = if (currentTab == HomeTab.Tags) selectedCategory else null

    val (containerColor, contentColor, badgeColor) = if (activeCategory != null) {
        val spec = TagUiUtils.getCategoryUiSpec(activeCategory)
        Triple(spec.containerColor, contentColorFor(spec.containerColor), spec.color)
    } else {
        Triple(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, Color.Transparent)
    }

    val badgeIconRes = when (activeCategory) {
        TagCategory.Spaces -> R.drawable.view_cozy_24px_fill
        TagCategory.People -> R.drawable.person_24px_fill
        TagCategory.Topics -> R.drawable.cards_stack_24px_fill
        null -> null
    }

    val contentDescription = activeCategory?.let {
        stringResource(R.string.new_param, it.singularLabel)
    } ?: stringResource(R.string.new_journal)

    return remember(activeCategory, containerColor, contentColor, badgeColor, badgeIconRes, contentDescription) {
        HomeFabConfig(badgeIconRes, badgeColor, containerColor, contentColor, contentDescription)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeBottomBar(
    pagerState: PagerState,
    selectedCategory: TagCategory,
    onFabClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberJuneHaptics()
    val animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    val boundsTransform = remember {
        BoundsTransform { _, _ -> animationSpec }
    }
    val currentTab = HomeTab.entries[pagerState.currentPage]

    Box(
        modifier = modifier
            .fillMaxWidth()
            .safeHorizontalInsetsPadding()
            .navigationBarsPadding()
            .padding(bottom = 12.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer(
                        shadowElevation = with(LocalDensity.current) { 6.dp.toPx() },
                        shape = CircleShape,
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(4.dp),
            ) {
                LookaheadScope {
                    val pill = remember {
                        movableContentOf<BoxScope> { boxScope ->
                            with(boxScope) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .animateBounds(
                                            lookaheadScope = this@LookaheadScope,
                                            boundsTransform = boundsTransform,
                                        )
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        HomeTab.entries.forEachIndexed { index, tab ->
                            val isSelected = pagerState.currentPage == index
                            val tabInteractionSource = remember { MutableInteractionSource() }
                            val isPressed by tabInteractionSource.collectIsPressedAsState()
                            val pressScale by animateFloatAsState(
                                targetValue = if (isPressed) 0.9f else 1f,
                                animationSpec = tween(durationMillis = 100),
                                label = "bottom_tab_press_scale"
                            )
                            Box(
                                modifier = Modifier.zIndex(if (isSelected) 0f else 1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    pill(this)
                                }
                                Column(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .selectable(
                                            selected = isSelected,
                                            onClick = {
                                                if (!isSelected) {
                                                    haptics.segmentTick()
                                                    scope.launch {
                                                        pagerState.animateScrollToPage(index)
                                                    }
                                                }
                                            },
                                            role = Role.Tab,
                                            indication = ripple(),
                                            interactionSource = tabInteractionSource,
                                        )
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    CompositionLocalProvider(
                                        LocalContentColor provides if (isSelected) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    ) {
                                        Icon(
                                            painter = painterResource(if (isSelected) tab.filledIconRes else tab.iconRes),
                                            contentDescription = stringResource(tab.labelRes),
                                            modifier = Modifier
                                                .size(24.dp)
                                                .graphicsLayer {
                                                    scaleX = pressScale
                                                    scaleY = pressScale
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HomeFab(
                currentTab = currentTab,
                selectedCategory = selectedCategory,
                onClick = onFabClick
            )
        }
    }
}

@Composable
private fun HomeFab(
    currentTab: HomeTab,
    selectedCategory: TagCategory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberJuneHaptics()
    val fabConfig = rememberHomeFabConfig(currentTab, selectedCategory)

    val animatedFabContainerColor by animateColorAsState(
        targetValue = fabConfig.containerColor,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "fab_container_color"
    )
    val animatedFabContentColor by animateColorAsState(
        targetValue = fabConfig.contentColor,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "fab_content_color"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        FloatingActionButton(
            onClick = {
                haptics.confirm()
                onClick()
            },
            shape = MaterialTheme.shapes.large,
            containerColor = animatedFabContainerColor,
            contentColor = animatedFabContentColor,
        ) {
            Icon(
                painter = painterResource(R.drawable.add_2_24px),
                contentDescription = fabConfig.contentDescription,
                modifier = Modifier.size(26.dp),
            )
        }

        AnimatedContent(
            targetState = fabConfig.badgeIconRes,
            transitionSpec = {
                fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    scaleIn(tween(200, easing = FastOutSlowInEasing), initialScale = 0.25f) togetherWith
                    fadeOut(tween(200, easing = FastOutSlowInEasing)) +
                    scaleOut(tween(200, easing = FastOutSlowInEasing), targetScale = 0.25f)
            },
            label = "fab_badge_swap",
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 2.dp, y = (-2).dp),
        ) { badgeRes ->
            if (badgeRes != null) {
                Surface(
                    shape = CircleShape,
                    color = fabConfig.badgeColor,
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            painter = painterResource(badgeRes),
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = fabConfig.containerColor,
                        )
                    }
                }
            }
        }
    }
}
