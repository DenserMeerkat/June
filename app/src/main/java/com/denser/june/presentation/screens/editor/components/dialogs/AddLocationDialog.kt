package com.denser.june.presentation.screens.editor.components.dialogs

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.JournalLocation
import com.denser.june.core.domain.model.JournalTheme
import com.denser.june.core.domain.model.enums.MapStyleProvider
import com.denser.june.core.domain.model.enums.MapTheme
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.preferences.PrivacyPreferences
import com.denser.june.presentation.components.*
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.theme.JuneThemeWrapper
import com.denser.june.presentation.utils.*
import com.denser.june.presentation.utils.MapAccentColorizer.getMapLibreMap
import kotlinx.coroutines.*
import org.koin.compose.koinInject
import org.maplibre.android.geometry.LatLng
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.rememberCameraState
import org.maplibre.compose.map.*
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position
import java.util.Locale
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Composable
fun AddLocationDialog(
    existingLocation: JournalLocation? = null,
    journalTheme: JournalTheme? = null,
    onLocationSelected: (JournalLocation) -> Unit = {},
    onRemoveLocation: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val privacyPreferences = koinInject<PrivacyPreferences>()
    val journalPreferences = koinInject<JournalPreferences>()
    val isInternetAllowed by privacyPreferences.getIsInternetAllowedFlow()
        .collectAsStateWithLifecycle(initialValue = true)
    val savedMapTheme by journalPreferences.mapTheme()
        .collectAsStateWithLifecycle(initialValue = MapTheme.APP)

    val mapStyleProvider by journalPreferences.mapStyleProvider()
        .collectAsStateWithLifecycle(initialValue = MapStyleProvider.MAPTILER)
    val isMapThemeAccentEnabled by journalPreferences.isMapThemeAccentEnabled()
        .collectAsStateWithLifecycle(initialValue = true)
    val isCustomLocationNameEnabled by journalPreferences.isCustomLocationNameEnabled()
        .collectAsStateWithLifecycle(initialValue = true)
    val isPlus = LocalIsPlus.current
    val shouldApplyAccents = isPlus && isMapThemeAccentEnabled

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    MapLibreInitializer(isInternetAllowed)

    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var isFetchingLocation by remember { mutableStateOf(false) }
    var isAddressLoading by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<MapSearchResult>>(emptyList()) }
    var isSearchFocused by remember { mutableStateOf(false) }
    var showSearchResults by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }

    val dummyFocusRequester = remember { FocusRequester() }

    fun dismissSearchAndKeyboard() {
        dummyFocusRequester.requestFocus()
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        showSearchResults = false
    }

    val searchCache = remember { mutableMapOf<String, List<MapSearchResult>>() }
    var searchJob by remember { mutableStateOf<Job?>(null) }

    fun executeSearch(query: String, immediate: Boolean = false) {
        val trimmed = query.trim()
        val minChars = if (immediate) 1 else 3
        if (trimmed.length < minChars) {
            searchJob?.cancel()
            isSearching = false
            hasSearched = false
            searchResults = emptyList()
            showSearchResults = false
            return
        }

        val cached = searchCache[trimmed.lowercase()]
        if (cached != null) {
            searchJob?.cancel()
            isSearching = false
            hasSearched = true
            searchResults = cached
            showSearchResults = true
            return
        }

        searchJob?.cancel()
        searchJob = scope.launch {
            if (!immediate) {
                delay(500)
            }
            if (!isInternetAllowed) return@launch
            isSearching = true
            hasSearched = true
            val results = MapProviderUtils.searchLocation(context, trimmed)
            searchCache[trimmed.lowercase()] = results
            searchResults = results
            isSearching = false
            showSearchResults = true
        }
    }

    val defaultLocationName = stringResource(R.string.move_map_to_select)
    val networkRestrictedText = stringResource(R.string.network_restricted)

    var currentLocation by remember {
        mutableStateOf(existingLocation ?: JournalLocation(0.0, 0.0, name = defaultLocationName))
    }
    var showEditNameDialog by remember { mutableStateOf(false) }

    val startPosition = remember {
        if (existingLocation != null && existingLocation.latitude != 0.0) {
            CameraPosition(
                target = Position(
                    longitude = existingLocation.longitude,
                    latitude = existingLocation.latitude
                ),
                zoom = 15.0
            )
        } else {
            CameraPosition(target = Position(longitude = 0.0, latitude = 0.0), zoom = 1.0)
        }
    }
    val cameraState = rememberCameraState(firstPosition = startPosition)

    val isAtSelectedLocation by remember(cameraState.position.target, existingLocation) {
        derivedStateOf {
            existingLocation?.let { existing ->
                val target = cameraState.position.target
                MapProviderUtils.isSameCoordinates(target.latitude, target.longitude, existing.latitude, existing.longitude)
            } ?: false
        }
    }

    var isMapDarkMode by rememberMapDarkMode(savedMapTheme)
    val mapStyleUrl by produceState("", mapStyleProvider, isMapDarkMode) {
        value = MapProviderUtils.getStyleUrl(
            provider = mapStyleProvider,
            isDark = isMapDarkMode
        )
    }

    val lastFetchedLatLng = remember { mutableStateOf<LatLng?>(null) }

    LaunchedEffect(cameraState.position.target, isInternetAllowed) {
        val target = cameraState.position.target
        if (target.latitude == 0.0 && target.longitude == 0.0) return@LaunchedEffect

        val newLatLng = LatLng(target.latitude, target.longitude)
        val lastFetched = lastFetchedLatLng.value

        if (lastFetched != null && MapProviderUtils.isSameCoordinates(newLatLng.latitude, newLatLng.longitude, lastFetched.latitude, lastFetched.longitude)) {
            return@LaunchedEffect
        }

        isAddressLoading = true
        delay(800)
        val fetchedLocation = MapProviderUtils.updateLocationFromCenter(context, newLatLng)
        val preservedCustomName = existingLocation
            ?.takeIf { existing ->
                MapProviderUtils.isSameCoordinates(
                    fetchedLocation.latitude,
                    fetchedLocation.longitude,
                    existing.latitude,
                    existing.longitude
                )
            }
            ?.customName
        currentLocation = fetchedLocation.copy(customName = preservedCustomName)
        lastFetchedLatLng.value = newLatLng
        isAddressLoading = false
    }

    fun animateToLocation(latLng: LatLng, zoom: Double = 15.0) {
        scope.launch {
            cameraState.animateTo(
                finalPosition = CameraPosition(
                    target = Position(longitude = latLng.longitude, latitude = latLng.latitude),
                    zoom = zoom
                ),
                duration = 1.5.seconds
            )
        }
    }

    fun performLocationFetch() {
        isFetchingLocation = true
        scope.launch {
            val location = MapProviderUtils.fetchCurrentLocation(context)
            if (location != null && (location.latitude != 0.0 || location.longitude != 0.0)) {
                animateToLocation(LatLng(location.latitude, location.longitude))
            }
            isFetchingLocation = false
        }
    }

    val locationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        performLocationFetch()
    }

    fun checkSettingsAndFetch() {
        if (MapProviderUtils.isLocationServiceEnabled(context)) {
            performLocationFetch()
        } else {
            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            locationSettingsLauncher.launch(intent)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) checkSettingsAndFetch() else isFetchingLocation = false
    }

    val onMyLocationClick = {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            checkSettingsAndFetch()
        } else {
            isFetchingLocation = true
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    LaunchedEffect(Unit) {
        if (existingLocation == null && isInternetAllowed) {
            onMyLocationClick()
        }
    }

    val dialogBgColor = if (isMapDarkMode) Color(0xFF121212) else Color(0xFFFFFFFF)
    JuneFullScreenDialog(
        onDismissRequest = {
            if (showSearchResults || isSearchFocused) {
                dismissSearchAndKeyboard()
            } else {
                onDismiss()
            }
        },
        isDarkTheme = isMapDarkMode,
        windowBackgroundColor = dialogBgColor
    ) {
        JuneThemeWrapper(theme = journalTheme) {
            val colorScheme = MaterialTheme.colorScheme
            val displayLocation = if (!isInternetAllowed && (currentLocation.name == defaultLocationName || currentLocation.name == networkRestrictedText || currentLocation.name == "Move map to select")) {
                currentLocation.copy(name = networkRestrictedText)
            } else currentLocation
            val onJumpToExisting: (() -> Unit)? = if (isInternetAllowed) {
                {
                    existingLocation?.let {
                        animateToLocation(LatLng(it.latitude, it.longitude))
                    }
                }
            } else null
            val onConfirmSelection = {
                onLocationSelected(currentLocation)
                onDismiss()
            }
            val onRemoveSelection: (() -> Unit)? = if (existingLocation != null) {
                {
                    onRemoveLocation?.invoke()
                    onDismiss()
                }
            } else null
            val onEditLocationName: (() -> Unit)? = if (isCustomLocationNameEnabled) {
                { showEditNameDialog = true }
            } else null
            val onResultSelected: (MapSearchResult) -> Unit = { result ->
                dismissSearchAndKeyboard()
                animateToLocation(LatLng(result.latitude, result.longitude))
                val prevQuery = searchQuery
                searchQuery = result.name
                searchCache[result.name.trim().lowercase()] = searchResults
                if (prevQuery.isNotBlank()) {
                    searchCache[prevQuery.trim().lowercase()] = searchResults
                }
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = dialogBgColor
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useSplitLayout = shouldUseSideBySideOverlay(maxWidth, maxHeight)

                    Box(
                        modifier = Modifier
                            .size(0.dp)
                            .focusRequester(dummyFocusRequester)
                            .focusable()
                    )

                    if (useSplitLayout) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Surface(
                                modifier = Modifier
                                    .width(380.dp)
                                    .fillMaxHeight()
                                    .consumePaneEdgeInsets(WindowInsetsSides.End),
                                tonalElevation = 2.dp,
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .safeHorizontalInsetsPadding()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        MapSearchBar(
                                            query = searchQuery,
                                            onQueryChange = {
                                                searchQuery = it
                                                executeSearch(it, immediate = false)
                                            },
                                            onSearch = {
                                                keyboardController?.hide()
                                                executeSearch(searchQuery, immediate = true)
                                            },
                                            onClear = {
                                                searchJob?.cancel()
                                                searchQuery = ""
                                                searchResults = emptyList()
                                                hasSearched = false
                                                showSearchResults = false
                                            },
                                            isSearching = isSearching,
                                            onBack = onDismiss,
                                            enabled = isInternetAllowed,
                                            onFocusChanged = { isFocused ->
                                                isSearchFocused = isFocused
                                                if (isFocused) {
                                                    val trimmed = searchQuery.trim()
                                                    if (trimmed.length >= 3) {
                                                        val cached = searchCache[trimmed.lowercase()]
                                                        if (cached != null) {
                                                            searchResults = cached
                                                            hasSearched = true
                                                        }
                                                        showSearchResults = true
                                                    }
                                                }
                                            }
                                        )

                                        if (!isInternetAllowed) {
                                            InternetRestrictedBanner()
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                    ) {
                                        if (showSearchResults && (searchResults.isNotEmpty() || (hasSearched && !isSearching))) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .verticalScroll(rememberScrollState())
                                                    .padding(vertical = 4.dp)
                                            ) {
                                                MapSearchResultsList(
                                                    searchResults = searchResults,
                                                    hasSearched = hasSearched,
                                                    isSearching = isSearching,
                                                    onResultClick = onResultSelected
                                                )
                                            }
                                        }
                                    }

                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    )

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .safeHorizontalInsetsPadding()
                                            .navigationBarsPadding()
                                            .padding(horizontal = 20.dp, vertical = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        ActiveLocationDetailsContent(
                                            location = displayLocation,
                                            isLoading = isAddressLoading,
                                            isAtTarget = isAtSelectedLocation,
                                            customNameEnabled = isCustomLocationNameEnabled,
                                            onEditName = onEditLocationName,
                                            onLocationIconClick = onJumpToExisting,
                                            onConfirm = onConfirmSelection,
                                            onRemove = onRemoveSelection,
                                            enabled = isInternetAllowed
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .consumePaneEdgeInsets(WindowInsetsSides.Start)
                            ) {
                                MapViewportContent(
                                    isInternetAllowed = isInternetAllowed,
                                    mapStyleUrl = mapStyleUrl,
                                    cameraState = cameraState,
                                    shouldApplyAccents = shouldApplyAccents,
                                    colorScheme = colorScheme,
                                    mapStyleProvider = mapStyleProvider,
                                    isMapDarkMode = isMapDarkMode,
                                    isAddressLoading = isAddressLoading
                                )

                                if (isInternetAllowed) {
                                    MapAttributions(
                                        provider = mapStyleProvider,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .safeHorizontalInsetsPadding()
                                            .navigationBarsPadding()
                                            .padding(start = 12.dp, bottom = 12.dp),
                                        isDarkMode = isMapDarkMode
                                    )
                                    MapControlColumn(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .safeHorizontalInsetsPadding()
                                            .navigationBarsPadding()
                                            .padding(end = 16.dp, bottom = 16.dp),
                                        isDarkMode = isMapDarkMode,
                                        onToggleDarkMode = { isMapDarkMode = !isMapDarkMode },
                                        isFetchingLocation = isFetchingLocation,
                                        onMyLocationClick = onMyLocationClick,
                                        onZoomIn = {
                                            scope.launch {
                                                val currentPos = cameraState.position
                                                cameraState.animateTo(
                                                    currentPos.copy(zoom = currentPos.zoom + 1),
                                                    300.milliseconds
                                                )
                                            }
                                        },
                                        onZoomOut = {
                                            scope.launch {
                                                val currentPos = cameraState.position
                                                cameraState.animateTo(
                                                    currentPos.copy(zoom = currentPos.zoom - 1),
                                                    300.milliseconds
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            MapViewportContent(
                                isInternetAllowed = isInternetAllowed,
                                mapStyleUrl = mapStyleUrl,
                                cameraState = cameraState,
                                shouldApplyAccents = shouldApplyAccents,
                                colorScheme = colorScheme,
                                mapStyleProvider = mapStyleProvider,
                                isMapDarkMode = isMapDarkMode,
                                isAddressLoading = isAddressLoading
                            )

                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .safeHorizontalInsetsPadding(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isInternetAllowed) {
                                    MapControlColumn(
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .padding(end = 16.dp),
                                        isDarkMode = isMapDarkMode,
                                        onToggleDarkMode = { isMapDarkMode = !isMapDarkMode },
                                        isFetchingLocation = isFetchingLocation,
                                        onMyLocationClick = onMyLocationClick,
                                        onZoomIn = {
                                            scope.launch {
                                                val currentPos = cameraState.position
                                                cameraState.animateTo(
                                                    currentPos.copy(zoom = currentPos.zoom + 1),
                                                    300.milliseconds
                                                )
                                            }
                                        },
                                        onZoomOut = {
                                            scope.launch {
                                                val currentPos = cameraState.position
                                                cameraState.animateTo(
                                                    currentPos.copy(zoom = currentPos.zoom - 1),
                                                    300.milliseconds
                                                )
                                            }
                                        }
                                    )
                                    MapAttributions(
                                        provider = mapStyleProvider,
                                        modifier = Modifier.padding(start = 8.dp),
                                        isDarkMode = isMapDarkMode
                                    )
                                }

                                MapBottomBar(
                                    location = displayLocation,
                                    isLoading = isAddressLoading,
                                    isAtTarget = isAtSelectedLocation,
                                    customNameEnabled = isCustomLocationNameEnabled,
                                    onEditName = onEditLocationName,
                                    onLocationIconClick = onJumpToExisting,
                                    onConfirm = onConfirmSelection,
                                    onRemove = onRemoveSelection,
                                    enabled = isInternetAllowed
                                )
                            }

                            if (showSearchResults && isSearchFocused) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            dismissSearchAndKeyboard()
                                        }
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .statusBarsPadding()
                                    .safeHorizontalInsetsPadding()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MapSearchBar(
                                    query = searchQuery,
                                    onQueryChange = {
                                        searchQuery = it
                                        executeSearch(it, immediate = false)
                                    },
                                    onSearch = {
                                        keyboardController?.hide()
                                        executeSearch(searchQuery, immediate = true)
                                    },
                                    onClear = {
                                        searchJob?.cancel()
                                        searchQuery = ""
                                        searchResults = emptyList()
                                        hasSearched = false
                                        showSearchResults = false
                                    },
                                    isSearching = isSearching,
                                    onBack = onDismiss,
                                    enabled = isInternetAllowed,
                                    onFocusChanged = { isFocused ->
                                        isSearchFocused = isFocused
                                        if (isFocused) {
                                            val trimmed = searchQuery.trim()
                                            if (trimmed.length >= 3) {
                                                val cached = searchCache[trimmed.lowercase()]
                                                if (cached != null) {
                                                    searchResults = cached
                                                    hasSearched = true
                                                }
                                                showSearchResults = true
                                            }
                                        }
                                    }
                                )

                                if (showSearchResults && isSearchFocused && (searchResults.isNotEmpty() || (hasSearched && !isSearching))) {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 280.dp)
                                                .verticalScroll(rememberScrollState())
                                                .padding(vertical = 4.dp)
                                        ) {
                                            MapSearchResultsList(
                                                searchResults = searchResults,
                                                hasSearched = hasSearched,
                                                isSearching = isSearching,
                                                onResultClick = onResultSelected
                                            )
                                        }
                                    }
                                }

                                if (!isInternetAllowed) {
                                    InternetRestrictedBanner()
                                }
                            }
                        }
                    }
                }
            }

            if (showEditNameDialog) {
                LocationNameDialog(
                    initialName = currentLocation.customName ?: currentLocation.name.orEmpty(),
                    canRestore = !currentLocation.customName.isNullOrBlank(),
                    onDismiss = { showEditNameDialog = false },
                    onRestore = {
                        currentLocation = currentLocation.copy(customName = null)
                        showEditNameDialog = false
                    },
                    onSave = { newName ->
                        currentLocation = currentLocation.copy(customName = newName)
                        showEditNameDialog = false
                    }
                )
            }
        }
    }
}

