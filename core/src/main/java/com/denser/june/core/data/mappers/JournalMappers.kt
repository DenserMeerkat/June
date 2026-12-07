package com.denser.june.core.data.mappers

import com.denser.june.core.data.database.journal.*
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.*

fun JournalEntity.asDomain(): Journal {
    return Journal(
        id = id,
        title = title,
        content = content,
        emoji = emoji,
        images = images,
        location = location,
        songDetails = songDetails,
        audios = audios,
        tags = tags,
        createdAt = createdAt,
        updatedAt = updatedAt,
        dateTime = dateTime,
        isBookmarked = isBookmarked,
        isArchived = isArchived,
        isDraft = isDraft,
        isLocked = isLocked,
        theme = theme,
        font = font,
        fontVariation = fontVariation,
        deletedAt = deletedAt,
        syncedAt = syncedAt,
        cloudId = cloudId
    )
}

fun Journal.asEntity(): JournalEntity {
    return JournalEntity(
        id = id,
        title = title,
        content = content,
        emoji = emoji,
        images = images,
        location = location,
        songDetails = songDetails,
        audios = audios,
        tags = tags,
        createdAt = createdAt,
        updatedAt = updatedAt,
        dateTime = dateTime,
        isBookmarked = isBookmarked,
        isArchived = isArchived,
        isDraft = isDraft,
        isLocked = isLocked,
        theme = theme,
        font = font,
        fontVariation = fontVariation,
        deletedAt = deletedAt,
        syncedAt = syncedAt,
        cloudId = cloudId
    )
}

fun List<JournalEntity>.asDomain(): List<Journal> = map { it.asDomain() }
fun List<Journal>.asEntity(): List<JournalEntity> = map { it.asEntity() }

fun TagEntity.asDomain(entryCount: Int = 0): Tag = Tag(
    name = name,
    category = TagCategory.fromName(category, name),
    displayName = displayName,
    icon = icon,
    imageFileName = imageFileName,
    shape = TagShape.fromName(shape),
    isExplicit = isExplicit,
    updatedAt = updatedAt,
    entryCount = entryCount
)

fun TagWithCount.asDomain(): Tag = Tag(
    name = name,
    category = TagCategory.fromName(category, name),
    displayName = displayName,
    icon = icon,
    imageFileName = imageFileName,
    shape = TagShape.fromName(shape),
    isExplicit = isExplicit,
    updatedAt = updatedAt,
    entryCount = entryCount
)

fun Tag.asEntity(): TagEntity = TagEntity(
    name = name,
    category = category.name,
    displayName = displayName,
    icon = icon,
    imageFileName = imageFileName,
    shape = shape?.name,
    isExplicit = isExplicit,
    updatedAt = updatedAt
)