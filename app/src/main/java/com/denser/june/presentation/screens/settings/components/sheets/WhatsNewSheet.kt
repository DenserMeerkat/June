package com.denser.june.presentation.screens.settings.components.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.denser.june.core.R
import com.denser.june.presentation.components.AnnouncementsCarousel
import com.denser.june.presentation.components.JuneFloatingAction
import com.denser.june.presentation.components.JuneFloatingActionBar
import com.denser.june.presentation.components.overlay.JuneBottomSheet
import com.denser.june.presentation.utils.AnnouncementEntry
import com.denser.june.presentation.utils.VersionEntry
import com.denser.june.presentation.utils.VersionReleaseType
import com.denser.june.presentation.utils.VersionUtils

@Composable
fun WhatsNewBottomSheet(
    modifier: Modifier = Modifier,
    versionEntry: VersionEntry?,
    announcements: List<AnnouncementEntry> = emptyList(),
    onDismissRequest: () -> Unit,
    onViewFullChangelog: () -> Unit = {},
    onAnnouncementAction: ((AnnouncementEntry) -> Unit)? = null
) {
    val formattedDate = remember(versionEntry?.date) {
        VersionUtils.formatReleaseDate(versionEntry?.date)
    }

    JuneBottomSheet(
        onDismiss = onDismissRequest,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.whats_new),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            if (versionEntry != null) {
                Spacer(modifier = Modifier.height(6.dp))
                val versionStyle = when (versionEntry.releaseType) {
                    VersionReleaseType.MAJOR -> MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
                    VersionReleaseType.MINOR -> MaterialTheme.typography.titleMedium
                    VersionReleaseType.PATCH, VersionReleaseType.BETA -> MaterialTheme.typography.bodyLarge
                }
                Text(
                    text = versionEntry.version,
                    style = versionStyle,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                if (formattedDate != null) {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.height(14.dp))
                }
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                if (announcements.isNotEmpty()) {
                    item {
                        AnnouncementsCarousel(
                            announcements = announcements,
                            onActionClick = { announcement ->
                                onAnnouncementAction?.invoke(announcement)
                            }
                        )
                    }
                }

                if (versionEntry != null) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                        ) {
                            versionEntry.changes.forEachIndexed { index, change ->
                                val shape = when {
                                    versionEntry.changes.size == 1 -> RoundedCornerShape(16.dp)
                                    index == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                                    index == versionEntry.changes.size - 1 -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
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

                                if (index < versionEntry.changes.size - 1) {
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

            Spacer(modifier = Modifier.height(8.dp))

            JuneFloatingActionBar(
                modifier = Modifier.wrapContentWidth()
            ) {
                JuneFloatingAction(
                    label = stringResource(R.string.changelog),
                    onClick = onViewFullChangelog,
                    selected = false
                )
                JuneFloatingAction(
                    label = stringResource(R.string.action_done),
                    onClick = onDismissRequest,
                    selected = null
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
