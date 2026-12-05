package com.denser.june.presentation.screens.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.denser.june.presentation.utils.UiUtils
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
    val pagerState = rememberPagerState(pageCount = { HomeTab.entries.size })
    val scope = rememberCoroutineScope()

    val tagsVM: TagsVM = koinViewModel()
    val activeTag by tagsVM.selectedPrimaryTag.collectAsStateWithLifecycle()
    val selectedCategory by tagsVM.selectedCategory.collectAsStateWithLifecycle()

    val journalsVM: JournalsVM = koinViewModel()
    val searchQuery by journalsVM.searchQuery.collectAsStateWithLifecycle()
    var isSearchActive by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            focusRequester.requestFocus()
        }
    }

    BackHandler(enabled = isSearchActive) {
        isSearchActive = false
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        journalsVM.resetAllFilters()
    }

    BackHandler(enabled = !isSearchActive && pagerState.currentPage != 0) {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    val isSplitActive = LocalIsSplitLayoutActive.current
    val editorSwitchCoordinator = LocalEditorSwitchCoordinator.current

    val onFabClick = {
        val currentTab = HomeTab.entries[pagerState.currentPage]
        if (isSplitActive && editorSwitchCoordinator?.isActiveEditorPristineBlank() == true) {
            if (currentTab == HomeTab.Tags && activeTag != null) {
                editorSwitchCoordinator.focusNextEditor = true
                handleFabClick(
                    currentTab = currentTab,
                    activeTag = activeTag,
                    isAutoTimeEnabled = isAutoTimeEnabled,
                    navigator = navigator
                )
            } else {
                editorSwitchCoordinator.requestFocus()
            }
        } else {
            if (isSplitActive) {
                editorSwitchCoordinator?.focusNextEditor = true
            }
            handleFabClick(
                currentTab = currentTab,
                activeTag = activeTag,
                isAutoTimeEnabled = isAutoTimeEnabled,
                navigator = navigator
            )
        }
    }

    val onSearchToggle = {
        if (isSearchActive) {
            isSearchActive = false
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            journalsVM.resetAllFilters()
        } else {
            scope.launch {
                if (pagerState.currentPage != 0) {
                    pagerState.animateScrollToPage(0)
                }
                isSearchActive = true
            }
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
                            if (!isSearchActive) {
                                onSearchToggle()
                            }
                            true
                        }
                        event.key == Key.Escape && isSearchActive -> {
                            onSearchToggle()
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
                        type = if (isSearchActive) JuneAppBarType.Small else JuneAppBarType.CenterAligned,
                        title = {
                            if (isSearchActive) {
                                TextField(
                                    value = searchQuery,
                                    onValueChange = journalsVM::onQueryChange,
                                    placeholder = { Text(stringResource(R.string.search_your_journal)) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester),
                                    colors = UiUtils.getTransparentTextFieldColors(),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { journalsVM.clearSearch() }) {
                                                Icon(
                                                    painterResource(R.drawable.close_24px),
                                                    contentDescription = stringResource(R.string.action_clear)
                                                )
                                            }
                                        }
                                    }
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.brand_app_name),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        },
                        navigationIcon = {
                            JuneTooltip(
                                text = stringResource(if (isSearchActive) R.string.action_back else R.string.search)
                            ) {
                                FilledIconButton(
                                    onClick = { onSearchToggle() },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                    ),
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (isSearchActive) R.drawable.arrow_back_24px else R.drawable.search_24px
                                        ),
                                        contentDescription = stringResource(
                                            if (isSearchActive) R.string.action_back else R.string.search
                                        )
                                    )
                                }
                            }
                        },
                        actions = {
                            if (!isSearchActive) {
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
                    userScrollEnabled = false,
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (HomeTab.entries[page]) {
                        HomeTab.Journals -> JournalsPage(
                            isSelected = pagerState.currentPage == 0,
                            isSearchActive = isSearchActive,
                            viewModel = journalsVM
                        )
                        HomeTab.Tags -> TagsPage()
                        HomeTab.Timeline -> TimelinePage()
                    }
                }
            }
            AnimatedVisibility(
                visible = !isSearchActive,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                HomeBottomBar(
                    pagerState = pagerState,
                    selectedCategory = selectedCategory,
                    activeTag = activeTag,
                    onFabClick = onFabClick
                )
            }
        }
}

private fun handleFabClick(
    currentTab: HomeTab,
    activeTag: String?,
    isAutoTimeEnabled: Boolean,
    navigator: AppNavigator
) {
    val initialDate = if (isAutoTimeEnabled) System.currentTimeMillis() else null
    val nonce = System.nanoTime()
    val route = if (currentTab == HomeTab.Tags && activeTag != null) {
        Route.Editor(initialDate = initialDate, initialTags = listOf(activeTag), sessionNonce = nonce)
    } else {
        Route.Editor(initialDate = initialDate, sessionNonce = nonce)
    }
    navigator.navigateTo(route, isSingleTop = true)
}