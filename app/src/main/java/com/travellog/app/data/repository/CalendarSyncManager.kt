package com.travellog.app.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.travellog.app.data.local.TripEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneOffset

data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val accountType: String,
    val isPrimary: Boolean
) {
    val isGoogle: Boolean
        get() = accountType.equals("com.google", ignoreCase = true)
}

class CalendarSyncManager(private val context: Context) {

    fun hasCalendarPermissions(): Boolean {
        val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR)
        val write = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR)
        return read == PackageManager.PERMISSION_GRANTED && write == PackageManager.PERMISSION_GRANTED
    }

    suspend fun listWritableCalendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermissions()) return@withContext emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

        val result = mutableListOf<DeviceCalendar>()
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val accNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
            val accTypeIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
            val primaryIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)

            while (cursor.moveToNext()) {
                result.add(
                    DeviceCalendar(
                        id = cursor.getLong(idIdx),
                        displayName = cursor.getString(nameIdx) ?: "Calendar",
                        accountName = cursor.getString(accNameIdx) ?: "",
                        accountType = cursor.getString(accTypeIdx) ?: "",
                        isPrimary = cursor.getInt(primaryIdx) == 1
                    )
                )
            }
        }
        result.sortedWith(
            compareByDescending<DeviceCalendar> { it.isGoogle }
                .thenByDescending { it.isPrimary }
                .thenBy { it.displayName }
        )
    }

    suspend fun syncTripToCalendar(
        trip: TripEntity,
        countryNames: List<String>,
        calendarId: Long
    ): Long? = withContext(Dispatchers.IO) {
        if (!hasCalendarPermissions()) return@withContext null

        val start = runCatching { LocalDate.parse(trip.startDate) }.getOrNull() ?: return@withContext null
        val end = runCatching { LocalDate.parse(trip.endDate) }.getOrNull() ?: start
        val dtStartMs = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        // Android CalendarContract all-day events treat DTEND as exclusive.
        val dtEndMs = end.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        val description = buildString {
            if (countryNames.isNotEmpty()) {
                append("Destinations: ${countryNames.joinToString(", ")}\n")
            }
            append("Logged with Travel Log")
        }

        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, trip.name)
            put(CalendarContract.Events.DESCRIPTION, description)
            put(CalendarContract.Events.EVENT_LOCATION, countryNames.joinToString(", "))
            put(CalendarContract.Events.ALL_DAY, 1)
            put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
            put(CalendarContract.Events.DTSTART, dtStartMs)
            put(CalendarContract.Events.DTEND, dtEndMs)
        }

        val existingId = trip.calendarEventId
        if (existingId != null && existingId > 0) {
            val updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingId)
            val updated = runCatching {
                context.contentResolver.update(updateUri, values, null, null)
            }.getOrDefault(0)
            if (updated > 0) return@withContext existingId
        }

        val insertedUri = runCatching {
            context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        }.getOrNull()
        insertedUri?.lastPathSegment?.toLongOrNull()
    }

    suspend fun deleteTripEvent(eventId: Long?) = withContext(Dispatchers.IO) {
        if (eventId == null || eventId <= 0 || !hasCalendarPermissions()) return@withContext
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        runCatching { context.contentResolver.delete(uri, null, null) }
    }
}
