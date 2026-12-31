package com.denser.june.presentation.screens.settings.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.denser.june.core.domain.model.enums.EditorLayoutDirection
import com.denser.june.core.domain.model.enums.LockType
import com.denser.june.presentation.screens.settings.SettingsState
import com.denser.june.presentation.screens.settings.screens.trash.binRetentionLabel
import com.denser.june.presentation.screens.settings.tiles.*
import java.time.format.TextStyle
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.utils.LanguageHelper
import androidx.compose.ui.res.stringResource
import com.denser.june.core.R

data class SettingsTriggers(
    val onDeleteAllJournals: () -> Unit = {},
    val onThemeSheetClick: (com.denser.june.presentation.components.color.ColorTab) -> Unit = {},
    val onLicenseClick: () -> Unit = {},
    val onMapAttributionsClick: () -> Unit = {},
    val onAboutLibrariesClick: () -> Unit = {},
    val onFontCreditsClick: () -> Unit = {},
    val onChangelogClick: () -> Unit = {},
    val onCheckForUpdatesClick: () -> Unit = {},
    val onCheckForUpdatesLongClick: () -> Unit = {},
    val onAboutHeaderClick: () -> Unit = {}
)

val LocalSettingsTriggers = staticCompositionLocalOf { SettingsTriggers() }

data class SettingTile(
    val key: String,
    val title: String,
    val subtitle: (Context, SettingsState) -> String?,
    val category: String,
    val keywords: List<String> = emptyList(),
    val content: @Composable () -> Unit
)

