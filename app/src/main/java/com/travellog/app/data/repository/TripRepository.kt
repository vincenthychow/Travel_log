package com.travellog.app.data.repository

import com.travellog.app.data.local.CountryDao
import com.travellog.app.data.local.DiaryLinkDao
import com.travellog.app.data.local.DiaryStorageType
import com.travellog.app.data.local.TripDao
import com.travellog.app.data.local.TripEntity
import com.travellog.app.data.local.TripWithCountries
import kotlinx.coroutines.flow.Flow

class TripRepository(
    private val tripDao: TripDao,
    private val countryDao: CountryDao,
    private val diaryLinkDao: DiaryLinkDao,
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
        diaryStorageType: String,
        diaryFolderRef: String?,
        diaryFolderDisplayName: String?
    ): Long {
        val existing = existingId?.let { tripDao.getTripById(it) }
        val allCountries = countryDao.getAllCountries().associateBy { it.code }
        val selectedCountryNames = countryCodes.mapNotNull { allCountries[it]?.name }

        var eventId = existing?.calendarEventId
        val effectiveCalendarId = if (syncToCalendar) calendarId else null

        val baseTrip = TripEntity(
            id = existing?.id ?: 0L,
            name = name.trim(),
            startDate = startDate,
            endDate = endDate,
            calendarId = effectiveCalendarId,
            calendarEventId = eventId,
            diaryStorageType = diaryStorageType,
            diaryFolderRef = diaryFolderRef,
            diaryFolderDisplayName = diaryFolderDisplayName,
            lastUsedCurrencyCode = existing?.lastUsedCurrencyCode,
            createdAtEpochMs = existing?.createdAtEpochMs ?: System.currentTimeMillis()
        )

        val tripId = if (existing == null) {
            tripDao.insertTrip(baseTrip)
        } else {
            tripDao.updateTrip(baseTrip)
            existing.id
        }
        tripDao.replaceTripCountries(tripId, countryCodes.take(10))

        if (existing != null && existing.diaryStorageType != diaryStorageType && diaryStorageType != DiaryStorageType.NONE) {
            diaryLinkDao.deleteLinksForOtherStorage(tripId, diaryStorageType)
        }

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

    suspend fun updateDiaryFolder(
        tripId: Long,
        storageType: String,
        folderRef: String?,
        displayName: String?
    ) {
        val trip = tripDao.getTripById(tripId) ?: return
        tripDao.updateTrip(
            trip.copy(
                diaryStorageType = storageType,
                diaryFolderRef = folderRef,
                diaryFolderDisplayName = displayName
            )
        )
        if (storageType != DiaryStorageType.NONE) {
            diaryLinkDao.deleteLinksForOtherStorage(tripId, storageType)
        }
    }

    suspend fun deleteTrip(tripId: Long) {
        val trip = tripDao.getTripById(tripId) ?: return
        calendarSyncManager.deleteTripEvent(trip.calendarEventId)
        tripDao.deleteTripById(tripId)
    }
}
