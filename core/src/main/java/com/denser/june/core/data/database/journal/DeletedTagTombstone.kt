package com.denser.june.core.data.database.journal

import androidx.room.*

@Entity(tableName = "deleted_tag_tombstones")
data class DeletedTagTombstone(
    @PrimaryKey
    val name: String,
    val deletedAt: Long = System.currentTimeMillis()
)
