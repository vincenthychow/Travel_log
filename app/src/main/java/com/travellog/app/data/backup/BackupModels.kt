package com.travellog.app.data.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val appVersionName: String,
    val settings: BackupSettings,
    val trips: List<BackupTrip> = emptyList(),
    val tripCountries: List<BackupTripCountry> = emptyList(),
    val tripDayCountries: List<BackupTripDayCountry> = emptyList(),
    val expenses: List<BackupExpense> = emptyList(),
    val importedMedia: List<BackupImportedMedia> = emptyList(),
    val cameraMedia: List<BackupImportedMedia> = emptyList(),
    val dayDiaries: List<BackupDayDiary> = emptyList(),
    val diaryLinks: List<BackupDiaryLink> = emptyList(),
    val tripDayThumbnails: List<BackupTripDayThumbnail> = emptyList()
)

@Serializable
data class BackupSettings(
    val homeCurrencyCode: String,
    val themeMode: String
)

@Serializable
data class BackupTrip(
    val id: Long,
    val name: String,
    val startDate: String,
    val endDate: String,
    val lastUsedCurrencyCode: String? = null,
    val createdAtEpochMs: Long = 0L
)

@Serializable
data class BackupTripCountry(
    val tripId: Long,
    val countryCode: String,
    val sortOrder: Int
)

@Serializable
data class BackupTripDayCountry(
    val tripId: Long,
    val localDate: String,
    val countryCode: String,
    val sortOrder: Int
)

@Serializable
data class BackupExpense(
    val id: Long = 0L,
    val tripId: Long? = null,
    val localDate: String,
    val localTime: String,
    val capturedZoneId: String,
    val capturedUtcOffset: String,
    val amount: Double,
    val currencyCode: String,
    val purpose: String,
    val category: String? = null,
    val rateToHomeCurrency: Double,
    val homeCurrencyCode: String,
    val createdAtEpochMs: Long = 0L
)

@Serializable
data class BackupImportedMedia(
    val id: Long = 0L,
    val tripId: Long? = null,
    val mediaType: String,
    val fileName: String,
    val displayName: String,
    val mimeType: String,
    val localDate: String,
    val localTime: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val importedAtEpochMs: Long = 0L
)

@Serializable
data class BackupDayDiary(
    val tripId: Long,
    val dayDate: String,
    val content: String,
    val updatedAtEpochMs: Long = 0L
)

@Serializable
data class BackupDiaryLink(
    val id: Long = 0L,
    val tripId: Long,
    val dayDate: String? = null,
    val displayName: String,
    val uriString: String,
    val mimeType: String,
    val isWebUrl: Boolean = false,
    val linkedAtEpochMs: Long = 0L
)

@Serializable
data class BackupTripDayThumbnail(
    val tripId: Long,
    val localDate: String,
    val mediaUri: String,
    val updatedAtEpochMs: Long = 0L
)
