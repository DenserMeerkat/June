package com.denser.june.presentation.screens.editor.state

import android.content.Context
import android.net.Uri
import com.denser.june.core.domain.model.JournalAudio
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.media.compress.*
import com.denser.june.core.media.compress.model.CompressionPreset
import com.denser.june.core.media.exif.ExifUtils
import com.denser.june.core.media.storage.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

class EditorMedia(
    private val context: Context,
    private val scope: CoroutineScope,
    private val journalPrefs: JournalPreferences
) {
    fun importMedia(
        uris: List<Uri>,
        isVideoHint: Boolean?,
        onStart: (tempKey: String) -> Unit,
        onReplaced: (tempKey: String, persistedPath: String) -> Unit,
        onProcessingFinished: (persistedPath: String) -> Unit,
        onFailed: (tempKey: String) -> Unit
    ) {
        uris.distinct().forEach { uri ->
            val uriString = uri.toString()
            onStart(uriString)
            scope.launch {
                val persistedPath = withContext(Dispatchers.IO) {
                    MediaStorageManager.persistMedia(context, uri)
                }
                if (persistedPath == null) {
                    onFailed(uriString)
                    return@launch
                }
                onReplaced(uriString, persistedPath)

                val isVideo = isVideoHint ?: ExifUtils.isVideoPath(persistedPath)
                val isCompressVideosEnabled = if (isVideo) journalPrefs.isCompressVideosEnabled().first() else false
                val videoQuality = if (isVideo && isCompressVideosEnabled) journalPrefs.getVideoCompressionQuality().first() else 1080
                val isCompressPhotosEnabled = if (!isVideo) journalPrefs.isCompressPhotosEnabled().first() else false
                val photoQuality = if (!isVideo && isCompressPhotosEnabled) journalPrefs.getPhotoCompressionQuality().first() else 80
                val needsCompression = ((isVideo && isCompressVideosEnabled) || (!isVideo && isCompressPhotosEnabled)) &&
                    CompressUtils.shouldCompressMedia(
                        context = context,
                        path = persistedPath,
                        targetVideoHeight = videoQuality,
                        maxPhotoDimension = 2048
                    )
                if (needsCompression) {
                    try {
                        withContext(Dispatchers.IO) {
                            if (isVideo) {
                                val preset = when {
                                    videoQuality <= 480 -> CompressionPreset.LOW
                                    videoQuality <= 720 -> CompressionPreset.MEDIUM
                                    else -> CompressionPreset.HIGH
                                }
                                CompressUtils.compressVideo(context, persistedPath, preset)
                            } else {
                                val preset = when {
                                    photoQuality <= 70 -> CompressionPreset.LOW
                                    photoQuality <= 80 -> CompressionPreset.MEDIUM
                                    else -> CompressionPreset.HIGH
                                }
                                CompressUtils.compressPhoto(context, persistedPath, preset)
                            }
                        }
                    } finally {
                        onProcessingFinished(persistedPath)
                    }
                } else {
                    onProcessingFinished(persistedPath)
                }
            }
        }
    }

    fun importAudio(
        uri: Uri,
        placeholder: JournalAudio,
        onStart: (JournalAudio) -> Unit,
        onSuccess: (tempId: String, resolved: JournalAudio) -> Unit,
        onFailed: (tempId: String) -> Unit
    ) {
        onStart(placeholder)
        scope.launch {
            val isCompressEnabled = journalPrefs.isCompressAudioEnabled().first()
            val targetQuality = journalPrefs.getAudioCompressionQuality().first()
            val targetBitrate = if (isCompressEnabled) {
                AudioCompressor.getBitrateForQuality(targetQuality)
            } else null

            val result = AudioStorageManager.persistAudio(
                context = context,
                sourceUri = uri,
                title = placeholder.title,
                targetBitrate = targetBitrate,
                existingId = placeholder.id,
                fallbackDateTime = placeholder.createdAt
            )
            if (result != null) {
                onSuccess(placeholder.id, result)
            } else {
                onFailed(placeholder.id)
            }
        }
    }
}
