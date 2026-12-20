package com.travellog.app

import com.travellog.app.domain.MediaMetadataParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZoneOffset

class MediaMetadataParserTest {

    @Test
    fun parsesExifDateTimeWithoutTimezoneShift() {
        assertEquals("2026-12-20" to "14:35", MediaMetadataParser.parseExifDateTime("2026:12:20 14:35:42"))
        assertEquals("2026-12-20" to "09:05", MediaMetadataParser.parseExifDateTime("2026:12:20 09:05:11.123"))
        assertNull(MediaMetadataParser.parseExifDateTime(null))
        assertNull(MediaMetadataParser.parseExifDateTime("invalid"))
    }

    @Test
    fun parsesIso6709LocationAndRejectsNullIsland() {
        val loc = MediaMetadataParser.parseIso6709Location("+35.0116+135.7681/")
        assertEquals(35.0116, loc!!.first, 0.0001)
        assertEquals(135.7681, loc.second, 0.0001)

        val west = MediaMetadataParser.parseIso6709Location("-33.8688-070.6693+500.0/")
        assertEquals(-33.8688, west!!.first, 0.0001)
        assertEquals(-70.6693, west.second, 0.0001)

        assertNull(MediaMetadataParser.parseIso6709Location("+0.0000+0.0000/"))
        assertNull(MediaMetadataParser.parseIso6709Location("+95.0+10.0/"))
        assertNull(MediaMetadataParser.parseIso6709Location(""))
    }

    @Test
    fun parsesUtcVideoDateUsingLongitudeToPreventTimezoneDrift() {
        // 2026-12-20 16:30 UTC -> in Tokyo (lon ~135.7E -> UTC+9) this is 2026-12-21 01:30
        val tokyo = MediaMetadataParser.parseVideoDate(
            raw = "20261220T163000.000Z",
            longitude = 135.7681,
            fallbackZone = ZoneId.of("America/Los_Angeles")
        )
        assertEquals("2026-12-21" to "01:30", tokyo)

        // Same instant with explicit offset +02:00 keeps wall-clock date/time verbatim
        val explicit = MediaMetadataParser.parseVideoDate(
            raw = "20261220T183000+0200",
            longitude = 135.7681
        )
        assertEquals("2026-12-20" to "18:30", explicit)

        // Preferred offset overrides longitude estimate
        val preferred = MediaMetadataParser.parseVideoDate(
            raw = "20261220T163000Z",
            longitude = 0.0,
            preferredOffset = ZoneOffset.ofHours(9)
        )
        assertEquals("2026-12-21" to "01:30", preferred)

        // Without longitude or preferred offset, falls back to provided zone
        val fallback = MediaMetadataParser.parseVideoDate(
            raw = "20261220T063000.000Z",
            longitude = null,
            fallbackZone = ZoneId.of("UTC")
        )
        assertEquals("2026-12-20" to "06:30", fallback)
    }

    @Test
    fun parsesCommonCameraFilenames() {
        assertEquals("2026-12-20" to "14:35", MediaMetadataParser.parseFilenameDateTime("IMG_20261220_143500.jpg"))
        assertEquals("2026-12-21" to "08:15", MediaMetadataParser.parseFilenameDateTime("VID-20261221-081500.mp4"))
        assertEquals("2026-12-22" to null, MediaMetadataParser.parseFilenameDateTime("DSC_20261222.JPG"))
        assertNull(MediaMetadataParser.parseFilenameDateTime("vacation_photo.jpg"))
    }

    @Test
    fun resolveImportedLocalDateAutoSortsInsideTripAndFallsBackOutside() {
        val inside = MediaMetadataParser.resolveImportedLocalDate(
            extractedDate = "2026-12-22",
            fallbackDate = "2026-12-20",
            tripStartDate = "2026-12-20",
            tripEndDate = "2026-12-25"
        )
        assertEquals("2026-12-22", inside.first)
        assertTrue(inside.second)

        val outside = MediaMetadataParser.resolveImportedLocalDate(
            extractedDate = "2026-11-01",
            fallbackDate = "2026-12-20",
            tripStartDate = "2026-12-20",
            tripEndDate = "2026-12-25"
        )
        assertEquals("2026-12-20", outside.first)
        assertFalse(outside.second)

        val missingExif = MediaMetadataParser.resolveImportedLocalDate(
            extractedDate = null,
            fallbackDate = "2026-12-21",
            tripStartDate = "2026-12-20",
            tripEndDate = "2026-12-25"
        )
        assertEquals("2026-12-21", missingExif.first)
        assertFalse(missingExif.second)

        val unbounded = MediaMetadataParser.resolveImportedLocalDate(
            extractedDate = "2026-08-10",
            fallbackDate = "2026-12-20",
            tripStartDate = null,
            tripEndDate = null
        )
        assertEquals("2026-08-10", unbounded.first)
        assertTrue(unbounded.second)
    }
}
