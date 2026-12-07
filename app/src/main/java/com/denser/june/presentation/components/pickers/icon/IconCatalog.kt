package com.denser.june.presentation.components.pickers.icon

import android.content.res.Resources
import androidx.annotation.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.presentation.utils.SearchCorpus
import com.denser.june.presentation.utils.SearchDocument
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.*
import kotlinx.serialization.json.*
import java.io.BufferedInputStream
import java.util.concurrent.ConcurrentHashMap

@Immutable
@Serializable
data class BundledIcon(
    val id: String,
    val name: String,
    val category: String,
    val keywords: List<String> = emptyList(),
    val paths: List<String>,
    val isStarter: Boolean = false,
    val popularity: Int = 0,
)

enum class IconCategory(
    val key: String,
    val sourceKeys: Set<String>,
    @param:DrawableRes val iconRes: Int,
    @param:DrawableRes val iconFilledRes: Int,
    @param:StringRes val labelRes: Int,
) {
    RECENT("recent", emptySet(), R.drawable.schedule_24px, R.drawable.schedule_24px, R.string.recent),
    ACTIVITIES("activities", setOf("activities"), R.drawable.trophy_24px, R.drawable.trophy_24px_fill, R.string.activities),
    SOCIAL("social", setOf("social", "communicate"), R.drawable.groups_24px, R.drawable.groups_24px_fill, R.string.social),
    HOME("home", setOf("home", "household"), R.drawable.home_24px, R.drawable.home_24px_fill, R.string.home),
    TRAVEL("travel", setOf("travel", "maps", "transit"), R.drawable.location_on_24px, R.drawable.location_on_24px_fill, R.string.travel),
    WORK("work", setOf("business"), R.drawable.list_alt_24px, R.drawable.list_alt_24px_fill, R.string.work),
    MEDIA("media", setOf("images", "audio_and_video"), R.drawable.music_video_24px, R.drawable.music_video_24px_fill, R.string.media),
    WRITING("writing", setOf("text"), R.drawable.edit_note_24px, R.drawable.edit_note_24px_fill, R.string.writing),
    PRIVACY("privacy", setOf("privacy"), R.drawable.lock_24px, R.drawable.lock_24px_fill, R.string.privacy),
    TECH("tech", setOf("hardware", "android"), R.drawable.devices_24px, R.drawable.devices_24px, R.string.tech),
    ACTIONS("actions", setOf("actions", "ui_actions"), R.drawable.check_circle_24px, R.drawable.check_circle_24px_fill, R.string.actions);

    companion object {
        private val PRIVACY_EXACT_IDS = setOf(
            "lock", "lock_open", "lock_open_right", "lock_person", "lock_clock", "lock_reset",
            "key", "key_off", "key_vertical", "password", "pin", "passkey",
            "fingerprint", "visibility", "visibility_off", "privacy",
        )
        private val PRIVACY_PREFIXES = listOf(
            "lock_", "shield_", "verified", "gpp_", "encrypted", "no_encryption",
            "enhanced_encryption", "vpn_", "privacy_", "safety_",
        )
        private val PRIVACY_ID_TOKENS = setOf(
            "lock", "locked", "unlock", "shield", "security", "privacy",
            "encrypted", "encryption", "passkey", "password", "fingerprint",
        )

        private val sourceLookup: Map<String, IconCategory> = buildMap {
            IconCategory.entries.forEach { category ->
                category.sourceKeys.forEach { rawKey -> put(rawKey, category) }
            }
        }

        fun fromSourceKey(rawCategory: String): IconCategory? = sourceLookup[rawCategory]

        fun resolveCategory(icon: BundledIcon): IconCategory {
            val id = icon.id
            if (id in PRIVACY_EXACT_IDS ||
                PRIVACY_PREFIXES.any { id.startsWith(it) } ||
                containsPrivacyToken(id)
            ) {
                return PRIVACY
            }
            return fromSourceKey(icon.category) ?: ACTIONS
        }

        private fun containsPrivacyToken(id: String): Boolean {
            var start = 0
            val len = id.length
            while (start < len) {
                val sep = id.indexOf('_', start)
                val end = if (sep == -1) len else sep
                if (end > start && id.substring(start, end) in PRIVACY_ID_TOKENS) {
                    return true
                }
                start = end + 1
            }
            return false
        }
    }
}

data class IconAssets(
    val icons: List<BundledIcon>,
    val byCategory: Map<String, List<BundledIcon>>,
    val byId: Map<String, BundledIcon>,
) {
    val searchDocuments: List<SearchDocument<BundledIcon>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        buildIconSearchDocuments(icons)
    }
    val searchCorpus: SearchCorpus<BundledIcon> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SearchCorpus(searchDocuments)
    }
}

