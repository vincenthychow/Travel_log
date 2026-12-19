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
}
