package com.denser.june.presentation.components.tags

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.core.domain.model.enums.TagShape
import com.denser.june.core.utils.TagUtils
import com.denser.june.presentation.components.pickers.icon.IconAssets
import com.denser.june.presentation.components.pickers.icon.IconCatalog

enum class TagEditorTab {
    SHAPE,
    ICON
}

@Immutable
data class TagCustomizationResult(
    val canonicalName: String,
    val category: TagCategory,
    val displayName: String?,
    val icon: String?,
    val imageFileName: String?,
    val shape: TagShape?
)

@Stable
class TagCustomizationState(
    val existingTag: Tag?,
    initialCategory: TagCategory,
    initialDisplayName: String,
    initialHandle: String,
    initialHandleEditedManually: Boolean,
    initialIconId: String?,
    initialImageFileName: String?,
    initialShape: TagShape,
    initialTab: TagEditorTab,
    initialExistingTagNames: Set<String>,
    initialIsPlus: Boolean,
    initialIconAssets: IconAssets?
) {
    var category by mutableStateOf(initialCategory)
        private set
    var displayNameInput by mutableStateOf(initialDisplayName)
        private set
    var handleInput by mutableStateOf(initialHandle)
        private set
    var handleEditedManually by mutableStateOf(initialHandleEditedManually)
        private set
    var iconId by mutableStateOf(initialIconId)
        private set
    var imageFileName by mutableStateOf(initialImageFileName)
        private set
    var selectedShape by mutableStateOf(initialShape)
        private set
    var activeTab by mutableStateOf(initialTab)
        private set

    internal var existingTagNames by mutableStateOf(initialExistingTagNames)
    internal var isPlus by mutableStateOf(initialIsPlus)
    internal var iconAssets by mutableStateOf(initialIconAssets)

    val isEditMode: Boolean
        get() = existingTag != null

    val hasCustomAvatar: Boolean
        get() = imageFileName != null || iconId != null

    val resolvedCanonical: String?
        get() {
            val rawHandleSource = if (category == TagCategory.Spaces) {
                handleInput
            } else {
                handleInput.ifBlank { displayNameInput }
            }
            return TagUtils.buildCanonicalName(rawHandleSource, category)
        }

    val isDuplicate: Boolean
        get() {
            val canonical = resolvedCanonical ?: return false
            val isSameExisting = existingTag != null && canonical.equals(existingTag.name, ignoreCase = true)
            return !isSameExisting && existingTagNames.any { it.equals(canonical, ignoreCase = true) }
        }

    val isCategoryChanged: Boolean
        get() = existingTag != null && category != existingTag.category

    val isValid: Boolean
        get() = resolvedCanonical != null && !isDuplicate

    val hasChanges: Boolean
        get() {
            if (existingTag == null) return true
            val currentCleanHandle = resolvedCanonical?.let { TagUtils.getCleanTagName(it) }
            val originalDisplayName = if (existingTag.category == TagCategory.Spaces) null else existingTag.displayName
            val currentDisplayName = if (category == TagCategory.Spaces) {
                null
            } else {
                displayNameInput.trim().takeIf { it.isNotBlank() && it != currentCleanHandle }
            }
            return resolvedCanonical != existingTag.name ||
                category != existingTag.category ||
                currentDisplayName != originalDisplayName ||
                iconId != existingTag.icon ||
                imageFileName != existingTag.imageFileName ||
                selectedShape != existingTag.resolvedShape
        }

    private val selectedIconIsPlus: Boolean
        get() = !iconId.isNullOrBlank() && !IconCatalog.isStarterIcon(iconId, iconAssets)

    private val usesNewPlusIcon: Boolean
        get() = selectedIconIsPlus && iconId != existingTag?.icon

    private val usesNewPlusShape: Boolean
        get() = !selectedShape.isFree && selectedShape != existingTag?.shape

    val requiresPlusOnSave: Boolean
        get() = !isPlus && (usesNewPlusIcon || usesNewPlusShape)

    val previewTag: Tag
        get() = Tag(
            name = resolvedCanonical ?: TagUtils.appendPrefix(handleInput.ifBlank { category.singularLabel }, category),
            category = category,
            displayName = if (category == TagCategory.Spaces) null else displayNameInput.trim().takeIf { it.isNotBlank() },
            icon = iconId,
            imageFileName = imageFileName,
            shape = selectedShape
        )

    fun selectTab(tab: TagEditorTab) {
        activeTab = tab
    }

    fun selectCategory(newCategory: TagCategory) {
        val previousCategory = category
        category = newCategory
        if (previousCategory == TagCategory.Spaces && newCategory != TagCategory.Spaces) {
            displayNameInput = handleInput
            if (!handleEditedManually) {
                handleInput = TagUtils.getCleanTagName(
                    TagUtils.buildCanonicalName(displayNameInput, newCategory).orEmpty()
                )
            }
        } else if (previousCategory != TagCategory.Spaces && newCategory == TagCategory.Spaces) {
            if (displayNameInput.isNotBlank() && handleInput.isBlank()) {
                handleInput = displayNameInput.take(TagUtils.TAG_CHARACTER_LIMIT)
            }
        }
        if (selectedShape == previousCategory.defaultShape()) {
            selectedShape = newCategory.defaultShape()
        }
    }

    fun updateDisplayName(next: String) {
        if (next.length <= TagUtils.DISPLAY_NAME_CHARACTER_LIMIT) {
            displayNameInput = next
            if (!handleEditedManually) {
                val derived = TagUtils.buildCanonicalName(next, category)
                handleInput = derived?.let { TagUtils.getCleanTagName(it) } ?: ""
            }
        }
    }

    fun updateSpaceHandle(next: String) {
        if (next.length <= TagUtils.TAG_CHARACTER_LIMIT) {
            handleInput = next
            handleEditedManually = true
        }
    }

    fun updatePrefixedHandle(next: String) {
        val maxHandleLen = TagUtils.TAG_CHARACTER_LIMIT - 1
        val cleaned = TagUtils.getCleanTagName(next).replace(CONTROL_WHITESPACE_REGEX, "")
        if (cleaned.length <= maxHandleLen) {
            handleInput = cleaned
            handleEditedManually = cleaned.isNotEmpty()
        }
    }

    private companion object {
        val CONTROL_WHITESPACE_REGEX = Regex("[\\n\\r\\t]")
    }

    fun clearHandle() {
        handleInput = ""
        handleEditedManually = category == TagCategory.Spaces
    }

    fun selectShape(shape: TagShape) {
        selectedShape = shape
    }

    fun selectIcon(pickedIconId: String?) {
        iconId = pickedIconId
        if (pickedIconId != null) imageFileName = null
    }

    fun applyPickedImage(savedFileName: String) {
        imageFileName = savedFileName
        iconId = null
    }

    fun clearAvatar() {
        imageFileName = null
        iconId = null
    }

    fun buildSaveResult(): TagCustomizationResult? {
        val canonical = resolvedCanonical ?: return null
        val cleanHandle = TagUtils.getCleanTagName(canonical)
        val displayName = if (category == TagCategory.Spaces) {
            null
        } else {
            displayNameInput.trim().takeIf { it.isNotBlank() && it != cleanHandle }
        }
        val finalShape = selectedShape.takeIf {
            it.isFree || isPlus || usesNewPlusShape || it == existingTag?.shape
        }
        return TagCustomizationResult(
            canonicalName = canonical,
            category = category,
            displayName = displayName,
            icon = iconId,
            imageFileName = imageFileName,
            shape = finalShape
        )
    }
}

