package com.denser.june

import com.denser.june.core.utils.SearchTextUtils
import com.denser.june.presentation.components.pickers.icon.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.roundToInt

class IconCatalogTest {

    private val testJson = Json { ignoreUnknownKeys = true }

    private val sampleIcons = listOf(
        BundledIcon(
            id = "home_repair_service",
            name = "Home Repair Service",
            category = "home",
            keywords = listOf("tools", "fix"),
            paths = listOf("M0 0h24v24H0z"),
            isStarter = false,
            popularity = 200
        ),
        BundledIcon(
            id = "home",
            name = "Home",
            category = "ui_actions",
            keywords = listOf("house", "abode"),
            paths = listOf("M0 0h24v24H0z"),
            isStarter = true,
            popularity = 173623
        ),
        BundledIcon(
            id = "flight",
            name = "Flight",
            category = "transit",
            keywords = listOf("airplane", "travel", "trip", "vacation"),
            paths = listOf("M0 0h24v24H0z"),
            isStarter = true,
            popularity = 6281
        ),
        BundledIcon(
            id = "local_cafe",
            name = "Local Cafe",
            category = "travel",
            keywords = listOf("coffee", "espresso", "drink"),
            paths = listOf("M0 0h24v24H0z"),
            isStarter = true,
            popularity = 3732
        ),
        BundledIcon(
            id = "account_balance_wallet",
            name = "Account Balance Wallet",
            category = "business",
            keywords = listOf("wallet", "cash"),
            paths = listOf("M0 0h24v24H0z"),
            isStarter = true,
            popularity = 4500
        ),
        BundledIcon(
            id = "photo_camera",
            name = "Photo Camera",
            category = "images",
            keywords = listOf("camera", "photo", "picture"),
            paths = listOf("M0 0h24v24H0z"),
            isStarter = true,
            popularity = 19166
        ),
        BundledIcon(
            id = "lock",
            name = "Lock",
            category = "actions",
            keywords = listOf("security", "privacy", "padlock"),
            paths = listOf("M0 0h24v24H0z"),
            isStarter = true,
            popularity = 32445
        ),
        BundledIcon(
            id = "keyboard_command_key",
            name = "Keyboard Command Key",
            category = "ui_actions",
            keywords = listOf("mac", "shortcut"),
            paths = listOf("M0 0h24v24H0z"),
            isStarter = false,
            popularity = 500
        ),
    )

    private fun loadRealIcons(): List<BundledIcon> {
        val file = listOf(
            File("src/main/res/raw/icons.json"),
            File("app/src/main/res/raw/icons.json"),
        ).firstOrNull { it.exists() }
        assertNotNull("Expected res/raw/icons.json to exist for catalog tests", file)
        return testJson.decodeFromString(file!!.readText())
    }

    @Test
    fun searchIcons_ranksExactAndPopularMatchesFirst() {
        val homeResults = IconCatalog.searchIcons(sampleIcons, "", "home")
        assertEquals("home", homeResults.first().id)

        val prefixKeyword = IconCatalog.searchIcons(sampleIcons, "", "coff")
        assertEquals(listOf("local_cafe"), prefixKeyword.map { it.id })
    }

    @Test
    fun searchIcons_supportsUnderscoredIdsAndHyphenatedQueries() {
        val byUnderscoredId = IconCatalog.searchIcons(sampleIcons, "", "photo_camera")
        assertEquals("photo_camera", byUnderscoredId.firstOrNull()?.id)

        val byWhitespaceId = IconCatalog.searchIcons(sampleIcons, "", "photo camera")
        assertEquals("photo_camera", byWhitespaceId.firstOrNull()?.id)
    }

    @Test
    fun searchIcons_emptyQueryUsesNormalizedCategoryKeys() {
        val travel = IconCatalog.searchIcons(sampleIcons, IconCategory.TRAVEL.key, "")
        assertEquals(setOf("flight", "local_cafe"), travel.map { it.id }.toSet())

        val privacy = IconCatalog.searchIcons(sampleIcons, IconCategory.PRIVACY.key, "")
        assertEquals(listOf("lock"), privacy.map { it.id })
    }

    @Test
    fun searchIcons_supportsSynonymsAndFuzzyTypos() {
        val bySynonym = IconCatalog.searchIcons(sampleIcons, "", "money")
        assertTrue(bySynonym.any { it.id == "account_balance_wallet" })

        val byTypo = IconCatalog.searchIcons(sampleIcons, "", "airplne")
        assertEquals(listOf("flight"), byTypo.map { it.id })
    }

