package com.denser.june.core.media.storage

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

object TagMediaStorage {

    private const val TAG_MEDIA_DIR = "tags/images"
    private val imageExistenceCache = ConcurrentHashMap<String, Boolean>()

    fun getTagImagesDir(filesDir: File): File =
        File(filesDir, TAG_MEDIA_DIR).apply { if (!exists()) mkdirs() }

    fun getTagImagesDir(context: Context): File = getTagImagesDir(context.filesDir)

    private fun buildCandidateFile(context: Context, fileName: String): File =
        File(File(context.filesDir, TAG_MEDIA_DIR), File(fileName).name)

    fun peekCachedTagImageFile(context: Context, fileName: String?): File? {
        if (fileName.isNullOrBlank()) return null
        val safeName = File(fileName).name
        if (imageExistenceCache[safeName] == true) {
            return File(File(context.filesDir, TAG_MEDIA_DIR), safeName)
        }
        return null
    }

    fun isKnownMissingTagImage(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return true
        return imageExistenceCache[File(fileName).name] == false
    }

    fun markTagImagePresent(fileName: String?) {
        if (fileName.isNullOrBlank()) return
        imageExistenceCache[File(fileName).name] = true
    }

    fun clearCache() {
        imageExistenceCache.clear()
    }

    fun resolveTagImageFile(context: Context, fileName: String?): File? {
        if (fileName.isNullOrBlank()) return null
        val file = buildCandidateFile(context, fileName)
        val exists = file.exists() && file.length() > 0L
        imageExistenceCache[file.name] = exists
        return file.takeIf { exists }
    }

    fun persistTagImage(
        context: Context,
        uri: Uri,
        maxDimension: Int = 768,
        quality: Int = 82
    ): String? {
        return try {
            val contentResolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

            val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxEdge > 0 && maxEdge / (sampleSize * 2) >= maxDimension) {
                sampleSize *= 2
            }

            val rawBitmap = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })
            } ?: return null

            val orientation = try {
                contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            }

            val rotated = if (!matrix.isIdentity) {
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true).also {
                    if (it != rawBitmap) rawBitmap.recycle()
                }
            } else rawBitmap

            val currentMax = maxOf(rotated.width, rotated.height)
            val finalBitmap = if (currentMax > maxDimension) {
                val scale = maxDimension.toFloat() / currentMax
                Bitmap.createScaledBitmap(
                    rotated,
                    (rotated.width * scale).toInt().coerceAtLeast(1),
                    (rotated.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it != rotated) rotated.recycle() }
            } else rotated

            val tempBytes = java.io.ByteArrayOutputStream().use { baos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                finalBitmap.recycle()
                baos.toByteArray()
            }

            val hash = MessageDigest.getInstance("SHA-256")
                .digest(tempBytes)
                .take(8)
                .joinToString("") { "%02x".format(it) }
            val fileName = "tag_$hash.jpg"
            val target = File(getTagImagesDir(context), fileName)
            if (!target.exists() || target.length() != tempBytes.size.toLong()) {
                target.outputStream().use { it.write(tempBytes) }
            }
            imageExistenceCache[fileName] = true
            fileName
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun cleanOrphanedTagImages(context: Context, activeFileNames: Set<String>) {
        val dir = getTagImagesDir(context)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in activeFileNames) {
                file.delete()
                imageExistenceCache.remove(file.name)
            }
        }
    }
}
