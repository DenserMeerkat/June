package com.denser.june.presentation.navigation

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import com.denser.june.core.domain.model.*
import com.denser.june.presentation.components.JuneMediaLightbox
import com.denser.june.presentation.screens.editor.*
import com.denser.june.presentation.screens.editor.screens.*
import com.denser.june.presentation.screens.home.HomeScreen
import com.denser.june.presentation.screens.home.tags.TagDetailScreen
import com.denser.june.presentation.screens.home.tags.TagDetailVM
import com.denser.june.presentation.screens.search.SearchScreen
import com.denser.june.presentation.screens.settings.SettingsScreen
import com.denser.june.presentation.screens.settings.screens.*
import com.denser.june.presentation.screens.settings.screens.reminder.ReminderScreen
import com.denser.june.presentation.screens.settings.screens.sync.SyncScreen
import com.denser.june.presentation.screens.settings.screens.trash.BinPreferencesScreen
import com.denser.june.presentation.screens.settings.screens.trash.BinScreen
import com.denser.june.presentation.screens.settings.screens.vault.VaultScreen
import com.denser.june.presentation.theme.JuneThemeWrapper
import org.koin.compose.viewmodel.koinViewModel

internal fun EntryProviderScope<Route>.homeAndEditorEntries(
    navigator: AppNavigator,
    fadeTransitionMetadata: Map<String, Any>,
    editorVmForRoute: (Route.Editor) -> EditorVM,
    tagDetailVmForRoute: (Route.TagDetail) -> TagDetailVM,
    activeEditorVM: () -> EditorVM?,
) {
    entry<Route.Home>(
        metadata = SplitPaneScene.primaryPane(SplitScope.Home)
    ) {
        HomeScreen()
    }

    entry<Route.Search>(
        metadata = SplitPaneScene.primaryPane(SplitScope.Home) + fadeTransitionMetadata
    ) {
        SearchScreen()
    }

    entry<Route.TagDetail>(
        metadata = SplitPaneScene.primaryPane(SplitScope.Home)
    ) { route ->
        val viewModel = remember(route) { tagDetailVmForRoute(route) }
        key(route.tagName) {
            TagDetailScreen(tagName = route.tagName, viewModel = viewModel)
        }
    }

    entry<Route.Editor>(
        metadata = SplitPaneScene.secondaryPane(SplitScope.Home)
    ) { route ->
        val viewModel = remember(route) { editorVmForRoute(route) }
        key(route) {
            EditorScreen(viewModel = viewModel)
        }
    }

    entry<Route.Items>(
        metadata = SplitPaneScene.secondaryPane(SplitScope.Home)
    ) {
        EditorThemedContent(activeEditorVM()) { editorVM, _ ->
            ItemsScreen(viewModel = editorVM)
        }
    }

    entry<Route.AddSong>(
        metadata = SplitPaneScene.secondaryPane(SplitScope.Home)
    ) {
        EditorThemedContent(activeEditorVM()) { editorVM, _ ->
            AddSongScreen(
                viewModel = editorVM,
                onNavigateBack = { navigator.navigateBack() }
            )
        }
    }

    entry<Route.RecordAudio>(
        metadata = SplitPaneScene.secondaryPane(SplitScope.Home) + fadeTransitionMetadata
    ) { route ->
        EditorThemedContent(activeEditorVM()) { editorVM, _ ->
            RecordAudioScreen(
                viewModel = editorVM,
                initialAudioId = route.initialAudioId,
                onNavigateBack = { navigator.navigateBack() }
            )
        }
    }

    entry<Route.MediaViewerRoute>(
        metadata = fadeTransitionMetadata
    ) { route ->
        JuneMediaLightbox(
            mediaPaths = route.mediaPaths,
            initialIndex = route.initialIndex,
            dateTime = route.dateTime,
            allowCompression = false
        )
    }

    entry<Route.JournalMediaDetail>(
        metadata = fadeTransitionMetadata
    ) { route ->
        EditorThemedContent(activeEditorVM()) { editorVM, state ->
            val allEditorImages = remember(state.images, state.audios, state.songDetails, state.location, state.mediaLayout) {
                val blocks = reconcileMediaLayout(
                    images = state.images,
                    audios = state.audios,
                    songDetails = state.songDetails,
                    location = state.location,
                    savedLayout = state.mediaLayout
                )
                flattenMediaPaths(blocks)
            }
            val editorImages = remember(allEditorImages) {
                allEditorImages.filterNot { it.startsWith("content://") }
            }
            val skippedBefore = remember(allEditorImages, route.initialIndex) {
                allEditorImages
                    .take(route.initialIndex.coerceIn(0, allEditorImages.size))
                    .count { it.startsWith("content://") }
            }
            val safeInitialIndex = (route.initialIndex - skippedBefore)
                .coerceIn(0, (editorImages.size - 1).coerceAtLeast(0))
            JuneMediaLightbox(
                mediaPaths = editorImages,
                initialIndex = safeInitialIndex,
                dateTime = route.dateTime ?: state.dateTime,
                journalId = route.journalId,
                allowCompression = !state.isReadMode,
                onDeleteMedia = if (state.isReadMode) null else { path ->
                    editorVM.onAction(EditorAction.RemoveImage(path))
                },
                onMediaCompressed = if (state.isReadMode) null else { _ ->
                    editorVM.onAction(EditorAction.Refresh)
                }
            )
        }
    }
}

