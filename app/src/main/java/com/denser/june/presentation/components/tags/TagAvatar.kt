package com.denser.june.presentation.components.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.media.storage.TagMediaStorage
import com.denser.june.core.utils.TagUtils
import com.denser.june.presentation.components.JuneAvatar
import com.denser.june.presentation.components.pickers.icon.*
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.utils.TagUiUtils
import com.denser.june.presentation.utils.TagUiUtils.contentVerticalOffsetFraction
import com.denser.june.presentation.utils.TagUiUtils.toComposeShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun TagAvatar(
    tag: Tag,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    borderWidth: Dp = 0.dp,
    borderColor: Color = MaterialTheme.colorScheme.surface,
    respectPlusGating: Boolean = true
) {
    val context = LocalContext.current
    val isPlus = LocalIsPlus.current
    val spec = TagUiUtils.getCategoryUiSpec(tag.category)
    val resolvedShape = tag.resolvedShape
    val displayShapeEnum = if (isPlus || !respectPlusGating || resolvedShape.isFree) {
        resolvedShape
    } else {
        tag.category.defaultShape()
    }
    val effectiveShape = displayShapeEnum.toComposeShape()

    val fileName = tag.imageFileName
    val imageFile: File? by produceState(
        initialValue = TagMediaStorage.peekCachedTagImageFile(context, fileName),
        fileName,
        context
    ) {
        value = if (fileName.isNullOrBlank() || TagMediaStorage.isKnownMissingTagImage(fileName)) {
            null
        } else {
            TagMediaStorage.peekCachedTagImageFile(context, fileName) ?: withContext(Dispatchers.IO) {
                TagMediaStorage.resolveTagImageFile(context, fileName)
            }
        }
    }

    val iconAssets = IconCatalog.rememberAssets(loadWhen = !tag.icon.isNullOrBlank())
    val customPaths = remember(tag.icon, iconAssets) {
        IconCatalog.resolvePathsById(tag.icon, iconAssets)
    }

    val fallbackIconRes = when {
        customPaths != null -> null
        tag.category == TagCategory.Spaces -> spec.filledIconRes
        tag.category == TagCategory.Topics && size >= 36.dp -> spec.filledIconRes
        else -> null
    }
    val iconSizeFraction = when {
        customPaths == null && tag.category == TagCategory.Topics && size >= 36.dp -> 0.48f
        else -> 0.52f
    }
    val fallbackLabel = when {
        customPaths != null || fallbackIconRes != null -> null
        tag.category == TagCategory.Topics -> "#"
        else -> TagUtils.deriveInitials(tag.effectiveLabel)
    }
    val labelFontSize = if (tag.category == TagCategory.Topics) {
        (size.value * 0.52f).sp
    } else {
        (size.value * 0.38f).coerceAtLeast(10f).sp
    }

    JuneAvatar(
        modifier = modifier,
        size = size,
        shape = effectiveShape,
        containerColor = spec.containerColor,
        contentColor = spec.color,
        borderWidth = borderWidth,
        borderColor = borderColor,
        contentVerticalOffset = size * displayShapeEnum.contentVerticalOffsetFraction(),
        contentDescription = if (fallbackIconRes != null && tag.category == TagCategory.Topics) null else tag.effectiveLabel,
        imageModel = imageFile,
        vectorPaths = customPaths,
        iconRes = fallbackIconRes,
        iconSizeFraction = iconSizeFraction,
        label = fallbackLabel,
        labelFontSize = labelFontSize
    )
}

@Composable
fun StackedTagAvatarGroup(
    tags: List<Tag>,
    modifier: Modifier = Modifier,
    maxVisible: Int = 3,
    avatarSize: Dp = 24.dp,
    overlap: Dp = 7.dp,
    borderWidth: Dp = 1.5.dp,
    borderColor: Color = MaterialTheme.colorScheme.surface
) {
    if (tags.isEmpty()) return
    val visibleTags = remember(tags, maxVisible) { tags.take(maxVisible) }
    val overflowCount = (tags.size - visibleTags.size).coerceAtLeast(0)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(-overlap)
    ) {
        visibleTags.forEachIndexed { index, tag ->
            TagAvatar(
                tag = tag,
                size = avatarSize,
                borderWidth = borderWidth,
                borderColor = borderColor,
                modifier = Modifier.zIndex((visibleTags.size - index + 1).toFloat())
            )
        }
        if (overflowCount > 0) {
            Box(
                modifier = Modifier
                    .zIndex(0f)
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(borderColor)
                    .padding(borderWidth)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+$overflowCount",
                    fontSize = (avatarSize.value * 0.36f).coerceAtLeast(9f).sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
