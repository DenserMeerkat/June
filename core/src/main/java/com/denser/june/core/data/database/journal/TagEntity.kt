package com.denser.june.core.data.database.journal

import androidx.room.*
import com.denser.june.core.domain.model.enums.TagCategory

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey
    val name: String,
    val category: String = TagCategory.Spaces.name,
    val displayName: String? = null,
    val icon: String? = null,
    val imageFileName: String? = null,
    val shape: String? = null,
    val isExplicit: Boolean = true,
    val updatedAt: Long = 0L
)