@Composable
private fun LocationNameDialog(
    initialName: String,
    canRestore: Boolean,
    onDismiss: () -> Unit,
    onRestore: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }

    JuneDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.edit_location_name),
        icon = R.drawable.edit_24px,
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canRestore) {
                    TextButton(onClick = onRestore) {
                        Text(stringResource(R.string.action_restore))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        text = {
            JuneTextField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.location_name)
            )
        }
    )
}

@Composable
private fun BoxScope.MapViewportContent(
    isInternetAllowed: Boolean,
    mapStyleUrl: String,
    cameraState: org.maplibre.compose.camera.CameraState,
    shouldApplyAccents: Boolean,
    colorScheme: ColorScheme,
    mapStyleProvider: MapStyleProvider,
    isMapDarkMode: Boolean,
    isAddressLoading: Boolean
) {
    if (isInternetAllowed && mapStyleUrl.isNotBlank()) {
        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            baseStyle = BaseStyle.Uri(mapStyleUrl),
            cameraState = cameraState,
            onMapLoadFinished = {
                if (shouldApplyAccents) {
                    cameraState.getMapLibreMap()?.getStyle { style ->
                        MapAccentColorizer.applyThemeAccents(
                            style = style,
                            colorScheme = colorScheme,
                            provider = mapStyleProvider,
                            isDark = isMapDarkMode
                        )
                    }
                }
            },
            options = MapOptions(
                renderOptions = RenderOptions(
                    renderMode = RenderOptions.RenderMode.TextureView
                ),
                ornamentOptions = OrnamentOptions(
                    isLogoEnabled = false,
                    isAttributionEnabled = false,
                    isCompassEnabled = false,
                    isScaleBarEnabled = false
                ),
                gestureOptions = GestureOptions(
                    isTiltEnabled = true,
                    isZoomEnabled = true,
                    isRotateEnabled = true,
                    isScrollEnabled = true
                )
            )
        )

        LaunchedEffect(mapStyleUrl, shouldApplyAccents, colorScheme, isMapDarkMode) {
            if (!shouldApplyAccents || mapStyleUrl.isBlank()) return@LaunchedEffect
            cameraState.getMapLibreMap()?.getStyle { style ->
                MapAccentColorizer.applyThemeAccents(
                    style = style,
                    colorScheme = colorScheme,
                    provider = mapStyleProvider,
                    isDark = isMapDarkMode
                )
            }
        }
    }

    if (isInternetAllowed) {
        Box(modifier = Modifier.align(Alignment.Center)) {
            MapLocationPin(
                isMoving = isAddressLoading
            )
        }
    }
}

