package com.denser.june.presentation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.MainVM
import com.denser.june.core.domain.billing.BillingHandler
import com.denser.june.presentation.components.overlay.PaneOverlayHost
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.plus.*
import com.denser.june.presentation.screens.settings.components.sheets.UpdatesChangelogBottomSheet
import com.denser.june.presentation.screens.settings.components.sheets.WhatsNewBottomSheet
import com.denser.june.presentation.theme.*
import com.denser.june.presentation.utils.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun JuneApp(
    pendingRoute: Route? = null,
    onRouteConsumed: () -> Unit = {}
) {
    val mainVM: MainVM = koinViewModel()
    val appState by mainVM.state.collectAsStateWithLifecycle()

    val navigator = koinInject<JuneNavigator>()
    val backStack = rememberSaveable(
        saver = listSaver<SnapshotStateList<Route>, String>(
            save = { list -> list.map { Json.encodeToString(Route.serializer(), it) } },
            restore = { savedList ->
                mutableStateListOf<Route>().apply {
                    val restored = savedList.mapNotNull {
                        runCatching { Json.decodeFromString(Route.serializer(), it) }.getOrNull()
                    }
                    addAll(if (restored.isEmpty()) listOf(Route.Home) else restored)
                }
            }
        )
    ) {
        mutableStateListOf<Route>(Route.Home)
    }

    val startupManager = koinInject<StartupManager>()
    val pendingWhatsChanged by startupManager.pendingWhatsChanged.collectAsStateWithLifecycle(initialValue = null)
    val pendingAnnouncements by startupManager.pendingAnnouncements.collectAsStateWithLifecycle(initialValue = emptyList())
    var showFullChangelogSheet by remember { mutableStateOf(false) }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(pendingRoute) {
        pendingRoute?.let { route ->
            while (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
            if (backStack.isEmpty()) {
                backStack.add(Route.Home)
            }
            if (route != Route.Home) {
                backStack.add(route)
            }
            onRouteConsumed()
        }
    }

    LaunchedEffect(Unit) {
        startupManager.checkStartupFlows()
    }

    val adaptiveInfo = currentWindowAdaptiveInfo()
    val windowSizeClass = adaptiveInfo.windowSizeClass
    val windowPosture = adaptiveInfo.windowPosture
    val layoutClass = rememberJuneLayoutClass(windowSizeClass)
    val isSplitActive = layoutClass.isExpandedOrLarger
    val editorSwitchCoordinator = remember(coroutineScope) { EditorSwitchCoordinator(coroutineScope) }

    LaunchedEffect(isSplitActive, backStack.size, backStack.lastOrNull()) {
        if (isSplitActive) {
            when (backStack.lastOrNull()) {
                is Route.Home -> backStack.add(newAutoDockedEditor())
                is Route.Settings -> backStack.add(Route.GeneralSettings)
                else -> Unit
            }
        } else {
            if (!editorSwitchCoordinator.isActiveEditorDirtyOrSaved()) {
                for (i in backStack.lastIndex downTo 0) {
                    val entry = backStack[i]
                    if (entry is Route.Editor && entry.isAutoDocked) {
                        backStack.removeAt(i)
                    }
                }
            }
        }
    }

    val handleBack: () -> Unit = {
        val topRoute = backStack.lastOrNull()
        when {
            isSplitActive &&
                topRoute is Route.Editor &&
                backStack.getOrNull(backStack.lastIndex - 1) is Route.Home -> {
                backStack[backStack.lastIndex] = newAutoDockedEditor()
            }
            isSplitActive &&
                topRoute is TopLevelSettingsEntry &&
                backStack.getOrNull(backStack.lastIndex - 1) is Route.Settings -> {
                backStack.removeAt(backStack.lastIndex)
                backStack.removeAt(backStack.lastIndex)
                if (backStack.isEmpty()) {
                    backStack.add(Route.Home)
                }
            }
            backStack.size > 1 -> {
                backStack.removeAt(backStack.lastIndex)
            }
            backStack.firstOrNull() != Route.Home -> {
                backStack.clear()
                backStack.add(Route.Home)
            }
        }
    }

    val currentHandleIntent by rememberUpdatedState<(NavigationIntent) -> Unit> { intent ->
        when (intent) {
            is NavigationIntent.NavigateBack -> handleBack()
            is NavigationIntent.NavigateTo -> {
                if (intent.popUpToRoute != null) {
                    val targetClass = intent.popUpToRoute::class
                    val index = backStack.indexOfLast { it::class == targetClass }
                    if (index != -1) {
                        val fromIndex = if (intent.inclusive) index else index + 1
                        while (backStack.size > fromIndex) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    }
                }
                val hasActiveHomeSplit = isSplitActive &&
                    intent.route is Route.Editor &&
                    backStack.hasActiveHomeEditorSplit()
                if (hasActiveHomeSplit) {
                    val mediaViewerIndex = backStack.indexOfLast { it is Route.MediaViewerRoute }
                    if (mediaViewerIndex != -1) {
                        while (backStack.size > mediaViewerIndex) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    }
                    val trimSecondaryAfterEditor: (Int) -> Int = { index ->
                        for (i in backStack.lastIndex downTo index + 1) {
                            if (backStack[i] !is Route.TagDetail) {
                                backStack.removeAt(i)
                            }
                        }
                        backStack.indexOfLast { it is Route.Editor }
                    }
                    editorSwitchCoordinator.requestSwitchOrClose(
                        target = intent.route,
                        onAlreadyOpen = {
                            val editorIndex = backStack.indexOfLast { it is Route.Editor }
                            if (editorIndex != -1) {
                                trimSecondaryAfterEditor(editorIndex)
                            }
                        },
                        onExecuteSwitch = { target ->
                            val rawIndex = backStack.indexOfLast { it is Route.Editor }
                            if (rawIndex != -1) {
                                val editorIndex = trimSecondaryAfterEditor(rawIndex)
                                if (target != null) {
                                    if (backStack[editorIndex] == target && target.journalId != null) {
                                        editorSwitchCoordinator.activeEditorVM?.reloadJournal(target.journalId)
                                    } else {
                                        backStack[editorIndex] = target
                                    }
                                } else {
                                    backStack[editorIndex] = newAutoDockedEditor()
                                }
                            } else if (target != null) {
                                backStack.add(target)
                            }
                        }
                    )
                    return@rememberUpdatedState
                }
                if (isSplitActive && intent.route is Route.Settings) {
                    val existingSettingsIndex = backStack.indexOfLast { it is Route.Settings }
                    if (existingSettingsIndex != -1 && intent.isSingleTop) {
                        while (backStack.size > existingSettingsIndex + 2) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                        if (backStack.lastOrNull() is Route.Settings) {
                            backStack.add(Route.GeneralSettings)
                        }
                        return@rememberUpdatedState
                    }
                    backStack.add(Route.Settings)
                    backStack.add(Route.GeneralSettings)
                    return@rememberUpdatedState
                }
                if (isSplitActive && intent.route is TopLevelSettingsEntry) {
                    val settingsIndex = backStack.indexOfLast { it is Route.Settings }
                    if (settingsIndex != -1) {
                        val rootChildIndex = settingsIndex + 1
                        if (backStack.getOrNull(rootChildIndex) == intent.route) {
                            while (backStack.size > rootChildIndex + 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                            return@rememberUpdatedState
                        }
                        while (backStack.size > rootChildIndex) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    }
                }
                if (intent.isSingleTop && backStack.lastOrNull() == intent.route) {
                    return@rememberUpdatedState
                }
                backStack.add(intent.route)
            }
        }
    }

    DisposableEffect(navigator) {
        val dispatcher: (NavigationIntent) -> Unit = { intent -> currentHandleIntent(intent) }
        navigator.attachDispatcher(dispatcher)
        onDispose { navigator.detachDispatcher(dispatcher) }
    }

    val billingHandler = koinInject<BillingHandler>()
    val isPlus by billingHandler.isPlus.collectAsStateWithLifecycle()
    val plusSheetController = rememberPlusSheetController()

    val uiDirection = if (appState.isForceLtrUi) LayoutDirection.Ltr else LocalLayoutDirection.current

    CompositionLocalProvider(
        LocalAppTheme provides appState.appTheme,
        LocalInternetAllowed provides appState.isInternetAllowed,
        LocalSyncEnabled provides appState.isSyncEnabled,
        LocalLayoutDirection provides uiDirection,
        LocalIsPlus provides isPlus,
        LocalPlusSheetController provides plusSheetController,
        LocalWindowPosture provides windowPosture,
        LocalJuneLayoutClass provides layoutClass,
        LocalEditorSwitchCoordinator provides editorSwitchCoordinator
    ) {
        JuneTheme(appTheme = appState.appTheme) {
            PaneOverlayHost(modifier = Modifier.fillMaxSize()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    JuneNavHost(
                        backStack = backStack,
                        onBack = handleBack
                    )
                }

                JunePlusPaywallScreen(controller = plusSheetController)
            }

            val uriHandler = LocalUriHandler.current

            if (pendingWhatsChanged != null || pendingAnnouncements.isNotEmpty()) {
                WhatsNewBottomSheet(
                    versionEntry = pendingWhatsChanged,
                    announcements = pendingAnnouncements,
                    onDismissRequest = {
                        coroutineScope.launch {
                            pendingWhatsChanged?.let { startupManager.dismissWhatsChanged(it.version) }
                            if (pendingAnnouncements.isNotEmpty()) {
                                startupManager.dismissAnnouncements(pendingAnnouncements.map { it.id })
                            }
                        }
                    },
                    onViewFullChangelog = {
                        coroutineScope.launch {
                            pendingWhatsChanged?.let { startupManager.dismissWhatsChanged(it.version) }
                            if (pendingAnnouncements.isNotEmpty()) {
                                startupManager.dismissAnnouncements(pendingAnnouncements.map { it.id })
                            }
                        }
                        showFullChangelogSheet = true
                    },
                    onAnnouncementAction = { announcement ->
                        coroutineScope.launch {
                            announcement.action?.let { action ->
                                handleAnnouncementAction(
                                    action = action,
                                    navigator = navigator,
                                    uriHandler = uriHandler,
                                    onOpenPlus = { plusSheetController.show() }
                                )
                            }
                            startupManager.dismissAnnouncements(pendingAnnouncements.map { it.id })
                            pendingWhatsChanged?.let { startupManager.dismissWhatsChanged(it.version) }
                        }
                    }
                )
            }

            if (showFullChangelogSheet) {
                UpdatesChangelogBottomSheet(
                    onDismiss = { showFullChangelogSheet = false }
                )
            }
        }
    }
}

private fun newAutoDockedEditor() = Route.Editor(
    sessionNonce = System.nanoTime(),
    isAutoDocked = true
)

private fun List<Route>.hasActiveHomeEditorSplit(): Boolean {
    val homeIndex = indexOfLast { it is Route.Home }
    if (homeIndex == -1 || homeIndex == lastIndex) return false
    val tail = subList(homeIndex + 1, size)
    return tail.all { it is HomeSplitEntry } && tail.any { it is Route.Editor }
}
