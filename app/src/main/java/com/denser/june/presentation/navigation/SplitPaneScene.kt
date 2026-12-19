package com.denser.june.presentation.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.Posture
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.navigation3.runtime.*
import androidx.navigation3.scene.*
import com.denser.june.presentation.components.overlay.PaneOverlayHost
import com.denser.june.presentation.utils.*

val LocalActiveSettingsRoute = compositionLocalOf<Route?> { null }
val LocalIsDockedSecondaryPane = compositionLocalOf { false }
val LocalIsSplitLayoutActive = compositionLocalOf { false }

enum class SplitScope(
    val primaryWeight: Float,
    internal val primaryKey: NavMetadataKey<Boolean>,
    internal val secondaryKey: NavMetadataKey<Boolean>,
) {
    Home(
        primaryWeight = 0.50f,
        primaryKey = PrimaryHomeKey,
        secondaryKey = SecondaryHomeKey,
    ),
    Settings(
        primaryWeight = 0.50f,
        primaryKey = PrimarySettingsKey,
        secondaryKey = SecondarySettingsKey,
    );

    fun isSupported(layoutClass: JuneLayoutClass): Boolean =
        layoutClass.isExpandedOrLarger

    private object PrimaryHomeKey : NavMetadataKey<Boolean>
    private object SecondaryHomeKey : NavMetadataKey<Boolean>
    private object PrimarySettingsKey : NavMetadataKey<Boolean>
    private object SecondarySettingsKey : NavMetadataKey<Boolean>
}

private data class SplitSceneKey(
    val scope: SplitScope,
    val primaryContentKey: Any,
)

