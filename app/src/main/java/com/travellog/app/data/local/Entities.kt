package com.travellog.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

object DiaryStorageType {
    const val NONE = "NONE"
    const val LOCAL_SAF = "LOCAL_SAF"
    const val ONEDRIVE = "ONEDRIVE"
}

object DiaryLinkState {
    const val LINKED = "LINKED"
    const val UNLINKED = "UNLINKED"
}

object DiarySyncStatus {
    const val SYNCED = "SYNCED"
    const val PENDING_UPLOAD = "PENDING_UPLOAD"
    const val CONFLICT = "CONFLICT"
}

enum class ExpenseCategory(val label: String) {
    FOOD("Food"),
    TRANSIT("Transit"),
    STAY("Stay"),
    ACTIVITY("Activity"),
    SHOPPING("Shopping"),
    OTHER("Other")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Golden Hour Polaroid"),
    DARK("Starlight Dark")
}

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startDate: String, // ISO YYYY-MM-DD
    val endDate: String,   // ISO YYYY-MM-DD
    val calendarId: Long? = null,
    val calendarEventId: Long? = null,
    val diaryStorageType: String = DiaryStorageType.NONE,
    val diaryFolderRef: String? = null,
    val diaryFolderDisplayName: String? = null,
    val lastUsedCurrencyCode: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "trip_countries",
    primaryKeys = ["tripId", "countryCode"],
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId"), Index("countryCode")]
)
data class TripCountryEntity(
    val tripId: Long,
    val countryCode: String,
    val sortOrder: Int
)

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId"), Index("localDate")]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val localDate: String,          // FROZEN YYYY-MM-DD
    val localTime: String,          // FROZEN HH:mm
    val capturedZoneId: String,     // e.g. Asia/Tokyo
    val capturedUtcOffset: String,  // e.g. +09:00
    val amount: Double,
    val currencyCode: String,
    val purpose: String,
    val category: String? = null,
    val rateToHomeCurrency: Double,
    val homeCurrencyCode: String,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "countries")
data class CountryEntity(
    @PrimaryKey val code: String, // ISO 3166-1 alpha-2
    val name: String,
    val currencyCode: String,     // ISO 4217
    val currencyName: String,
    val currencySymbol: String,
    val flagEmoji: String,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "exchange_rates")
data class ExchangeRateEntity(
    @PrimaryKey val currencyCode: String, // ISO 4217
    val rateFromUsd: Double,              // 1 USD = X currency
    val source: String,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "diary_links",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId"), Index("localDate")]
)
data class DiaryLinkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val localDate: String,          // YYYY-MM-DD
    val storageType: String,        // LOCAL_SAF | ONEDRIVE
    val fileRef: String,            // OneDrive immutable driveItem.id OR SAF documentUri
    val fileName: String,
    val fileInode: String? = null,  // "st_dev:st_ino" for local rename recovery
    val contentFingerprint: String? = null, // SHA-256 of first 4KB + size
    val linkState: String = DiaryLinkState.LINKED, // LINKED | UNLINKED
    val isExplicitlyLinked: Boolean = false,
    val cachedContent: String? = null,
    val syncStatus: String = DiarySyncStatus.SYNCED,
    val lastModifiedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "media_location_cache",
    indices = [Index("localDate")]
)
data class MediaLocationCacheEntity(
    @PrimaryKey val mediaStoreId: Long,
    val mediaType: String, // IMAGE | VIDEO
    val dateModifiedSec: Long,
    val localDate: String,
    val localTime: String,
    val latitude: Double?,
    val longitude: Double?,
    val durationMs: Long,
    val relativePath: String,
    val displayName: String,
    val contentUri: String
)

data class TripWithCountries(
    @Embedded val trip: TripEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "code",
        associateBy = Junction(
            value = TripCountryEntity::class,
            parentColumn = "tripId",
            entityColumn = "countryCode"
        )
    )
    val countries: List<CountryEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "tripId"
    )
    val countryLinks: List<TripCountryEntity>
) {
    val orderedCountries: List<CountryEntity>
        get() {
            val orderMap = countryLinks.associate { it.countryCode to it.sortOrder }
            return countries.sortedBy { orderMap[it.code] ?: Int.MAX_VALUE }
        }
}
