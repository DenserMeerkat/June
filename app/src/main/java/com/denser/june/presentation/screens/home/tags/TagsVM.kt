package com.denser.june.presentation.screens.home.tags

import androidx.lifecycle.*
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.utils.TagUtils
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class TagsVM(
    private val repository: JournalRepository
) : ViewModel() {

    private val _selectedCategory = MutableStateFlow(TagCategory.Spaces)
    val selectedCategory = _selectedCategory.asStateFlow()

    private val _createTagEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val createTagEvents: SharedFlow<Unit> = _createTagEvents.asSharedFlow()

    val allTags: StateFlow<List<Tag>?> = repository.observeTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val tagsForCategory: StateFlow<List<Tag>?> =
        combine(allTags, _selectedCategory) { tags, category ->
            tags?.filter { it.category == category }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun selectCategory(category: TagCategory) {
        _selectedCategory.value = category
    }

    fun requestCreateTag() {
        _createTagEvents.tryEmit(Unit)
    }

    fun saveTag(
        existingTag: Tag?,
        canonicalName: String,
        category: TagCategory,
        displayName: String?,
        icon: String?,
        imageFileName: String?,
        shape: TagShape?
    ) {
        viewModelScope.launch {
            if (existingTag != null) {
                if (existingTag.name != canonicalName) {
                    repository.renameTag(existingTag.name, canonicalName)
                    _selectedCategory.value = category
                }
                repository.updateTagCustomization(
                    name = canonicalName,
                    displayName = displayName,
                    icon = icon,
                    imageFileName = imageFileName,
                    shape = shape
                )
            } else {
                repository.upsertTag(
                    Tag(
                        name = canonicalName,
                        category = category,
                        displayName = displayName,
                        icon = icon,
                        imageFileName = imageFileName,
                        shape = shape
                    )
                )
                _selectedCategory.value = category
            }
        }
    }

    fun renameTag(oldName: String, newNameInput: String) {
        val trimmedInput = newNameInput.trim()
        val targetCategory = TagUtils.getCategoryForTag(trimmedInput)
        val cleanName = TagUtils.getCleanTagName(trimmedInput)
        val newTag = TagUtils.appendPrefix(cleanName, targetCategory)
        if (oldName == newTag) return

        viewModelScope.launch {
            repository.renameTag(oldName, newTag)
            _selectedCategory.value = targetCategory
        }
    }

    fun deleteTag(tagName: String) {
        viewModelScope.launch {
            repository.deleteTag(tagName)
        }
    }
}
