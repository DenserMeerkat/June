package com.denser.june.presentation.screens.editor.components.items

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.denser.june.core.domain.model.MediaGroupLayout
import com.denser.june.presentation.components.journal.MediaGridLayout

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LayoutChips(
    itemCount: Int,
    selectedLayout: MediaGroupLayout,
    onSelectLayout: (MediaGroupLayout) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val layouts = remember(itemCount) { MediaGroupLayout.validLayoutsFor(itemCount) }
    if (layouts.size <= 1) return
    val normalizedSelected = selectedLayout.normalizedFor(itemCount)
    val spatialDp = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        layouts.forEach { layout ->
            val isSelected = layout == normalizedSelected
            val label = layout.label()
            val corner by animateDpAsState(if (isSelected) 14.dp else 10.dp, spatialDp, label = "chipCorner")
            val bg by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                colorSpec,
                label = "chipBg"
            )
            val heroColor by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                colorSpec,
                label = "chipHero"
            )
            val barColor by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                colorSpec,
                label = "chipBar"
            )
            val shape = RoundedCornerShape(corner)

            Box(
                modifier = Modifier
                    .height(34.dp)
                    .width(52.dp)
                    .clip(shape)
                    .background(bg)
                    .semantics {
                        contentDescription = label
                        selected = isSelected
                    }
                    .clickable(enabled = enabled, role = Role.RadioButton) {
                        onSelectLayout(layout)
                    }
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                LayoutWireframe(layout, itemCount, heroColor, barColor)
            }
        }
    }
}

@Composable
internal fun LayoutWireframe(
    layout: MediaGroupLayout,
    itemCount: Int,
    heroColor: Color,
    secondaryColor: Color,
    primaryIndices: Set<Int> = setOf(0),
    gap: Dp = 2.dp,
    cornerRadius: Dp = 2.dp,
) {
    val barShape = RoundedCornerShape(cornerRadius)
    MediaGridLayout(
        layout = layout,
        itemCount = itemCount,
        gap = gap,
        modifier = Modifier.fillMaxSize()
    ) { index, _ ->
        val color = if (index in primaryIndices) heroColor else secondaryColor
        Box(Modifier.fillMaxSize().background(color, barShape))
    }
}

private fun MediaGroupLayout.label(): String = when (this) {
    MediaGroupLayout.COLUMNS -> "Columns"
    MediaGroupLayout.ROWS -> "Rows"
    MediaGroupLayout.HERO_START -> "Hero start"
    MediaGroupLayout.HERO_END -> "Hero end"
    MediaGroupLayout.HERO_TOP -> "Hero top"
    MediaGroupLayout.HERO_BOTTOM -> "Hero bottom"
    MediaGroupLayout.SINGLE, MediaGroupLayout.AUTO -> "Single"
}