@Composable
private fun MapSearchResultsList(
    searchResults: List<MapSearchResult>,
    hasSearched: Boolean,
    isSearching: Boolean,
    onResultClick: (MapSearchResult) -> Unit
) {
    if (searchResults.isNotEmpty()) {
        searchResults.forEachIndexed { index, result ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onResultClick(result) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.location_on_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = result.address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    } else if (hasSearched && !isSearching) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.search_off_24px),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.no_locations_found),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MapBottomBar(
    location: JournalLocation,
    isLoading: Boolean,
    isAtTarget: Boolean,
    customNameEnabled: Boolean = false,
    onEditName: (() -> Unit)? = null,
    onLocationIconClick: (() -> Unit)? = null,
    onConfirm: () -> Unit,
    onRemove: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(24.dp, 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ActiveLocationDetailsContent(
                location = location,
                isLoading = isLoading,
                isAtTarget = isAtTarget,
                customNameEnabled = customNameEnabled,
                onEditName = onEditName,
                onLocationIconClick = onLocationIconClick,
                onConfirm = onConfirm,
                onRemove = onRemove,
                enabled = enabled
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActiveLocationDetailsContent(
    location: JournalLocation,
    isLoading: Boolean,
    isAtTarget: Boolean,
    customNameEnabled: Boolean = false,
    onEditName: (() -> Unit)? = null,
    onLocationIconClick: (() -> Unit)? = null,
    onConfirm: () -> Unit,
    onRemove: (() -> Unit)? = null,
    enabled: Boolean = true
) {
            val displayName = if (customNameEnabled) {
                location.customName?.takeIf { it.isNotBlank() } ?: location.name
            } else location.name

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            enabled = customNameEnabled && !isLoading && onEditName != null,
                            onClick = { onEditName?.invoke() }
                        )
                ) {
                    Text(
                        text = if (isLoading) stringResource(R.string.locating) else (displayName ?: stringResource(R.string.unknown_place)),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = if (isLoading) stringResource(R.string.fetching_address) else (location.address ?: stringResource(R.string.no_address_available)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isLoading) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        minLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (isAtTarget) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(48.dp),
                    onClick = { onLocationIconClick?.invoke() },
                    enabled = onLocationIconClick != null
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isLoading) {
                            ContainedLoadingIndicator(
                                modifier = Modifier.size(32.dp)
                            )
                        } else {
                            val icon = when {
                                isAtTarget -> R.drawable.location_on_24px_fill
                                else -> R.drawable.explore_24px
                            }
                            Icon(
                                painter = painterResource(icon),
                                contentDescription = null,
                                tint = if (isAtTarget) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.explore_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isLoading) stringResource(R.string.locating) else MapProviderUtils.formatCoordinates(location.latitude, location.longitude),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onRemove != null) {
                    FilledIconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .size(56.dp)
                            .fillMaxHeight(),
                        shape = RoundedCornerShape(20.dp),
                        enabled = !isLoading && enabled,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.delete_24px),
                            contentDescription = stringResource(R.string.remove_location),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(20.dp),
                    enabled = !isLoading && enabled
                ) {
                    Text(
                        stringResource(R.string.confirm_location),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MapSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit = {},
    isSearching: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onFocusChanged: (Boolean) -> Unit = {}
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back_24px),
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }
            TextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        stringResource(R.string.search_location_placeholder),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = onClear,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.close_24px),
                                contentDescription = stringResource(R.string.action_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focusState ->
                        onFocusChanged(focusState.isFocused)
                    },
                singleLine = true,
                enabled = enabled,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                colors = UiUtils.getTransparentTextFieldColors(),
                textStyle = MaterialTheme.typography.bodyLarge
            )
            IconButton(
                onClick = onSearch,
                enabled = !isSearching && enabled,
                modifier = Modifier.size(40.dp)
            ) {
                if (isSearching) {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        painterResource(R.drawable.search_24px),
                        contentDescription = stringResource(R.string.search),
                        tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}