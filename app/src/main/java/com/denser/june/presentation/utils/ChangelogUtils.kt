package com.denser.june.presentation.utils

import android.content.Context
import com.denser.june.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

enum class VersionReleaseType {
    MAJOR,
    MINOR,
    PATCH,
    BETA
}

data class VersionEntry(
    val version: String,
    val date: String? = null,
    val changes: List<String>,
    val releaseType: VersionReleaseType = VersionUtils.classifyReleaseType(version)
)

object VersionUtils {

    private val distributionSuffixes = listOf("-play", "-foss", "-dev", "-beta")

    fun normalizeVersion(version: String): String {
        var cleaned = version.trim().removePrefix("v").removePrefix("V")
        var stripped = true
        while (stripped) {
            stripped = false
            for (suffix in distributionSuffixes) {
                if (cleaned.endsWith(suffix, ignoreCase = true)) {
                    val candidate = cleaned.dropLast(suffix.length)
                    if (suffix != "-beta") {
                        cleaned = candidate
                        stripped = true
                        break
                    }
                }
            }
        }
        return cleaned
    }

    fun normalizeInstalledVersion(versionName: String): String {
        var cleaned = versionName.trim().removePrefix("v").removePrefix("V")
        var stripped = true
        while (stripped) {
            stripped = false
            for (suffix in distributionSuffixes) {
                if (cleaned.endsWith(suffix, ignoreCase = true)) {
                    cleaned = cleaned.dropLast(suffix.length)
                    stripped = true
                    break
                }
            }
        }
        return cleaned
    }

    fun isSameVersion(installedVersion: String, entryVersion: String): Boolean {
        val installedNormalized = normalizeInstalledVersion(installedVersion)
        val entryNormalized = normalizeVersion(entryVersion)
        return installedNormalized.equals(entryNormalized, ignoreCase = true) ||
            installedNormalized.equals(entryNormalized.substringBefore("-"), ignoreCase = true)
    }

    fun classifyReleaseType(version: String): VersionReleaseType {
        val clean = version.trim().removePrefix("v").removePrefix("V")
        if (clean.contains("-")) {
            val preRelease = clean.substringAfter("-").lowercase(Locale.ROOT)
            if (preRelease.contains("beta") || preRelease.contains("alpha") || preRelease.contains("rc")) {
                return VersionReleaseType.BETA
            }
        }
        val base = clean.substringBefore("-")
        val parts = base.split(".").map { it.toIntOrNull() ?: 0 }
        val major = parts.getOrElse(0) { 0 }
        val minor = parts.getOrElse(1) { 0 }
        val patch = parts.getOrElse(2) { 0 }

        return when {
            patch > 0 -> VersionReleaseType.PATCH
            major > 0 && minor == 0 && patch == 0 -> VersionReleaseType.MAJOR
            else -> VersionReleaseType.MINOR
        }
    }

    fun compareVersions(a: String, b: String): Int {
        val cleanA = normalizeVersion(a)
        val cleanB = normalizeVersion(b)

        val baseA = cleanA.substringBefore("-")
        val baseB = cleanB.substringBefore("-")

        val partsA = baseA.split(".").mapNotNull { it.toIntOrNull() }
        val partsB = baseB.split(".").mapNotNull { it.toIntOrNull() }

        val length = maxOf(partsA.size, partsB.size)
        for (i in 0 until length) {
            val partA = partsA.getOrElse(i) { 0 }
            val partB = partsB.getOrElse(i) { 0 }
            if (partA != partB) return partA.compareTo(partB)
        }

        val hasSuffixA = cleanA.contains("-")
        val hasSuffixB = cleanB.contains("-")

        return when {
            !hasSuffixA && hasSuffixB -> 1
            hasSuffixA && !hasSuffixB -> -1
            hasSuffixA && hasSuffixB -> cleanA.substringAfter("-").compareTo(cleanB.substringAfter("-"))
            else -> 0
        }
    }

    fun isNewerVersion(current: String, candidate: String): Boolean {
        return compareVersions(candidate, current) > 0
    }

    fun isCachedUpdateNewer(
        cachedVersionName: String,
        installedVersionName: String = BuildConfig.VERSION_NAME,
        installedVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean {
        val cachedCode = cachedVersionName.toIntOrNull()
        if (cachedCode != null) {
            return cachedCode > installedVersionCode
        }
        return isNewerVersion(normalizeInstalledVersion(installedVersionName), cachedVersionName)
    }

    fun formatReleaseDate(isoDate: String?, locale: Locale = Locale.getDefault()): String? {
        if (isoDate.isNullOrBlank()) return null
        return runCatching {
            val date = LocalDate.parse(isoDate.trim())
            date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
        }.getOrNull() ?: isoDate
    }
}

object ChangelogParser {

    fun loadFromAssets(context: Context, flavor: String = BuildConfig.FLAVOR): List<VersionEntry> {
        return try {
            val jsonString = context.assets.open("changelog.json").bufferedReader().use { it.readText() }
            parse(jsonString, flavor)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parse(jsonString: String, flavor: String = BuildConfig.FLAVOR): List<VersionEntry> {
        return try {
            val jsonArray = JSONArray(jsonString)
            val list = mutableListOf<VersionEntry>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val version = obj.getString("version")
                val date = obj.optString("date").takeIf { it.isNotBlank() }
                val changesArray = obj.getJSONArray("changes")
                val changesList = mutableListOf<String>()
                for (j in 0 until changesArray.length()) {
                    val element = changesArray.get(j)
                    if (element is String) {
                        changesList.add(element)
                    } else if (element is JSONObject) {
                        val text = element.getString("text")
                        val flavors = if (element.has("flavors") && !element.isNull("flavors")) {
                            val arr = element.getJSONArray("flavors")
                            List(arr.length()) { k -> arr.getString(k) }
                        } else {
                            null
                        }
                        if (flavors == null || flavors.contains(flavor)) {
                            changesList.add(text)
                        }
                    }
                }
                if (changesList.isNotEmpty()) {
                    list.add(
                        VersionEntry(
                            version = version,
                            date = date,
                            changes = changesList,
                            releaseType = VersionUtils.classifyReleaseType(version)
                        )
                    )
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
}
