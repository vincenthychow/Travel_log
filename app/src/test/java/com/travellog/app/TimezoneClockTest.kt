package com.travellog.app

import com.travellog.app.domain.TimezoneClock
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone

class TimezoneClockTest {

    @Test
    fun frozenTimestampDoesNotChangeWhenSystemTimezoneChanges() {
        val originalDefault = TimeZone.getDefault()
        try {
            // Capture expense while in Tokyo (2026-12-20 23:45 JST = 14:45 UTC)
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            val tokyoInstant = Instant.parse("2026-12-20T14:45:00Z")
            val tokyoClock = Clock.fixed(tokyoInstant, ZoneId.of("Asia/Tokyo"))

            val frozen = TimezoneClock.captureNow(tokyoClock)
            assertEquals("2026-12-20", frozen.localDate)
            assertEquals("23:45", frozen.localTime)
            assertEquals("+09:00", frozen.capturedUtcOffset)

            // Simulate flying home to Los Angeles (-08:00) and UTC
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            assertEquals("2026-12-20", frozen.localDate)
            assertEquals("23:45", frozen.localTime)
            assertEquals("UTC+09:00", frozen.displayOffsetLabel)
            assertEquals("20 Dec 2026", TimezoneClock.formatMediumDate(frozen.localDate))

            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            assertEquals("2026-12-20", frozen.localDate)
            assertEquals("23:45", frozen.localTime)
        } finally {
            TimeZone.setDefault(originalDefault)
        }
    }

    @Test
    fun tripDaysBetweenIncludesStartAndEndDates() {
        val days = TimezoneClock.tripDaysBetween("2026-12-18", "2026-12-21")
        assertEquals(
            listOf("2026-12-18", "2026-12-19", "2026-12-20", "2026-12-21"),
            days
        )
    }
}
