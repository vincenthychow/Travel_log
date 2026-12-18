package com.travellog.app.domain

import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class FrozenTimestamp(
    val localDate: String,       // YYYY-MM-DD
    val localTime: String,       // HH:mm
    val capturedZoneId: String,  // e.g. Asia/Tokyo
    val capturedUtcOffset: String // e.g. +09:00 or Z -> UTC+0
) {
    val displayOffsetLabel: String
        get() = when {
            capturedUtcOffset == "Z" || capturedUtcOffset == "+00:00" -> "UTC"
            else -> "UTC$capturedUtcOffset"
        }
}

object TimezoneClock {
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val DISPLAY_FULL_FORMAT = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)
    private val DISPLAY_MEDIUM_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val STAMP_SHORT_FORMAT = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
    private val BOARDING_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)

    /**
     * Captures the phone's current wall-clock date, time, and zone once as immutable strings.
     * Subsequent phone timezone changes never alter these saved values.
     */
    fun captureNow(clock: Clock = Clock.systemDefaultZone()): FrozenTimestamp {
        val now = ZonedDateTime.now(clock)
        return FrozenTimestamp(
            localDate = now.toLocalDate().toString(),
            localTime = now.toLocalTime().format(TIME_FORMAT),
            capturedZoneId = now.zone.id,
            capturedUtcOffset = normalizeOffset(now.offset.id)
        )
    }

    fun fromLocal(
        date: LocalDate,
        time: LocalTime,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FrozenTimestamp {
        val zdt = ZonedDateTime.of(date, time, zoneId)
        return FrozenTimestamp(
            localDate = date.toString(),
            localTime = time.format(TIME_FORMAT),
            capturedZoneId = zoneId.id,
            capturedUtcOffset = normalizeOffset(zdt.offset.id)
        )
    }

    fun todayLocalDate(clock: Clock = Clock.systemDefaultZone()): String =
        LocalDate.now(clock).toString()

    fun tripDaysBetween(startIso: String, endIso: String): List<String> {
        val start = runCatching { LocalDate.parse(startIso) }.getOrNull() ?: return emptyList()
        val end = runCatching { LocalDate.parse(endIso) }.getOrNull() ?: return emptyList()
        if (end.isBefore(start)) return listOf(start.toString())
        val days = mutableListOf<String>()
        var cursor = start
        while (!cursor.isAfter(end)) {
            days.add(cursor.toString())
            cursor = cursor.plusDays(1)
        }
        return days
    }

    fun formatFullDate(isoDate: String): String =
        runCatching { LocalDate.parse(isoDate).format(DISPLAY_FULL_FORMAT) }.getOrDefault(isoDate)

    fun formatMediumDate(isoDate: String): String =
        runCatching { LocalDate.parse(isoDate).format(DISPLAY_MEDIUM_FORMAT) }.getOrDefault(isoDate)

    fun formatStampDate(isoDate: String): String =
        runCatching { LocalDate.parse(isoDate).format(STAMP_SHORT_FORMAT).uppercase(Locale.ENGLISH) }.getOrDefault(isoDate)

    fun formatDateRange(startIso: String, endIso: String): String {
        val start = runCatching { LocalDate.parse(startIso) }.getOrNull() ?: return "$startIso – $endIso"
        val end = runCatching { LocalDate.parse(endIso) }.getOrNull() ?: return "$startIso – $endIso"
        return if (start.year == end.year) {
            if (start.month == end.month) {
                "${start.dayOfMonth} – ${end.dayOfMonth} ${end.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${end.year}"
            } else {
                "${start.dayOfMonth} ${start.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} – ${end.dayOfMonth} ${end.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${end.year}"
            }
        } else {
            "${start.format(BOARDING_FORMAT)} – ${end.format(BOARDING_FORMAT)}"
        }
    }

    private fun normalizeOffset(raw: String): String =
        if (raw == "Z") "+00:00" else raw
}