object SettingsTileRegistry {
    @Composable
    fun getTiles(): List<SettingTile> {
        return listOf(
            SettingTile(
                key = "ALWAYS_OPEN_NEW_NOTE",
                title = stringResource(R.string.always_open_new_note),
                subtitle = { _, _ -> null },
                category = "General",
                keywords = listOf("open", "new", "note", "start", "startup", "always", "editor"),
                content = { NewNoteTile() }
            ),
            SettingTile(
                key = "OPEN_IN_READ_MODE",
                title = stringResource(R.string.open_in_read_mode),
                subtitle = { _, _ -> null },
                category = "General",
                keywords = listOf("open", "read", "mode", "view", "preview", "editor"),
                content = { ReadModeTile() }
            ),
            SettingTile(
                key = "REMINDERS",
                title = stringResource(R.string.reminders),
                subtitle = { context, _ -> context.getString(R.string.reminders_desc) },
                category = "General",
                keywords = listOf("reminder", "notification", "schedule", "alert"),
                content = { RemindersTile() }
            ),
            SettingTile(
                key = "INCLUDE_TIME",
                title = stringResource(R.string.include_time),
                subtitle = { _, _ -> null },
                category = "General",
                keywords = listOf("time", "include", "journal", "auto"),
                content = { IncludeTimeTile() }
            ),
            SettingTile(
                key = "HAPTIC_FEEDBACK",
                title = stringResource(R.string.haptic_feedback),
                subtitle = { _, _ -> null },
                category = "General",
                keywords = listOf("haptic", "feedback", "vibration", "touch", "tactile"),
                content = { HapticFeedbackTile() }
            ),
            SettingTile(
                key = "TIME_FORMAT",
                title = stringResource(R.string.time_format),
                subtitle = { context, state ->
                    if (state.timeFormat == TimeFormat.TWELVE_HOUR)
                        context.getString(R.string.time_format_12h)
                    else
                        context.getString(R.string.time_format_24h)
                },
                category = "General",
                keywords = listOf("time", "clock", "hour", "format", "12", "24"),
                content = { TimeFormatTile() }
            ),
            SettingTile(
                key = "MAP_SETTINGS",
                title = stringResource(R.string.map_settings),
                subtitle = { context, _ -> context.getString(R.string.map_settings_desc) },
                category = "General",
                keywords = listOf("map", "maptiler", "stadia", "mapbox", "key", "style", "settings", "carto"),
                content = { MapSettingsTile() }
            ),
            SettingTile(
                key = "MARKDOWN_EDITOR",
                title = stringResource(R.string.markdown),
                subtitle = { _, _ -> null },
                category = "General",
                keywords = listOf("markdown", "editor", "rich", "text", "format", "plain"),
                content = { MarkdownEditorTile() }
            ),
            SettingTile(
                key = "EDITOR_TOOLBAR",
                title = stringResource(R.string.edit_toolbar),
                subtitle = { _, _ -> null },
                category = "General",
                keywords = listOf("editor", "toolbar", "formatting", "buttons", "reorder", "customize", "markdown"),
                content = { EditorToolbarTile() }
            ),
            SettingTile(
                key = "KEYBOARD_CAPITALIZATION",
                title = stringResource(R.string.keyboard_capitalization),
                subtitle = { _, _ -> null },
                category = "General",
                keywords = listOf("keyboard", "capitalization", "casing", "auto", "letters", "sentences"),
                content = { KeyboardCapitalizationTile() }
            ),
            SettingTile(
                key = "EDITOR_DIRECTION",
                title = stringResource(R.string.editor_direction),
                subtitle = { context, state ->
                    if (state.editorLayoutDirection == EditorLayoutDirection.AUTO)
                        context.getString(R.string.editor_direction_auto)
                    else
                        state.editorLayoutDirection.name
                },
                category = "General",
                keywords = listOf("editor", "direction", "rtl", "ltr", "writing", "auto", "text"),
                content = { EditorDirectionTile() }
            ),
            SettingTile(
                key = "COMPRESS_PHOTOS",
                title = stringResource(R.string.compress_photos),
                subtitle = { _, state ->
                    if (state.isCompressPhotosEnabled) {
                        when {
                            state.photoCompressionQuality <= 70 -> "Low"
                            state.photoCompressionQuality <= 80 -> "Medium"
                            else -> "High"
                        }
                    } else null
                },
                category = "General",
                keywords = listOf("compress", "photo", "image", "quality", "size"),
                content = { CompressPhotosTile() }
            ),
            SettingTile(
                key = "COMPRESS_VIDEOS",
                title = stringResource(R.string.compress_videos),
                subtitle = { _, state ->
                    if (state.isCompressVideosEnabled) {
                        when (state.videoCompressionQuality) {
                            480 -> "480p"
                            720 -> "720p"
                            else -> "1080p"
                        }
                    } else null
                },
                category = "General",
                keywords = listOf("compress", "video", "quality", "size", "480p", "720p", "1080p"),
                content = { CompressVideosTile() }
            ),
            SettingTile(
                key = "COMPRESS_AUDIO",
                title = stringResource(R.string.compress_audio),
                subtitle = { _, state ->
                    if (state.isCompressAudioEnabled) {
                        "${state.audioCompressionQuality} kbps"
                    } else null
                },
                category = "General",
                keywords = listOf("compress", "audio", "voice", "quality", "size", "bitrate", "recording"),
                content = { CompressAudioTile() }
            ),
            SettingTile(
                key = "START_OF_WEEK",
                title = stringResource(R.string.start_of_week),
                subtitle = { _, state -> state.startOfWeek.getDisplayName(TextStyle.FULL, java.util.Locale.getDefault()) },
                category = "General",
                keywords = listOf("start", "week", "day", "calendar", "sunday", "monday"),
                content = { StartOfWeekTile() }
            ),
            SettingTile(
                key = "DELETE_ALL_JOURNALS",
                title = stringResource(R.string.delete_all_journals),
                subtitle = { context, _ -> context.getString(R.string.delete_all_journals_desc) },
                category = "Data & Sync",
                keywords = listOf("delete", "remove", "erase", "all", "journals", "clear"),
                content = { DeleteAllJournalsTile() }
            ),
            SettingTile(
                key = "LANGUAGE",
                title = stringResource(R.string.language),
                subtitle = { context, _ -> LanguageHelper.getCurrentLanguageNativeName(context) },
                category = "Appearance",
                keywords = listOf("language", "locale", "translation", "i18n", "arabic", "spanish", "german", "french", "persian"),
                content = { LanguageTile() }
            ),
            SettingTile(
                key = "FORCE_LTR_APP_LAYOUT",
                title = stringResource(R.string.force_ltr_layout),
                subtitle = { _, _ -> null },
                category = "Appearance",
                keywords = listOf("force", "ltr", "rtl", "layout", "direction", "app", "navigation", "arabic", "persian", "hebrew"),
                content = { ForceLtrAppLayoutTile() }
            ),
            SettingTile(
                key = "APP_THEME",
                title = stringResource(R.string.app_theme),
                subtitle = { context, state -> context.getString(state.appTheme.themeMode.stringRes) },
                category = "Appearance",
                keywords = listOf("theme", "dark", "light", "mode", "amoled", "color"),
                content = { AppThemeTile() }
            ),
            SettingTile(
                key = "APP_FONT",
                title = stringResource(R.string.app_font),
                subtitle = { _, state -> state.appTheme.appFont },
                category = "Appearance",
                keywords = listOf("font", "typography", "text", "style", "size"),
                content = { AppFontTile() }
            ),
            SettingTile(
                key = "AMOLED",
                title = stringResource(R.string.amoled),
                subtitle = { _, _ -> null },
                category = "Appearance",
                keywords = listOf("amoled", "black", "dark", "oled", "battery"),
                content = { AmoledTile() }
            ),
            SettingTile(
                key = "MATERIAL_THEME",
                title = stringResource(R.string.material_theme),
                subtitle = { _, _ -> null },
                category = "Appearance",
                keywords = listOf("material", "you", "dynamic", "color", "wallpaper"),
                content = { MaterialThemeTile() }
            ),
            SettingTile(
                key = "SEED_COLOR",
                title = stringResource(R.string.seed_color),
                subtitle = { _, _ -> null },
                category = "Appearance",
                keywords = listOf("seed", "color", "picker", "accent", "custom"),
                content = { SeedColorTile() }
            ),
            SettingTile(
                key = "PALETTE_SELECTION",
                title = stringResource(R.string.palette_selection),
                subtitle = { context, _ -> context.getString(R.string.palette_selection_desc) },
                category = "Appearance",
                keywords = listOf("palette", "style", "theme", "tonal", "scheme"),
                content = { PaletteSettingsItem() }
            ),
            SettingTile(
                key = "APP_LOCK",
                title = stringResource(R.string.lock_method),
                subtitle = { context, state ->
                    if (state.isAppLockEnabled) {
                        when (state.lockType) {
                            LockType.BIOMETRIC -> context.getString(R.string.same_as_screen_lock)
                            LockType.PIN -> context.getString(R.string.custom_pin)
                            LockType.PASSWORD -> context.getString(R.string.custom_password)
                            LockType.PATTERN -> context.getString(R.string.custom_pattern)
                        }
                    } else {
                        context.getString(R.string.no_lock)
                    }
                },
                category = "Privacy & Security",
                keywords = listOf("lock", "security", "pin", "biometric", "password", "privacy"),
                content = { AppLockTile() }
            ),
            SettingTile(
                key = "VAULT_LOCK",
                title = stringResource(R.string.vault),
                subtitle = { context, _ -> context.getString(R.string.vault_desc) },
                category = "Privacy & Security",
                keywords = listOf("vault", "lock", "security", "pin", "password", "pattern", "protect"),
                content = { VaultLockTile() }
            ),
            SettingTile(
                key = "SCREEN_PRIVACY",
                title = stringResource(R.string.screen_privacy),
                subtitle = { context, _ -> context.getString(R.string.screen_privacy_desc) },
                category = "Privacy & Security",
                keywords = listOf("screenshot", "privacy", "screen", "recents", "secure"),
                content = { ScreenPrivacyTile() }
            ),
            SettingTile(
                key = "INTERNET_ACCESS",
                title = stringResource(R.string.internet_access),
                subtitle = { _, _ -> null },
                category = "Privacy & Security",
                keywords = listOf("internet", "network", "wifi", "offline", "data"),
                content = { InternetAccessTile() }
            ),
            SettingTile(
                key = "LOCATION_PERMISSION",
                title = stringResource(R.string.location),
                subtitle = { _, _ -> null },
                category = "Privacy & Security",
                keywords = listOf("location", "permission", "gps", "map", "place"),
                content = { LocationPermissionTile() }
            ),
            SettingTile(
                key = "NOTIFICATION_PERMISSION",
                title = stringResource(R.string.notification),
                subtitle = { _, _ -> null },
                category = "Privacy & Security",
                keywords = listOf("notification", "permission", "alert", "reminder"),
                content = { NotificationPermissionTile() }
            ),
            SettingTile(
                key = "MICROPHONE_PERMISSION",
                title = stringResource(R.string.microphone),
                subtitle = { _, _ -> null },
                category = "Privacy & Security",
                keywords = listOf("microphone", "mic", "audio", "record", "permission"),
                content = { MicrophonePermissionTile() }
            ),

            SettingTile(
                key = "CLOUD_SYNC",
                title = stringResource(R.string.cloud_sync),
                subtitle = { _, _ -> null },
                category = "Data & Sync",
                keywords = listOf("cloud", "sync", "google", "drive", "backup", "webdav"),
                content = { CloudSyncTile() }
            ),
            SettingTile(
                key = "BACKUP",
                title = stringResource(R.string.action_backup),
                subtitle = { _, _ -> null },
                category = "Data & Sync",
                keywords = listOf("backup", "export", "save", "data", "zip", "archive"),
                content = { BackupTile() }
            ),
            SettingTile(
                key = "RESTORE",
                title = stringResource(R.string.action_restore),
                subtitle = { _, _ -> null },
                category = "Data & Sync",
                keywords = listOf("restore", "import", "load", "recover", "data", "backup"),
                content = { RestoreTile() }
            ),
            SettingTile(
                key = "AUTO_BACKUP",
                title = stringResource(R.string.auto_backup),
                subtitle = { _, _ -> null },
                category = "Data & Sync",
                keywords = listOf("auto", "backup", "automatic", "schedule", "daily", "charging"),
                content = { AutoBackupTile() }
            ),
            SettingTile(
                key = "SETTINGS_BACKUP",
                title = stringResource(R.string.settings_backup),
                subtitle = { _, _ -> null },
                category = "Data & Sync",
                keywords = listOf("settings", "backup", "preferences", "config", "restore"),
                content = { SettingsBackupTile() }
            ),
            SettingTile(
                key = "EXPORT_MARKDOWN",
                title = stringResource(R.string.export_markdown_archive),
                subtitle = { context, _ -> context.getString(R.string.export_markdown_archive_desc) },
                category = "Data & Sync",
                keywords = listOf("markdown", "export", "md", "archive", "notes", "text"),
                content = { ExportMarkdownTile() }
            ),
            SettingTile(
                key = "IMPORT_MARKDOWN",
                title = stringResource(R.string.import_markdown),
                subtitle = { context, _ -> context.getString(R.string.import_markdown_desc) },
                category = "Data & Sync",
                keywords = listOf("markdown", "import", "md", "notes", "text", "zip"),
                content = { ImportMarkdownTile() }
            ),
            SettingTile(
                key = "IMPORT_OTHER_APPS",
                title = stringResource(R.string.import_other_apps),
                subtitle = { _, _ -> null },
                category = "Data & Sync",
                keywords = listOf("import", "migrate", "apps", "day one", "journey", "diarium", "storypad", "daily", "you"),
                content = { ImportOtherAppsTile() }
            ),
            SettingTile(
                key = "BIN_PREFERENCES",
                title = stringResource(R.string.bin_preferences),
                subtitle = { context, state -> binRetentionLabel(context, state.binRetention) },
                category = "Data & Sync",
                keywords = listOf("bin", "trash", "retention", "auto", "delete", "purge", "cleanup", "storage", "days"),
                content = { BinPreferencesTile() }
            ),
            SettingTile(
                key = "ABOUT_HEADER",
                title = stringResource(R.string.about_june),
                subtitle = { context, _ -> context.getString(R.string.about_june_desc) },
                category = "About",
                keywords = listOf("about", "version", "github", "developer", "author"),
                content = { AboutHeaderTile() }
            ),
            SettingTile(
                key = "DEVELOPER",
                title = stringResource(R.string.developer_profile),
                subtitle = { _, _ -> "Denser Meerkat" },
                category = "About",
                keywords = listOf("developer", "author", "meerkat", "denser", "github", "email"),
                content = { DeveloperTile() }
            ),
            SettingTile(
                key = "LICENSE",
                title = stringResource(R.string.license),
                subtitle = { context, _ -> context.getString(R.string.gpl_license_desc) },
                category = "About",
                keywords = listOf("license", "gpl", "open", "source", "terms"),
                content = { LicenseTile() }
            ),
            SettingTile(
                key = "ABOUT_LIBRARIES",
                title = stringResource(R.string.about_libraries),
                subtitle = { context, _ -> context.getString(R.string.about_libraries_desc) },
                category = "About",
                keywords = listOf("libraries", "licenses", "open", "source", "dependency"),
                content = { AboutLibrariesTile() }
            ),
            SettingTile(
                key = "MAP_CREDITS",
                title = stringResource(R.string.map_credits),
                subtitle = { context, _ -> context.getString(R.string.map_credits_desc) },
                category = "About",
                keywords = listOf("map", "attributions", "licenses", "credits", "osm", "maptiler", "mapbox", "stadia", "carto"),
                content = { MapCreditsTile() }
            ),
            SettingTile(
                key = "FONT_CREDITS",
                title = stringResource(R.string.font_credits),
                subtitle = { context, _ -> context.getString(R.string.font_credits_desc) },
                category = "About",
                keywords = listOf("font", "typography", "licenses", "credits", "google", "roboto", "recursive", "shantell"),
                content = { FontCreditsTile() }
            ),
            SettingTile(
                key = "CHANGELOG",
                title = stringResource(R.string.changelog),
                subtitle = { context, _ -> context.getString(R.string.changelog_desc) },
                category = "About",
                keywords = listOf("changelog", "release", "history", "notes", "version", "updates", "announcements"),
                content = { ChangelogTile() }
            ),
            SettingTile(
                key = "TRANSLATE",
                title = stringResource(R.string.translate_app),
                subtitle = { context, _ -> context.getString(R.string.help_translate_desc) },
                category = "About",
                keywords = listOf("translate", "weblate", "translation", "i18n", "languages", "crowd", "community"),
                content = { TranslateTile() }
            ),
            SettingTile(
                key = "CHECK_FOR_UPDATES",
                title = stringResource(R.string.check_for_updates),
                subtitle = { context, _ -> context.getString(R.string.check_for_updates_desc) },
                category = "About",
                keywords = listOf("update", "check", "version", "github", "playstore", "latest", "frequency", "schedule"),
                content = { CheckForUpdatesTile() }
            ),
        )
    }

    @Composable
    fun getTilesForCategory(category: String): List<SettingTile> {
        return getTiles().filter { it.category == category }
    }

    @Composable
    fun getTile(key: String): SettingTile? {
        return getTiles().find { it.key == key }
    }
}
