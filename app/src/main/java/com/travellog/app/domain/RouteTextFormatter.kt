package com.travellog.app.domain

import java.util.Locale

data class PlaceAddressParts(
    val subLocality: String? = null,
    val subAdminArea: String? = null,
    val locality: String? = null,
    val featureName: String? = null,
    val thoroughfare: String? = null,
    val adminArea: String? = null,
    val countryName: String? = null
)

object RouteTextFormatter {
    const val ROUTE_ARROW = " \u2192 "

    private val PLUS_CODE_REGEX = Regex("^[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{2,}$", RegexOption.IGNORE_CASE)
    private val COORD_LIKE_REGEX = Regex("^-?\\d+(\\.\\d+)?\\s*,\\s*-?\\d+(\\.\\d+)?$")

    fun coordCacheKey(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.3f,%.3f", latitude, longitude)

    fun fallbackCoordLabel(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.3f, %.3f", latitude, longitude)

    fun pickBestPlaceName(parts: PlaceAddressParts): String? {
        val cleanedSubAdmin = parts.subAdminArea?.trim()?.let { raw ->
            if (raw.endsWith(" District", ignoreCase = true)) {
                raw.dropLast(" District".length).trim().takeIf { it.isNotBlank() } ?: raw
            } else {
                raw
            }
        }
        val candidates = listOf(
            parts.subLocality,
            cleanedSubAdmin,
            parts.locality,
            parts.featureName,
            parts.thoroughfare,
            parts.adminArea,
            parts.countryName
        )
        for (raw in candidates) {
            val sanitized = sanitizeCandidate(raw)
            if (sanitized != null) return sanitized
        }
        return null
    }

    private fun sanitizeCandidate(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.none { it.isLetter() }) return null
        if (PLUS_CODE_REGEX.matches(trimmed)) return null
        if (COORD_LIKE_REGEX.matches(trimmed)) return null
        return trimmed
    }

    fun collapseConsecutivePlaces(names: List<String>): List<String> {
        val result = mutableListOf<String>()
        for (raw in names) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val last = result.lastOrNull()
            if (last == null || !last.equals(trimmed, ignoreCase = true)) {
                result.add(trimmed)
            }
        }
        return result
    }

    fun formatRouteLine(placeNames: List<String>): String =
        collapseConsecutivePlaces(placeNames).joinToString(ROUTE_ARROW)
}
