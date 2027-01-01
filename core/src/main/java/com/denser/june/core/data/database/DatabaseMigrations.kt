package com.denser.june.core.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.denser.june.core.domain.logging.AppLogger

object DatabaseMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Running database migration from version 1 to 2..."
            )
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `tags` (
                    `tagId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, 
                    `name` TEXT NOT NULL
                )
            """.trimIndent())
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `journal_tag_cross_ref` (
                    `id` INTEGER NOT NULL, 
                    `tagId` INTEGER NOT NULL, 
                    PRIMARY KEY(`id`, `tagId`)
                )
            """.trimIndent())
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_tag_cross_ref_tagId` ON `journal_tag_cross_ref` (`tagId`)")
            db.execSQL("ALTER TABLE `journals` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Successfully completed database migration from version 1 to 2."
            )
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Running database migration from version 2 to 3..."
            )
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `journals_new` (
                    `id` TEXT NOT NULL, 
                    `title` TEXT NOT NULL, 
                    `content` TEXT NOT NULL, 
                    `emoji` TEXT, 
                    `images` TEXT NOT NULL, 
                    `location` TEXT, 
                    `songDetails` TEXT, 
                    `tags` TEXT NOT NULL, 
                    `createdAt` INTEGER NOT NULL DEFAULT 0, 
                    `updatedAt` INTEGER, 
                    `dateTime` INTEGER NOT NULL, 
                    `isBookmarked` INTEGER NOT NULL, 
                    `isArchived` INTEGER NOT NULL, 
                    `isDraft` INTEGER NOT NULL, 
                    `deletedAt` INTEGER, 
                    `syncedAt` INTEGER DEFAULT NULL, 
                    `cloudId` TEXT DEFAULT NULL, 
                    PRIMARY KEY(`id`)
                )
            """.trimIndent())
            
            db.execSQL("""
                INSERT INTO journals_new (id, title, content, emoji, images, location, songDetails, tags, createdAt, updatedAt, dateTime, isBookmarked, isArchived, isDraft)
                SELECT CAST(id AS TEXT), title, content, emoji, images, location, songDetails, tags, createdAt, updatedAt, dateTime, isBookmarked, isArchived, isDraft FROM journals
            """.trimIndent())
            
            db.execSQL("DROP TABLE journals")
            db.execSQL("ALTER TABLE journals_new RENAME TO journals")

            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `journal_tag_cross_ref_new` (
                    `id` TEXT NOT NULL, 
                    `tagId` INTEGER NOT NULL, 
                    PRIMARY KEY(`id`, `tagId`)
                )
            """.trimIndent())
            
            db.execSQL("""
                INSERT INTO journal_tag_cross_ref_new (id, tagId)
                SELECT CAST(id AS TEXT), tagId FROM journal_tag_cross_ref
            """.trimIndent())
            
            db.execSQL("DROP TABLE journal_tag_cross_ref")
            db.execSQL("ALTER TABLE journal_tag_cross_ref_new RENAME TO journal_tag_cross_ref")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_tag_cross_ref_tagId` ON `journal_tag_cross_ref` (`tagId`)")

            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `deleted_journal_tombstones` (
                    `id` TEXT NOT NULL, 
                    `deletedAt` INTEGER NOT NULL, 
                    PRIMARY KEY(`id`)
                )
            """.trimIndent())
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Successfully completed database migration from version 2 to 3."
            )
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Running database migration from version 3 to 4..."
            )
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `tags_new` (
                    `name` TEXT NOT NULL,
                    PRIMARY KEY(`name`)
                )
            """.trimIndent())

            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `journal_tag_cross_ref_new` (
                    `id` TEXT NOT NULL,
                    `tagName` TEXT NOT NULL,
                    PRIMARY KEY(`id`, `tagName`)
                )
            """.trimIndent())

            db.execSQL("""
                INSERT OR IGNORE INTO journal_tag_cross_ref_new (id, tagName)
                SELECT ref.id, t.name
                FROM journal_tag_cross_ref ref
                INNER JOIN tags t ON ref.tagId = t.tagId
            """.trimIndent())

            db.execSQL("""
                INSERT OR IGNORE INTO tags_new (name)
                SELECT DISTINCT name FROM tags
            """.trimIndent())

            db.execSQL("DROP TABLE journal_tag_cross_ref")
            db.execSQL("ALTER TABLE journal_tag_cross_ref_new RENAME TO journal_tag_cross_ref")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_tag_cross_ref_tagName` ON `journal_tag_cross_ref` (`tagName`)")

            db.execSQL("DROP TABLE tags")
            db.execSQL("ALTER TABLE tags_new RENAME TO tags")
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Successfully completed database migration from version 3 to 4."
            )
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Running database migration from version 4 to 5..."
            )
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `song_library` (
                    `contentHash` TEXT NOT NULL,
                    `localPath` TEXT NOT NULL,
                    `localArtPath` TEXT,
                    `sourceUrl` TEXT,
                    `sourceType` TEXT NOT NULL DEFAULT 'LINK',
                    `title` TEXT NOT NULL,
                    `artistName` TEXT NOT NULL,
                    `albumName` TEXT,
                    `genre` TEXT,
                    `thumbnailUrl` TEXT,
                    `addedAt` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`contentHash`)
                )
            """.trimIndent())
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Successfully completed database migration from version 4 to 5."
            )
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Running database migration from version 5 to 6..."
            )
            db.execSQL("ALTER TABLE `journals` ADD COLUMN `isLocked` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `journals` ADD COLUMN `theme` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `journals` ADD COLUMN `font` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `journals` ADD COLUMN `fontVariation` TEXT DEFAULT NULL")
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Successfully completed database migration from version 5 to 6."
            )
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Running database migration from version 6 to 7..."
            )
            db.execSQL("ALTER TABLE `journals` ADD COLUMN `audios` TEXT NOT NULL DEFAULT '[]'")
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Successfully completed database migration from version 6 to 7."
            )
        }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Running database migration from version 7 to 8..."
            )
            db.execSQL("ALTER TABLE `tags` ADD COLUMN `category` TEXT NOT NULL DEFAULT 'Spaces'")
            db.execSQL("ALTER TABLE `tags` ADD COLUMN `displayName` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `tags` ADD COLUMN `icon` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `tags` ADD COLUMN `imageFileName` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `tags` ADD COLUMN `shape` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `tags` ADD COLUMN `isExplicit` INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE `tags` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")

            db.execSQL("""
                UPDATE `tags`
                SET `category` = CASE
                    WHEN `name` LIKE '@%' THEN 'People'
                    WHEN `name` LIKE '#%' THEN 'Topics'
                    ELSE 'Spaces'
                END
            """.trimIndent())

            db.execSQL("""
                UPDATE `tags`
                SET `isExplicit` = 0
                WHERE `name` NOT IN (
                    SELECT DISTINCT ref.tagName
                    FROM `journal_tag_cross_ref` ref
                    INNER JOIN `journals` j ON ref.id = j.id
                    WHERE j.deletedAt IS NULL AND j.isLocked = 0
                )
            """.trimIndent())

            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `deleted_tag_tombstones` (
                    `name` TEXT NOT NULL,
                    `deletedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`name`)
                )
            """.trimIndent())
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Successfully completed database migration from version 7 to 8."
            )
        }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Running database migration from version 8 to 9..."
            )
            db.execSQL("ALTER TABLE `journals` ADD COLUMN `mediaLayout` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `journals` ADD COLUMN `locations` TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("""
                UPDATE `journals`
                SET `locations` = '[' || `location` || ']'
                WHERE `location` IS NOT NULL AND TRIM(`location`) != '' AND `location` != 'null'
            """.trimIndent())
            db.execSQL("ALTER TABLE `journals` ADD COLUMN `songs` TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("""
                UPDATE `journals`
                SET `songs` = '[' || `songDetails` || ']'
                WHERE `songDetails` IS NOT NULL AND TRIM(`songDetails`) != '' AND `songDetails` != 'null'
            """.trimIndent())
            AppLogger.d(
                AppLogger.Category.DATABASE,
                "DatabaseMigrations",
                "Successfully completed database migration from version 8 to 9."
            )
        }
    }
}

