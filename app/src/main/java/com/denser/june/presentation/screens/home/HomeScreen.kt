package com.denser.june.presentation.screens.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.MainVM
import com.denser.june.core.R
import com.denser.june.presentation.components.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.home.components.HomeBottomBar
import com.denser.june.presentation.screens.home.journals.JournalsPage
import com.denser.june.presentation.screens.home.journals.JournalsVM
import com.denser.june.presentation.screens.home.tags.TagsPage
import com.denser.june.presentation.screens.home.tags.TagsVM
import com.denser.june.presentation.screens.home.timeline.TimelinePage
import com.denser.june.presentation.utils.PagerSwipeHapticEffect
import com.denser.june.presentation.utils.rememberJuneHaptics
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

enum class HomeTab(@get:StringRes val labelRes: Int, val iconRes: Int, val filledIconRes: Int) {
    Journals(R.string.journals, R.drawable.home_24px, R.drawable.home_24px_fill),
    Tags(R.string.tags, R.drawable.view_cozy_24px, R.drawable.view_cozy_24px_fill),
    Timeline(R.string.timeline, R.drawable.event_note_24px, R.drawable.event_note_24px_fill),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen() {
    val navigator = koinInject<AppNavigator>()
    val activity = LocalActivity.current as? androidx.activity.ComponentActivity
    val mainVM: MainVM = if (activity != null) {
        koinViewModel(viewModelStoreOwner = activity)
    } else {
        koinViewModel()
    }
    val appState by mainVM.state.collectAsStateWithLifecycle()
    val journalPrefs = koinInject<com.denser.june.core.domain.preferences.JournalPreferences>()
    val isAutoTimeEnabled by journalPrefs.isAutoTimeEnabled().collectAsStateWithLifecycle(initialValue = false)

    val journalsVM: JournalsVM = koinViewModel()
    val tagsVM: TagsVM = koinViewModel()
    val updateManager = koinInject<com.denser.june.presentation.utils.UpdateManager>()
    val hasUpdateAvailable by updateManager.hasUpdateAvailable.collectAsStateWithLifecycle()

    val pagerState = rememberPagerState(pageCount = { HomeTab.entries.size })
    val scope = rememberCoroutineScope()
    val haptics = rememberJuneHaptics()
    PagerSwipeHapticEffect(pagerState) { haptics.segmentTick() }

    val selectedTagCategory by tagsVM.selectedCategory.collectAsStateWithLifecycle()
    val isHomeActive = LocalActivePrimaryHomeRoute.current == Route.Home

    BackHandler(enabled = isHomeActive && pagerState.currentPage != 0) {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    val isSplitActive = LocalIsSplitLayoutActive.current
    val editorSwitchCoordinator = LocalEditorSwitchCoordinator.current

    val onFabClick = {
        val currentTab = HomeTab.entries[pagerState.currentPage]
        if (currentTab == HomeTab.Tags) {
            tagsVM.requestCreateTag()
        } else if (isSplitActive && editorSwitchCoordinator?.isActiveEditorPristineBlank() == true) {
            editorSwitchCoordinator.requestFocus()
        } else {
            if (isSplitActive) {
                editorSwitchCoordinator?.focusNextEditor = true
            }
            handleFabClick(
                isAutoTimeEnabled = isAutoTimeEnabled,
                navigator = navigator
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    val isModifierPressed = event.isCtrlPressed || event.isMetaPressed
                    when {
                        isModifierPressed && event.key == Key.N -> {
                            onFabClick()
                            true
                        }
                        isModifierPressed && event.key == Key.F -> {
                            navigator.navigateTo(Route.Search, isSingleTop = true)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        JuneScaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                JuneTopAppBar(
                    type = JuneAppBarType.CenterAligned,
                    title = {
                        Text(
                            text = stringResource(R.string.brand_app_name),
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        JuneTooltip(text = stringResource(R.string.search)) {
                            FilledIconButton(
                                onClick = { navigator.navigateTo(Route.Search, isSingleTop = true) },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.search_24px),
                                    contentDescription = stringResource(R.string.search)
                                )
                            }
                        }
                    },
                    actions = {
                        if (appState.isSyncEnabled && appState.isInternetAllowed) {
                            SyncIndicator(
                                status = appState.syncStatus,
                                onClick = { navigator.navigateTo(Route.SyncSettings, isSingleTop = true) }
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        JuneTooltip(text = stringResource(R.string.label_settings)) {
                            FilledIconButton(
                                onClick = { navigator.navigateTo(Route.Settings, isSingleTop = true) },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                ),
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (hasUpdateAvailable) {
                                            Badge()
                                        }
                                    }
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.settings_24px),
                                        contentDescription = stringResource(R.string.label_settings)
                                    )
                                }
                            }
                        }
                    }
                )
            }
        ) { _ ->
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (HomeTab.entries[page]) {
                    HomeTab.Journals -> JournalsPage(viewModel = journalsVM)
                    HomeTab.Tags -> TagsPage(viewModel = tagsVM)
                    HomeTab.Timeline -> TimelinePage(
                        isActive = isHomeActive && pagerState.currentPage == HomeTab.Timeline.ordinal
                    )
                }
            }
        }

        HomeBottomBar(
            pagerState = pagerState,
            selectedCategory = selectedTagCategory,
            onFabClick = onFabClick
        )
    }
}

private fun handleFabClick(
    isAutoTimeEnabled: Boolean,
    navigator: AppNavigator
) {
    val initialDate = if (isAutoTimeEnabled) System.currentTimeMillis() else null
    val nonce = System.nanoTime()
    val route = Route.Editor(initialDate = initialDate, sessionNonce = nonce)
    navigator.navigateTo(route, isSingleTop = true)
}
