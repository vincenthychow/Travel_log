package com.travellog.app.data.repository

import com.travellog.app.data.local.CountryDao
import com.travellog.app.data.local.DayThumbnailEntity
import com.travellog.app.data.local.ExpenseDao
import com.travellog.app.data.local.TripDao
import com.travellog.app.data.local.TripEntity
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.domain.TripExpenseFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TripRepository(
    private val tripDao: TripDao,
    private val countryDao: CountryDao,
    private val expenseDao: ExpenseDao,
    private val calendarSyncManager: CalendarSyncManager
) {
    fun observeAllTrips(): Flow<List<TripWithCountries>> = tripDao.observeAllTripsWithCountries()

    fun observeTrip(tripId: Long): Flow<TripWithCountries?> = tripDao.observeTripWithCountries(tripId)

    suspend fun getTrip(tripId: Long): TripWithCountries? = tripDao.getTripWithCountries(tripId)

    suspend fun saveTrip(
        existingId: Long?,
        name: String,
        startDate: String,
        endDate: String,
        countryCodes: List<String>,
        syncToCalendar: Boolean,
        calendarId: Long?,
        dayCountryCodes: Map<String, List<String>> = emptyMap()
    ): Long {
        val existing = existingId?.let { tripDao.getTripById(it) }
        val boundedCountryCodes = countryCodes.take(10)
        val allCountries = countryDao.getAllCountries().associateBy { it.code }
        val selectedCountryNames = boundedCountryCodes.mapNotNull { allCountries[it]?.name }

        val eventId = existing?.calendarEventId
        val effectiveCalendarId = if (syncToCalendar) calendarId else null

        val baseTrip = TripEntity(
            id = existing?.id ?: 0L,
            name = name.trim(),
            startDate = startDate,
            endDate = endDate,
            calendarId = effectiveCalendarId,
            calendarEventId = eventId,
            lastUsedCurrencyCode = existing?.lastUsedCurrencyCode,
            createdAtEpochMs = existing?.createdAtEpochMs ?: System.currentTimeMillis()
        )

        val tripId = if (existing == null) {
            tripDao.insertTrip(baseTrip)
        } else {
            tripDao.updateTrip(baseTrip)
            existing.id
        }
        tripDao.replaceTripCountries(tripId, boundedCountryCodes)
        val sanitizedDayCountries = TripExpenseFilter.sanitizeDayCountries(
            dayCountries = dayCountryCodes,
            startDate = startDate,
            endDate = endDate,
            tripCountryCodes = boundedCountryCodes
        )
        tripDao.replaceTripDayCountries(tripId, sanitizedDayCountries)
        if (existing != null) {
            expenseDao.detachExpensesOutsideRange(tripId, startDate, endDate)
            tripDao.deleteDayThumbnailsOutsideRange(tripId, startDate, endDate)
        }
        expenseDao.attachUnlinkedExpensesInRange(tripId, startDate, endDate)

        if (syncToCalendar && effectiveCalendarId != null) {
            val newEventId = calendarSyncManager.syncTripToCalendar(
                baseTrip.copy(id = tripId),
                selectedCountryNames,
                effectiveCalendarId
            )
            if (newEventId != null && newEventId != eventId) {
                tripDao.updateTrip(baseTrip.copy(id = tripId, calendarEventId = newEventId))
            }
        } else if (!syncToCalendar && eventId != null) {
            calendarSyncManager.deleteTripEvent(eventId)
            tripDao.updateTrip(baseTrip.copy(id = tripId, calendarId = null, calendarEventId = null))
        }

        return tripId
    }

    suspend fun updateDayCountries(tripId: Long, localDate: String, countryCodes: List<String>) {
        val trip = tripDao.getTripWithCountries(tripId) ?: return
        if (!TripExpenseFilter.isDateWithinTrip(localDate, trip.trip.startDate, trip.trip.endDate)) return
        val allowedCodes = trip.orderedCountries.map { it.code }.toSet()
        val filtered = countryCodes.filter { it in allowedCodes }.distinct()
        tripDao.replaceDayCountriesForDate(tripId, localDate, filtered)
    }

    fun observeDayThumbnails(tripId: Long): Flow<Map<String, String>> =
        tripDao.observeDayThumbnailsForTrip(tripId)
            .map { list -> list.associate { it.localDate to it.mediaUri } }

    fun observeDayThumbnail(tripId: Long, localDate: String): Flow<String?> =
        tripDao.observeDayThumbnail(tripId, localDate)
            .map { it?.mediaUri }

    suspend fun setDayThumbnail(tripId: Long, localDate: String, mediaUri: String) {
        val trip = tripDao.getTripById(tripId) ?: return
        if (!TripExpenseFilter.isDateWithinTrip(localDate, trip.startDate, trip.endDate)) return
        tripDao.upsertDayThumbnail(
            DayThumbnailEntity(
                tripId = tripId,
                localDate = localDate,
                mediaUri = mediaUri,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearDayThumbnail(tripId: Long, localDate: String) {
        tripDao.deleteDayThumbnail(tripId, localDate)
    }

    suspend fun clearThumbnailsForMediaUri(mediaUri: String) {
        tripDao.deleteDayThumbnailsByUri(mediaUri)
    }

    suspend fun deleteTrip(tripId: Long) {
        val trip = tripDao.getTripById(tripId) ?: return
        calendarSyncManager.deleteTripEvent(trip.calendarEventId)
        tripDao.deleteTripById(tripId)
    }
}
