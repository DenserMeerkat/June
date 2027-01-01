package com.denser.june.presentation.screens.editor.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.denser.june.presentation.components.InternetRestrictedIndicator
import com.denser.june.presentation.components.JuneDropdownMenu
import com.denser.june.presentation.components.JuneDropdownMenuItem
import com.denser.june.presentation.theme.LocalInternetAllowed
import com.denser.june.core.R
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.denser.june.core.domain.model.JournalLocation
import com.denser.june.core.domain.model.enums.MapTheme
import com.denser.june.presentation.components.MapLocationPin
import com.denser.june.presentation.components.MapAttributions
import com.denser.june.presentation.components.MapLibreInitializer
import com.denser.june.presentation.components.rememberMapDarkMode
import com.denser.june.presentation.utils.MapProviderUtils
import com.denser.june.presentation.utils.MapAccentColorizer
import com.denser.june.presentation.utils.MapAccentColorizer.getMapLibreMap
import com.denser.june.presentation.utils.rememberJuneHaptics
import com.denser.june.core.domain.preferences.JournalPreferences
import org.koin.compose.koinInject
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.domain.model.enums.MapStyleProvider
import com.denser.june.presentation.plus.LocalIsPlus
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.rememberCameraState
import org.maplibre.compose.map.GestureOptions
import org.maplibre.compose.map.MapOptions
import org.maplibre.compose.map.RenderOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.OrnamentOptions
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

@Composable
fun JournalMapItem(
    location: JournalLocation,
    onMapClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1.7f)
) {
    val isInternetAllowed = LocalInternetAllowed.current

    var showMenu by remember { mutableStateOf(false) }
    var pressOffset by remember { mutableStateOf(DpOffset.Zero) }
    val interactionSource = remember { MutableInteractionSource() }
    val context = LocalContext.current
    val haptics = rememberJuneHaptics()
    val journalPreferences = koinInject<JournalPreferences>()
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
    val colorScheme = MaterialTheme.colorScheme

    MapLibreInitializer(isInternetAllowed)

    val cameraState = rememberCameraState(
        firstPosition = CameraPosition(
            target = Position(location.longitude, location.latitude),
            zoom = 15.0
        )
    )

    val isMapDarkMode by rememberMapDarkMode(savedMapTheme)
    val mapStyleUrl by produceState("", mapStyleProvider, isMapDarkMode) {
        value = MapProviderUtils.getStyleUrl(
            provider = mapStyleProvider,
            isDark = isMapDarkMode
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (isInternetAllowed) {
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
                        gestureOptions = GestureOptions(
                            isTiltEnabled = false,
                            isZoomEnabled = false,
                            isRotateEnabled = false,
                            isScrollEnabled = false,
                        ),
                        ornamentOptions = OrnamentOptions(
                            isLogoEnabled = false,
                            isAttributionEnabled = false,
                            isCompassEnabled = false,
                            isScaleBarEnabled = false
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
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 12.dp)
            ) {
                if (isInternetAllowed) {
                    MapAttributions(provider = mapStyleProvider, isDarkMode = isMapDarkMode)
                }
            }
            val isClickable = onMapClick != null
            val isMenuEnabled = onMapClick != null || onRemove != null

            Surface(
                onClick = { onMapClick?.invoke() },
                enabled = isClickable,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.location_on_24px),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = (if (isCustomLocationNameEnabled) location.customName?.takeIf { it.isNotBlank() } else null)
                            ?: location.name ?: stringResource(R.string.pinned_location),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(32.dp))
                    .indication(interactionSource, LocalIndication.current)
                    .pointerInput(isClickable, isMenuEnabled) {
                        detectTapGestures(
                            onTap = { onMapClick?.invoke() },
                            onLongPress = { offset ->
                                if (isMenuEnabled) {
                                    haptics.longPress()
                                    showMenu = true
                                    pressOffset = DpOffset(offset.x.toDp(), offset.y.toDp())
                                }
                            },
                            onPress = { offset ->
                                val press = PressInteraction.Press(offset)
                                interactionSource.emit(press)
                                tryAwaitRelease()
                                interactionSource.emit(PressInteraction.Release(press))
                            }
                        )
                    }
            )

            if (!isInternetAllowed) {
                InternetRestrictedIndicator(
                    modifier = Modifier.fillMaxSize().padding(top = 32.dp)
                )
            }

            if (isInternetAllowed) {
                Box(modifier = Modifier.align(Alignment.Center)) {
                    MapLocationPin()
                }
            }
            if (showMenu && isMenuEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .wrapContentSize(align = Alignment.TopStart)
                        .offset(x = pressOffset.x, y = pressOffset.y)
                        .size(1.dp)
                ) {
                JuneDropdownMenu(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 200.dp),
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                ) {
                    if (onMapClick != null) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(R.string.change_location)) },
                            onClick = {
                                showMenu = false
                                onMapClick()
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.edit_24px), null) }
                        )
                    }
                    if (onRemove != null) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(R.string.action_remove)) },
                            onClick = {
                                showMenu = false
                                onRemove()
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.delete_24px), null) }
                        )
                    }
                }
                }
            }
        }
    }
}