package com.denser.june.presentation.screens.settings

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.denser.june.core.domain.backup.BackupOperationStatus
import com.denser.june.core.domain.backup.PreBackupCounts
import com.denser.june.core.domain.importers.ImportSummary
import com.denser.june.core.domain.model.AppTheme
import com.denser.june.core.domain.model.enums.AutoBackupInterval
import com.denser.june.core.domain.model.enums.BinRetention
import com.denser.june.core.domain.model.enums.LockType
import com.denser.june.core.domain.model.enums.MapTheme
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.domain.model.enums.FontType
import com.denser.june.core.domain.model.enums.EditorLayoutDirection
import com.denser.june.core.domain.model.enums.EditorToolbarConfig
import com.denser.june.presentation.utils.AsyncOp
import java.io.File
import java.time.DayOfWeek

@Stable
@Immutable
data class SettingsState(
    val appTheme: AppTheme = AppTheme(),
    val deleteButtonEnabled: Boolean = true,
    val exportState: AsyncOp<File> = AsyncOp.Idle,
    val exportMarkdownState: AsyncOp<File> = AsyncOp.Idle,
    val restoreState: AsyncOp<Unit> = AsyncOp.Idle,
    val importMarkdownState: AsyncOp<Int> = AsyncOp.Idle,
    val appImportState: AsyncOp<ImportSummary> = AsyncOp.Idle,
    val isAppLockEnabled: Boolean = false,
    val lockType: LockType = LockType.BIOMETRIC,
    val pinHash: String? = null,
    val passwordHash: String? = null,
    val patternHash: String? = null,
    val isPlus: Boolean = false,
    val securityQuestion: String? = null,
    val securityAnswerHash: String? = null,
    val isScreenPrivacyEnabled: Boolean = false,
    val isAutoTimeEnabled: Boolean = false,
    val startOfWeek: DayOfWeek = DayOfWeek.SUNDAY,
    val timeFormat: TimeFormat = TimeFormat.TWELVE_HOUR,
    val selectedFontType: FontType = FontType.APP,
    val pendingFontName: String? = null,
    val isInternetAllowed: Boolean = true,
    val mapTheme: MapTheme = MapTheme.APP,
    val isMarkdownEnabled: Boolean = true,
    val alwaysOpenNewNote: Boolean = false,
    val openInReadMode: Boolean = false,
    val isKeyboardCapitalizationEnabled: Boolean = true,
    val editorToolbarConfig: EditorToolbarConfig = EditorToolbarConfig.DEFAULT,
    val editorLayoutDirection: EditorLayoutDirection = EditorLayoutDirection.AUTO,
    val isForceLtrUi: Boolean = true,
    val isCompressPhotosEnabled: Boolean = false,
    val photoCompressionQuality: Int = 80,
    val isCompressVideosEnabled: Boolean = false,
    val videoCompressionQuality: Int = 1080,
    val isCompressAudioEnabled: Boolean = false,
    val audioCompressionQuality: Int = 128,
    val preBackupCounts: PreBackupCounts? = null,
    val backupOperationStatus: BackupOperationStatus = BackupOperationStatus.Idle,
    val autoBackupOperationStatus: BackupOperationStatus = BackupOperationStatus.Idle,
    val restoreOperationStatus: BackupOperationStatus = BackupOperationStatus.Idle,
    val hasMapKeys: Boolean = false,
    val settingsRestoreState: AsyncOp<Unit> = AsyncOp.Idle,
    val isAutoBackupEnabled: Boolean = false,
    val autoBackupFolderUri: String? = null,
    val autoBackupFolderName: String? = null,
    val autoBackupInterval: AutoBackupInterval = AutoBackupInterval.WEEKLY,
    val autoBackupRetentionCount: Int = 3,
    val autoBackupRequireCharging: Boolean = false,
    val autoBackupLastTime: Long = 0L,
    val autoBackupIncludeMedia: Boolean = true,
    val autoBackupIncludeAudios: Boolean = true,
    val autoBackupIncludeSongs: Boolean = true,
    val autoBackupIncludeSettings: Boolean = true,
    val binRetention: BinRetention = BinRetention.THIRTY_DAYS,
    val isHapticFeedbackEnabled: Boolean = true
)
