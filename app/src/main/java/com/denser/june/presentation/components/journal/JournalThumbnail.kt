package com.denser.june.presentation.components.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.firstMediaPath
import com.denser.june.core.domain.model.reconcileMediaLayout
import com.denser.june.presentation.components.RestrictedAsyncImage

@Composable
fun JournalThumbnail(
    journal: Journal,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    mediaOperations: ItemActions = remember { ItemActions(onMediaClick = null) }
) {
    val songDetails = journal.songDetails

    Surface(
        modifier = modifier.size(width = 96.dp, height = 60.dp),
        shape = shape,
        color = containerColor,
    ) {
        when {
            journal.images.isNotEmpty() -> {
                val coverPath = remember(journal.images, journal.mediaLayout) {
                    if (journal.mediaLayout == null) {
                        journal.images.last()
                    } else {
                        val blocks = reconcileMediaLayout(
                            images = journal.images,
                            audios = journal.audios,
                            songDetails = journal.songDetails,
                            location = journal.location,
                            savedLayout = journal.mediaLayout
                        )
                        firstMediaPath(blocks, journal.images) ?: journal.images.last()
                    }
                }
                MosaicCard(
                    mediaList = listOf(coverPath),
                    enablePlayback = false,
                    modifier = Modifier.fillMaxSize(),
                    operations = mediaOperations,
                    roundedCornerShape = shape
                )
            }
            songDetails != null -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    RestrictedAsyncImage(
                        imageUrl = songDetails.thumbnailUrl,
                        localPath = songDetails.localThumbnailPath,
                        contentDescription = songDetails.title,
                        modifier = Modifier.fillMaxSize(),
                        iconSize = 24.dp,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(20.dp)
                            .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.music_note_24px),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.book_5_24px),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}
