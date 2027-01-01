package com.denser.june.presentation.screens.editor.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import com.denser.june.core.R
import com.denser.june.presentation.components.JuneTooltip

private val PillHeight = 32.dp
private val ReadOnlyPillWidth = 44.dp

@Composable
internal fun EditorEmojiPill(
    emoji: String?,
    isReadMode: Boolean,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    val showChevron = !isReadMode && enabled && onClick != null
    val label = stringResource(if (emoji != null) R.string.change_emoji else R.string.add_emoji)
    val content: @Composable () -> Unit = {
        Row(
            modifier = if (showChevron) Modifier.padding(start = 11.dp, end = 5.dp) else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)
        ) {
            if (emoji != null) {
                Text(text = emoji, fontSize = 17.sp)
            } else {
                Icon(
                    painter = painterResource(R.drawable.mood_24px),
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(19.dp)
                )
            }
            if (showChevron) {
                Icon(
                    painter = painterResource(R.drawable.chevron_right_24px),
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }

    if (!showChevron) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            modifier = modifier.size(width = ReadOnlyPillWidth, height = PillHeight),
            content = content
        )
    } else {
        Box(modifier = modifier) {
            JuneTooltip(text = label) {
                Surface(
                    onClick = onClick,
                    shape = CircleShape,
                    color = containerColor,
                    modifier = Modifier.height(PillHeight),
                    content = content
                )
            }
        }
    }
}
