package com.travellog.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TripEntity::class,
        TripCountryEntity::class,
        ExpenseEntity::class,
        CountryEntity::class,
        ExchangeRateEntity::class,
        MediaLocationCacheEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class TravelLogDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun countryDao(): CountryDao
    abstract fun exchangeRateDao(): ExchangeRateDao
    abstract fun mediaLocationCacheDao(): MediaLocationCacheDao

    companion object {
        @Volatile
        private var INSTANCE: TravelLogDatabase? = null

        fun getInstance(context: Context): TravelLogDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TravelLogDatabase::class.java,
                    "travel_log.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
