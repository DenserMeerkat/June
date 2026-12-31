package com.denser.june.presentation.screens.editor.components.toolbar

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.EditorToolbarConfig
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.overlay.JuneFullPaneOverlay
import com.denser.june.presentation.utils.rememberJuneHaptics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolbarSheet(
    config: EditorToolbarConfig,
    onConfigChange: (EditorToolbarConfig) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberJuneHaptics()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var draftConfig by remember { mutableStateOf(config) }
    var pendingSavedConfig by remember { mutableStateOf<EditorToolbarConfig?>(null) }

    val commit: (EditorToolbarConfig) -> Unit = { updated ->
        val normalized = updated.normalize()
        draftConfig = normalized
        pendingSavedConfig = normalized
        onConfigChange(normalized)
    }

    val dragState = remember(listState, scope) {
        ToolbarDragState(
            listState = listState,
            scope = scope,
            getConfig = { draftConfig },
            onMoveInSection = { group, from, to ->
                draftConfig = draftConfig.withMovedItemInSection(group, from, to)
            },
            onDragFinished = { commit(draftConfig) },
            onStartHaptic = { haptics.longPress() },
            onSwapHaptic = { haptics.segmentTick() }
        )
    }

    DisposableEffect(dragState) { onDispose { dragState.cancel() } }

    LaunchedEffect(config, dragState.isDragging) {
        when {
            pendingSavedConfig != null -> if (config == pendingSavedConfig) pendingSavedConfig = null
            !dragState.isDragging && config != draftConfig -> draftConfig = config
        }
    }

    JuneFullPaneOverlay(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) { requestDismiss ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(modifier = Modifier.fillMaxSize()) {
            JuneTopAppBar(
                type = JuneAppBarType.Small,
                title = { Text(stringResource(R.string.edit_toolbar)) },
                navigationIcon = { JuneCloseButton(onClick = requestDismiss) },
                actions = {
                    if (draftConfig != EditorToolbarConfig.DEFAULT) {
                        TextButton(
                            onClick = {
                                haptics.confirm()
                                pendingSavedConfig = EditorToolbarConfig.DEFAULT
                                draftConfig = EditorToolbarConfig.DEFAULT
                                onReset()
                            }
                        ) {
                            Text(stringResource(R.string.action_reset))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                )
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 16.dp)
            ) {
                EditorToolbarPreview(config = draftConfig)
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp + navBarBottom)
                ) {
                    draftConfig.sectionOrder.forEachIndexed { sectionIndex, group ->
                        val sectionItems = draftConfig.itemsIn(group)
                        item(key = "section_header_${group.name}") {
                            ToolbarSectionHeader(
                                title = group.title,
                                activeCount = sectionItems.count { it.enabled },
                                totalCount = sectionItems.size,
                                canMoveUp = sectionIndex > 0,
                                canMoveDown = sectionIndex < draftConfig.sectionOrder.lastIndex,
                                onMoveUp = {
                                    haptics.segmentTick()
                                    commit(draftConfig.withMovedSection(sectionIndex, sectionIndex - 1))
                                },
                                onMoveDown = {
                                    haptics.segmentTick()
                                    commit(draftConfig.withMovedSection(sectionIndex, sectionIndex + 1))
                                },
                                modifier = Modifier
                                    .animateItem()
                                    .padding(start = 24.dp, end = 16.dp)
                                    .padding(top = if (sectionIndex == 0) 4.dp else 18.dp, bottom = 6.dp)
                            )
                        }

                        itemsIndexed(items = sectionItems, key = { _, entry -> entry.item.name }) { index, entry ->
                            val isDragging = dragState.draggingItem == entry.item
                            val placement = if (isDragging) Modifier else Modifier.animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null,
                                placementSpec = spring(
                                    stiffness = Spring.StiffnessMediumLow,
                                    dampingRatio = Spring.DampingRatioNoBouncy
                                )
                            )
                            ToolbarItemRow(
                                entry = entry,
                                index = index,
                                count = sectionItems.size,
                                isDragging = isDragging,
                                dragState = dragState,
                                onToggle = { enabled ->
                                    haptics.toggle(enabled)
                                    commit(draftConfig.withItemEnabled(entry.item, enabled))
                                },
                                modifier = placement
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = if (index < sectionItems.lastIndex) 2.dp else 0.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