object IconCatalog {
    private val json = Json { ignoreUnknownKeys = true }
    private val assetsMutex = Mutex()
    private val vectorCache = ConcurrentHashMap<String, ImageVector>()
    private val pathCache = ConcurrentHashMap<String, List<Path>>()

    @Volatile
    private var cachedAssets: IconAssets? = null

    fun getCachedAssets(): IconAssets? = cachedAssets

    @Composable
    fun rememberAssets(loadWhen: Boolean = true): IconAssets? {
        val context = LocalContext.current
        var assets by remember { mutableStateOf(cachedAssets) }
        LaunchedEffect(loadWhen, assets) {
            if (loadWhen && assets == null) {
                assets = loadAssets(context.applicationContext.resources)
            }
        }
        return assets
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun loadAssets(resources: Resources): IconAssets {
        cachedAssets?.let { return it }
        return assetsMutex.withLock {
            cachedAssets?.let { return it }
            val icons = withContext(Dispatchers.IO) {
                BufferedInputStream(resources.openRawResource(com.denser.june.R.raw.icons)).use { stream ->
                    json.decodeFromStream<List<BundledIcon>>(stream)
                }
            }
            withContext(Dispatchers.Default) {
                val tieredIcons = IconTierPolicy.applyTierPolicy(icons)
                val groupedByCategory = tieredIcons
                    .groupBy { IconCategory.resolveCategory(it).key }
                    .mapValues { (_, list) ->
                        list.sortedWith(
                            compareByDescending<BundledIcon> { it.isStarter }
                                .thenByDescending { it.popularity }
                        )
                    }
                val assets = IconAssets(
                    icons = tieredIcons,
                    byCategory = groupedByCategory,
                    byId = tieredIcons.associateBy { it.id },
                )
                cachedAssets = assets
                assets
            }
        }
    }

    fun getCachedPaths(iconId: String): List<Path>? = pathCache[iconId]

    fun resolvePaths(icon: BundledIcon): List<Path> {
        pathCache[icon.id]?.let { return it }
        val parser = PathParser()
        val built = ArrayList<Path>(icon.paths.size)
        for (i in icon.paths.indices) {
            val path = parser.parsePathString(icon.paths[i]).toPath()
            path.translate(androidx.compose.ui.geometry.Offset(0f, 960f))
            built.add(path)
        }
        pathCache.putIfAbsent(icon.id, built)
        return pathCache[icon.id] ?: built
    }

    fun resolvePathsById(iconId: String?, assets: IconAssets?): List<Path>? {
        if (iconId.isNullOrBlank()) return null
        pathCache[iconId]?.let { return it }
        val entry = assets?.byId?.get(iconId) ?: return null
        return resolvePaths(entry)
    }

    suspend fun prefetchPaths(icons: List<BundledIcon>) {
        if (icons.isEmpty()) return
        withContext(Dispatchers.Default) {
            val parser = PathParser()
            for (i in icons.indices) {
                val icon = icons[i]
                if (!pathCache.containsKey(icon.id)) {
                    val built = ArrayList<Path>(icon.paths.size)
                    for (p in icon.paths.indices) {
                        val path = parser.parsePathString(icon.paths[p]).toPath()
                        path.translate(androidx.compose.ui.geometry.Offset(0f, 960f))
                        built.add(path)
                    }
                    pathCache.putIfAbsent(icon.id, built)
                }
            }
        }
    }

    fun resolveVector(icon: BundledIcon): ImageVector {
        vectorCache[icon.id]?.let { return it }
        val built = ImageVector.Builder(
            name = icon.id,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 960f,
            viewportHeight = 960f,
            autoMirror = false,
        ).apply {
            group(translationY = 960f) {
                icon.paths.forEach { pathData ->
                    addPath(
                        pathData = PathParser().parsePathString(pathData).toNodes(),
                        fill = SolidColor(Color.Black),
                    )
                }
            }
        }.build()
        vectorCache.putIfAbsent(icon.id, built)
        return vectorCache[icon.id] ?: built
    }

    fun resolveVectorById(iconId: String?, assets: IconAssets?): ImageVector? {
        if (iconId.isNullOrBlank()) return null
        vectorCache[iconId]?.let { return it }
        val entry = assets?.byId?.get(iconId) ?: return null
        return resolveVector(entry)
    }

    fun isStarterIcon(iconId: String?, assets: IconAssets?): Boolean {
        if (iconId.isNullOrBlank()) return true
        return assets?.byId?.get(iconId)?.isStarter ?: true
    }

    fun searchIcons(
        assets: IconAssets,
        rawQuery: String,
    ): List<BundledIcon> = searchIconCorpus(assets.searchCorpus, rawQuery)

    fun searchIcons(
        icons: List<BundledIcon>,
        selectedCategoryKey: String,
        rawQuery: String,
    ): List<BundledIcon> = searchAndRankIcons(icons, selectedCategoryKey, rawQuery)
}
