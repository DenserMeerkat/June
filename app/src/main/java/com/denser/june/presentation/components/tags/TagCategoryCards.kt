package com.denser.june.presentation.components.tags

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag

@Composable
fun TagSelectionBadge(
    color: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    iconSize: Dp = 12.dp
) {
    Surface(
        shape = CircleShape,
        color = color,
        contentColor = contentColor,
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.check_24px),
                contentDescription = null,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TagSpaceCard(
    tag: Tag,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 52.dp,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    border: BorderStroke? = null,
    labelStyle: TextStyle = MaterialTheme.typography.titleMedium,
    labelFontWeight: FontWeight = FontWeight.SemiBold,
    labelColor: Color = Color.Unspecified,
    topTrailingContent: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = shape,
        color = containerColor,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TagAvatar(tag = tag, size = avatarSize)
                topTrailingContent?.invoke()
            }

            Text(
                text = tag.effectiveLabel,
                style = labelStyle,
                fontWeight = labelFontWeight,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TagPersonTile(
    tag: Tag,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 84.dp,
    avatarBorderWidth: Dp = 0.dp,
    avatarBorderColor: Color = MaterialTheme.colorScheme.surface,
    clipShape: Shape = RoundedCornerShape(20.dp),
    labelStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    labelFontWeight: FontWeight = FontWeight.SemiBold,
    labelColor: Color = Color.Unspecified,
    avatarOverlayContent: (@Composable BoxScope.() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .clip(clipShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            TagAvatar(
                tag = tag,
                size = avatarSize,
                borderWidth = avatarBorderWidth,
                borderColor = avatarBorderColor
            )
            avatarOverlayContent?.invoke(this)
        }

        Text(
            text = tag.effectiveLabel,
            style = labelStyle,
            fontWeight = labelFontWeight,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
