package com.travellog.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.regex.Pattern
import kotlin.math.roundToInt

object MediaMetadataParser {
    private val exifFormat = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.US)
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val filenameDateRegex = Pattern.compile(
        "(?:IMG|VID|PXL|MVIMG|DSC)[_-]?(\\d{4})(\\d{2})(\\d{2})(?:[_-](\\d{2})(\\d{2}))?",
        Pattern.CASE_INSENSITIVE
    )
    private val iso6709Regex = Pattern.compile("([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)")
    private val compactUtcRegex = Pattern.compile("^(\\d{8}T\\d{6})(?:\\.\\d+)?Z$")
    private val compactOffsetRegex = Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})T(\\d{2})(\\d{2})(\\d{2})(?:\\.\\d+)?([+-]\\d{2}:?\\d{2})$")
    private val compactLocalRegex = Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})T(\\d{2})(\\d{2})(\\d{2})(?:\\.\\d+)?$")
    private val compactUtcFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss", Locale.US).withZone(ZoneOffset.UTC)

    /**
     * Parses EXIF wall-clock date/time strings ("yyyy:MM:dd HH:mm:ss", optionally with fractional seconds)
     * into (YYYY-MM-DD, HH:mm) without applying any timezone conversion.
     */
    fun parseExifDateTime(rawDateTime: String?): Pair<String, String>? {
        if (rawDateTime.isNullOrBlank()) return null
        val trimmed = rawDateTime.trim().substringBefore('.')
        return runCatching {
            val ldt = LocalDateTime.parse(trimmed, exifFormat)
            ldt.toLocalDate().toString() to ldt.toLocalTime().format(timeFormat)
        }.getOrNull()
    }

    /**
     * Parses ISO 6709 coordinate strings (e.g. "+35.0116+135.7681/") into (latitude, longitude),
     * rejecting invalid ranges and the common (0.0, 0.0) null-island sentinel.
     */
    fun parseIso6709Location(raw: String?): Pair<Double, Double>? {
        if (raw.isNullOrBlank()) return null
        val matcher = iso6709Regex.matcher(raw.trim())
        if (!matcher.find()) return null
        val lat = matcher.group(1)?.toDoubleOrNull() ?: return null
        val lon = matcher.group(2)?.toDoubleOrNull() ?: return null
        if (lat == 0.0 && lon == 0.0) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }

    /**
     * Parses video creation timestamps from MediaMetadataRetriever.
     * - Explicit offsets (e.g. "+09:00") are preserved as local wall-clock time.
     * - Local timestamps without zone are preserved verbatim.
     * - UTC ("...Z") timestamps are converted using [preferredOffset], then estimated solar offset
     *   from [longitude], and finally [fallbackZone] to avoid drifting to a wrong day after flying home.
     */
    fun parseVideoDate(
        raw: String?,
        longitude: Double? = null,
        preferredOffset: ZoneOffset? = null,
        fallbackZone: ZoneId = ZoneId.systemDefault()
    ): Pair<String, String>? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim()

        // Compact UTC: 20261220T063500.000Z or 20261220T063500Z
        val utcMatcher = compactUtcRegex.matcher(clean)
        if (utcMatcher.matches()) {
            val base = utcMatcher.group(1) ?: return null
            return runCatching {
                val instant = Instant.from(compactUtcFormatter.parse(base))
                val zone: ZoneId = preferredOffset
                    ?: longitude?.let { approximateOffsetForLongitude(it) }
                    ?: fallbackZone
                val zdt = instant.atZone(zone)
                zdt.toLocalDate().toString() to zdt.toLocalTime().format(timeFormat)
            }.getOrNull()
        }

        // Compact with explicit offset: 20261220T153500+0900 or +09:00
        val offsetMatcher = compactOffsetRegex.matcher(clean)
        if (offsetMatcher.matches()) {
            return runCatching {
                val yyyy = offsetMatcher.group(1)
                val mm = offsetMatcher.group(2)
                val dd = offsetMatcher.group(3)
                val hh = offsetMatcher.group(4)
                val min = offsetMatcher.group(5)
                val sec = offsetMatcher.group(6)
                val rawOff = offsetMatcher.group(7) ?: "+00:00"
                val normOff = if (rawOff.length == 5 && !rawOff.contains(':')) {
                    "${rawOff.substring(0, 3)}:${rawOff.substring(3, 5)}"
                } else {
                    rawOff
                }
                val odt = OffsetDateTime.parse("$yyyy-$mm-${dd}T$hh:$min:$sec$normOff")
                odt.toLocalDate().toString() to odt.toLocalTime().format(timeFormat)
            }.getOrNull()
        }

        // Compact local (no zone): 20261220T153500
        val localMatcher = compactLocalRegex.matcher(clean)
        if (localMatcher.matches()) {
            return runCatching {
                val yyyy = localMatcher.group(1)
                val mm = localMatcher.group(2)
                val dd = localMatcher.group(3)
                val hh = localMatcher.group(4)
                val min = localMatcher.group(5)
                val sec = localMatcher.group(6)
                val ldt = LocalDateTime.parse("$yyyy-$mm-${dd}T$hh:$min:$sec")
                ldt.toLocalDate().toString() to ldt.toLocalTime().format(timeFormat)
            }.getOrNull()
        }

        // Standard ISO-8601 UTC or Offset
        runCatching {
            val odt = OffsetDateTime.parse(clean)
            return if (clean.endsWith("Z")) {
                val zone: ZoneId = preferredOffset
                    ?: longitude?.let { approximateOffsetForLongitude(it) }
                    ?: fallbackZone
                val zdt = odt.toInstant().atZone(zone)
                zdt.toLocalDate().toString() to zdt.toLocalTime().format(timeFormat)
            } else {
                odt.toLocalDate().toString() to odt.toLocalTime().format(timeFormat)
            }
        }

        // Standard ISO-8601 LocalDateTime
        return runCatching {
            val ldt = LocalDateTime.parse(clean)
            ldt.toLocalDate().toString() to ldt.toLocalTime().format(timeFormat)
        }.getOrNull()
    }

    /**
     * Parses date (and optional HH:mm time) from common camera filenames such as
     * IMG_20261220_143500.jpg, VID-20261220-081500.mp4, PXL_20261220_143500123.jpg, DSC_20261220.JPG.
     */
    fun parseFilenameDateTime(displayName: String): Pair<String, String?>? {
        val matcher = filenameDateRegex.matcher(displayName)
        if (!matcher.find()) return null
        val yyyy = matcher.group(1) ?: return null
        val mm = matcher.group(2) ?: return null
        val dd = matcher.group(3) ?: return null
        val dateStr = "$yyyy-$mm-$dd"
        if (runCatching { LocalDate.parse(dateStr) }.isFailure) return null
        val hh = matcher.group(4)
        val min = matcher.group(5)
        val timeStr = if (hh != null && min != null) {
            val h = hh.toIntOrNull()
            val m = min.toIntOrNull()
            if (h != null && m != null && h in 0..23 && m in 0..59) "$hh:$min" else null
        } else {
            null
        }
        return dateStr to timeStr
    }

    /**
     * Resolves the trip day assigned to an imported photo/video.
     * Returns (assignedIsoDate, matchedByExif).
     * If [extractedDate] is a valid ISO date and either no trip bounds are provided or it falls
     * within [tripStartDate]..[tripEndDate], it is auto-sorted to [extractedDate].
     * Otherwise it falls back to [fallbackDate] so imported media is never silently hidden.
     */
    fun resolveImportedLocalDate(
        extractedDate: String?,
        fallbackDate: String,
        tripStartDate: String?,
        tripEndDate: String?
    ): Pair<String, Boolean> {
        val parsed = extractedDate?.trim()?.takeIf { it.isNotEmpty() }?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        } ?: return fallbackDate to false

        val iso = parsed.toString()
        if (tripStartDate.isNullOrBlank() || tripEndDate.isNullOrBlank()) {
            return iso to true
        }
        return if (iso in tripStartDate..tripEndDate) {
            iso to true
        } else {
            fallbackDate to false
        }
    }

    fun approximateOffsetForLongitude(longitude: Double): ZoneOffset {
        val hours = (longitude / 15.0).roundToInt().coerceIn(-12, 14)
        return ZoneOffset.ofHours(hours)
    }
}