    @Test
    fun isStarterIcon_identifiesStarterVsPlus() {
        val assets = IconAssets(
            icons = sampleIcons,
            byCategory = sampleIcons.groupBy { IconCategory.resolveCategory(it).key },
            byId = sampleIcons.associateBy { it.id }
        )
        assertTrue(IconCatalog.isStarterIcon("flight", assets))
        assertFalse(IconCatalog.isStarterIcon("home_repair_service", assets))
        assertTrue(IconCatalog.isStarterIcon(null, assets))
    }

    @Test
    fun iconCategory_groupsAllExpectedJournalingSources() {
        assertEquals(IconCategory.TRAVEL, IconCategory.fromSourceKey("travel"))
        assertEquals(IconCategory.TRAVEL, IconCategory.fromSourceKey("maps"))
        assertEquals(IconCategory.TRAVEL, IconCategory.fromSourceKey("transit"))
        assertEquals(IconCategory.SOCIAL, IconCategory.fromSourceKey("social"))
        assertEquals(IconCategory.SOCIAL, IconCategory.fromSourceKey("communicate"))
        assertEquals(IconCategory.MEDIA, IconCategory.fromSourceKey("images"))
        assertEquals(IconCategory.MEDIA, IconCategory.fromSourceKey("audio_and_video"))
        assertEquals(IconCategory.HOME, IconCategory.fromSourceKey("home"))
        assertEquals(IconCategory.HOME, IconCategory.fromSourceKey("household"))
        assertEquals(IconCategory.WORK, IconCategory.fromSourceKey("business"))
        assertEquals(IconCategory.WRITING, IconCategory.fromSourceKey("text"))
        assertEquals(IconCategory.TECH, IconCategory.fromSourceKey("hardware"))
        assertEquals(IconCategory.TECH, IconCategory.fromSourceKey("android"))
        assertEquals(IconCategory.ACTIONS, IconCategory.fromSourceKey("actions"))
        assertEquals(IconCategory.ACTIONS, IconCategory.fromSourceKey("ui_actions"))
    }

    @Test
    fun iconCategory_reclassifiesPrivacyWithoutKeyboardFalsePositives() {
        assertEquals(IconCategory.PRIVACY, IconCategory.resolveCategory(sampleIcons.first { it.id == "lock" }))
        assertEquals(
            IconCategory.ACTIONS,
            IconCategory.resolveCategory(sampleIcons.first { it.id == "keyboard_command_key" })
        )
    }

    @Test
    fun realCatalog_synonymsAndSearchQualityInvariantsHold() {
        val realIcons = loadRealIcons()
        val docs = buildIconSearchDocuments(realIcons)

        // All bundled icons map into a visible browsing category cleanly
        val unmappedCategories = realIcons.map { it.category }.distinct() -
            IconCategory.entries.flatMap { it.sourceKeys }.toSet()
        assertTrue("Unmapped raw categories: $unmappedCategories", unmappedCategories.isEmpty())

        // Every synonym target produces at least one match in the real catalog
        for ((query, targets) in ICON_SYNONYMS) {
            for (target in targets) {
                val targetResults = searchIconDocuments(docs, target)
                assertTrue(
                    "Dead synonym target '$target' for '$query'",
                    targetResults.isNotEmpty()
                )
            }
        }

        // Exact ID lookup with underscores works
        assertEquals("photo_camera", searchIconDocuments(docs, "photo_camera").first().id)

        // Short queries avoid mid-word keyword floods (used to hit 679..1739 icons)
        val catResults = searchIconDocuments(docs, "cat")
        assertTrue("Expected < 200 matches for 'cat', got ${catResults.size}", catResults.size < 200)
        assertTrue(catResults.take(5).any { it.id == "pets" })

        val earResults = searchIconDocuments(docs, "ear")
        assertTrue("Expected < 100 matches for 'ear', got ${earResults.size}", earResults.size < 100)

        // Popularity + _off demotion surface core icons first
        val carResults = searchIconDocuments(docs, "car").map { it.id }
        assertTrue(
            "Expected directions_car ahead of car_crash: ${carResults.take(6)}",
            carResults.indexOf("directions_car") < carResults.indexOf("car_crash")
        )

        val dreamResults = searchIconDocuments(docs, "dream").map { it.id }
        assertTrue(
            "Expected bedtime ahead of bedtime_off: ${dreamResults.take(6)}",
            dreamResults.indexOf("bedtime") in 0 until dreamResults.indexOf("bedtime_off")
        )

        // Privacy category includes lock/key/password/fingerprint cleanly
        val grouped = realIcons.groupBy { IconCategory.resolveCategory(it).key }
        val privacyIds = grouped[IconCategory.PRIVACY.key].orEmpty().map { it.id }.toSet()
        assertTrue(privacyIds.size >= 90)
        assertTrue("lock" in privacyIds)
        assertTrue("password" in privacyIds)
        assertTrue("fingerprint" in privacyIds)
        assertFalse("keyboard_command_key" in privacyIds)
        assertTrue(SearchTextUtils.tokenizeSearchWords("e-commerce") == listOf("e", "commerce"))

        val corpus = com.denser.june.presentation.utils.SearchCorpus(docs)
        for (q in listOf("happy", "dream", "car", "photo_camera", "airplne", "happy birthday", "cat")) {
            assertEquals(
                "SearchCorpus parity mismatch for '$q'",
                searchIconDocuments(docs, q).map { it.id },
                searchIconCorpus(corpus, q).map { it.id }
            )
        }
    }

