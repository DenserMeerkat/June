package com.denser.june.presentation.screens.editor.components.tags

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.*
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.overlay.*
import com.denser.june.presentation.components.tags.TagCustomizationSheet
import com.denser.june.presentation.navigation.LocalIsSplitLayoutActive

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun JournalTagsSheet(
    tags: List<String>,
    availableTags: List<Tag>,
    onSaveTags: (List<String>) -> Unit,
    onSaveTagCustomization: (
        existingTag: Tag?,
        canonicalName: String,
        category: TagCategory,
        displayName: String?,
        icon: String?,
        imageFileName: String?,
        shape: TagShape?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val isSplitLayoutActive = LocalIsSplitLayoutActive.current
    val state = rememberJournalTagsState(initialTags = tags, availableTags = availableTags)

    var showInfoSheet by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var customizingTag by remember { mutableStateOf<Tag?>(null) }
    var creatingCategory by remember { mutableStateOf<TagCategory?>(null) }

    val hasActiveSubModal =
        showInfoSheet || showExitDialog || creatingCategory != null || customizingTag != null

    JuneFullPaneOverlay(
        onDismiss = onDismiss,
        visible = !isDismissing,
        dismissOnBackPress = !state.hasChanges,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) { requestDismiss ->
        BackHandler(enabled = state.hasChanges && !hasActiveSubModal) {
            showExitDialog = true
        }

        if (showInfoSheet) {
            TagInfoSheet(onDismiss = { showInfoSheet = false })
        }

        if (showExitDialog) {
            JuneActionSheet(
                onDismiss = { showExitDialog = false },
                onConfirm = {
                    onSaveTags(state.localTags)
                    isDismissing = true
                },
                title = stringResource(R.string.save_changes_title),
                description = stringResource(R.string.unsaved_tags_message),
                confirmButtonText = stringResource(R.string.action_save),
                confirmIcon = R.drawable.file_save_24px,
                dismissButtonText = stringResource(R.string.action_discard),
                dismissIcon = R.drawable.close_24px,
                onDismissAction = { requestDismiss() },
                icon = R.drawable.file_save_24px
            )
        }

        if (creatingCategory != null || customizingTag != null) {
            val editing = customizingTag
            TagCustomizationSheet(
                existingTag = editing,
                initialCategory = editing?.category ?: creatingCategory ?: TagCategory.People,
                initialInput = if (editing == null) state.cleanQuery else "",
                existingTagNames = state.existingTagNames,
                onDismiss = {
                    creatingCategory = null
                    customizingTag = null
                },
                onSave = { result ->
                    onSaveTagCustomization(
                        editing,
                        result.canonicalName,
                        result.category,
                        result.displayName,
                        result.icon,
                        result.imageFileName,
                        result.shape
                    )
                    state.applySavedCustomization(editing, result.canonicalName)
                    creatingCategory = null
                    customizingTag = null
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            JournalTagsTopBar(
                hasChanges = state.hasChanges,
                onInfoClick = { showInfoSheet = true },
                onCancelClick = {
                    if (state.hasChanges) showExitDialog = true else requestDismiss()
                },
                onConfirmClick = {
                    if (state.hasChanges) onSaveTags(state.localTags)
                    isDismissing = true
                }
            )

            JuneAdaptiveOverlaySplit(
                isSplitLayoutActive = isSplitLayoutActive,
                primaryWeight = 0.38f,
                secondaryWeight = 0.62f,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                primaryContent = { isSideBySide, paneModifier ->
                    if (isSideBySide) {
                        ActiveTagsRegion(
                            activeTags = state.activeGrouped,
                            useFlowLayout = true,
                            onRemove = state::toggleTag,
                            onCustomize = { customizingTag = it },
                            modifier = paneModifier
                        )
                    } else {
                        AnimatedVisibility(
                            visible = !WindowInsets.isImeVisible,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            ActiveTagsRegion(
                                activeTags = state.activeGrouped,
                                useFlowLayout = false,
                                onRemove = state::toggleTag,
                                onCustomize = { customizingTag = it },
                                modifier = paneModifier.padding(bottom = 12.dp)
                            )
                        }
                    }
                },
                secondaryPanel = { panelModifier, panelShape, applyNavPadding ->
                    TagLibraryPanel(
                        selectedTab = state.selectedTab,
                        onTabSelect = { state.selectedTab = it },
                        query = state.query,
                        cleanQuery = state.cleanQuery,
                        isSearching = state.trimmedQuery.isNotEmpty(),
                        filteredLibrary = state.filteredLibrary,
                        selectedTagNames = state.localTagsSet,
                        existingTagNames = state.existingTagNames,
                        onQueryChange = state::updateQuery,
                        onToggleTag = state::toggleTag,
                        onCustomizeTag = { customizingTag = it },
                        onCreateCategory = { creatingCategory = it },
                        panelShape = panelShape,
                        applyNavigationBarsPadding = applyNavPadding,
                        modifier = panelModifier
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalTagsTopBar(
    hasChanges: Boolean,
    onInfoClick: () -> Unit,
    onCancelClick: () -> Unit,
    onConfirmClick: () -> Unit
) {
    JuneTopAppBar(
        type = JuneAppBarType.Small,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.tags),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = onInfoClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.info_24px),
                        contentDescription = stringResource(R.string.how_tags_work),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        navigationIcon = {
            JuneCloseButton(
                onClick = onCancelClick,
                contentDescription = stringResource(R.string.action_cancel)
            )
        },
        actions = {
            JuneTopBarConfirmButton(
                iconRes = R.drawable.check_24px,
                labelRes = R.string.action_done,
                isPrimary = hasChanges,
                enabled = true,
                onClick = onConfirmClick
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    )
}
