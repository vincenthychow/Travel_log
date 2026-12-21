package com.travellog.app

import com.travellog.app.data.backup.BackupDayDiary
import com.travellog.app.data.backup.BackupDiaryLink
import com.travellog.app.data.backup.BackupExpense
import com.travellog.app.data.backup.BackupImportedMedia
import com.travellog.app.data.backup.BackupPayload
import com.travellog.app.data.backup.BackupSettings
import com.travellog.app.data.backup.BackupTrip
import com.travellog.app.data.backup.BackupTripCountry
import com.travellog.app.data.backup.BackupTripDayCountry
import com.travellog.app.data.backup.BackupTripDayThumbnail
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupPayloadSerializationTest {

    @Test
    fun backupPayloadRoundTripsThroughJson() {
        val original = BackupPayload(
            schemaVersion = 1,
            exportedAtEpochMs = 1_766_200_000_000L,
            appVersionName = "1.1.0",
            settings = BackupSettings(homeCurrencyCode = "HKD", themeMode = "LIGHT"),
            trips = listOf(
                BackupTrip(
                    id = 7L,
                    name = "Kyoto Winter",
                    startDate = "2026-12-20",
                    endDate = "2026-12-25",
                    lastUsedCurrencyCode = "JPY",
                    createdAtEpochMs = 1_766_000_000_000L
                )
            ),
            tripCountries = listOf(
                BackupTripCountry(tripId = 7L, countryCode = "JP", sortOrder = 0)
            ),
            tripDayCountries = listOf(
                BackupTripDayCountry(tripId = 7L, localDate = "2026-12-20", countryCode = "JP", sortOrder = 0)
            ),
            expenses = listOf(
                BackupExpense(
                    id = 1L,
                    tripId = 7L,
                    localDate = "2026-12-20",
                    localTime = "12:30",
                    capturedZoneId = "Asia/Tokyo",
                    capturedUtcOffset = "+09:00",
                    amount = 1800.0,
                    currencyCode = "JPY",
                    purpose = "Ramen lunch",
                    category = "FOOD",
                    rateToHomeCurrency = 0.052,
                    homeCurrencyCode = "HKD",
                    createdAtEpochMs = 1_766_100_000_000L
                )
            ),
            importedMedia = listOf(
                BackupImportedMedia(
                    id = 3L,
                    tripId = 7L,
                    mediaType = "IMAGE",
                    fileName = "imp_abc123.jpg",
                    displayName = "DSCF0001.JPG",
                    mimeType = "image/jpeg",
                    localDate = "2026-12-20",
                    localTime = "14:10",
                    latitude = 35.0116,
                    longitude = 135.7681,
                    durationMs = 0L,
                    fileSizeBytes = 2_048_000L,
                    importedAtEpochMs = 1_766_150_000_000L
                )
            ),
            dayDiaries = listOf(
                BackupDayDiary(
                    tripId = 7L,
                    dayDate = "2026-12-20",
                    content = "Snowy evening walk in Gion.",
                    updatedAtEpochMs = 1_766_180_000_000L
                )
            ),
            diaryLinks = listOf(
                BackupDiaryLink(
                    id = 5L,
                    tripId = 7L,
                    dayDate = "2026-12-20",
                    displayName = "Kyoto_Diary.docx",
                    uriString = "content://com.google.android.apps.docs.storage/document/123",
                    mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    isWebUrl = false,
                    linkedAtEpochMs = 1_766_190_000_000L
                )
            ),
            tripDayThumbnails = listOf(
                BackupTripDayThumbnail(
                    tripId = 7L,
                    localDate = "2026-12-20",
                    mediaUri = "file:///data/user/0/com.travellog.app/files/imported_media/imp_abc123.jpg",
                    updatedAtEpochMs = 1_766_195_000_000L
                )
            )
        )

        val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val encoded = codec.encodeToString(original)
        val decoded = codec.decodeFromString<BackupPayload>(encoded)

        assertEquals(original, decoded)
    }

    @Test
    fun legacyBackupPayloadWithoutDiariesDeserializesWithEmptyLists() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 1766200000000,
              "appVersionName": "1.2.0",
              "settings": { "homeCurrencyCode": "HKD", "themeMode": "LIGHT" }
            }
        """.trimIndent()
        val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val decoded = codec.decodeFromString<BackupPayload>(legacyJson)
        assertEquals(emptyList<BackupDayDiary>(), decoded.dayDiaries)
        assertEquals(emptyList<BackupDiaryLink>(), decoded.diaryLinks)
        assertEquals(emptyList<BackupTripDayThumbnail>(), decoded.tripDayThumbnails)
    }
}
