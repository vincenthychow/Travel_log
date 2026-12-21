package com.travellog.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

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
    tableName = "trip_day_countries",
    primaryKeys = ["tripId", "localDate", "countryCode"],
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId"), Index(value = ["tripId", "localDate"]), Index("countryCode")]
)
data class TripDayCountryEntity(
    val tripId: Long,
    val localDate: String,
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
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("tripId"), Index("localDate")]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long?,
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
    val contentUri: String,
    val locationPermGranted: Boolean = false
)

@Entity(
    tableName = "imported_media",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("tripId"),
        Index("localDate"),
        Index(value = ["fileName"], unique = true)
    ]
)
data class ImportedMediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long? = null,
    val mediaType: String, // IMAGE | VIDEO
    val fileName: String,
    val displayName: String,
    val mimeType: String,
    val localDate: String, // YYYY-MM-DD
    val localTime: String, // HH:mm
    val latitude: Double? = null,
    val longitude: Double? = null,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val importedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "day_diaries",
    primaryKeys = ["tripId", "dayDate"],
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class DayDiaryEntity(
    val tripId: Long,
    val dayDate: String, // ISO YYYY-MM-DD
    val content: String,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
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
    indices = [Index("tripId"), Index(value = ["tripId", "dayDate"])]
)
data class DiaryLinkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val dayDate: String? = null, // Non-null YYYY-MM-DD for day-level links, null for trip-level links
    val displayName: String,
    val uriString: String,       // SAF content URI or web URL
    val mimeType: String,
    val isWebUrl: Boolean = false,
    val linkedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "trip_day_thumbnails",
    primaryKeys = ["tripId", "localDate"],
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class DayThumbnailEntity(
    val tripId: Long,
    val localDate: String,
    val mediaUri: String,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "place_name_cache")
data class PlaceNameCacheEntity(
    @PrimaryKey val coordKey: String,
    val placeName: String,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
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
    val countryLinks: List<TripCountryEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "tripId"
    )
    val dayCountryLinks: List<TripDayCountryEntity> = emptyList()
) {
    val orderedCountries: List<CountryEntity>
        get() {
            val orderMap = countryLinks.associate { it.countryCode to it.sortOrder }
            return countries.sortedBy { orderMap[it.code] ?: Int.MAX_VALUE }
        }

    fun countriesForDay(localDate: String): List<CountryEntity> {
        val byCode = countries.associateBy { it.code }
        return dayCountryLinks
            .filter { it.localDate == localDate }
            .sortedBy { it.sortOrder }
            .mapNotNull { byCode[it.countryCode] }
    }

    fun effectiveCountriesForDay(localDate: String): List<CountryEntity> {
        val dayList = countriesForDay(localDate)
        return if (dayList.isNotEmpty()) dayList else orderedCountries
    }

    val dayCountryCodesMap: Map<String, List<String>>
        get() {
            val validCodes = countries.map { it.code }.toSet()
            return dayCountryLinks
                .filter { it.countryCode in validCodes }
                .groupBy { it.localDate }
                .mapValues { (_, links) ->
                    links.sortedBy { it.sortOrder }.map { it.countryCode }.distinct()
                }
                .filterValues { it.isNotEmpty() }
        }
}
