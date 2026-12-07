package com.denser.june.core.domain.model

import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.utils.TagUtils
import kotlinx.serialization.Serializable

@Serializable
data class Tag(
    val name: String,
    val category: TagCategory = TagCategory.fromTag(name),
    val displayName: String? = null,
    val icon: String? = null,
    val imageFileName: String? = null,
    val shape: TagShape? = null,
    val isExplicit: Boolean = true,
    val updatedAt: Long = 0L,
    val entryCount: Int = 0
) {
    val cleanName: String get() = TagUtils.getCleanTagName(name)
    val effectiveLabel: String get() = displayName?.takeIf { it.isNotBlank() } ?: cleanName
    val resolvedShape: TagShape get() = shape ?: category.defaultShape()
}
