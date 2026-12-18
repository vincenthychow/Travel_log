package com.travellog.app

import com.travellog.app.domain.GeotaggedMedia
import com.travellog.app.domain.RouteClusterer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteClustererTest {

    @Test
    fun clustersNearbyPhotosOnSameDayChronologically() {
        val items = listOf(
            GeotaggedMedia(2L, "IMAGE", "2026-12-20", "10:05", 35.01165, 135.76812, "u2", "b.jpg", 0),
            GeotaggedMedia(1L, "IMAGE", "2026-12-20", "10:00", 35.01160, 135.76810, "u1", "a.jpg", 0),
            GeotaggedMedia(3L, "VIDEO", "2026-12-20", "14:00", 34.96714, 135.77267, "u3", "c.mp4", 12000),
            GeotaggedMedia(4L, "IMAGE", "2026-12-21", "09:00", 34.96715, 135.77268, "u4", "d.jpg", 0)
        )
        val stops = RouteClusterer.clusterStops(items, radiusMeters = 60.0)
        assertEquals(3, stops.size)
        assertEquals(2, stops[0].items.size)
        assertEquals("10:00", stops[0].startTime)
        assertEquals("10:05", stops[0].endTime)
        assertEquals("2026-12-20", stops[1].localDate)
        assertEquals("2026-12-21", stops[2].localDate)
    }

    @Test
    fun generatesValidGoogleMapsRouteUrlWithSubsampledWaypoints() {
        val many = (1..15).map { idx ->
            GeotaggedMedia(
                id = idx.toLong(),
                mediaType = "IMAGE",
                localDate = "2026-12-20",
                localTime = String.format("%02d:00", idx),
                latitude = 35.0 + idx * 0.01,
                longitude = 135.0 + idx * 0.01,
                contentUri = "u$idx",
                displayName = "$idx.jpg",
                durationMs = 0
            )
        }
        val stops = RouteClusterer.clusterStops(many)
        val url = RouteClusterer.googleMapsRouteUrl(stops)
        assertNotNull(url)
        assertTrue(url!!.startsWith("https://www.google.com/maps/dir/?api=1"))
        assertTrue(url.contains("origin=35.010000,135.010000"))
        assertTrue(url.contains("destination=35.150000,135.150000"))
        assertTrue(url.contains("waypoints="))
    }
}
