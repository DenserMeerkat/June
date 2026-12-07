package com.denser.june.presentation.components.tags

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.core.domain.preferences.EmojiPreferences
import com.denser.june.core.media.storage.TagMediaStorage
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.overlay.JuneAdaptiveOverlaySplit
import com.denser.june.presentation.components.overlay.JuneFullPaneOverlay
import com.denser.june.presentation.components.pickers.icon.IconCatalog
import com.denser.june.presentation.navigation.LocalIsSplitLayoutActive
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.plus.LocalPlusSheetController
import com.denser.june.presentation.utils.TagUiUtils
import com.denser.june.presentation.utils.UiUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
fun TagCustomizationSheet(
    existingTag: Tag? = null,
    initialCategory: TagCategory = existingTag?.category ?: TagCategory.Spaces,
    initialInput: String = "",
    existingTagNames: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onSave: (TagCustomizationResult) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isPlus = LocalIsPlus.current
    val plusSheetController = LocalPlusSheetController.current
    val emojiPreferences = koinInject<EmojiPreferences>()
    val isSplitLayoutActive = LocalIsSplitLayoutActive.current
    val coroutineScope = rememberCoroutineScope()

    val recentIconIds = remember {
        mutableStateListOf<String>().apply {
            addAll(emojiPreferences.getRecentIcons())
        }
    }

    val iconAssets = IconCatalog.rememberAssets()
    val state = rememberTagCustomizationState(
        existingTag = existingTag,
        initialCategory = initialCategory,
        existingTagNames = existingTagNames,
        isPlus = isPlus,
        iconAssets = iconAssets,
        initialInput = initialInput
    )

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val savedFileName = withContext(Dispatchers.IO) {
                    TagMediaStorage.persistTagImage(context, uri)
                }
                savedFileName?.let(state::applyPickedImage)
            }
        }
    }

    val launchImagePicker = {
        imagePicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val commitSave = {
        state.buildSaveResult()?.let { result ->
            result.icon?.takeIf { it.isNotBlank() }?.let { icon ->
                emojiPreferences.addRecentIcon(icon)
                recentIconIds.remove(icon)
                recentIconIds.add(0, icon)
            }
            onSave(result)
        }
    }

    val categorySpec = TagUiUtils.getCategoryUiSpec(state.category)

    JuneFullPaneOverlay(onDismiss = onDismiss) { requestDismiss ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            TagCustomizationTopBar(
                title = if (!state.isEditMode) {
                    stringResource(R.string.new_param, state.category.singularLabel)
                } else {
                    stringResource(R.string.action_edit)
                },
                isEditMode = state.isEditMode,
                hasChanges = state.hasChanges,
                isValid = state.isValid,
                requiresPlusOnSave = state.requiresPlusOnSave,
                onDismiss = {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    requestDismiss()
                },
                onSaveClick = {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    if (state.requiresPlusOnSave) {
                        plusSheetController.show { commitSave() }
                    } else {
                        commitSave()
                    }
                }
            )

            JuneAdaptiveOverlaySplit(
                isSplitLayoutActive = isSplitLayoutActive,
                primaryWeight = 0.42f,
                secondaryWeight = 0.58f,
                compactVerticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                primaryContent = { isSideBySide, paneModifier ->
                    if (isSideBySide) {
                        Column(
                            modifier = paneModifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TagCategorySelector(
                                selectedCategory = state.category,
                                onSelect = state::selectCategory
                            )
                            TagAvatarPreview(
                                tag = state.previewTag,
                                size = 104.dp,
                                hasCustomAvatar = state.hasCustomAvatar,
                                onSelectIcon = { state.selectTab(TagEditorTab.ICON) },
                                onPickImage = launchImagePicker,
                                onClear = state::clearAvatar
                            )
                            TagEditorInputs(
                                category = state.category,
                                accentColor = categorySpec.color,
                                displayNameInput = state.displayNameInput,
                                handleInput = state.handleInput,
                                resolvedCanonical = state.resolvedCanonical,
                                isDuplicate = state.isDuplicate,
                                onDisplayNameChange = state::updateDisplayName,
                                onSpaceHandleChange = state::updateSpaceHandle,
                                onPrefixedHandleChange = state::updatePrefixedHandle,
                                onClearHandle = state::clearHandle
                            )
                            TagValidationBanner(
                                isDuplicate = state.isDuplicate,
                                isCategoryChanged = state.isCategoryChanged,
                                targetCategoryLabel = state.category.label
                            )
                        }
                    } else {
                        Column(
                            modifier = paneModifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TagCategorySelector(
                                selectedCategory = state.category,
                                onSelect = state::selectCategory,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                TagAvatarPreview(
                                    tag = state.previewTag,
                                    size = 84.dp,
                                    hasCustomAvatar = state.hasCustomAvatar,
                                    onSelectIcon = { state.selectTab(TagEditorTab.ICON) },
                                    onPickImage = launchImagePicker,
                                    onClear = state::clearAvatar
                                )

                                TagEditorInputs(
                                    category = state.category,
                                    accentColor = categorySpec.color,
                                    displayNameInput = state.displayNameInput,
                                    handleInput = state.handleInput,
                                    resolvedCanonical = state.resolvedCanonical,
                                    isDuplicate = state.isDuplicate,
                                    onDisplayNameChange = state::updateDisplayName,
                                    onSpaceHandleChange = state::updateSpaceHandle,
                                    onPrefixedHandleChange = state::updatePrefixedHandle,
                                    onClearHandle = state::clearHandle,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            TagValidationBanner(
                                isDuplicate = state.isDuplicate,
                                isCategoryChanged = state.isCategoryChanged,
                                targetCategoryLabel = state.category.label
                            )
                        }
                    }
                },
                secondaryPanel = { panelModifier, panelShape, applyNavPadding ->
                    TagCustomizationPanel(
                        activeTab = state.activeTab,
                        onTabSelect = state::selectTab,
                        selectedShape = state.selectedShape,
                        onShapeSelect = state::selectShape,
                        selectedIconId = state.iconId,
                        onIconSelect = state::selectIcon,
                        iconAssets = iconAssets,
                        recentIconIds = recentIconIds,
                        onRemoveRecentIcon = { removedId ->
                            emojiPreferences.removeRecentIcon(removedId)
                            recentIconIds.remove(removedId)
                        },
                        accentColor = categorySpec.color,
                        accentContainerColor = categorySpec.containerColor,
                        isPlus = isPlus,
                        onPlusClick = { plusSheetController.show() },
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
private fun TagCustomizationTopBar(
    title: String,
    isEditMode: Boolean,
    hasChanges: Boolean,
    isValid: Boolean,
    requiresPlusOnSave: Boolean,
    onDismiss: () -> Unit,
    onSaveClick: () -> Unit
) {
    JuneTopAppBar(
        type = JuneAppBarType.Small,
        title = {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            JuneCloseButton(
                onClick = onDismiss,
                contentDescription = stringResource(R.string.action_cancel)
            )
        },
        actions = {
            val isDoneAction = isEditMode && !hasChanges
            val isPrimary = !isDoneAction && isValid
            JuneTopBarConfirmButton(
                iconRes = if (isPrimary && requiresPlusOnSave) UiUtils.PLUS_ICON_RES else R.drawable.check_24px,
                labelRes = if (isDoneAction) R.string.action_done else R.string.action_save,
                isPrimary = isPrimary,
                enabled = isDoneAction || isValid,
                onClick = if (isDoneAction) onDismiss else onSaveClick
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    )
}
