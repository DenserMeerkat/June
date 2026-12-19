package com.denser.june.core.media.storage

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CleanOrphanResult(val deletedFilesCount: Int, val freedBytes: Long)

object MediaStorageManager {

    fun persistMedia(context: Context, uri: Uri): String? {
        return try {
            val contentResolver = context.contentResolver
            val mimeType = contentResolver.getType(uri)

            val extension = when {
                mimeType?.startsWith("video") == true -> "mp4"
                else -> "jpg"
            }

            val inputStream = contentResolver.openInputStream(uri) ?: return null

            val mediaDir = File(context.filesDir, "media").apply { if (!exists()) mkdirs() }
            val fileName = "media_${System.currentTimeMillis()}_${(0..999).random()}.$extension"
            val file = File(mediaDir, fileName)

            file.outputStream().use { output ->
                inputStream.copyTo(output)
            }
            file.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun deleteMedia(path: String?): Boolean {
        if (path == null) return false
        return try {
            val file = File(path)
            if (file.exists()) file.delete() else false
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun cleanOrphanedFiles(context: Context, activePaths: List<String>): CleanOrphanResult {
        val activeFileNames = activePaths.map { File(it).name }.toSet()
        var deletedCount = 0
        var freedBytes = 0L

        fun processDirectory(dir: File) {
            if (!dir.exists()) return
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name !in activeFileNames) {
                    val size = file.length()
                    if (file.delete()) {
                        deletedCount++
                        freedBytes += size
                    }
                }
            }
        }

        processDirectory(File(context.filesDir, "media"))
        val legacyDir = File(context.filesDir, "journal_media")
        processDirectory(legacyDir)
        if (legacyDir.exists() && legacyDir.listFiles()?.isEmpty() == true) {
            legacyDir.delete()
        }

        return CleanOrphanResult(deletedFilesCount = deletedCount, freedBytes = freedBytes)
    }

    fun cleanStaleCacheFiles(
        context: Context,
        activePaths: Collection<String>,
        staleTempAgeMs: Long = 60L * 60L * 1000L,
        staleCaptureAgeMs: Long = 24L * 60L * 60L * 1000L
    ): CleanOrphanResult {
        val activeFileNames = activePaths.map { File(it).name }.toSet()
        val now = System.currentTimeMillis()
        var deletedCount = 0
        var freedBytes = 0L

        val stalePrefixes = listOf(
            "JuneBackup_",
            "JuneMarkdownExport_",
            "diarium_import_",
            "daily_you_",
            "preview_",
            "comp_"
        )

        context.cacheDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val age = now - file.lastModified()
            val shouldDelete = when {
                file.name.startsWith("uncompressed_") ->
                    file.name.removePrefix("uncompressed_") !in activeFileNames
                file.name.endsWith(".zip", ignoreCase = true) ->
                    age > staleTempAgeMs
                stalePrefixes.any { file.name.startsWith(it) } ->
                    age > staleTempAgeMs
                else -> false
            }
            if (shouldDelete) {
                val size = file.length()
                if (file.delete()) {
                    deletedCount++
                    freedBytes += size
                }
            }
        }

        context.externalCacheDir?.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val age = now - file.lastModified()
            if (age > staleCaptureAgeMs && (file.name.startsWith("JPEG_") || file.name.startsWith("MP4_"))) {
                val size = file.length()
                if (file.delete()) {
                    deletedCount++
                    freedBytes += size
                }
            }
        }

        return CleanOrphanResult(deletedFilesCount = deletedCount, freedBytes = freedBytes)
    }

    fun migrateLegacyMediaStorage(context: Context) {
        try {
            val legacyDir = File(context.filesDir, "journal_media")
            if (!legacyDir.exists() || !legacyDir.isDirectory) return
            val targetDir = File(context.filesDir, "media").apply { if (!exists()) mkdirs() }
            legacyDir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    val destFile = File(targetDir, file.name)
                    if (destFile.exists() && destFile.length() > 0L) {
                        file.delete()
                    } else {
                        val renamed = file.renameTo(destFile)
                        if (!renamed) {
                            try {
                                file.copyTo(destFile, overwrite = true)
                                file.delete()
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
            if (legacyDir.listFiles()?.isEmpty() == true) {
                legacyDir.delete()
            }
        } catch (_: Exception) {}
    }

    fun createTempPictureUri(context: Context): Uri {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val imageFileName = "JPEG_${timeStamp}_"

        val image = File.createTempFile(
            imageFileName,
            ".jpg",
            context.externalCacheDir
        )

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            image
        )
    }

    fun createTempVideoUri(context: Context): Uri {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val videoFileName = "MP4_${timeStamp}_"

        val video = File.createTempFile(
            videoFileName,
            ".mp4",
            context.externalCacheDir
        )

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            video
        )
    }

    fun resolveMediaFile(context: Context, path: String?): File {
        if (path.isNullOrBlank()) return File("")
        var decoded: String = path
        while (decoded.contains("%2F", ignoreCase = true) || decoded.contains("%3A", ignoreCase = true)) {
            val next = try { Uri.decode(decoded) } catch (_: Exception) { decoded } ?: decoded
            if (next == decoded) break
            decoded = next
        }
        val clean = if (decoded.startsWith("file://")) decoded.removePrefix("file://") else decoded
        val direct = File(clean)
        if (direct.exists() && direct.length() > 0L) return direct

        val fileName = direct.name.substringAfterLast('/')
        val internalMedia = File(File(context.filesDir, "media"), fileName)
        if (internalMedia.exists() && internalMedia.length() > 0L) return internalMedia

        val legacyMedia = File(File(context.filesDir, "journal_media"), fileName)
        if (legacyMedia.exists() && legacyMedia.length() > 0L) return legacyMedia

        return direct
    }

    fun getMediaDir(context: Context): File {
        return File(context.filesDir, "media").apply {
            if (!exists()) mkdirs()
        }
    }

    fun saveImportedStream(
        context: Context,
        inputStream: InputStream,
        source: String,
        originalFileName: String
    ): String {
        val mediaDir = getMediaDir(context)
        val ext = originalFileName.substringAfterLast('.', "jpg")
        val safeBase = originalFileName.substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(40)
        val safeSource = source.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val fileName = "import_${safeSource}_${safeBase}.$ext"
        val targetFile = File(mediaDir, fileName)
        if (targetFile.exists() && targetFile.length() > 0) {
            val buf = ByteArray(8192)
            while (inputStream.read(buf) > 0) {}
            return targetFile.absolutePath
        }
        FileOutputStream(targetFile).use { fos ->
            inputStream.copyTo(fos)
        }
        return targetFile.absolutePath
    }

    fun saveImportedBytes(
        context: Context,
        bytes: ByteArray,
        source: String,
        identifier: String,
        extension: String = "jpg"
    ): String {
        val mediaDir = getMediaDir(context)
        val safeId = identifier.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)
        val safeSource = source.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val fileName = "import_${safeSource}_${safeId}.$extension"
        val targetFile = File(mediaDir, fileName)
        if (targetFile.exists() && targetFile.length() == bytes.size.toLong()) {
            return targetFile.absolutePath
        }
        FileOutputStream(targetFile).use { it.write(bytes) }
        return targetFile.absolutePath
    }
}
