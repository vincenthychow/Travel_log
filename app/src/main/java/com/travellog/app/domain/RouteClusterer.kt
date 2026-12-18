package com.travellog.app.domain

import java.net.URLEncoder
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class GeotaggedMedia(
    val id: Long,
    val mediaType: String, // IMAGE | VIDEO
    val localDate: String, // YYYY-MM-DD
    val localTime: String, // HH:mm
    val latitude: Double,
    val longitude: Double,
    val contentUri: String,
    val displayName: String,
    val durationMs: Long
)

data class RouteStop(
    val index: Int, // 1-based stop number
    val latitude: Double,
    val longitude: Double,
    val localDate: String,
    val startTime: String,
    val endTime: String,
    val items: List<GeotaggedMedia>
)

object RouteClusterer {
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val MAX_GOOGLE_WAYPOINTS = 9

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Sorts geotagged media chronologically by frozen (localDate, localTime) and clusters
     * consecutive items within [radiusMeters] (on the same day) into clean numbered stops.
     */
    fun clusterStops(
        items: List<GeotaggedMedia>,
        radiusMeters: Double = 60.0
    ): List<RouteStop> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedWith(compareBy<GeotaggedMedia> { it.localDate }.thenBy { it.localTime }.thenBy { it.id })

        val groups = mutableListOf<MutableList<GeotaggedMedia>>()
        for (item in sorted) {
            val currentGroup = groups.lastOrNull()
            if (currentGroup == null) {
                groups.add(mutableListOf(item))
            } else {
                val anchor = currentGroup.first()
                val sameDay = anchor.localDate == item.localDate
                val dist = haversineMeters(anchor.latitude, anchor.longitude, item.latitude, item.longitude)
                if (sameDay && dist <= radiusMeters) {
                    currentGroup.add(item)
                } else {
                    groups.add(mutableListOf(item))
                }
            }
        }

        return groups.mapIndexed { idx, group ->
            val avgLat = group.map { it.latitude }.average()
            val avgLon = group.map { it.longitude }.average()
            RouteStop(
                index = idx + 1,
                latitude = avgLat,
                longitude = avgLon,
                localDate = group.first().localDate,
                startTime = group.first().localTime,
                endTime = group.last().localTime,
                items = group
            )
        }
    }

    fun googleMapsPinUrl(lat: Double, lon: Double): String =
        String.format(Locale.US, "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f", lat, lon)

    fun googleMapsGeoUri(lat: Double, lon: Double, label: String? = null): String {
        val coords = String.format(Locale.US, "%.6f,%.6f", lat, lon)
        return if (label.isNullOrBlank()) {
            "geo:$coords?q=$coords"
        } else {
            "geo:$coords?q=$coords(${URLEncoder.encode(label, "UTF-8")})"
        }
    }

    /**
     * Generates a Google Maps Directions deep link from a list of stops.
     * Google Maps URL limits waypoints to ~9 intermediate stops, so longer routes
     * are evenly sub-sampled while preserving the exact origin and destination.
     */
    fun googleMapsRouteUrl(stops: List<RouteStop>): String? {
        if (stops.isEmpty()) return null
        if (stops.size == 1) {
            return googleMapsPinUrl(stops.first().latitude, stops.first().longitude)
        }
        val origin = stops.first()
        val dest = stops.last()
        val middle = stops.subList(1, stops.size - 1)
        val sampledMiddle = if (middle.size <= MAX_GOOGLE_WAYPOINTS) {
            middle
        } else {
            val step = (middle.size - 1).toDouble() / (MAX_GOOGLE_WAYPOINTS - 1)
            (0 until MAX_GOOGLE_WAYPOINTS).map { i ->
                middle[(i * step).roundToInt().coerceIn(0, middle.lastIndex)]
            }.distinctBy { it.index }
        }

        val originStr = String.format(Locale.US, "%.6f,%.6f", origin.latitude, origin.longitude)
        val destStr = String.format(Locale.US, "%.6f,%.6f", dest.latitude, dest.longitude)
        val base = "https://www.google.com/maps/dir/?api=1&origin=$originStr&destination=$destStr&travelmode=walking"
        if (sampledMiddle.isEmpty()) return base
        val wpStr = sampledMiddle.joinToString("|") {
            String.format(Locale.US, "%.6f,%.6f", it.latitude, it.longitude)
        }
        return "$base&waypoints=${URLEncoder.encode(wpStr, "UTF-8")}"
    }
}
