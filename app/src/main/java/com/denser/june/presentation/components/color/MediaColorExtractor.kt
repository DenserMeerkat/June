package com.denser.june.presentation.components.color

import android.content.Context
import coil.Coil
import coil.ImageLoader
import com.denser.june.core.media.color.*
import com.denser.june.core.media.storage.MediaStorageManager
import com.denser.june.presentation.theme.buildPalette
import com.denser.june.presentation.theme.loadBitmapForPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaColorExtractor {

    suspend fun extractAll(
        context: Context,
        imagePaths: List<String>,
        songThumbnail: Any? = null,
        loader: ImageLoader = Coil.imageLoader(context)
    ): Pair<List<ExtractedMediaColor>, List<ExtractedMediaTheme>> = withContext(Dispatchers.IO) {
        val colorResults = mutableListOf<ExtractedMediaColor>()
        val themeResults = mutableListOf<ExtractedMediaTheme>()
        val seenColors = mutableSetOf<Int>()

        suspend fun processSource(data: Any, label: String) {
            try {
                val bitmap = loadBitmapForPalette(context, loader, data) ?: return
                val palette = buildPalette(bitmap)
                MediaColorEngine.extractSeedColors(palette).forEach { color ->
                    if (seenColors.add(color)) {
                        colorResults.add(ExtractedMediaColor(color, label, data))
                    }
                }
                themeResults.addAll(MediaColorEngine.extractThemes(palette, label, data))
            } catch (_: Exception) {
            }
        }

        songThumbnail?.let { processSource(it, "Song Art") }

        imagePaths.forEachIndexed { index, path ->
            val label = if (imagePaths.size == 1) "Photo" else "Photo ${index + 1}"
            val resolved: Any = MediaStorageManager.resolveMediaFile(context, path)
                .takeIf { it.exists() && it.length() > 0L } ?: path
            processSource(resolved, label)
        }

        colorResults to themeResults
    }

    suspend fun extractColors(
        context: Context,
        imagePaths: List<String>,
        songThumbnail: Any? = null
    ): List<ExtractedMediaColor> = extractAll(context, imagePaths, songThumbnail).first

    suspend fun extractThemes(
        context: Context,
        imagePaths: List<String>,
        songThumbnail: Any? = null
    ): List<ExtractedMediaTheme> = extractAll(context, imagePaths, songThumbnail).second
}
