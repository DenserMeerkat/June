package com.denser.june.presentation.screens.editor.components.tags

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.presentation.components.JuneTooltip
import com.denser.june.presentation.components.overlay.*
import com.denser.june.presentation.components.tags.TagAvatar
import com.denser.june.presentation.utils.TagUiUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
fun TagPreviewSheet(
    tag: Tag,
    onViewJournals: () -> Unit,
    onDismiss: () -> Unit
) {
    val journalRepo = koinInject<JournalRepository>()
    val spec = TagUiUtils.getCategoryUiSpec(tag.category)
    val journalsLabel = stringResource(R.string.journals)
    val sheetBg = MaterialTheme.colorScheme.surfaceContainerLow
    val entryCount by produceState<Int?>(initialValue = tag.entryCount.takeIf { it > 0 }, tag.name) {
        value = withContext(Dispatchers.IO) {
            journalRepo.observeTag(tag.name).first()?.entryCount ?: tag.entryCount
        }
    }

    JuneBottomSheet(
        onDismiss = onDismiss,
        containerColor = sheetBg,
        showCloseButton = true,
        dragHandle = { JuneDragHandle(padding = PaddingValues(top = 12.dp, bottom = 0.dp)) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(modifier = Modifier.size(96.dp)) {
                TagAvatar(tag = tag, size = 96.dp)
                Surface(
                    shape = CircleShape,
                    color = spec.containerColor,
                    border = BorderStroke(2.dp, sheetBg),
                    modifier = Modifier
                        .size(30.dp)
                        .align(Alignment.BottomEnd)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(spec.filledIconRes),
                            contentDescription = tag.category.label,
                            tint = spec.color,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = tag.effectiveLabel,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tag.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                entryCount?.let { count ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.book_5_24px),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = pluralStringResource(R.plurals.entries_count, count, count),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            JuneTooltip(text = journalsLabel) {
                FilledTonalIconButton(
                    onClick = {
                        dismiss()
                        onViewJournals()
                    },
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.chevron_right_24px),
                        contentDescription = journalsLabel,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}
