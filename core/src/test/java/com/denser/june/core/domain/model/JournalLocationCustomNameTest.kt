package com.denser.june.core.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class JournalLocationCustomNameTest {

    private val canonicalJson = Json {
        encodeDefaults = true
        explicitNulls = true
    }

    @Test
    fun nullCustomNameIsNotEncoded() {
        val location = JournalLocation(
            latitude = 26.09,
            longitude = 119.29,
            name = "Road",
            address = "Full address"
        )

        val encoded = canonicalJson.encodeToString(JournalLocation.serializer(), location)

        assertFalse(encoded.contains("customName"))
    }

    @Test
    fun legacyJsonWithoutCustomNameDecodesAsNull() {
        val legacyJson = """{"latitude":26.09,"longitude":119.29,"name":"Road","address":"Full address"}"""

        val location = Json { ignoreUnknownKeys = true }
            .decodeFromString(JournalLocation.serializer(), legacyJson)

        assertEquals("Road", location.name)
        assertEquals("Full address", location.address)
        assertNull(location.customName)
    }

    @Test
    fun customNameRoundTripsWithMapFieldsIntact() {
        val location = JournalLocation(
            latitude = 26.09,
            longitude = 119.29,
            name = "Road",
            address = "Full address",
            customName = "Home"
        )

        val encoded = canonicalJson.encodeToString(JournalLocation.serializer(), location)
        val decoded = canonicalJson.decodeFromString(JournalLocation.serializer(), encoded)

        assertEquals("Home", decoded.customName)
        assertEquals("Road", decoded.name)
        assertEquals("Full address", decoded.address)
    }
}
