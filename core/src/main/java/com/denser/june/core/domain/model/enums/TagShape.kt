package com.denser.june.core.domain.model.enums

enum class TagShape {
    CIRCLE, SQUARE, SLANTED, ARCH, FAN, ARROW, SEMI_CIRCLE, OVAL, PILL, TRIANGLE, DIAMOND,
    CLAM_SHELL, PENTAGON, GEM, SUNNY, VERY_SUNNY, COOKIE_4_SIDED, COOKIE_6_SIDED, COOKIE_7_SIDED,
    COOKIE_9_SIDED, COOKIE_12_SIDED, GHOSTISH, CLOVER_4_LEAF, CLOVER_8_LEAF, BURST, SOFT_BURST,
    BOOM, SOFT_BOOM, FLOWER, PUFFY, PUFFY_DIAMOND, PIXEL_CIRCLE, PIXEL_TRIANGLE, BUN, HEART;

    val isFree: Boolean
        get() = ordinal < FREE_SHAPE_COUNT

    companion object {
        const val FREE_SHAPE_COUNT = 15

        fun fromName(name: String?): TagShape? =
            name?.let { entries.firstOrNull { shape -> shape.name == it } }
    }
}
