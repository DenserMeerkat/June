package com.denser.june

import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.core.domain.model.enums.TagShape
import com.denser.june.presentation.components.pickers.icon.BundledIcon
import com.denser.june.presentation.components.pickers.icon.IconAssets
import com.denser.june.presentation.components.tags.TagCustomizationState
import com.denser.june.presentation.components.tags.TagEditorTab
import com.denser.june.presentation.components.tags.deriveTagInitialInputs
import org.junit.Assert.*
import org.junit.Test

class TagCustomizationStateTest {

    private val sampleAssets = IconAssets(
        icons = listOf(
            BundledIcon(
                id = "home",
                name = "Home",
                category = "home",
                paths = listOf("M0 0h24v24H0z"),
                isStarter = true
            ),
            BundledIcon(
                id = "rocket_launch",
                name = "Rocket Launch",
                category = "travel",
                paths = listOf("M0 0h24v24H0z"),
                isStarter = false
            )
        ),
        byCategory = emptyMap(),
        byId = mapOf(
            "home" to BundledIcon(
                id = "home",
                name = "Home",
                category = "home",
                paths = listOf("M0 0h24v24H0z"),
                isStarter = true
            ),
            "rocket_launch" to BundledIcon(
                id = "rocket_launch",
                name = "Rocket Launch",
                category = "travel",
                paths = listOf("M0 0h24v24H0z"),
                isStarter = false
            )
        )
    )

    private fun createState(
        existingTag: Tag? = null,
        initialCategory: TagCategory = existingTag?.category ?: TagCategory.Spaces,
        existingTagNames: Set<String> = emptySet(),
        isPlus: Boolean = false
    ): TagCustomizationState {
        val displayName = when {
            existingTag == null -> ""
            existingTag.category == TagCategory.Spaces -> existingTag.name
            else -> existingTag.displayName ?: existingTag.cleanName
        }
        return TagCustomizationState(
            existingTag = existingTag,
            initialCategory = initialCategory,
            initialDisplayName = displayName,
            initialHandle = existingTag?.cleanName ?: "",
            initialHandleEditedManually = existingTag != null,
            initialIconId = existingTag?.icon,
            initialImageFileName = existingTag?.imageFileName,
            initialShape = existingTag?.shape ?: initialCategory.defaultShape(),
            initialTab = TagEditorTab.SHAPE,
            initialExistingTagNames = existingTagNames,
            initialIsPlus = isPlus,
            initialIconAssets = sampleAssets
        )
    }

    @Test
    fun displayNameAutoDerivesHandleUntilEditedManually() {
        val state = createState(initialCategory = TagCategory.People)

        state.updateDisplayName("Alice Smith")
        assertEquals("Alice_Smith", state.handleInput)
        assertEquals("@Alice_Smith", state.resolvedCanonical)

        state.updatePrefixedHandle("ali")
        assertTrue(state.handleEditedManually)
        state.updateDisplayName("Alice Johnson")
        assertEquals("ali", state.handleInput)
        assertEquals("@ali", state.resolvedCanonical)

        val result = state.buildSaveResult()
        assertNotNull(result)
        assertEquals("@ali", result!!.canonicalName)
        assertEquals("Alice Johnson", result.displayName)
    }

    @Test
    fun duplicateDetectionRespectsExistingTagCaseInsensitively() {
        val existing = Tag(name = "Work", category = TagCategory.Spaces)
        val state = createState(
            existingTag = existing,
            existingTagNames = setOf("Work", "Travel", "@alice")
        )

        assertFalse(state.isDuplicate)
        assertFalse(state.hasChanges)

        state.updateSpaceHandle("travel")
        assertTrue(state.isDuplicate)
        assertFalse(state.isValid)

        state.updateSpaceHandle("Journal")
        assertFalse(state.isDuplicate)
        assertTrue(state.isValid)
        assertTrue(state.hasChanges)
    }

    @Test
    fun categorySwitchUpdatesDefaultShapeAndFlagsMove() {
        val existing = Tag(name = "Travel", category = TagCategory.Spaces)
        val state = createState(existingTag = existing)

        assertEquals(TagShape.SQUARE, state.selectedShape)
        assertFalse(state.isCategoryChanged)

        state.selectCategory(TagCategory.Topics)
        assertTrue(state.isCategoryChanged)
        assertEquals(TagShape.SUNNY, state.selectedShape)
        assertEquals("#Travel", state.resolvedCanonical)
    }

    @Test
    fun plusGatingRequiresPlusOnlyForNewPlusShapeOrIcon() {
        val existing = Tag(
            name = "@alice",
            category = TagCategory.People,
            icon = "rocket_launch",
            shape = TagShape.HEART
        )
        val state = createState(existingTag = existing, isPlus = false)

        // Keeping existing Plus icon/shape does not require unlocking Plus again
        assertFalse(state.requiresPlusOnSave)

        // Selecting a starter icon clears image and does not require Plus
        state.selectIcon("home")
        assertFalse(state.requiresPlusOnSave)

        // Switching to a new Plus shape requires Plus
        state.selectShape(TagShape.FLOWER)
        assertTrue(state.requiresPlusOnSave)
    }

    @Test
    fun imageAndIconSelectionAreMutuallyExclusive() {
        val state = createState()

        state.selectIcon("home")
        assertEquals("home", state.iconId)
        assertNull(state.imageFileName)

        state.applyPickedImage("tag_abc.jpg")
        assertEquals("tag_abc.jpg", state.imageFileName)
        assertNull(state.iconId)

        state.selectIcon("home")
        assertEquals("home", state.iconId)
        assertNull(state.imageFileName)

        state.clearAvatar()
        assertFalse(state.hasCustomAvatar)
    }

    @Test
    fun initialInputPrefillsSpacesAndPrefixedCategoriesCleanly() {
        val peopleInputs = deriveTagInitialInputs(
            existingTag = null,
            category = TagCategory.People,
            initialInput = "  Alice Smith  "
        )
        assertEquals("Alice Smith", peopleInputs.displayName)
        assertEquals("Alice_Smith", peopleInputs.handle)

        val spaceInputs = deriveTagInitialInputs(
            existingTag = null,
            category = TagCategory.Spaces,
            initialInput = "#Work Log"
        )
        assertEquals("", spaceInputs.displayName)
        assertEquals("Work Log", spaceInputs.handle)
    }
}
