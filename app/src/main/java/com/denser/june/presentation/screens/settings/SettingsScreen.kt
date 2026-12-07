package com.denser.june.presentation.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.billing.BillingHandler
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.color.ColorTab
import com.denser.june.presentation.components.plus.PlusLeadingIconContainer
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.plus.LocalPlusSheetController
import com.denser.june.presentation.screens.settings.components.*
import com.denser.june.presentation.screens.settings.components.sheets.*
import com.denser.june.presentation.utils.*
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen() {
    val settingsVM: SettingsVM = koinViewModel()
    val state by settingsVM.state.collectAsStateWithLifecycle()
    val onAction = settingsVM::onAction
    val navigator = koinInject<AppNavigator>()
    val billingHandler = koinInject<BillingHandler>()
    val isPlus by billingHandler.isPlus.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var searchQuery by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var themeSheetTab by remember { mutableStateOf<ColorTab?>(null) }
    var showLicenseSheet by remember { mutableStateOf(false) }
    var showMapCreditsSheet by remember { mutableStateOf(false) }
    var showFontCreditsSheet by remember { mutableStateOf(false) }
    var showAboutLibrariesSheet by remember { mutableStateOf(false) }
    var showChangelogSheet by remember { mutableStateOf(false) }
    var showCheckingUpdatesDialog by remember { mutableStateOf(false) }
    var lastVaultClickTime by remember { mutableLongStateOf(0L) }

    val updateChecker = koinInject<UpdateChecker>()
    var updateInfo by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var showNoUpdateDialog by remember { mutableStateOf(false) }
    var updateErrorMsg by remember { mutableStateOf<String?>(null) }
    var showInternetDisabledDialog by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val searchableSettings = SettingsTileRegistry.getTiles()

    val filteredSettings = remember(searchQuery, searchableSettings, state) {
        val query = searchQuery.trim().lowercase()
        if (query.isEmpty()) {
            emptyList()
        } else {
            searchableSettings.filter { setting ->
                setting.key != "ABOUT_HEADER" && setting.key != "DEVELOPER" && (
                        setting.title.lowercase().contains(query) ||
                                setting.subtitle(context, state)?.lowercase()
                                    ?.contains(query) == true ||
                                setting.category.lowercase().contains(query) ||
                                setting.keywords.any { keyword ->
                                    keyword.lowercase().contains(query)
                                }
                        )
            }
        }
    }

    val plusSheetController = LocalPlusSheetController.current
    val activeSettingsRoute = LocalActiveSettingsRoute.current

    JuneScaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            JuneTopAppBar(
                type = JuneAppBarType.Large,
                scrollBehavior = scrollBehavior,
                title = { Text(text = stringResource(R.string.label_settings)) },
                titleMaxWidth = UiUtils.READABLE_CONTENT_MAX_WIDTH,
                navigationIcon = {
                    JuneBackButton(onClick = { navigator.navigateBack() })
                },
                actions = {
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            plusSheetController.show()
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = if (isPlus) "Plus" else "Get Plus",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val triggers = remember(navigator) {
            SettingsTriggers(
                onDeleteAllJournals = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    showDeleteDialog = true
                },
                onThemeSheetClick = { tab ->
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    themeSheetTab = tab
                },
                onLicenseClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    showLicenseSheet = true
                },
                onMapAttributionsClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    showMapCreditsSheet = true
                },
                onFontCreditsClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    showFontCreditsSheet = true
                },
                onAboutLibrariesClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    showAboutLibrariesSheet = true
                },
                onChangelogClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    showChangelogSheet = true
                },
                onCheckForUpdatesClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    showCheckingUpdatesDialog = true
                    updateChecker.checkForUpdates(
                        context = context,
                        onUpdateAvailable = { versionName, changelog, downloadUrl ->
                            showCheckingUpdatesDialog = false
                            updateInfo = Triple(versionName, changelog, downloadUrl)
                        },
                        onNoUpdate = {
                            showCheckingUpdatesDialog = false
                            showNoUpdateDialog = true
                        },
                        onError = { throwable ->
                            showCheckingUpdatesDialog = false
                            if (throwable is InternetDisabledException) {
                                showInternetDisabledDialog = true
                            } else {
                                updateErrorMsg = throwable.message ?: "An unknown error occurred"
                            }
                        }
                    )
                }
            )
        }

        CompositionLocalProvider(LocalSettingsTriggers provides triggers) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxSize()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        placeholder = { Text(stringResource(R.string.search_settings_placeholder)) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.search_24px),
                                contentDescription = stringResource(R.string.search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        painter = painterResource(R.drawable.close_24px),
                                        contentDescription = stringResource(R.string.cd_clear_search)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        )
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (searchQuery.isEmpty()) {
                            item {
                                SettingSection {
                                    SettingsItem(
                                        title = stringResource(R.string.general),
                                        selected = activeSettingsRoute == Route.GeneralSettings,
                                        leadingContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.category_24px),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(
                                                    horizontal = 6.dp,
                                                    vertical = 4.dp
                                                )
                                            )
                                        },
                                        onClick = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            navigator.navigateTo(Route.GeneralSettings)
                                        }
                                    )
                                    SettingsItem(
                                        title = stringResource(R.string.editor),
                                        selected = activeSettingsRoute == Route.EditorSettings,
                                        leadingContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.article_24px),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(
                                                    horizontal = 6.dp,
                                                    vertical = 4.dp
                                                )
                                            )
                                        },
                                        onClick = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            navigator.navigateTo(Route.EditorSettings)
                                        }
                                    )
                                    SettingsItem(
                                        title = stringResource(R.string.appearance),
                                        selected = activeSettingsRoute == Route.AppearanceSettings,
                                        leadingContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.format_paint_24px),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(
                                                    horizontal = 6.dp,
                                                    vertical = 4.dp
                                                )
                                            )
                                        },
                                        onClick = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            navigator.navigateTo(Route.AppearanceSettings)
                                        }
                                    )
                                    SettingsItem(
                                        title = stringResource(R.string.privacy_and_security),
                                        selected = activeSettingsRoute == Route.PrivacySecuritySettings,
                                        leadingContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.shield_lock_24px),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(
                                                    horizontal = 6.dp,
                                                    vertical = 4.dp
                                                )
                                            )
                                        },
                                        onClick = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            navigator.navigateTo(Route.PrivacySecuritySettings)
                                        }
                                    )
                                    SettingsItem(
                                        title = stringResource(R.string.data_and_sync),
                                        selected = activeSettingsRoute == Route.SyncBackupSettings,
                                        leadingContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.home_storage_gear_24px),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(
                                                    horizontal = 6.dp,
                                                    vertical = 4.dp
                                                )
                                            )
                                        },
                                        onClick = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            navigator.navigateTo(Route.SyncBackupSettings)
                                        }
                                    )
                                    SettingsItem(
                                        title = stringResource(R.string.vault),
                                        selected = activeSettingsRoute == Route.Vault,
                                        leadingContent = {
                                            if (!isPlus) {
                                                PlusLeadingIconContainer {
                                                    Icon(
                                                        painter = painterResource(R.drawable.lock_24px),
                                                        contentDescription = null,
                                                        tint = UiUtils.plusContentColor,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            } else {
                                                Icon(
                                                    painter = painterResource(R.drawable.lock_24px),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.padding(
                                                        horizontal = 6.dp,
                                                        vertical = 4.dp
                                                    )
                                                )
                                            }
                                        },
                                        onClick = {
                                            val now = android.os.SystemClock.elapsedRealtime()
                                            if (now - lastVaultClickTime >= 500L) {
                                                lastVaultClickTime = now
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                                navigator.navigateTo(Route.Vault)
                                            }
                                        }
                                    )
                                    SettingsItem(
                                        title = stringResource(R.string.bin),
                                        selected = activeSettingsRoute == Route.Bin,
                                        leadingContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.delete_24px),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(
                                                    horizontal = 6.dp,
                                                    vertical = 4.dp
                                                )
                                            )
                                        },
                                        onClick = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            navigator.navigateTo(Route.Bin)
                                        }
                                    )
                                    SettingsItem(
                                        title = stringResource(R.string.about),
                                        selected = activeSettingsRoute == Route.AboutSettings,
                                        leadingContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.info_24px),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(
                                                    horizontal = 6.dp,
                                                    vertical = 4.dp
                                                )
                                            )
                                        },
                                        onClick = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            navigator.navigateTo(Route.AboutSettings)
                                        }
                                    )
                                }
                            }
                        } else {
                            if (filteredSettings.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillParentMaxWidth()
                                            .padding(vertical = 64.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        JunePlaceholderPage(
                                            icon = R.drawable.search_off_24px,
                                            title = stringResource(R.string.no_settings_found),
                                            subtitle = stringResource(
                                                R.string.no_settings_found_desc,
                                                searchQuery
                                            )
                                        )
                                    }
                                }
                            } else {
                                val grouped = filteredSettings.groupBy { it.category }
                                grouped.forEach { (category, tiles) ->
                                    item {
                                        SettingSection(title = category) {
                                            tiles.forEach { tile ->
                                                Box(
                                                    modifier = Modifier.clickable {
                                                        focusManager.clearFocus()
                                                        keyboardController?.hide()
                                                    }
                                                ) {
                                                    tile.content()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(32.dp))
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        JuneActionSheet(
            title = stringResource(R.string.move_all_to_bin),
            description = stringResource(R.string.move_all_to_bin_desc),
            confirmText = stringResource(R.string.action_delete),
            confirmButtonText = stringResource(R.string.move_all_to_bin),
            icon = R.drawable.delete_24px,
            isDestructive = true,
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                onAction(SettingsAction.OnDeleteJournals)
                showDeleteDialog = false
            }
        )
    }

    themeSheetTab?.let { tab ->
        com.denser.june.presentation.screens.settings.components.sheets.ThemeCustomizationSheet(
            initialTab = tab,
            onDismiss = { themeSheetTab = null }
        )
    }

    if (showLicenseSheet) {
        LicenseBottomSheet(
            setShowSheet = { showLicenseSheet = it }
        )
    }

    if (showMapCreditsSheet) {
        MapCreditsBottomSheet(
            setShowSheet = { showMapCreditsSheet = it }
        )
    }

    if (showFontCreditsSheet) {
        FontCreditsBottomSheet(
            setShowSheet = { showFontCreditsSheet = it }
        )
    }

    if (showAboutLibrariesSheet) {
        AboutLibrariesBottomSheet(
            setShowSheet = { showAboutLibrariesSheet = it }
        )
    }

    if (showChangelogSheet) {
        ChangelogBottomSheet(
            setShowSheet = { showChangelogSheet = it }
        )
    }

    UpdateBottomSheet(
        state = UpdateSheetState(
            showChecking = showCheckingUpdatesDialog,
            updateInfo = updateInfo,
            showNoUpdate = showNoUpdateDialog,
            errorMsg = updateErrorMsg,
            showInternetDisabled = showInternetDisabledDialog
        ),
        onDismissChecking = { showCheckingUpdatesDialog = false },
        onDismissUpdateInfo = { updateInfo = null },
        onDismissNoUpdate = { showNoUpdateDialog = false },
        onDismissError = { updateErrorMsg = null },
        onDismissInternetDisabled = { showInternetDisabledDialog = false },
        navigator = navigator
    )
}