    @Test
    fun iconTierPolicy_allocatesBalanced20PercentPerCategoryAndExcludesChrome() {
        val realIcons = loadRealIcons()
        val starterIds = IconTierPolicy.resolveStarterIds(realIcons)

        val totalRatio = starterIds.size.toDouble() / realIcons.size
        assertTrue(
            "Expected ~20% starter icons overall, got ${starterIds.size}/${realIcons.size} ($totalRatio)",
            totalRatio in 0.19..0.21
        )

        val byCategory = realIcons.groupBy { IconCategory.resolveCategory(it) }
        for ((category, categoryIcons) in byCategory) {
            if (category == IconCategory.RECENT) continue
            val expectedQuota = (categoryIcons.size * IconTierPolicy.FREE_RATIO)
                .roundToInt()
                .coerceIn(1, categoryIcons.size)
            val actualCount = categoryIcons.count { it.id in starterIds }
            assertEquals(
                "Category ${category.key} starter quota mismatch",
                expectedQuota,
                actualCount
            )
        }

        val excludedChromeIds = listOf(
            "arrow_back",
            "arrow_forward_ios",
            "chevron_right",
            "menu",
            "close",
            "keyboard_backspace",
            "content_copy",
            "grid_view",
            "battery_horiz_075",
            "nest_eco_leaf",
            "check_box_outline_blank"
        )
        for (chromeId in excludedChromeIds) {
            assertFalse("UI chrome/telemetry icon '$chromeId' should be Plus", chromeId in starterIds)
        }

        val essentialJournalingIds = listOf(
            "home",
            "person",
            "favorite",
            "star",
            "book",
            "local_cafe",
            "photo_camera",
            "music_note",
            "lock",
            "sunny",
            "pets",
            "hiking"
        )
        for (essentialId in essentialJournalingIds) {
            assertTrue("Essential journaling icon '$essentialId' should be Free", essentialId in starterIds)
        }
    }

    @Test
    fun iconTierPolicy_scalesConsistentlyWhenCatalogGrows() {
        val realIcons = loadRealIcons()
        val syntheticExtras = (1..250).map { idx ->
            BundledIcon(
                id = "custom_topic_$idx",
                name = "Custom Topic $idx",
                category = "activities",
                paths = listOf("M0 0h24v24H0z"),
                isStarter = false,
                popularity = 100 + idx
            )
        } + (1..50).map { idx ->
            BundledIcon(
                id = "arrow_extra_$idx",
                name = "Arrow Extra $idx",
                category = "actions",
                paths = listOf("M0 0h24v24H0z"),
                isStarter = false,
                popularity = 50_000 + idx
            )
        }

        val expanded = realIcons + syntheticExtras
        val expandedStarters = IconTierPolicy.resolveStarterIds(expanded)

        val activitiesIcons = expanded.filter { IconCategory.resolveCategory(it) == IconCategory.ACTIVITIES }
        val expectedActivities = (activitiesIcons.size * IconTierPolicy.FREE_RATIO)
            .roundToInt()
            .coerceIn(1, activitiesIcons.size)
        assertEquals(expectedActivities, activitiesIcons.count { it.id in expandedStarters })

        for (idx in 1..50) {
            assertFalse("New UI-chrome icon arrow_extra_$idx must remain Plus", "arrow_extra_$idx" in expandedStarters)
        }
    }

    @Test
    fun realCatalog_jsonStarterFlagsMatchKotlinPolicy() {
        val realIcons = loadRealIcons()
        val jsonStarterIds = realIcons.filter { it.isStarter }.map { it.id }.toSet()
        val policyStarterIds = IconTierPolicy.resolveStarterIds(realIcons)
        assertEquals(policyStarterIds, jsonStarterIds)
    }
}