internal fun EntryProviderScope<Route>.settingsEntries() {
    val settingsPaneMetadata = SplitPaneScene.secondaryPane(SplitScope.Settings)

    entry<Route.Settings>(
        metadata = SplitPaneScene.primaryPane(SplitScope.Settings)
    ) {
        SettingsScreen()
    }

    entry<Route.GeneralSettings>(metadata = settingsPaneMetadata) { GeneralSettingsScreen() }
    entry<Route.EditorSettings>(metadata = settingsPaneMetadata) { EditorSettingsScreen() }
    entry<Route.MapSettings>(metadata = settingsPaneMetadata) { MapSettingsScreen() }
    entry<Route.AppearanceSettings>(metadata = settingsPaneMetadata) { AppearanceSettingsScreen() }
    entry<Route.PrivacySecuritySettings>(metadata = settingsPaneMetadata) { PrivacySecuritySettingsScreen() }
    entry<Route.SyncBackupSettings>(metadata = settingsPaneMetadata) { DataSyncSettingsScreen() }
    entry<Route.AboutSettings>(metadata = settingsPaneMetadata) { AboutSettingsScreen() }
    entry<Route.AppLockSettings>(metadata = settingsPaneMetadata) { AppLockSettingsScreen() }
    entry<Route.VaultLockSettings>(metadata = settingsPaneMetadata) { VaultLockSettingsScreen() }

    entry<Route.PinSetup> { route -> PinSetupScreen(forVault = route.forVault) }
    entry<Route.PasswordSetup> { route -> PasswordSetupScreen(forVault = route.forVault) }
    entry<Route.PatternSetup> { route -> PatternSetupScreen(forVault = route.forVault) }
    entry<Route.RecoverySetup> { route ->
        RecoverySetupScreen(lockType = route.lockType, forVault = route.forVault)
    }

    entry<Route.Vault>(metadata = settingsPaneMetadata) { VaultScreen() }
    entry<Route.Bin>(metadata = settingsPaneMetadata) { BinScreen() }
    entry<Route.BinPreferences>(metadata = settingsPaneMetadata) { BinPreferencesScreen() }
    entry<Route.SyncSettings>(metadata = settingsPaneMetadata) { SyncScreen() }
    entry<Route.ReminderSettings>(metadata = settingsPaneMetadata) { ReminderScreen() }
    entry<Route.Fonts>(metadata = settingsPaneMetadata) { route ->
        FontSelectionScreen(type = route.type)
    }
    entry<Route.DeveloperSettings>(metadata = settingsPaneMetadata) { DeveloperSettingsScreen() }
    entry<Route.ConsoleLogs>(metadata = settingsPaneMetadata) { ConsoleLogsScreen() }
}

@Composable
private fun EditorThemedContent(
    resolvedVM: EditorVM?,
    content: @Composable (EditorVM, EditorState) -> Unit,
) {
    val editorVM = resolvedVM ?: koinViewModel()
    val state by editorVM.state.collectAsStateWithLifecycle()
    JuneThemeWrapper(
        theme = state.theme,
        font = state.font,
        fontVariation = state.fontVariation
    ) {
        content(editorVM, state)
    }
}