internal data class TagInitialInputs(
    val displayName: String,
    val handle: String
)

internal fun deriveTagInitialInputs(
    existingTag: Tag?,
    category: TagCategory,
    initialInput: String
): TagInitialInputs {
    if (existingTag != null) {
        val displayName = if (existingTag.category == TagCategory.Spaces) {
            existingTag.name
        } else {
            existingTag.displayName ?: existingTag.cleanName
        }
        return TagInitialInputs(displayName = displayName, handle = existingTag.cleanName)
    }

    val cleanInitial = TagUtils.getCleanTagName(initialInput.trim())
    return if (category == TagCategory.Spaces) {
        TagInitialInputs(
            displayName = "",
            handle = cleanInitial.take(TagUtils.TAG_CHARACTER_LIMIT)
        )
    } else {
        TagInitialInputs(
            displayName = cleanInitial.take(TagUtils.DISPLAY_NAME_CHARACTER_LIMIT),
            handle = TagUtils.buildCanonicalName(cleanInitial, category)
                ?.let { TagUtils.getCleanTagName(it) }
                .orEmpty()
        )
    }
}

@Composable
fun rememberTagCustomizationState(
    existingTag: Tag?,
    initialCategory: TagCategory,
    existingTagNames: Set<String>,
    isPlus: Boolean,
    iconAssets: IconAssets?,
    initialInput: String = ""
): TagCustomizationState {
    val startCategory = existingTag?.category ?: initialCategory
    val initialInputs = deriveTagInitialInputs(existingTag, startCategory, initialInput)
    val startShape = existingTag?.shape ?: startCategory.defaultShape()

    val savedCategory = rememberSaveable(existingTag?.name, initialCategory, initialInput) { mutableStateOf(startCategory) }
    val savedDisplayName = rememberSaveable(existingTag?.name, initialCategory, initialInput) { mutableStateOf(initialInputs.displayName) }
    val savedHandle = rememberSaveable(existingTag?.name, initialCategory, initialInput) { mutableStateOf(initialInputs.handle) }
    val savedHandleEdited = rememberSaveable(existingTag?.name, initialCategory, initialInput) { mutableStateOf(existingTag != null) }
    val savedIconId = rememberSaveable(existingTag?.name, initialCategory, initialInput) { mutableStateOf(existingTag?.icon) }
    val savedImageFileName = rememberSaveable(existingTag?.name, initialCategory, initialInput) { mutableStateOf(existingTag?.imageFileName) }
    val savedShape = rememberSaveable(existingTag?.name, initialCategory, initialInput) { mutableStateOf(startShape) }
    val savedTab = rememberSaveable(existingTag?.name, initialCategory, initialInput) { mutableStateOf(TagEditorTab.SHAPE) }

    val state = remember(existingTag?.name, initialCategory, initialInput) {
        TagCustomizationState(
            existingTag = existingTag,
            initialCategory = savedCategory.value,
            initialDisplayName = savedDisplayName.value,
            initialHandle = savedHandle.value,
            initialHandleEditedManually = savedHandleEdited.value,
            initialIconId = savedIconId.value,
            initialImageFileName = savedImageFileName.value,
            initialShape = savedShape.value,
            initialTab = savedTab.value,
            initialExistingTagNames = existingTagNames,
            initialIsPlus = isPlus,
            initialIconAssets = iconAssets
        )
    }

    state.existingTagNames = existingTagNames
    state.isPlus = isPlus
    state.iconAssets = iconAssets

    SideEffect {
        savedCategory.value = state.category
        savedDisplayName.value = state.displayNameInput
        savedHandle.value = state.handleInput
        savedHandleEdited.value = state.handleEditedManually
        savedIconId.value = state.iconId
        savedImageFileName.value = state.imageFileName
        savedShape.value = state.selectedShape
        savedTab.value = state.activeTab
    }

    return state
}
