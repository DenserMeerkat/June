package com.denser.june.presentation.components.pickers.icon

import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Deterministic Free vs Plus classification policy for bundled Material icons.
 *
 * Keeps [FREE_RATIO] (1/5th) of every resolved [IconCategory] available for free while
 * reserving UI/editor chrome, negated/CRUD variants, smart-home telemetry, numeric
 * meters, and developer acronyms for Plus so starter picks stay clean and journaling-focused.
 */
object IconTierPolicy {
    const val FREE_RATIO = 0.20

    private const val ONE_WORD_SIMPLICITY_BONUS = 1.2
    private const val TWO_WORD_SIMPLICITY_BONUS = 0.5

    private val DIGIT_TOKEN_REGEX = Regex("^\\d+[a-z]*$")

    private val EXCLUDED_PREFIXES = listOf(
        // Navigation & editor UI chrome
        "arrow_", "chevron_", "keyboard_", "unfold_", "expand_", "collapse_",
        "drag_", "swipe_", "pan_", "move_", "turn_", "u_turn_", "ramp_", "roundabout_",
        "splitscreen", "scrollbar",
        "format_", "align_", "vertical_align_", "horizontal_", "border_", "text_fields",
        "view_",
        // Smart-home telemetry, numeric meters & camera/codec controls
        "battery_", "signal_", "nest_", "google_", "gpp_", "e911_", "stadia_", "temp_preferences_",
        "filter_", "looks_", "crop_", "rotate_", "flip_", "hdr_",
        "1x_", "2g_", "3g_", "4g_", "5g_", "forward_", "replay_", "timer_",
        // CRUD / state / GIS map pin variants
        "add_", "remove_", "delete_", "close_", "cancel_", "hide_", "clear_", "reset_",
        "switch_", "mode_", "location_searching", "my_location", "share_location",
    )

    private val EXCLUDED_SUFFIXES = listOf(
        "_off", "_disabled", "_outline", "_outlined", "_blank", "_alt", "_sharp",
        "_ios", "_mac", "_windows", "_chromebook", "_horiz", "_vert",
    )

    private val EXCLUDED_TOKENS = setOf(
        "checkbox", "check_box", "radio", "toggle", "scrollbar", "toolbar", "wysiwyg",
        "javascript", "html", "css", "php", "sdk", "apk", "adb", "dns", "api", "dvr",
        "tty", "mimo", "p2p", "ecg", "atr", "hvac", "rss", "nfc", "gif", "hdr", "hd", "sd",
        "vrpano", "deblur", "dehaze", "loupe", "flaky", "pageview", "unarchive",
        "backspace", "subdirectory", "fullscreen", "zoom",
    )

    private val EXCLUDED_EXACT = setOf(
        "menu", "menu_open", "close", "more_vert", "more_horiz", "first_page", "last_page",
        "logout", "login", "cancel", "delete", "add", "remove", "clear", "refresh",
        "autorenew", "sync", "error", "block", "do_not_disturb_on",
        "indeterminate_check_box", "drag_indicator", "drag_handle", "repartition",
        "e911_avatar", "360", "2d", "3d", "wc", "lan", "host", "ios",
        "east", "west", "north", "south", "north_east", "north_west", "south_east", "south_west",
        "unknown_document", "disabled_by_default", "disabled_visible",
        "content_copy", "content_cut", "content_paste", "select_all", "deselect",
        "undo", "redo", "tab", "tabs", "dock_to_left", "sort", "apps", "widgets", "grid_view",
        "manage_accounts", "admin_panel_settings", "open_in_new", "open_in_full",
        "minimize", "maximize", "upload", "download", "downloading", "cached",
        "input", "output", "reorder", "margin", "padding", "subscript", "superscript",
        "csv", "polyline", "toc", "compare", "opacity", "straighten", "explicit",
        "sensors", "styler", "valve", "matter", "communication", "dialpad",
        "assured_workload", "near_me", "where_to_vote", "person_pin_circle", "person_pin",
        "location_away", "beenhere", "traffic", "moving",
    )

    private val STARTER_COMPARATOR = Comparator<BundledIcon> { a, b ->
        val scoreCmp = starterScore(b).compareTo(starterScore(a))
        if (scoreCmp != 0) return@Comparator scoreCmp
        val popCmp = b.popularity.compareTo(a.popularity)
        if (popCmp != 0) return@Comparator popCmp
        a.id.compareTo(b.id)
    }

    fun isEligibleForStarter(icon: BundledIcon): Boolean {
        val id = icon.id
        if (id in EXCLUDED_EXACT) return false
        if (EXCLUDED_PREFIXES.any { id.startsWith(it) }) return false
        if (EXCLUDED_SUFFIXES.any { id.endsWith(it) }) return false
        val tokens = id.split('_')
        return tokens.none { it in EXCLUDED_TOKENS || DIGIT_TOKEN_REGEX.matches(it) }
    }

    fun starterScore(icon: BundledIcon): Double {
        val wordCount = icon.id.split('_').count { it.isNotEmpty() }
        val simplicityBonus = when (wordCount) {
            1 -> ONE_WORD_SIMPLICITY_BONUS
            2 -> TWO_WORD_SIMPLICITY_BONUS
            else -> 0.0
        }
        return ln(1.0 + icon.popularity.coerceAtLeast(0)) + simplicityBonus
    }

    fun resolveStarterIds(icons: List<BundledIcon>): Set<String> {
        if (icons.isEmpty()) return emptySet()
        return icons
            .groupBy { IconCategory.resolveCategory(it) }
            .filterKeys { it != IconCategory.RECENT }
            .values
            .flatMapTo(HashSet()) { categoryIcons ->
                val quota = (categoryIcons.size * FREE_RATIO)
                    .roundToInt()
                    .coerceIn(1, categoryIcons.size)
                val eligible = categoryIcons
                    .filter(::isEligibleForStarter)
                    .sortedWith(STARTER_COMPARATOR)
                if (eligible.size >= quota) {
                    eligible.take(quota).map { it.id }
                } else {
                    val pickedIds = eligible.mapTo(HashSet()) { it.id }
                    val backfill = categoryIcons
                        .filterNot { it.id in pickedIds }
                        .sortedWith(STARTER_COMPARATOR)
                        .take(quota - eligible.size)
                    (eligible + backfill).map { it.id }
                }
            }
    }

    fun applyTierPolicy(icons: List<BundledIcon>): List<BundledIcon> {
        val starterIds = resolveStarterIds(icons)
        return icons.map { icon ->
            val shouldBeStarter = icon.id in starterIds
            if (icon.isStarter == shouldBeStarter) icon else icon.copy(isStarter = shouldBeStarter)
        }
    }
}
