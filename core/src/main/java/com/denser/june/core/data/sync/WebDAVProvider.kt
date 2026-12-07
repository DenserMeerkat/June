package com.denser.june.core.data.sync
 
import android.content.Context

import android.util.Base64
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.preferences.SyncPreferences
import com.denser.june.core.domain.sync.*
import com.denser.june.core.domain.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import com.denser.june.core.domain.sync.serialize
import com.denser.june.core.domain.sync.deserializeJournal
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File

import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*
import okio.buffer
import okio.sink
import com.denser.june.core.domain.sync.RemoteFileMeta

class WebDAVProvider(
    private val context: Context,
    private val client: OkHttpClient,
    private val syncPrefs: SyncPreferences
) : CloudProvider {

    override val name: String = "WebDAV"
    private val _isConnected = MutableStateFlow(false)

    private companion object {
        const val XML_PROPFIND_BODY = """
            <?xml version="1.0" encoding="utf-8" ?>
            <d:propfind xmlns:d="DAV:">
                <d:prop>
                    <d:resourcetype/>
                    <d:displayname/>
                    <d:getlastmodified/>
                </d:prop>
            </d:propfind>
        """
    }

    private data class WebDavAuth(val baseUrl: String, val auth: String)

    @Volatile
    private var cachedAuth: WebDavAuth? = null
    private val verifiedRemoteFolders = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private val userAgent: String by lazy {
        val versionName = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (e: Exception) {
            "Unknown"
        }
        "June/$versionName (Android)"
    }

    private suspend fun getAuth(): WebDavAuth? {
        cachedAuth?.let { return it }
        val url = syncPrefs.getWebDavUrl().first() ?: return null
        val user = syncPrefs.getWebDavUsername().first() ?: ""
        val pass = syncPrefs.getWebDavPassword().first() ?: ""
        val auth = createAuthHeader(user, pass)
        val authObj = WebDavAuth(url, auth)
        cachedAuth = authObj
        return authObj
    }

    private fun Request.Builder.webDavHeaders(auth: String, depth: String? = "0") = apply {
        header("Authorization", auth)
        header("User-Agent", userAgent)
        header("X-Requested-With", "XMLHttpRequest")
        depth?.let { header("Depth", it) }
    }

    override suspend fun connect(): Result<Unit> = withContext(Dispatchers.IO) {
        cachedAuth = null
        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Connecting to WebDAV server...")
        val authInfo = getAuth()
        if (authInfo == null) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to connect: Missing WebDAV credentials")
            return@withContext Result.failure<Unit>(Exception("Missing WebDAV credentials"))
        }

        val request = Request.Builder()
            .url(authInfo.baseUrl)
            .method("PROPFIND", XML_PROPFIND_BODY.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = "0")
            .header("Accept", "application/xml")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "PROPFIND check successful. Setting up folders...")
                    val folderResult = ensureJuneFoldersExist(authInfo)
                    if (folderResult.isFailure) {
                        val err = folderResult.exceptionOrNull() ?: Exception("Failed to setup folders")
                        AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to setup directories", err)
                        return@withContext Result.failure(err)
                    }
                    _isConnected.value = true
                    AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "WebDAV connected and folders validated successfully.")
                    Result.success(Unit)
                } else {
                    AppLogger.w(AppLogger.Category.SYNC, "WebDAVProvider", "Auth failed with response code: ${response.code}")
                    Result.failure(Exception("Auth failed: ${response.code}"))
                }
            }
        } catch (e: IOException) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Connection encountered IOException", e)
            Result.failure(e)
        }
    }

    private fun ensureJuneFoldersExist(authInfo: WebDavAuth): Result<Unit> {
        val juneFolder = authInfo.baseUrl.trimEnd('/') + "/June/"
        if (!checkRemoteResourceExists(juneFolder, authInfo.auth)) {
            val result = createRemoteFolder(juneFolder, authInfo.auth)
            if (result.isFailure) return result
        }

        val mediaFolder = juneFolder + "media/"
        if (!checkRemoteResourceExists(mediaFolder, authInfo.auth)) {
            val result = createRemoteFolder(mediaFolder, authInfo.auth)
            if (result.isFailure) return result
        }

        val journalsFolder = juneFolder + "journals/"
        if (!checkRemoteResourceExists(journalsFolder, authInfo.auth)) {
            val result = createRemoteFolder(journalsFolder, authInfo.auth)
            if (result.isFailure) return result
        }

        val songMediaFolder = juneFolder + "songs/"
        if (!checkRemoteResourceExists(songMediaFolder, authInfo.auth)) {
            val result = createRemoteFolder(songMediaFolder, authInfo.auth)
            if (result.isFailure) return result
        }

        val audiosFolder = juneFolder + "audios/"
        if (!checkRemoteResourceExists(audiosFolder, authInfo.auth)) {
            val result = createRemoteFolder(audiosFolder, authInfo.auth)
            if (result.isFailure) return result
        }

        val tagsFolder = juneFolder + "tags/"
        if (!checkRemoteResourceExists(tagsFolder, authInfo.auth)) {
            val result = createRemoteFolder(tagsFolder, authInfo.auth)
            if (result.isFailure) return result
        }

        val tagImagesFolder = tagsFolder + "images/"
        if (!checkRemoteResourceExists(tagImagesFolder, authInfo.auth)) {
            val result = createRemoteFolder(tagImagesFolder, authInfo.auth)
            if (result.isFailure) return result
        }

        return Result.success(Unit)
    }

    private fun checkRemoteResourceExists(path: String, auth: String): Boolean {
        val request = Request.Builder()
            .url(path)
            .method("PROPFIND", XML_PROPFIND_BODY.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .webDavHeaders(auth, depth = "0")
            .header("Accept", "application/xml")
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val isXml = response.body?.contentType()?.toString()?.contains("xml", ignoreCase = true) == true
                        || response.header("Content-Type")?.contains("xml", ignoreCase = true) == true
                
                response.isSuccessful && (response.code == 207 || (response.code == 200 && isXml))
            }
        } catch (e: Exception) {
            false
        }
    }

    private fun createRemoteFolder(path: String, auth: String): Result<Unit> {
        val request = Request.Builder()
            .url(path)
            .method("MKCOL", null)
            .header("Content-Type", "application/xml; charset=utf-8")
            .webDavHeaders(auth, depth = null)
            .build()
            
        return try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 405) {
                    Result.success(Unit)
                } else if (path.endsWith("/")) {
                    val fallbackPath = path.trimEnd('/')
                    val fallbackRequest = request.newBuilder().url(fallbackPath).build()
                    client.newCall(fallbackRequest).execute().use { fbResponse ->
                        if (fbResponse.isSuccessful || fbResponse.code == 405) {
                            Result.success(Unit)
                        } else {
                            Result.failure(Exception("Failed to create folder $path: ${fbResponse.code}"))
                        }
                    }
                } else {
                    Result.failure(Exception("Failed to create folder $path: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun createAuthHeader(user: String, pass: String): String {
        val credentials = "$user:$pass"
        return "Basic " + Base64.encodeToString(credentials.toByteArray(), Base64.NO_WRAP)
    }

    override fun isConnected(): Flow<Boolean> = _isConnected

    override suspend fun disconnect() {
        cachedAuth = null
        _isConnected.value = false
        syncPrefs.setSelectedProvider(null)
    }

    override suspend fun uploadJournal(journal: Journal): Result<String> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        val journalFileName = "${journal.id}.json"
        val journalUrl = "${authInfo.baseUrl.trimEnd('/')}/June/journals/$journalFileName"
        val content = journal.serialize()

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Uploading journal $journalFileName (size: ${content.length} chars)...")

        val request = Request.Builder()
            .url(journalUrl)
            .put(content.toRequestBody("application/json".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Successfully uploaded journal $journalFileName. Status: ${response.code}")
                    Result.success(journalFileName) 
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to upload journal $journalFileName. Status: ${response.code}")
                    Result.failure(Exception("Upload failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception while uploading journal $journalFileName", e)
            Result.failure(e)
        }
    }

    override suspend fun downloadJournal(cloudId: String): Result<Journal> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Downloading journal $cloudId...")

        val request = Request.Builder()
            .url("${authInfo.baseUrl.trimEnd('/')}/June/journals/$cloudId")
            .webDavHeaders(authInfo.auth, depth = null)
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body == null) {
                        AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Downloaded empty body for journal $cloudId")
                        return@use Result.failure<Journal>(Exception("Empty body"))
                    }
                    AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Successfully downloaded journal $cloudId. Status: ${response.code}")
                    Result.success(body.deserializeJournal())
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to download journal $cloudId. Status: ${response.code}")
                    Result.failure(Exception("Download failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception while downloading journal $cloudId", e)
            Result.failure(e)
        }
    }

    override suspend fun uploadMedia(journalId: String, file: File): Result<String> = withContext(Dispatchers.IO) {
        val authInfo = getAuth()
        if (authInfo == null) {
            return@withContext Result.failure<String>(Exception("Missing WebDAV credentials"))
        }
        
        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Uploading media ${file.name} to flat pool...")
        val folderUrl = "${authInfo.baseUrl.trimEnd('/')}/June/media/"
        if (!checkRemoteResourceExists(folderUrl, authInfo.auth)) {
            val createRes = createRemoteFolder(folderUrl, authInfo.auth)
            if (createRes.isFailure) {
                AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to create media pool folder")
                return@withContext Result.failure<String>(createRes.exceptionOrNull() ?: Exception("Failed to create media pool folder"))
            }
        }

        val mediaUrl = "$folderUrl${file.name}"
        val request = Request.Builder()
            .url(mediaUrl)
            .put(file.asRequestBody("application/octet-stream".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = null)
            .build()
            
        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Successfully uploaded media ${file.name}. Status: ${response.code}")
                    Result.success(file.name)
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to upload media ${file.name}. Status: ${response.code}")
                    Result.failure(Exception("Media upload failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception while uploading media ${file.name}", e)
            Result.failure(e)
        }
    }

    override suspend fun downloadMedia(journalId: String, cloudId: String, targetFile: File): Result<File> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Downloading media file: $cloudId...")
        val flatPoolUrl = "${authInfo.baseUrl.trimEnd('/')}/June/media/$cloudId"
        var request = Request.Builder()
            .url(flatPoolUrl)
            .webDavHeaders(authInfo.auth, depth = null)
            .get()
            .build()

        var isSuccess = false

        try {
            val response = client.newCall(request).execute()
            var activeResponse = response
            if (!activeResponse.isSuccessful && journalId.isNotBlank()) {
                AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Flat pool media not found. Checking namespaced location for $cloudId...")
                activeResponse.close()
                val namespacedUrl = "${authInfo.baseUrl.trimEnd('/')}/June/media/$journalId/$cloudId"
                request = Request.Builder()
                    .url(namespacedUrl)
                    .webDavHeaders(authInfo.auth, depth = null)
                    .get()
                    .build()
                activeResponse = client.newCall(request).execute()
            }

            activeResponse.use { res ->
                if (res.isSuccessful) {
                    res.body?.source()?.let { source ->
                        targetFile.parentFile?.mkdirs()
                        targetFile.sink().buffer().use { it.writeAll(source) }
                        isSuccess = true
                    }
                }
            }

            if (isSuccess) {
                AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Successfully downloaded media $cloudId.")
                Result.success(targetFile)
            } else {
                AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to download media $cloudId.")
                Result.failure(Exception("Media download failed"))
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception downloading media $cloudId", e)
            Result.failure(e)
        }
    }

    override suspend fun updateManifest(manifest: SyncManifest): Result<Unit> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        val content = manifest.serialize()
        val request = Request.Builder()
            .url("${authInfo.baseUrl.trimEnd('/')}/June/manifest.json")
            .put(content.toRequestBody("application/json".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) Result.success(Unit)
                else Result.failure(Exception("Manifest update failed: ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getManifest(): Result<SyncManifest?> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        val request = Request.Builder()
            .url("${authInfo.baseUrl.trimEnd('/')}/June/manifest.json")
            .webDavHeaders(authInfo.auth, depth = null)
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@use Result.failure(Exception("Empty manifest response"))
                    val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; coerceInputValues = true }
                    Result.success(json.decodeFromString<SyncManifest>(body))
                } else if (response.code == 404) {
                    Result.success(null)
                } else {
                    Result.failure(Exception("Manifest get failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseWebDavPropfind(xmlInput: String): List<Pair<String, String>> {
        val results = mutableListOf<Pair<String, String>>()
        try {
            val parser = android.util.Xml.newPullParser()
            parser.setInput(xmlInput.reader())
            var eventType = parser.eventType
            var currentHref = ""
            var currentLastModified = ""
            
            while (eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                val name = parser.name
                when (eventType) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> {
                        if (name.equals("href", ignoreCase = true) || name.endsWith(":href", ignoreCase = true)) {
                            currentHref = parser.nextText().trim()
                        } else if (name.equals("getlastmodified", ignoreCase = true) || name.endsWith(":getlastmodified", ignoreCase = true)) {
                            currentLastModified = parser.nextText().trim()
                        }
                    }
                    org.xmlpull.v1.XmlPullParser.END_TAG -> {
                        if (name.equals("response", ignoreCase = true) || name.endsWith(":response", ignoreCase = true)) {
                            if (currentHref.isNotBlank()) {
                                results.add(currentHref to currentLastModified)
                            }
                            currentHref = ""
                            currentLastModified = ""
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
        }
        return results
    }

    override suspend fun listJournals(): Result<List<RemoteFileMeta>> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        val journalsFolder = authInfo.baseUrl.trimEnd('/') + "/June/journals/"
        val request = Request.Builder()
            .url(journalsFolder)
            .method("PROPFIND", XML_PROPFIND_BODY.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = "1")
            .header("Accept", "application/xml")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val parsed = parseWebDavPropfind(body)
                    val files = parsed.mapNotNull { (href, dateStr) ->
                        val decodedHref = try {
                            java.net.URLDecoder.decode(href, "UTF-8")
                        } catch (e: Exception) {
                            href
                        }
                        val filename = File(decodedHref).name
                        if (filename.endsWith(".json", ignoreCase = true)) {
                            val timestamp = parseHttpDate(dateStr)
                            RemoteFileMeta(filename, timestamp)
                        } else {
                            null
                        }
                    }
                    Result.success(files.distinctBy { it.name })
                } else {
                    Result.failure(Exception("List journals failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseHttpDate(dateStr: String?): Long {
        if (dateStr == null) return 0L
        val trimmed = dateStr.trim()

        try {
            val format = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US)
            format.timeZone = TimeZone.getTimeZone("GMT")
            return format.parse(trimmed)?.time ?: 0L
        } catch (e: Exception) {
            try {
                val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                format.timeZone = TimeZone.getTimeZone("UTC")
                return format.parse(trimmed)?.time ?: 0L
            } catch (e2: Exception) {
                return 0L
            }
        }
    }

    override suspend fun listMedia(): Result<List<String>> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        val mediaFolder = authInfo.baseUrl.trimEnd('/') + "/June/media/"
        val request = Request.Builder()
            .url(mediaFolder)
            .method("PROPFIND", XML_PROPFIND_BODY.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = "1")
            .header("Accept", "application/xml")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val parsed = parseWebDavPropfind(body)
                    val files = parsed.mapNotNull { (href, _) ->
                        val decodedHref = try {
                            java.net.URLDecoder.decode(href, "UTF-8")
                        } catch (e: Exception) {
                            href
                        }
                        val name = File(decodedHref.trimEnd('/')).name
                        if (name.isNotBlank() && !name.equals("media", ignoreCase = true) && name.contains(".")) {
                            name
                        } else null
                    }.distinct()
                    AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Listed ${files.size} media files from flat pool /June/media/: $files (Raw PROPFIND responses: ${parsed.size})")
                    Result.success(files)
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to list media files. HTTP status: ${response.code}")
                    Result.failure(Exception("List media failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception listing media files", e)
            Result.failure(e)
        }
    }

    override suspend fun deleteMedia(journalId: String, filename: String): Result<Unit> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Deleting media resource $filename for journal $journalId...")
        val targetUrl = if (journalId.isNotBlank()) {
            "${authInfo.baseUrl.trimEnd('/')}/June/media/$journalId/$filename"
        } else {
            "${authInfo.baseUrl.trimEnd('/')}/June/media/$filename"
        }
        val request = Request.Builder()
            .url(targetUrl)
            .delete()
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 404) {
                    if (journalId.isNotBlank()) {
                        val flatUrl = "${authInfo.baseUrl.trimEnd('/')}/June/media/$filename"
                        val flatReq = Request.Builder().url(flatUrl).delete().webDavHeaders(authInfo.auth, depth = null).build()
                        try {
                            client.newCall(flatReq).execute().close()
                        } catch (e: Exception) {}
                    }
                    Result.success(Unit)
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to delete media $filename. Status: ${response.code}")
                    Result.failure(Exception("Delete media failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception deleting media $filename", e)
            Result.failure(e)
        }
    }

    override suspend fun deleteJournal(cloudId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Deleting journal resource: $cloudId...")
        val journalUrl = "${authInfo.baseUrl.trimEnd('/')}/June/journals/$cloudId"
        val request = Request.Builder()
            .url(journalUrl)
            .delete()
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 404) {
                    Result.success(Unit)
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to delete journal $cloudId. Status: ${response.code}")
                    Result.failure(Exception("Delete journal failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception deleting journal $cloudId", e)
            Result.failure(e)
        }
    }

    override suspend fun uploadSongMedia(file: File): Result<String> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Uploading song media ${file.name}...")
        val folderUrl = "${authInfo.baseUrl.trimEnd('/')}/June/songs/"
        if (!checkRemoteResourceExists(folderUrl, authInfo.auth)) {
            val createRes = createRemoteFolder(folderUrl, authInfo.auth)
            if (createRes.isFailure) {
                return@withContext Result.failure(createRes.exceptionOrNull() ?: Exception("Failed to create songs folder"))
            }
        }

        val songUrl = "$folderUrl${file.name}"
        val request = Request.Builder()
            .url(songUrl)
            .put(file.asRequestBody("application/octet-stream".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Successfully uploaded song media ${file.name}.")
                    Result.success(file.name)
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to upload song media ${file.name}. Status: ${response.code}")
                    Result.failure(Exception("Song media upload failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception uploading song media ${file.name}", e)
            Result.failure(e)
        }
    }

    override suspend fun downloadSongMedia(filename: String, targetFile: File): Result<File> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Downloading song media file: $filename...")
        val primaryUrl = "${authInfo.baseUrl.trimEnd('/')}/June/songs/$filename"
        val fallbackUrl = "${authInfo.baseUrl.trimEnd('/')}/June/song_media/$filename"

        suspend fun tryDownload(url: String): Result<File>? {
            val request = Request.Builder()
                .url(url)
                .webDavHeaders(authInfo.auth, depth = null)
                .get()
                .build()
            return try {
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        response.body?.source()?.let { source ->
                            targetFile.parentFile?.mkdirs()
                            targetFile.sink().buffer().use { it.writeAll(source) }
                            AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Successfully downloaded song media $filename.")
                            Result.success(targetFile)
                        } ?: Result.failure(Exception("Empty song media response body"))
                    } else if (response.code == 404) {
                        null
                    } else {
                        Result.failure(Exception("Song media download failed: ${response.code}"))
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val primaryResult = tryDownload(primaryUrl)
        if (primaryResult != null) return@withContext primaryResult

        val fallbackResult = tryDownload(fallbackUrl)
        if (fallbackResult != null) return@withContext fallbackResult

        Result.failure(Exception("Song media file not found: $filename"))
    }

    override suspend fun listSongMedia(): Result<List<String>> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        suspend fun listFolder(folderPath: String, excludeName: String): List<String> {
            val request = Request.Builder()
                .url(folderPath)
                .method("PROPFIND", XML_PROPFIND_BODY.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType()))
                .webDavHeaders(authInfo.auth, depth = "1")
                .header("Accept", "application/xml")
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string() ?: ""
                        val parsed = parseWebDavPropfind(body)
                        parsed.mapNotNull { (href, _) ->
                            val decodedHref = try {
                                java.net.URLDecoder.decode(href, "UTF-8")
                            } catch (e: Exception) {
                                href
                            }
                            val name = File(decodedHref.trimEnd('/')).name
                            if (name.isNotBlank() && !name.equals(excludeName, ignoreCase = true) && name.contains(".")) {
                                name
                            } else null
                        }
                    } else emptyList()
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        val songs = listFolder("${authInfo.baseUrl.trimEnd('/')}/June/songs/", "songs")
        val legacy = listFolder("${authInfo.baseUrl.trimEnd('/')}/June/song_media/", "song_media")
        val all = (songs + legacy).distinct()
        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Listed ${all.size} song media files: $all")
        Result.success(all)
    }

    override suspend fun deleteSongMedia(filename: String): Result<Unit> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Deleting song media: $filename...")
        val songUrl = "${authInfo.baseUrl.trimEnd('/')}/June/songs/$filename"
        val request = Request.Builder()
            .url(songUrl)
            .delete()
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 404) {
                    Result.success(Unit)
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to delete song media $filename. Status: ${response.code}")
                    Result.failure(Exception("Delete song media failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception deleting song media $filename", e)
            Result.failure(e)
        }
    }

    override suspend fun uploadAudio(file: File): Result<String> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Uploading audio ${file.name}...")
        val folderUrl = "${authInfo.baseUrl.trimEnd('/')}/June/audios/"
        if (!checkRemoteResourceExists(folderUrl, authInfo.auth)) {
            val createRes = createRemoteFolder(folderUrl, authInfo.auth)
            if (createRes.isFailure) {
                return@withContext Result.failure(createRes.exceptionOrNull() ?: Exception("Failed to create audios folder"))
            }
        }

        val audioUrl = "$folderUrl${file.name}"
        val request = Request.Builder()
            .url(audioUrl)
            .put(file.asRequestBody("application/octet-stream".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Successfully uploaded audio ${file.name}.")
                    Result.success(file.name)
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to upload audio ${file.name}. Status: ${response.code}")
                    Result.failure(Exception("Audio upload failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception uploading audio ${file.name}", e)
            Result.failure(e)
        }
    }

    override suspend fun downloadAudio(filename: String, targetFile: File): Result<File> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Downloading audio file: $filename...")
        val primaryUrl = "${authInfo.baseUrl.trimEnd('/')}/June/audios/$filename"
        val fallbackUrl = "${authInfo.baseUrl.trimEnd('/')}/June/journal_audio/$filename"

        suspend fun tryDownload(url: String): Result<File>? {
            val request = Request.Builder()
                .url(url)
                .webDavHeaders(authInfo.auth, depth = null)
                .get()
                .build()
            return try {
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        response.body?.source()?.let { source ->
                            targetFile.parentFile?.mkdirs()
                            targetFile.sink().buffer().use { it.writeAll(source) }
                            AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Successfully downloaded audio $filename.")
                            Result.success(targetFile)
                        } ?: Result.failure(Exception("Empty audio response body"))
                    } else if (response.code == 404) {
                        null
                    } else {
                        Result.failure(Exception("Audio download failed: ${response.code}"))
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val primaryResult = tryDownload(primaryUrl)
        if (primaryResult != null) return@withContext primaryResult

        val fallbackResult = tryDownload(fallbackUrl)
        if (fallbackResult != null) return@withContext fallbackResult

        Result.failure(Exception("Audio file not found: $filename"))
    }

    override suspend fun listAudios(): Result<List<String>> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        suspend fun listFolder(folderPath: String, excludeName: String): List<String> {
            val request = Request.Builder()
                .url(folderPath)
                .method("PROPFIND", XML_PROPFIND_BODY.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType()))
                .webDavHeaders(authInfo.auth, depth = "1")
                .header("Accept", "application/xml")
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string() ?: ""
                        val parsed = parseWebDavPropfind(body)
                        parsed.mapNotNull { (href, _) ->
                            val decodedHref = try {
                                java.net.URLDecoder.decode(href, "UTF-8")
                            } catch (e: Exception) {
                                href
                            }
                            val name = File(decodedHref.trimEnd('/')).name
                            if (name.isNotBlank() && !name.equals(excludeName, ignoreCase = true) && name.contains(".")) {
                                name
                            } else null
                        }
                    } else emptyList()
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        val audios = listFolder("${authInfo.baseUrl.trimEnd('/')}/June/audios/", "audios")
        val legacy = listFolder("${authInfo.baseUrl.trimEnd('/')}/June/journal_audio/", "journal_audio")
        val all = (audios + legacy).distinct()
        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Listed ${all.size} audio files: $all")
        Result.success(all)
    }

    override suspend fun deleteAudio(filename: String): Result<Unit> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))

        AppLogger.d(AppLogger.Category.SYNC, "WebDAVProvider", "Deleting audio: $filename...")
        val audioUrl = "${authInfo.baseUrl.trimEnd('/')}/June/audios/$filename"
        val request = Request.Builder()
            .url(audioUrl)
            .delete()
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 404) {
                    Result.success(Unit)
                } else {
                    AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Failed to delete audio $filename. Status: ${response.code}")
                    Result.failure(Exception("Delete audio failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.SYNC, "WebDAVProvider", "Exception deleting audio $filename", e)
            Result.failure(e)
        }
    }

    override suspend fun uploadTagsMetadata(payload: TagsSyncPayload): Result<Unit> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))
        val request = Request.Builder()
            .url("${authInfo.baseUrl.trimEnd('/')}/June/tags.json")
            .put(payload.serialize().toRequestBody("application/json".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) Result.success(Unit)
                else Result.failure(Exception("Tags metadata upload failed: ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun downloadTagsMetadata(): Result<TagsSyncPayload?> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))
        val request = Request.Builder()
            .url("${authInfo.baseUrl.trimEnd('/')}/June/tags.json")
            .webDavHeaders(authInfo.auth, depth = null)
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@use Result.success(null)
                    Result.success(body.deserializeTagsPayload())
                } else if (response.code == 404) {
                    Result.success(null)
                } else {
                    Result.failure(Exception("Tags metadata download failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun uploadTagMedia(file: File): Result<String> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))
        val tagsFolder = "${authInfo.baseUrl.trimEnd('/')}/June/tags/"
        val imagesFolder = "${tagsFolder}images/"
        if (imagesFolder !in verifiedRemoteFolders) {
            if (tagsFolder !in verifiedRemoteFolders) {
                if (!checkRemoteResourceExists(tagsFolder, authInfo.auth)) {
                    createRemoteFolder(tagsFolder, authInfo.auth).onFailure { return@withContext Result.failure(it) }
                }
                verifiedRemoteFolders.add(tagsFolder)
            }
            if (!checkRemoteResourceExists(imagesFolder, authInfo.auth)) {
                createRemoteFolder(imagesFolder, authInfo.auth).onFailure { return@withContext Result.failure(it) }
            }
            verifiedRemoteFolders.add(imagesFolder)
        }

        val targetUrl = "$imagesFolder${file.name}"
        val request = Request.Builder()
            .url(targetUrl)
            .put(file.asRequestBody("image/jpeg".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(file.name)
                } else if (response.code == 404 || response.code == 409) {
                    verifiedRemoteFolders.remove(tagsFolder)
                    verifiedRemoteFolders.remove(imagesFolder)
                    if (!checkRemoteResourceExists(tagsFolder, authInfo.auth)) {
                        createRemoteFolder(tagsFolder, authInfo.auth).onFailure { return@withContext Result.failure(it) }
                    }
                    verifiedRemoteFolders.add(tagsFolder)
                    if (!checkRemoteResourceExists(imagesFolder, authInfo.auth)) {
                        createRemoteFolder(imagesFolder, authInfo.auth).onFailure { return@withContext Result.failure(it) }
                    }
                    verifiedRemoteFolders.add(imagesFolder)
                    val retryRequest = Request.Builder()
                        .url(targetUrl)
                        .put(file.asRequestBody("image/jpeg".toMediaType()))
                        .webDavHeaders(authInfo.auth, depth = null)
                        .build()
                    client.newCall(retryRequest).execute().use { retryResponse ->
                        if (retryResponse.isSuccessful) Result.success(file.name)
                        else Result.failure(Exception("Tag image upload failed: ${retryResponse.code}"))
                    }
                } else {
                    Result.failure(Exception("Tag image upload failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun downloadTagMedia(filename: String, targetFile: File): Result<File> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))
        val request = Request.Builder()
            .url("${authInfo.baseUrl.trimEnd('/')}/June/tags/images/$filename")
            .webDavHeaders(authInfo.auth, depth = null)
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    response.body?.source()?.let { source ->
                        targetFile.parentFile?.mkdirs()
                        targetFile.sink().buffer().use { it.writeAll(source) }
                        Result.success(targetFile)
                    } ?: Result.failure(Exception("Empty tag image response body"))
                } else {
                    Result.failure(Exception("Tag image download failed: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun listTagMedia(): Result<List<String>> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))
        val folderPath = "${authInfo.baseUrl.trimEnd('/')}/June/tags/images/"
        val request = Request.Builder()
            .url(folderPath)
            .method("PROPFIND", XML_PROPFIND_BODY.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .webDavHeaders(authInfo.auth, depth = "1")
            .header("Accept", "application/xml")
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val list = parseWebDavPropfind(body).mapNotNull { (href, _) ->
                        val decodedHref = try {
                            java.net.URLDecoder.decode(href, "UTF-8")
                        } catch (_: Exception) {
                            href
                        }
                        val name = File(decodedHref.trimEnd('/')).name
                        if (name.isNotBlank() && !name.equals("images", ignoreCase = true) && name.contains(".")) name else null
                    }.distinct()
                    Result.success(list)
                } else {
                    Result.success(emptyList())
                }
            }
        } catch (_: Exception) {
            Result.success(emptyList())
        }
    }

    override suspend fun deleteTagMedia(filename: String): Result<Unit> = withContext(Dispatchers.IO) {
        val authInfo = getAuth() ?: return@withContext Result.failure(Exception("Missing WebDAV credentials"))
        val request = Request.Builder()
            .url("${authInfo.baseUrl.trimEnd('/')}/June/tags/images/$filename")
            .delete()
            .webDavHeaders(authInfo.auth, depth = null)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 404) Result.success(Unit)
                else Result.failure(Exception("Delete tag image failed: ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
