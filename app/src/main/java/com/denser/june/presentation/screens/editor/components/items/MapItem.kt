package com.denser.june.presentation.screens.editor.components.items

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.JournalLocation
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.presentation.components.*
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.theme.LocalInternetAllowed
import com.denser.june.presentation.utils.*
import com.denser.june.presentation.utils.MapAccentColorizer.getMapLibreMap
import org.koin.compose.koinInject
import org.maplibre.compose.camera.*
import org.maplibre.compose.map.*
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

@Composable
fun MapItem(
    location: JournalLocation,
    onMapClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    onOpenItems: (() -> Unit)? = null,
    itemsLabelRes: Int = R.string.items,
    itemsIconRes: Int = R.drawable.view_carousel_24px,
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1.7f)
) {
    val isInternetAllowed = LocalInternetAllowed.current
    val journalPreferences = koinInject<JournalPreferences>()
    val savedMapTheme by journalPreferences.mapTheme()
        .collectAsStateWithLifecycle(initialValue = MapTheme.APP)
    val mapStyleProvider by journalPreferences.mapStyleProvider()
        .collectAsStateWithLifecycle(initialValue = MapStyleProvider.MAPTILER)
    val isMapThemeAccentEnabled by journalPreferences.isMapThemeAccentEnabled()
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

    val isClickable = onMapClick != null
    val isMenuEnabled = onMapClick != null || onOpenItems != null || onRemove != null

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        ContextMenuBox(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(32.dp)),
            captureTouch = isClickable || isMenuEnabled,
            onTap = onMapClick,
            menuEnabled = isMenuEnabled,
            menuContent = { dismiss ->
                if (onMapClick != null) {
                    JuneDropdownMenuItem(
                        text = { Text(stringResource(R.string.change)) },
                        onClick = {
                            dismiss()
                            onMapClick()
                        },
                        leadingIcon = { Icon(painterResource(R.drawable.edit_24px), null) }
                    )
                }
                if (onOpenItems != null) {
                    JuneDropdownMenuItem(
                        text = { Text(stringResource(itemsLabelRes)) },
                        onClick = {
                            dismiss()
                            onOpenItems()
                        },
                        leadingIcon = { Icon(painterResource(itemsIconRes), null) }
                    )
                }
                if (onRemove != null) {
                    JuneDropdownMenuItem(
                        text = { Text(stringResource(R.string.action_remove)) },
                        onClick = {
                            dismiss()
                            onRemove()
                        },
                        leadingIcon = {
                            Icon(
                                painterResource(R.drawable.delete_24px),
                                null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    )
                }
            }
        ) {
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
                        text = location.name ?: stringResource(R.string.pinned_location),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!isInternetAllowed) {
                InternetRestrictedIndicator(
                    modifier = Modifier.fillMaxSize().padding(top = 32.dp)
                )
            } else {
                Box(modifier = Modifier.align(Alignment.Center)) {
                    MapLocationPin()
                }
            }
        }
    }
}
