package com.denser.june.presentation.navigation

import com.denser.june.core.domain.model.enums.FontType
import com.denser.june.core.domain.model.enums.LockType
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

interface HomeSplitEntry
interface TopLevelSettingsEntry

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Home : Route

    @Serializable
    data object Search : Route, HomeSplitEntry

    @Serializable
    data class TagDetail(val tagName: String) : Route, HomeSplitEntry

    @Serializable
    data class Editor(
        val journalId: String? = null,
        val initialDate: Long? = null,
        val initialTags: List<String>? = null,
        val initialTitle: String? = null,
        val initialContent: String? = null,
        val initialEmoji: String? = null,
        val sessionNonce: Long = 0L,
        val isAutoDocked: Boolean = false
    ) : Route, HomeSplitEntry

    @Serializable
    data class JournalMedia(val journalId: String) : Route, HomeSplitEntry

    @Serializable
    data object AddSong : Route, HomeSplitEntry

    @Serializable
    data class RecordAudio(val initialAudioId: String? = null) : Route, HomeSplitEntry

    @Serializable
    data class JournalMediaDetail(
        val journalId: String,
        val initialIndex: Int,
        val dateTime: Long? = null
    ) : Route, HomeSplitEntry

    @Serializable
    data class MediaViewerRoute(
        val mediaPaths: List<String>,
        val initialIndex: Int,
        val dateTime: Long? = null
    ) : Route, HomeSplitEntry

    @Serializable
    data object Bin : Route, TopLevelSettingsEntry

    @Serializable
    data object BinPreferences : Route

    @Serializable
    data object Vault : Route, TopLevelSettingsEntry

    @Serializable
    data object VaultSettings : Route

    @Serializable
    data object SyncSettings : Route

    @Serializable
    data object ReminderSettings : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data object GeneralSettings : Route, TopLevelSettingsEntry

    @Serializable
    data object EditorSettings : Route, TopLevelSettingsEntry

    @Serializable
    data object AppearanceSettings : Route, TopLevelSettingsEntry

    @Serializable
    data object PrivacySecuritySettings : Route, TopLevelSettingsEntry

    @Serializable
    data object SyncBackupSettings : Route, TopLevelSettingsEntry

    @Serializable
    data object AboutSettings : Route, TopLevelSettingsEntry

    @Serializable
    data object AppLockSettings : Route

    @Serializable
    data object VaultLockSettings : Route

    @Serializable
    data class PinSetup(val forVault: Boolean = false) : Route

    @Serializable
    data class PasswordSetup(val forVault: Boolean = false) : Route

    @Serializable
    data class PatternSetup(val forVault: Boolean = false) : Route

    @Serializable
    data class RecoverySetup(val lockType: LockType = LockType.PIN, val forVault: Boolean = false) : Route

    @Serializable
    data class Fonts(val type: FontType = FontType.APP) : Route

    @Serializable
    data object MapSettings : Route

    @Serializable
    data object DeveloperSettings : Route

    @Serializable
    data object ConsoleLogs : Route
}