class SplitPaneScene<T : Any>(
    val scope: SplitScope,
    val primaryEntry: NavEntry<T>,
    private val secondaryEntries: List<NavEntry<T>>,
    allEntries: List<NavEntry<T>>,
) : Scene<T> {
    override val key: Any = SplitSceneKey(scope, primaryEntry.contentKey)
    override val entries: List<NavEntry<T>> = listOf(primaryEntry) + secondaryEntries
    override val previousEntries: List<NavEntry<T>> = allEntries.dropLast(1)

    override val content: @Composable () -> Unit = {
        val layoutDirection = LocalLayoutDirection.current
        val directionMultiplier = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
        val density = LocalDensity.current
        val posture = LocalWindowPosture.current
        val windowWidthPx = LocalWindowInfo.current.containerSize.width

        var windowOriginX by remember { mutableFloatStateOf(0f) }
        val minPanePx = remember(density) { with(density) { 300.dp.roundToPx() } }
        val defaultDividerPx = remember(density) { with(density) { 1.dp.roundToPx() } }

        val geometry = remember(
            windowWidthPx,
            scope.primaryWeight,
            posture,
            minPanePx,
            defaultDividerPx,
            windowOriginX,
        ) {
            calculateSplitPartitionGeometry(
                containerWidthPx = windowWidthPx,
                defaultPrimaryWeight = scope.primaryWeight,
                posture = posture,
                minPaneWidthPx = minPanePx,
                defaultDividerWidthPx = defaultDividerPx,
                windowOriginX = windowOriginX,
            )
        }

        val targetPrimaryWidthDp = with(density) { geometry.primaryWidthPx.toDp() }
        val targetSecondaryWidthDp = with(density) { geometry.secondaryWidthPx.toDp() }
        val dividerWidthDp = with(density) { geometry.dividerWidthPx.toDp() }

        Layout(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    windowOriginX = coords.positionInWindow().x
                },
            content = {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clipToBounds()
                        .consumePaneEdgeInsets(WindowInsetsSides.End)
                ) {
                    ProvidePaneLayoutClass(paneWidthDp = targetPrimaryWidthDp) {
                        CompositionLocalProvider(LocalIsSplitLayoutActive provides true) {
                            PaneOverlayHost {
                                primaryEntry.Content()
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(dividerWidthDp)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    VerticalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }

                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clipToBounds()
                        .consumePaneEdgeInsets(WindowInsetsSides.Start),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    if (secondaryEntries.isNotEmpty()) {
                        AnimatedContent(
                            targetState = secondaryEntries,
                            contentKey = { stack -> stack.last().contentKey },
                            transitionSpec = {
                                if (initialState.isEmpty() || targetState.isEmpty()) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val sameRoot = initialState.firstOrNull()?.contentKey ==
                                        targetState.firstOrNull()?.contentKey
                                    when {
                                        sameRoot && targetState.size > initialState.size -> {
                                            (slideInHorizontally(tween(220)) { directionMultiplier * it / 3 } +
                                                fadeIn(tween(220)))
                                                .togetherWith(
                                                    slideOutHorizontally(tween(150)) { -directionMultiplier * it / 6 } +
                                                        fadeOut(tween(150))
                                                )
                                        }
                                        sameRoot && targetState.size < initialState.size -> {
                                            (slideInHorizontally(tween(180)) { -directionMultiplier * it / 6 } +
                                                fadeIn(tween(180)))
                                                .togetherWith(
                                                    slideOutHorizontally(tween(200)) { directionMultiplier * it / 3 } +
                                                        fadeOut(tween(200))
                                                )
                                        }
                                        else -> fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        ) { stack ->
                            val activeEntry = stack.last()
                            ProvidePaneLayoutClass(paneWidthDp = targetSecondaryWidthDp) {
                                CompositionLocalProvider(
                                    LocalIsDockedSecondaryPane provides true,
                                    LocalIsSplitLayoutActive provides true,
                                ) {
                                    PaneOverlayHost {
                                        activeEntry.Content()
                                    }
                                }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        ) { measurables, constraints ->
            val totalW = constraints.maxWidth
            val totalH = constraints.maxHeight
            val currentGeometry = calculateSplitPartitionGeometry(
                containerWidthPx = totalW,
                defaultPrimaryWeight = scope.primaryWeight,
                posture = posture,
                minPaneWidthPx = minPanePx,
                defaultDividerWidthPx = defaultDividerPx,
                windowOriginX = windowOriginX,
            )

            val primaryPlaceable = measurables[0].measure(
                Constraints.fixed(currentGeometry.primaryWidthPx, totalH)
            )
            val dividerPlaceable = measurables[1].measure(
                Constraints.fixed(currentGeometry.dividerWidthPx, totalH)
            )
            val secondaryPlaceable = measurables[2].measure(
                Constraints.fixed(currentGeometry.secondaryWidthPx, totalH)
            )

            layout(totalW, totalH) {
                primaryPlaceable.placeRelative(0, 0)
                dividerPlaceable.placeRelative(currentGeometry.primaryWidthPx, 0)
                secondaryPlaceable.placeRelative(
                    currentGeometry.primaryWidthPx + currentGeometry.dividerWidthPx,
                    0
                )
            }
        }
    }

    companion object {
        fun primaryPane(scope: SplitScope) = metadata { put(scope.primaryKey, true) }
        fun secondaryPane(scope: SplitScope) = metadata { put(scope.secondaryKey, true) }
    }
}

class SplitPaneSceneStrategy<T : Any>(
    private val layoutClass: JuneLayoutClass,
) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        val lastEntry = entries.lastOrNull() ?: return null

        val primaryScope = SplitScope.entries.firstOrNull { candidate ->
            candidate.isSupported(layoutClass) &&
                lastEntry.metadata.contains(candidate.primaryKey)
        }
        if (primaryScope != null) {
            return SplitPaneScene(
                scope = primaryScope,
                primaryEntry = lastEntry,
                secondaryEntries = emptyList(),
                allEntries = entries,
            )
        }

        val secondaryScope = SplitScope.entries.firstOrNull { candidate ->
            candidate.isSupported(layoutClass) &&
                lastEntry.metadata.contains(candidate.secondaryKey)
        } ?: return null

        var firstSecondaryIndex = entries.lastIndex
        while (firstSecondaryIndex > 0 &&
            entries[firstSecondaryIndex - 1].metadata.contains(secondaryScope.secondaryKey)
        ) {
            firstSecondaryIndex--
        }

        val candidatePrimaryIndex = firstSecondaryIndex - 1
        if (candidatePrimaryIndex < 0) return null

        val primaryEntry = entries[candidatePrimaryIndex]
        if (!primaryEntry.metadata.contains(secondaryScope.primaryKey)) return null

        return SplitPaneScene(
            scope = secondaryScope,
            primaryEntry = primaryEntry,
            secondaryEntries = entries.subList(firstSecondaryIndex, entries.size),
            allEntries = entries,
        )
    }
}
