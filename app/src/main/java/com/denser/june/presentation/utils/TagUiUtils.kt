package com.denser.june.presentation.utils

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import androidx.graphics.shapes.RoundedPolygon
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.utils.TagUtils
import java.util.EnumMap

object TagUiUtils {

    data class CategoryUiSpec(
        val iconRes: Int,
        val filledIconRes: Int,
        val color: Color,
        val containerColor: Color,
        val emptyMessageRes: Int,
        val descriptionRes: Int
    )

    @Composable
    fun getCategoryUiSpec(category: TagCategory): CategoryUiSpec {
        val (color, containerColor) = when (category) {
            TagCategory.Spaces -> MaterialTheme.colorScheme.onSecondaryContainer to MaterialTheme.colorScheme.secondaryContainer
            TagCategory.People -> MaterialTheme.colorScheme.onPrimaryContainer to MaterialTheme.colorScheme.primaryContainer
            TagCategory.Topics -> MaterialTheme.colorScheme.onTertiaryContainer to MaterialTheme.colorScheme.tertiaryContainer
        }
        return CategoryUiSpec(
            iconRes = category.iconRes,
            filledIconRes = category.filledIconRes,
            color = color,
            containerColor = containerColor,
            emptyMessageRes = category.emptyMessageRes,
            descriptionRes = category.descriptionRes
        )
    }

    @Composable
    fun getTagBaseColors(tag: String): Pair<Color, Color> {
        val category = TagUtils.getCategoryForTag(tag)
        val spec = getCategoryUiSpec(category)
        return spec.containerColor to spec.color
    }

    @Composable
    fun getTagSuggestionChipColors(tag: String): ChipColors {
        val (container, content) = getTagBaseColors(tag)
        return SuggestionChipDefaults.suggestionChipColors(
            containerColor = container,
            labelColor = content,
            iconContentColor = content
        )
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    fun TagShape.toRoundedPolygon(): RoundedPolygon = when (this) {
        TagShape.CIRCLE -> MaterialShapes.Circle
        TagShape.SQUARE -> MaterialShapes.Square
        TagShape.SLANTED -> MaterialShapes.Slanted
        TagShape.ARCH -> MaterialShapes.Arch
        TagShape.FAN -> MaterialShapes.Fan
        TagShape.ARROW -> MaterialShapes.Arrow
        TagShape.SEMI_CIRCLE -> MaterialShapes.SemiCircle
        TagShape.OVAL -> MaterialShapes.Oval
        TagShape.PILL -> MaterialShapes.Pill
        TagShape.TRIANGLE -> MaterialShapes.Triangle
        TagShape.DIAMOND -> MaterialShapes.Diamond
        TagShape.CLAM_SHELL -> MaterialShapes.ClamShell
        TagShape.PENTAGON -> MaterialShapes.Pentagon
        TagShape.GEM -> MaterialShapes.Gem
        TagShape.SUNNY -> MaterialShapes.Sunny
        TagShape.VERY_SUNNY -> MaterialShapes.VerySunny
        TagShape.COOKIE_4_SIDED -> MaterialShapes.Cookie4Sided
        TagShape.COOKIE_6_SIDED -> MaterialShapes.Cookie6Sided
        TagShape.COOKIE_7_SIDED -> MaterialShapes.Cookie7Sided
        TagShape.COOKIE_9_SIDED -> MaterialShapes.Cookie9Sided
        TagShape.COOKIE_12_SIDED -> MaterialShapes.Cookie12Sided
        TagShape.GHOSTISH -> MaterialShapes.Ghostish
        TagShape.CLOVER_4_LEAF -> MaterialShapes.Clover4Leaf
        TagShape.CLOVER_8_LEAF -> MaterialShapes.Clover8Leaf
        TagShape.BURST -> MaterialShapes.Burst
        TagShape.SOFT_BURST -> MaterialShapes.SoftBurst
        TagShape.BOOM -> MaterialShapes.Boom
        TagShape.SOFT_BOOM -> MaterialShapes.SoftBoom
        TagShape.FLOWER -> MaterialShapes.Flower
        TagShape.PUFFY -> MaterialShapes.Puffy
        TagShape.PUFFY_DIAMOND -> MaterialShapes.PuffyDiamond
        TagShape.PIXEL_CIRCLE -> MaterialShapes.PixelCircle
        TagShape.PIXEL_TRIANGLE -> MaterialShapes.PixelTriangle
        TagShape.BUN -> MaterialShapes.Bun
        TagShape.HEART -> MaterialShapes.Heart
    }

    private val defaultShapeCache = EnumMap<TagShape, Shape>(TagShape::class.java)

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    fun TagShape.toComposeShape(startAngle: Int = 0): Shape {
        if (startAngle == 0) {
            defaultShapeCache[this]?.let { return it }
            val built = CenteredOutlineShape(toRoundedPolygon().toShape(0))
            defaultShapeCache[this] = built
            return built
        }
        return CenteredOutlineShape(toRoundedPolygon().toShape(startAngle))
    }

    /** Optical vertical offset as a fraction of avatar size for asymmetric silhouettes. */
    fun TagShape.contentVerticalOffsetFraction(): Float = when (this) {
        TagShape.TRIANGLE, TagShape.PIXEL_TRIANGLE -> 0.08f
        TagShape.SEMI_CIRCLE -> 0.06f
        TagShape.ARCH, TagShape.FAN -> 0.04f
        TagShape.PENTAGON, TagShape.BUN -> 0.03f
        TagShape.ARROW, TagShape.HEART -> -0.04f
        else -> 0f
    }
}

private class CenteredOutlineShape(
    private val delegate: Shape
) : Shape {
    private val normDx: Float
    private val normDy: Float

    init {
        val unitOutline = delegate.createOutline(Size(1f, 1f), LayoutDirection.Ltr, UNIT_DENSITY)
        val unitPath = when (unitOutline) {
            is Outline.Generic -> unitOutline.path
            is Outline.Rounded -> Path().apply { addRoundRect(unitOutline.roundRect) }
            is Outline.Rectangle -> Path().apply { addRect(unitOutline.rect) }
        }
        val bounds = unitPath.getBounds()
        normDx = 0.5f - bounds.center.x
        normDy = 0.5f - bounds.center.y
    }

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val raw = delegate.createOutline(size, layoutDirection, density)
        if (kotlin.math.abs(normDx) < 1e-4f && kotlin.math.abs(normDy) < 1e-4f) {
            return raw
        }
        val path = when (raw) {
            is Outline.Generic -> raw.path
            is Outline.Rounded -> Path().apply { addRoundRect(raw.roundRect) }
            is Outline.Rectangle -> Path().apply { addRect(raw.rect) }
        }
        return Outline.Generic(
            Path().apply { addPath(path, Offset(normDx * size.width, normDy * size.height)) }
        )
    }

    private companion object {
        val UNIT_DENSITY = Density(1f)
    }
}
