package com.denser.june.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.presentation.utils.AnnouncementActionType
import com.denser.june.presentation.utils.AnnouncementEntry
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnouncementsCarousel(
    announcements: List<AnnouncementEntry>,
    onActionClick: (AnnouncementEntry) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    if (announcements.isEmpty()) return

    if (announcements.size == 1) {
        val single = announcements.first()
        Box(modifier = modifier.padding(contentPadding)) {
            AnnouncementCard(
                announcement = single,
                onActionClick = { onActionClick(single) }
            )
        }
    } else {
        val carouselState = rememberCarouselState { announcements.size }
        val scope = rememberCoroutineScope()

        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .padding(contentPadding)
        ) {
            val preferredWidth = (maxWidth - 64.dp).coerceIn(220.dp, 360.dp)
            HorizontalMultiBrowseCarousel(
                state = carouselState,
                preferredItemWidth = preferredWidth,
                itemSpacing = 8.dp,
                minSmallItemWidth = 48.dp,
                maxSmallItemWidth = 56.dp,
                modifier = Modifier.fillMaxWidth()
            ) { index ->
                val item = announcements[index]
                val isFocal = carouselState.currentItem == index

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(184.dp)
                        .maskClip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                        .clickable(enabled = !isFocal) {
                            scope.launch {
                                carouselState.animateScrollToItem(index)
                            }
                        }
                ) {
                    AnnouncementCardContent(
                        announcement = item,
                        onActionClick = {
                            if (isFocal) {
                                onActionClick(item)
                            } else {
                                scope.launch {
                                    carouselState.animateScrollToItem(index)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val range = (carouselItemDrawInfo.maxSize - carouselItemDrawInfo.minSize)
                                    .coerceAtLeast(1f)
                                val progress = ((carouselItemDrawInfo.size - carouselItemDrawInfo.minSize) / range)
                                    .coerceIn(0f, 1f)
                                alpha = ((progress - 0.35f) / 0.65f).coerceIn(0f, 1f)
                            }
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 14.dp)
                            .graphicsLayer {
                                val range = (carouselItemDrawInfo.maxSize - carouselItemDrawInfo.minSize)
                                    .coerceAtLeast(1f)
                                val progress = ((carouselItemDrawInfo.size - carouselItemDrawInfo.minSize) / range)
                                    .coerceIn(0f, 1f)
                                alpha = (1f - (progress / 0.45f)).coerceIn(0f, 1f)
                            },
                        contentAlignment = Alignment.TopCenter
                    ) {
                        AnnouncementIconBadge(iconName = item.icon)
                    }
                }
            }
        }
    }
}

@Composable
fun AnnouncementCard(
    announcement: AnnouncementEntry,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
    ) {
        AnnouncementCardContent(
            announcement = announcement,
            onActionClick = onActionClick
        )
    }
}

@Composable
private fun AnnouncementCardContent(
    announcement: AnnouncementEntry,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnnouncementIconBadge(iconName = announcement.icon)

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = announcement.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = announcement.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        announcement.action?.let { action ->
            Spacer(modifier = Modifier.height(8.dp))
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                Button(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryColor,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .align(Alignment.End)
                        .height(34.dp)
                ) {
                    Text(
                        text = action.text,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val iconRes = when (action.type) {
                        AnnouncementActionType.WEB_URL -> R.drawable.open_in_new_24px
                        AnnouncementActionType.IN_APP_ROUTE -> R.drawable.arrow_forward_24px
                    }
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnouncementIconBadge(
    iconName: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val iconRes = remember(iconName) {
        if (!iconName.isNullOrBlank()) {
            val resId = context.resources.getIdentifier(iconName, "drawable", context.packageName)
            if (resId != 0) resId else R.drawable.info_24px
        } else {
            R.drawable.info_24px
        }
    }

    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(primaryColor.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = primaryColor,
            modifier = Modifier.size(18.dp)
        )
    }
}
