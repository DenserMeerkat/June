package com.denser.june.presentation.screens.home.timeline.components.journal

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.denser.june.core.domain.model.Journal
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.screens.home.timeline.components.common.TimelineDateColumn
import java.time.LocalDate

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimelineJournalCard(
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
    colors: JournalCardColors = rememberJournalCardColors(journal)
) {
    val displayTitle = rememberJournalDisplayTitle(journal)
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
            verticalAlignment = Alignment.Top
        ) {
            TimelineDateColumn(
                dateTime = journal.dateTime,
                modifier = Modifier.align(Alignment.CenterVertically)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.Top),
                verticalArrangement = Arrangement.Top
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

                JournalMetadataBadges(journal = journal)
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
    }
}

fun LazyListScope.timelineDayGroup(
    date: LocalDate,
    journals: List<Journal>,
    is24Hour: Boolean,
    isHighlighted: Boolean = false,
    activeJournalId: String? = null,
    onToggleBookmark: ((String) -> Unit)? = null,
    onJournalClick: ((Journal) -> Unit)? = null,
    onLongClick: (Journal) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalCount = journals.size
    itemsIndexed(
        items = journals,
        key = { _, journal -> journal.id },
        contentType = { _, _ -> "timeline_journal" }
    ) { index, journal ->
        val shape = rememberJournalGroupShape(index = index, totalCount = totalCount)
        val isLast = index == totalCount - 1
        val itemModifier = modifier
            .fillMaxWidth()
            .padding(bottom = if (isLast) 6.dp else 0.dp)
            .animateItem()

        TimelineJournalCard(
            journal = journal,
            shape = shape,
            is24Hour = is24Hour,
            isHighlighted = isHighlighted || (activeJournalId != null && journal.id == activeJournalId),
            onToggleBookmark = onToggleBookmark?.let { { it(journal.id) } },
            onJournalClick = onJournalClick?.let { { it(journal) } },
            onLongClick = { onLongClick(journal) },
            modifier = itemModifier
        )
    }
}

