package com.travellog.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Transaction
    @Query("SELECT * FROM trips ORDER BY startDate DESC, id DESC")
    fun observeAllTripsWithCountries(): Flow<List<TripWithCountries>>

    @Transaction
    @Query("SELECT * FROM trips WHERE id = :tripId")
    fun observeTripWithCountries(tripId: Long): Flow<TripWithCountries?>

    @Transaction
    @Query("SELECT * FROM trips WHERE id = :tripId")
    suspend fun getTripWithCountries(tripId: Long): TripWithCountries?

    @Query("SELECT * FROM trips WHERE id = :tripId")
    suspend fun getTripById(tripId: Long): TripEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrip(trip: TripEntity): Long

    @Update
    suspend fun updateTrip(trip: TripEntity)

    @Query("DELETE FROM trips WHERE id = :tripId")
    suspend fun deleteTripById(tripId: Long)

    @Query("SELECT * FROM trips ORDER BY id ASC")
    suspend fun getAllTrips(): List<TripEntity>

    @Query("SELECT * FROM trip_countries ORDER BY tripId ASC, sortOrder ASC")
    suspend fun getAllTripCountries(): List<TripCountryEntity>

    @Query("SELECT * FROM trip_day_countries ORDER BY tripId ASC, localDate ASC, sortOrder ASC")
    suspend fun getAllTripDayCountries(): List<TripDayCountryEntity>

    @Query("DELETE FROM trips")
    suspend fun deleteAllTrips()

    @Query("UPDATE trips SET lastUsedCurrencyCode = :currencyCode WHERE id = :tripId")
    suspend fun updateLastUsedCurrency(tripId: Long, currencyCode: String)

    @Query("DELETE FROM trip_countries WHERE tripId = :tripId")
    suspend fun deleteTripCountries(tripId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTripCountries(links: List<TripCountryEntity>)

    @Transaction
    suspend fun replaceTripCountries(tripId: Long, countryCodes: List<String>) {
        deleteTripCountries(tripId)
        insertTripCountries(
            countryCodes.take(10).mapIndexed { idx, code ->
                TripCountryEntity(tripId = tripId, countryCode = code, sortOrder = idx)
            }
        )
    }

    @Query("DELETE FROM trip_day_countries WHERE tripId = :tripId")
    suspend fun deleteTripDayCountries(tripId: Long)

    @Query("DELETE FROM trip_day_countries WHERE tripId = :tripId AND localDate = :localDate")
    suspend fun deleteDayCountriesForDate(tripId: Long, localDate: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTripDayCountries(links: List<TripDayCountryEntity>)

    @Transaction
    suspend fun replaceTripDayCountries(tripId: Long, dayCountries: Map<String, List<String>>) {
        deleteTripDayCountries(tripId)
        val rows = mutableListOf<TripDayCountryEntity>()
        dayCountries.forEach { (date, codes) ->
            codes.distinct().forEachIndexed { idx, code ->
                rows.add(
                    TripDayCountryEntity(
                        tripId = tripId,
                        localDate = date,
                        countryCode = code,
                        sortOrder = idx
                    )
                )
            }
        }
        if (rows.isNotEmpty()) {
            insertTripDayCountries(rows)
        }
    }

    @Transaction
    suspend fun replaceDayCountriesForDate(tripId: Long, localDate: String, countryCodes: List<String>) {
        deleteDayCountriesForDate(tripId, localDate)
        val rows = countryCodes.distinct().mapIndexed { idx, code ->
            TripDayCountryEntity(
                tripId = tripId,
                localDate = localDate,
                countryCode = code,
                sortOrder = idx
            )
        }
        if (rows.isNotEmpty()) {
            insertTripDayCountries(rows)
        }
    }

    @Query("SELECT * FROM trip_day_thumbnails WHERE tripId = :tripId")
    fun observeDayThumbnailsForTrip(tripId: Long): Flow<List<DayThumbnailEntity>>

    @Query("SELECT * FROM trip_day_thumbnails WHERE tripId = :tripId AND localDate = :localDate LIMIT 1")
    fun observeDayThumbnail(tripId: Long, localDate: String): Flow<DayThumbnailEntity?>

    @Query("SELECT * FROM trip_day_thumbnails ORDER BY tripId ASC, localDate ASC")
    suspend fun getAllDayThumbnails(): List<DayThumbnailEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDayThumbnail(item: DayThumbnailEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDayThumbnails(items: List<DayThumbnailEntity>)

    @Query("DELETE FROM trip_day_thumbnails WHERE tripId = :tripId AND localDate = :localDate")
    suspend fun deleteDayThumbnail(tripId: Long, localDate: String)

    @Query("DELETE FROM trip_day_thumbnails WHERE tripId = :tripId AND (localDate < :startDate OR localDate > :endDate)")
    suspend fun deleteDayThumbnailsOutsideRange(tripId: Long, startDate: String, endDate: String)

    @Query("DELETE FROM trip_day_thumbnails WHERE mediaUri = :mediaUri")
    suspend fun deleteDayThumbnailsByUri(mediaUri: String)

    @Query("DELETE FROM trip_day_thumbnails")
    suspend fun deleteAllDayThumbnails()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY localDate DESC, localTime DESC, id DESC")
    fun observeAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY localDate ASC, localTime ASC, id ASC")
    fun observeExpensesForTrip(tripId: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE tripId = :tripId AND localDate = :localDate ORDER BY localTime ASC, id ASC")
    fun observeExpensesForDay(tripId: Long, localDate: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :expenseId")
    suspend fun getExpenseById(expenseId: Long): ExpenseEntity?

    @Query("SELECT * FROM expenses ORDER BY id ASC")
    suspend fun getAllExpenses(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Query("DELETE FROM expenses")
    suspend fun deleteAllExpenses()

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    suspend fun deleteExpenseById(expenseId: Long)

    @Query("UPDATE expenses SET tripId = NULL WHERE tripId = :tripId AND (localDate < :startDate OR localDate > :endDate)")
    suspend fun detachExpensesOutsideRange(tripId: Long, startDate: String, endDate: String)

    @Query("UPDATE expenses SET tripId = :tripId WHERE tripId IS NULL AND localDate >= :startDate AND localDate <= :endDate")
    suspend fun attachUnlinkedExpensesInRange(tripId: Long, startDate: String, endDate: String): Int
}

@Dao
interface CountryDao {
    @Query("SELECT * FROM countries ORDER BY name ASC")
    fun observeAllCountries(): Flow<List<CountryEntity>>

    @Query("SELECT * FROM countries ORDER BY name ASC")
    suspend fun getAllCountries(): List<CountryEntity>

    @Query("SELECT COUNT(*) FROM countries")
    suspend fun countCountries(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCountries(countries: List<CountryEntity>)
}

@Dao
interface ExchangeRateDao {
    @Query("SELECT * FROM exchange_rates")
    fun observeAllRates(): Flow<List<ExchangeRateEntity>>

    @Query("SELECT * FROM exchange_rates")
    suspend fun getAllRates(): List<ExchangeRateEntity>

    @Query("SELECT COUNT(*) FROM exchange_rates")
    suspend fun countRates(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRates(rates: List<ExchangeRateEntity>)
}

@Dao
interface MediaLocationCacheDao {
    @Query("SELECT * FROM media_location_cache WHERE mediaStoreId IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<MediaLocationCacheEntity>

    @Query("SELECT * FROM media_location_cache WHERE localDate = :localDate")
    suspend fun getByDate(localDate: String): List<MediaLocationCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MediaLocationCacheEntity>)

    @Query("DELETE FROM media_location_cache")
    suspend fun deleteAll()
}

@Dao
interface ImportedMediaDao {
    @Query("SELECT * FROM imported_media ORDER BY localDate ASC, localTime ASC, id ASC")
    fun observeAll(): Flow<List<ImportedMediaEntity>>

    @Query("SELECT * FROM imported_media ORDER BY localDate ASC, localTime ASC, id ASC")
    suspend fun getAll(): List<ImportedMediaEntity>

    @Query("SELECT * FROM imported_media WHERE localDate >= :startDate AND localDate <= :endDate ORDER BY localDate ASC, localTime ASC, id ASC")
    suspend fun getForRange(startDate: String, endDate: String): List<ImportedMediaEntity>

    @Query("SELECT * FROM imported_media WHERE localDate = :localDate ORDER BY localTime ASC, id ASC")
    suspend fun getForDay(localDate: String): List<ImportedMediaEntity>

    @Query("SELECT * FROM imported_media WHERE id = :id")
    suspend fun getById(id: Long): ImportedMediaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ImportedMediaEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ImportedMediaEntity>)

    @Query("DELETE FROM imported_media WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM imported_media")
    suspend fun deleteAll()
}

@Dao
interface DiaryDao {
    @Query("SELECT * FROM day_diaries WHERE tripId = :tripId ORDER BY dayDate ASC")
    fun observeDiariesForTrip(tripId: Long): Flow<List<DayDiaryEntity>>

    @Query("SELECT * FROM day_diaries WHERE tripId = :tripId AND dayDate = :dayDate LIMIT 1")
    fun observeDiaryForDay(tripId: Long, dayDate: String): Flow<DayDiaryEntity?>

    @Query("SELECT * FROM day_diaries WHERE tripId = :tripId ORDER BY dayDate ASC")
    suspend fun getDiariesForTrip(tripId: Long): List<DayDiaryEntity>

    @Query("SELECT * FROM day_diaries WHERE tripId = :tripId AND dayDate = :dayDate LIMIT 1")
    suspend fun getDiaryForDay(tripId: Long, dayDate: String): DayDiaryEntity?

    @Query("SELECT * FROM day_diaries ORDER BY tripId ASC, dayDate ASC")
    suspend fun getAllDiaries(): List<DayDiaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDiary(entry: DayDiaryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDiaries(entries: List<DayDiaryEntity>)

    @Query("DELETE FROM day_diaries WHERE tripId = :tripId AND dayDate = :dayDate")
    suspend fun deleteDiaryForDay(tripId: Long, dayDate: String)

    @Query("DELETE FROM day_diaries")
    suspend fun deleteAllDiaries()

    @Query("SELECT * FROM diary_links WHERE tripId = :tripId ORDER BY linkedAtEpochMs DESC, id DESC")
    fun observeLinksForTrip(tripId: Long): Flow<List<DiaryLinkEntity>>

    @Query("SELECT * FROM diary_links WHERE tripId = :tripId AND dayDate = :dayDate ORDER BY linkedAtEpochMs DESC, id DESC")
    fun observeLinksForDay(tripId: Long, dayDate: String): Flow<List<DiaryLinkEntity>>

    @Query("SELECT * FROM diary_links ORDER BY tripId ASC, id ASC")
    suspend fun getAllLinks(): List<DiaryLinkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLink(link: DiaryLinkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLinks(links: List<DiaryLinkEntity>)

    @Update
    suspend fun updateLink(link: DiaryLinkEntity)

    @Query("DELETE FROM diary_links WHERE id = :id")
    suspend fun deleteLinkById(id: Long)

    @Query("DELETE FROM diary_links")
    suspend fun deleteAllLinks()
}

@Dao
interface PlaceNameCacheDao {
    @Query("SELECT * FROM place_name_cache WHERE coordKey IN (:keys)")
    suspend fun getByKeys(keys: List<String>): List<PlaceNameCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PlaceNameCacheEntity>)

    @Query("DELETE FROM place_name_cache")
    suspend fun deleteAll()
}
