package com.denser.june.presentation.utils

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.Posture
import androidx.compose.material3.adaptive.allVerticalHingeBounds
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.denser.june.core.R
import kotlin.math.roundToInt

object UiUtils {

    val BOTTOM_BAR_PADDING = 100.dp

    val BREAKPOINT_MEDIUM: Dp = 600.dp
    val BREAKPOINT_EXPANDED: Dp = 840.dp

    val READABLE_CONTENT_MAX_WIDTH: Dp = 680.dp
    val SHEET_MAX_WIDTH: Dp = 520.dp
    val ACTION_SHEET_MAX_WIDTH: Dp = 480.dp
    val DIALOG_MAX_WIDTH: Dp = 420.dp

    @DrawableRes
    val PLUS_ICON_RES = R.drawable.flower_24px_fill

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val plusShape: Shape
        @Composable
        get() = MaterialShapes.Clover4Leaf.toShape()

    val plusContainerColor: Color
        @Composable
        get() = MaterialTheme.colorScheme.tertiaryContainer

    val plusContentColor: Color
        @Composable
        get() = MaterialTheme.colorScheme.onTertiaryContainer

    @Composable
    fun getTransparentTextFieldColors() = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        disabledContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        disabledTextColor = MaterialTheme.colorScheme.onSurface
    )
}

enum class JuneLayoutClass {
    Compact,
    Medium,
    Expanded;

    val isCompact: Boolean get() = this == Compact
    val isExpandedOrLarger: Boolean get() = this == Expanded
}

val LocalWindowPosture = staticCompositionLocalOf<Posture?> { null }

val LocalJuneLayoutClass = staticCompositionLocalOf { JuneLayoutClass.Compact }

fun layoutClassForWidth(widthDp: Dp): JuneLayoutClass = when {
    widthDp >= UiUtils.BREAKPOINT_EXPANDED -> JuneLayoutClass.Expanded
    widthDp >= UiUtils.BREAKPOINT_MEDIUM -> JuneLayoutClass.Medium
    else -> JuneLayoutClass.Compact
}

@Composable
fun rememberJuneLayoutClass(windowSizeClass: WindowSizeClass): JuneLayoutClass =
    remember(windowSizeClass) {
        when {
            windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) -> JuneLayoutClass.Expanded
            windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) -> JuneLayoutClass.Medium
            else -> JuneLayoutClass.Compact
        }
    }

@Composable
fun ProvidePaneLayoutClass(
    paneWidthDp: Dp,
    content: @Composable () -> Unit
) {
    val paneLayoutClass = remember(paneWidthDp) { layoutClassForWidth(paneWidthDp) }
    CompositionLocalProvider(LocalJuneLayoutClass provides paneLayoutClass) {
        content()
    }
}

data class SplitPartitionGeometry(
    val primaryWidthPx: Int,
    val dividerWidthPx: Int,
    val secondaryWidthPx: Int,
    val hasVerticalHinge: Boolean,
)

fun calculateSplitPartitionGeometry(
    containerWidthPx: Int,
    defaultPrimaryWeight: Float,
    posture: Posture?,
    minPaneWidthPx: Int,
    defaultDividerWidthPx: Int,
    windowOriginX: Float = 0f,
): SplitPartitionGeometry {
    if (containerWidthPx <= 0) {
        return SplitPartitionGeometry(0, 0, 0, hasVerticalHinge = false)
    }
    val verticalHinge = posture?.allVerticalHingeBounds?.firstOrNull { bounds ->
        val localLeft = bounds.left - windowOriginX
        val localRight = bounds.right - windowOriginX
        localLeft >= minPaneWidthPx && (containerWidthPx - localRight) >= minPaneWidthPx
    }
    if (verticalHinge != null) {
        val localLeft = (verticalHinge.left - windowOriginX).roundToInt().coerceAtLeast(0)
        val localRight = (verticalHinge.right - windowOriginX).roundToInt().coerceAtMost(containerWidthPx)
        val dividerPx = (localRight - localLeft).coerceAtLeast(defaultDividerWidthPx)
        val secondaryPx = (containerWidthPx - localLeft - dividerPx).coerceAtLeast(0)
        return SplitPartitionGeometry(
            primaryWidthPx = localLeft,
            dividerWidthPx = dividerPx,
            secondaryWidthPx = secondaryPx,
            hasVerticalHinge = true,
        )
    }
    val primaryPx = (containerWidthPx * defaultPrimaryWeight).roundToInt().coerceIn(0, containerWidthPx)
    val dividerPx = defaultDividerWidthPx.coerceAtMost((containerWidthPx - primaryPx).coerceAtLeast(0))
    val secondaryPx = (containerWidthPx - primaryPx - dividerPx).coerceAtLeast(0)
    return SplitPartitionGeometry(
        primaryWidthPx = primaryPx,
        dividerWidthPx = dividerPx,
        secondaryWidthPx = secondaryPx,
        hasVerticalHinge = false,
    )
}

fun shouldUseSideBySideOverlay(
    width: Dp,
    height: Dp,
    minWidth: Dp = UiUtils.BREAKPOINT_EXPANDED,
    isSplitLayoutActive: Boolean = false
): Boolean = !isSplitLayoutActive && width >= minWidth && width > height

@Composable
fun Modifier.consumePaneEdgeInsets(side: WindowInsetsSides): Modifier {
    val insetsToConsume = WindowInsets.systemBars
        .union(WindowInsets.displayCutout)
        .only(side)
    return this.consumeWindowInsets(insetsToConsume)
}

@Composable
fun Modifier.safeHorizontalInsetsPadding(): Modifier =
    this.windowInsetsPadding(
        WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal)
    )

@Composable
fun Modifier.horizontalScaffoldPadding(paddingValues: PaddingValues): Modifier {
    val layoutDirection = LocalLayoutDirection.current
    return this.padding(
        start = paddingValues.calculateStartPadding(layoutDirection),
        end = paddingValues.calculateEndPadding(layoutDirection)
    )
}