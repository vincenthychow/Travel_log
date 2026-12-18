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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    suspend fun deleteExpenseById(expenseId: Long)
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
interface DiaryLinkDao {
    @Query("SELECT * FROM diary_links WHERE tripId = :tripId")
    fun observeLinksForTrip(tripId: Long): Flow<List<DiaryLinkEntity>>

    @Query("SELECT * FROM diary_links WHERE tripId = :tripId AND localDate = :localDate")
    fun observeLinksForDay(tripId: Long, localDate: String): Flow<List<DiaryLinkEntity>>

    @Query("SELECT * FROM diary_links WHERE tripId = :tripId AND localDate = :localDate")
    suspend fun getLinksForDay(tripId: Long, localDate: String): List<DiaryLinkEntity>

    @Query("SELECT * FROM diary_links WHERE id = :id")
    suspend fun getLinkById(id: Long): DiaryLinkEntity?

    @Query("SELECT * FROM diary_links WHERE syncStatus = 'PENDING_UPLOAD'")
    suspend fun getPendingUploads(): List<DiaryLinkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLink(link: DiaryLinkEntity): Long

    @Update
    suspend fun updateLink(link: DiaryLinkEntity)

    @Query("DELETE FROM diary_links WHERE tripId = :tripId AND storageType != :storageType")
    suspend fun deleteLinksForOtherStorage(tripId: Long, storageType: String)

    @Query("DELETE FROM diary_links WHERE id = :id")
    suspend fun deleteLinkById(id: Long)
}

@Dao
interface MediaLocationCacheDao {
    @Query("SELECT * FROM media_location_cache WHERE mediaStoreId IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<MediaLocationCacheEntity>

    @Query("SELECT * FROM media_location_cache WHERE localDate = :localDate")
    suspend fun getByDate(localDate: String): List<MediaLocationCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MediaLocationCacheEntity>)
}
