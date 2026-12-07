package com.denser.june.presentation.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest

@Composable
fun JuneAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    shape: Shape = CircleShape,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    borderWidth: Dp = 0.dp,
    borderColor: Color = MaterialTheme.colorScheme.surface,
    contentVerticalOffset: Dp = 0.dp,
    contentDescription: String? = null,
    imageModel: Any? = null,
    imageLoader: ImageLoader? = null,
    vectorPaths: List<Path>? = null,
    @DrawableRes iconRes: Int? = null,
    iconSizeFraction: Float = 0.52f,
    label: String? = null,
    labelFontSize: TextUnit = (size.value * 0.38f).coerceAtLeast(10f).sp,
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    val outerModifier = modifier
        .size(size)
        .clip(shape)
        .then(
            if (borderWidth > 0.dp) {
                Modifier
                    .background(borderColor)
                    .padding(borderWidth)
                    .clip(shape)
            } else {
                Modifier
            }
        )
        .background(containerColor)

    val contentOffsetModifier = if (contentVerticalOffset != 0.dp) {
        Modifier.offset(y = contentVerticalOffset)
    } else {
        Modifier
    }

    var imageSucceeded by remember(imageModel) { mutableStateOf(false) }

    Box(
        modifier = outerModifier,
        contentAlignment = Alignment.Center
    ) {
        if (!imageSucceeded) {
            when {
                vectorPaths != null -> {
                    val semanticsModifier = if (contentDescription != null) {
                        Modifier.semantics {
                            this.contentDescription = contentDescription
                            role = Role.Image
                        }
                    } else {
                        Modifier
                    }
                    Canvas(
                        modifier = contentOffsetModifier
                            .size(size * iconSizeFraction)
                            .then(semanticsModifier)
                    ) {
                        val sx = this.size.width / 960f
                        val sy = this.size.height / 960f
                        scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                            for (i in vectorPaths.indices) {
                                drawPath(vectorPaths[i], color = contentColor)
                            }
                        }
                    }
                }
                iconRes != null -> {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = contentDescription,
                        tint = contentColor,
                        modifier = contentOffsetModifier.size(size * iconSizeFraction)
                    )
                }
                label != null -> {
                    Text(
                        text = label,
                        style = TextStyle(
                            fontSize = labelFontSize,
                            fontWeight = FontWeight.Bold,
                            color = contentColor,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both
                            )
                        ),
                        modifier = contentOffsetModifier
                    )
                }
            }
        }

        if (imageModel != null) {
            val rawPx = with(density) { size.roundToPx().coerceAtLeast(1) }
            val targetPx = when {
                rawPx <= 96 -> 96
                rawPx <= 192 -> 192
                else -> 320
            }
            val request = remember(imageModel, targetPx, context) {
                ImageRequest.Builder(context)
                    .data(imageModel)
                    .size(targetPx)
                    .crossfade(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            val onState: (AsyncImagePainter.State) -> Unit = remember(imageModel) {
                { state -> imageSucceeded = state is AsyncImagePainter.State.Success }
            }
            if (imageLoader != null) {
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    onState = onState,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    onState = onState,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
