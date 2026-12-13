package com.denser.june.presentation.screens.settings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.denser.june.core.R
import com.denser.june.presentation.utils.VersionEntry
import com.denser.june.presentation.utils.VersionReleaseType
import com.denser.june.presentation.utils.VersionUtils

@Composable
fun VersionChangelogCard(
    entry: VersionEntry,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "ChangelogChevronRotation"
    )

    val formattedDate = remember(entry.date) {
        VersionUtils.formatReleaseDate(entry.date)
    }

    val versionTextStyle = when (entry.releaseType) {
        VersionReleaseType.MAJOR -> MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
        VersionReleaseType.MINOR -> MaterialTheme.typography.titleMedium
        VersionReleaseType.PATCH, VersionReleaseType.BETA -> MaterialTheme.typography.bodyLarge
    }

    val versionTextWeight = when (entry.releaseType) {
        VersionReleaseType.MAJOR -> FontWeight.Bold
        VersionReleaseType.MINOR -> FontWeight.SemiBold
        VersionReleaseType.PATCH, VersionReleaseType.BETA -> FontWeight.Medium
    }

    val versionTextColor = when (entry.releaseType) {
        VersionReleaseType.MAJOR, VersionReleaseType.MINOR -> MaterialTheme.colorScheme.primary
        VersionReleaseType.PATCH, VersionReleaseType.BETA -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entry.version,
                style = versionTextStyle,
                fontWeight = versionTextWeight,
                color = versionTextColor,
                modifier = Modifier.weight(1f)
            )

            if (formattedDate != null) {
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Icon(
                painter = painterResource(R.drawable.keyboard_arrow_down_24px),
                contentDescription = if (isExpanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                entry.changes.forEachIndexed { index, change ->
                    val shape = when {
                        entry.changes.size == 1 -> RoundedCornerShape(16.dp)
                        index == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                        index == entry.changes.size - 1 -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                        else -> RectangleShape
                    }

                    ListItem(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        headlineContent = {
                            Text(
                                text = change,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    )

                    if (index < entry.changes.size - 1) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            thickness = 1.dp
                        )
                    }
                }
            }
        }
    }
}
