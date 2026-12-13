package com.denser.june.presentation.components.journal

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.utils.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JournalCard(
    journal: Journal,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    is24Hour: Boolean = false,
    showDate: Boolean = false,
    isHighlighted: Boolean = false,
    actionIcon: Int? = null,
    onActionClick: (() -> Unit)? = null,
    onToggleBookmark: (() -> Unit)? = null,
    onJournalClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    colors: JournalCardColors = rememberJournalCardColors(journal),
    extraBadgeText: String? = null,
    leadingContent: (@Composable RowScope.() -> Unit)? = null
) {
    val displayTitle = rememberJournalDisplayTitle(journal)
    val formattedDate = remember(journal.dateTime) { journal.dateTime.toFullDate() }
    var everHighlighted by remember { mutableStateOf(isHighlighted) }
    if (isHighlighted) everHighlighted = true

    val highlightBorderColor = if (everHighlighted) {
        animateColorAsState(
            targetValue = if (isHighlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
            } else {
                Color.Transparent
            },
            animationSpec = tween(durationMillis = 600),
            label = "journal_card_highlight"
        ).value
    } else {
        Color.Transparent
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (everHighlighted && highlightBorderColor.alpha > 0f) {
                    Modifier.border(width = 2.dp, color = highlightBorderColor, shape = shape)
                } else Modifier
            )
            .clip(shape)
            .combinedClickable(
                enabled = onJournalClick != null || onLongClick != null,
                onClick = { onJournalClick?.invoke() },
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(
            containerColor = colors.containerColor
        ),
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null) {
                leadingContent()
                Spacer(modifier = Modifier.width(4.dp))
            } else {
                JournalThumbnail(
                    journal = journal,
                    containerColor = colors.innerContainerColor,
                    mediaOperations = DefaultCardMediaOperations
                )
                Spacer(modifier = Modifier.width(14.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.dateColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    JuneBadge(
                        show = journal.isDraft,
                        icon = R.drawable.edit_24px_fill
                    )

                    JuneBadge(
                        show = !extraBadgeText.isNullOrBlank(),
                        icon = R.drawable.schedule_24px,
                        label = extraBadgeText
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            JournalActionButton(
                isBookmarked = journal.isBookmarked,
                innerContainerColor = colors.innerContainerColor,
                actionIcon = actionIcon,
                onActionClick = onActionClick,
                onToggleBookmark = onToggleBookmark
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HighlightJournalCard(
    journal: Journal,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    is24Hour: Boolean = false,
    isHighlighted: Boolean = false,
    actionIcon: Int? = null,
    onActionClick: (() -> Unit)? = null,
    onToggleBookmark: (() -> Unit)? = null,
    onJournalClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    colors: JournalCardColors = rememberJournalCardColors(journal),
    extraBadgeText: String? = null
) {
    if (journal.images.isEmpty()) {
        JournalCard(
            journal = journal,
            modifier = modifier,
            shape = shape,
            is24Hour = is24Hour,
            isHighlighted = isHighlighted,
            actionIcon = actionIcon,
            onActionClick = onActionClick,
            onToggleBookmark = onToggleBookmark,
            onJournalClick = onJournalClick,
            onLongClick = onLongClick,
            colors = colors,
            extraBadgeText = extraBadgeText
        )
    } else {
        val displayImages = remember(journal.images) {
            journal.images.reversed().take(3)
        }
        val displayTitle = rememberJournalDisplayTitle(journal)
        val dayText = remember(journal.dateTime) { journal.dateTime.toDayOfMonth() }
        val monthText = remember(journal.dateTime) { journal.dateTime.toShortMonth() }
        var everHighlighted by remember { mutableStateOf(isHighlighted) }
        if (isHighlighted) everHighlighted = true

        val highlightBorderColor = if (everHighlighted) {
            animateColorAsState(
                targetValue = if (isHighlighted) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                } else {
                    Color.Transparent
                },
                animationSpec = tween(durationMillis = 600),
                label = "highlight_journal_card_border"
            ).value
        } else {
            Color.Transparent
        }

        Card(
            modifier = modifier
                .fillMaxWidth()
                .then(
                    if (everHighlighted && highlightBorderColor.alpha > 0f) {
                        Modifier.border(width = 2.dp, color = highlightBorderColor, shape = shape)
                    } else Modifier
                )
                .clip(shape)
                .combinedClickable(
                    enabled = onJournalClick != null || onLongClick != null,
                    onClick = { onJournalClick?.invoke() },
                    onLongClick = onLongClick
                ),
            colors = CardDefaults.cardColors(
                containerColor = colors.containerColor
            ),
            shape = shape
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = dayText,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = monthText,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.dateColor,
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(3.dp))

                        JournalMetadataBadges(
                            journal = journal,
                            extraBadgeText = extraBadgeText
                        )
                    }
                    JournalActionButton(
                        isBookmarked = journal.isBookmarked,
                        innerContainerColor = colors.innerContainerColor,
                        actionIcon = actionIcon,
                        onActionClick = onActionClick,
                        onToggleBookmark = onToggleBookmark
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                JournalMosaicCard(
                    mediaList = displayImages,
                    enablePlayback = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.7f),
                    operations = DefaultCardMediaOperations,
                    roundedCornerShape = RoundedCornerShape(16.dp)
                )
            }
        }
    }
}