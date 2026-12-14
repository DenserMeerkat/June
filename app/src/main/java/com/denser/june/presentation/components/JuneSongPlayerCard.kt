package com.denser.june.presentation.components

import android.content.Intent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.denser.june.core.R
import com.denser.june.core.domain.model.SongDetails
import com.denser.june.core.domain.model.SongSourceType
import com.denser.june.core.media.storage.SongMediaStorage
import com.denser.june.presentation.theme.LocalInternetAllowed
import com.denser.june.presentation.theme.rememberDynamicThemeColors
import com.denser.june.presentation.utils.rememberJuneHaptics
import ir.mahozad.multiplatform.wavyslider.material3.WavySlider
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun JuneSongPlayerCard(
    details: SongDetails,
    isPlaying: Boolean,
    isLoading: Boolean,
    sliderValue: Float,
    isRepeatEnabled: Boolean,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onToggleRepeat: () -> Unit,
    theme: com.denser.june.core.domain.model.JournalTheme? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = rememberJuneHaptics()
    val isInternetAllowed = LocalInternetAllowed.current
    val localArtFile = remember(details.localThumbnailPath) {
        SongMediaStorage.resolveSongMedia(context, details.localThumbnailPath, "art")
    }
    val artModel = remember(localArtFile, details.thumbnailUrl, isInternetAllowed) {
        localArtFile ?: if (isInternetAllowed) details.thumbnailUrl else null
    }
    val themeColors = rememberDynamicThemeColors(artModel, theme)
    val hasAudio = remember(details.previewUrl, details.localPreviewPath, isInternetAllowed) {
        val hasLocal = SongMediaStorage.resolveSongMedia(context, details.localPreviewPath, "library") != null
        hasLocal || (isInternetAllowed && details.previewUrl != null)
    }

    var rippleTrigger by remember { mutableIntStateOf(0) }
    val rippleScale = remember { Animatable(1f) }
    val rippleAlpha = remember { Animatable(0f) }

    LaunchedEffect(rippleTrigger) {
        if (rippleTrigger > 0) {
            rippleScale.snapTo(1f)
            rippleAlpha.snapTo(0.7f)
            launch {
                rippleScale.animateTo(
                    targetValue = 24f,
                    animationSpec = tween(durationMillis = 1000, easing = LinearOutSlowInEasing)
                )
            }
            launch {
                rippleAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 1000, easing = LinearOutSlowInEasing)
                )
            }
        }
    }

    val availableLinks = remember(details.links) {
        details.links.toAvailableLinks()
    }

    val hasAlbumCover = artModel != null
    val surfaceColor =
        if (hasAlbumCover) themeColors.surface else MaterialTheme.colorScheme.surfaceContainerLowest

    Surface(
        color = surfaceColor,
        contentColor = themeColors.onSurface,
        shape = RoundedCornerShape(32.dp),
        modifier = modifier,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val heightVal = maxHeight
            val scale = (heightVal / 210.dp).coerceIn(0.85f, 1.4f)
            val textScale = 1f + (scale - 1f) * 0.65f
            val sliderScale = 1f + (scale - 1f) * 0.4f

            val horizontalPadding = 16.dp * scale
            val topPadding = 16.dp * scale
            val bottomPadding = 8.dp * scale
            val albumSize = (heightVal * 0.42f).coerceIn(76.dp, 148.dp)
            val albumCornerRadius = (16.dp * scale).coerceAtMost(24.dp)
            val iconSize = 22.dp * scale
            val playButtonWidth = 64.dp * scale
            val playButtonHeight = 48.dp * scale
            val playEndPadding = 24.dp * scale
            val rippleSize = 42.dp * scale
            val repeatButtonSize = 28.dp * scale
            val repeatIconSize = 18.dp * scale

            RestrictedAsyncImage(
                imageUrl = details.thumbnailUrl,
                localPath = details.localThumbnailPath,
                contentDescription = null,
                iconTint = themeColors.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.25f)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = playEndPadding + (playButtonWidth - rippleSize) / 2f)
            ) {
                Box(
                    modifier = Modifier
                        .size(rippleSize)
                        .scale(rippleScale.value)
                        .alpha(rippleAlpha.value)
                        .background(themeColors.primaryContainer.copy(alpha = 0.5f), CircleShape)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = horizontalPadding,
                        top = topPadding,
                        end = horizontalPadding,
                        bottom = bottomPadding
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(albumSize)
                            .clip(RoundedCornerShape(albumCornerRadius))
                            .shadow(8.dp, RoundedCornerShape(albumCornerRadius))
                            .background(themeColors.secondaryContainer)
                    ) {
                        RestrictedAsyncImage(
                            imageUrl = details.thumbnailUrl,
                            localPath = details.localThumbnailPath,
                            contentDescription = "Album Art",
                            iconSize = 32.dp * scale,
                            iconTint = themeColors.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    val isLocal =
                        details.sourceType == SongSourceType.LOCAL_FILE || (details.localPreviewPath != null && details.previewUrl == null)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp * scale)
                    ) {
                        if (!isLocal && availableLinks.isNotEmpty()) {
                            CompositionLocalProvider(
                                LocalMinimumInteractiveComponentSize provides 32.dp * scale
                            ) {
                                var showLinksMenu by remember { mutableStateOf(false) }
                                ListenDropdownMenu(
                                    availableLinks = availableLinks,
                                    expanded = showLinksMenu,
                                    onDismissRequest = { showLinksMenu = false },
                                    trigger = {
                                        ListenChip(
                                            onClick = { showLinksMenu = true },
                                            containerColor = themeColors.primaryContainer,
                                            contentColor = themeColors.onPrimaryContainer,
                                            scale = 1f + (scale - 1f) * 0.6f
                                        )
                                    }
                                )
                            }
                        }

                        if (isLocal) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(iconSize)
                            ) {
                                Surface(
                                    modifier = Modifier.size(iconSize * 0.83f),
                                    shape = CircleShape,
                                    color = themeColors.primaryContainer,
                                    content = {}
                                )
                                Icon(
                                    painter = painterResource(R.drawable.folder_open_24px),
                                    contentDescription = stringResource(R.string.local_audio),
                                    modifier = Modifier.size(iconSize * 0.55f),
                                    tint = themeColors.onPrimaryContainer
                                )
                            }
                        } else {
                            val activeProvider = details.previewUrlProvider ?: "Spotify"
                            val activeUrl = when (activeProvider) {
                                "Spotify" -> details.links.spotify
                                "Deezer" -> details.links.deezer
                                "Apple Music" -> details.links.appleMusic
                                else -> details.links.spotify
                            } ?: availableLinks.firstOrNull()?.second

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(iconSize)
                                    .clip(CircleShape)
                                    .clickable(enabled = activeUrl != null) {
                                        try {
                                            val intent = Intent(Intent.ACTION_VIEW, activeUrl?.toUri())
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            e.printStackTrace()
                                        }
                                    }
                            ) {
                                Surface(
                                    modifier = Modifier.size(iconSize * 0.83f),
                                    shape = CircleShape,
                                    color = themeColors.onPrimaryContainer,
                                    content = {}
                                )
                                Icon(
                                    painter = painterResource(getPlatformIcon(activeProvider)),
                                    contentDescription = stringResource(R.string.cd_open_provider, activeProvider),
                                    modifier = Modifier.size(iconSize),
                                    tint = themeColors.primaryContainer
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                val titleStyle = MaterialTheme.typography.titleMedium
                val artistStyle = MaterialTheme.typography.bodyMedium
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp * scale),
                    verticalArrangement = Arrangement.spacedBy(4.dp * scale)
                ) {
                    Text(
                        modifier = Modifier.padding(end = playEndPadding + playButtonWidth + 12.dp - horizontalPadding),
                        text = details.title,
                        style = titleStyle.copy(fontSize = titleStyle.fontSize * textScale),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = themeColors.onSurface
                    )
                    Text(
                        modifier = Modifier.padding(end = playEndPadding + playButtonWidth + 12.dp - horizontalPadding),
                        text = details.artistName,
                        style = artistStyle.copy(fontSize = artistStyle.fontSize * textScale),
                        color = themeColors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(4.dp * scale))
                    WavySlider(
                        value = sliderValue,
                        onValueChange = {
                            haptics.throttledTick(60L)
                            onSeek(it)
                        },
                        onValueChangeFinished = {
                            haptics.tick()
                            onSeekFinished()
                        },
                        enabled = hasAudio,
                        trackThickness = 4.dp * sliderScale,
                        waveThickness = 2.dp * sliderScale,
                        waveHeight = 4.dp * sliderScale,
                        thumb = {
                            if (!isLoading && hasAudio) {
                                Surface(
                                    modifier = Modifier
                                        .size(width = 4.dp * sliderScale, height = 16.dp * sliderScale),
                                    shape = CircleShape,
                                    color = themeColors.onSurface
                                ) {}
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = themeColors.onSurface,
                            activeTrackColor = themeColors.onSurface,
                            inactiveTrackColor = themeColors.onSurface.copy(alpha = 0.2f),
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp * scale))
                    CompositionLocalProvider(
                        LocalMinimumInteractiveComponentSize provides 36.dp * scale
                    ) {
                        FilledIconToggleButton(
                            checked = isRepeatEnabled,
                            onCheckedChange = { onToggleRepeat() },
                            modifier = Modifier.size(repeatButtonSize),
                            shapes = IconButtonDefaults.toggleableShapes(),
                            colors = IconButtonDefaults.filledIconToggleButtonColors(
                                containerColor = Color.Transparent,
                                checkedContainerColor = themeColors.primaryContainer
                            )
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.repeat_24px),
                                contentDescription = stringResource(R.string.cd_toggle_repeat),
                                tint = if (isRepeatEnabled) themeColors.onPrimaryContainer else themeColors.onSurface,
                                modifier = Modifier.size(repeatIconSize)
                            )
                        }
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = playEndPadding)
            ) {
                PlayPauseButton(
                    modifier = Modifier.size(width = playButtonWidth, height = playButtonHeight),
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    enabled = hasAudio,
                    onClick = {
                        rippleTrigger++
                        onPlayPause()
                    },
                    containerColor = themeColors.primaryContainer,
                    contentColor = themeColors.onPrimaryContainer,
                    iconSize = 32.dp * scale,
                    checkedCornerRadius = (16.dp * scale).coerceAtMost(22.dp)
                )
            }
        }
    }
}
