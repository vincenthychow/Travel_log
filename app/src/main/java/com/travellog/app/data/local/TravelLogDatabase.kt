package com.travellog.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TripEntity::class,
        TripCountryEntity::class,
        TripDayCountryEntity::class,
        ExpenseEntity::class,
        CountryEntity::class,
        ExchangeRateEntity::class,
        MediaLocationCacheEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class TravelLogDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun countryDao(): CountryDao
    abstract fun exchangeRateDao(): ExchangeRateDao
    abstract fun mediaLocationCacheDao(): MediaLocationCacheDao

    companion object {
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trip_day_countries` (
                        `tripId` INTEGER NOT NULL,
                        `localDate` TEXT NOT NULL,
                        `countryCode` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`tripId`, `localDate`, `countryCode`),
                        FOREIGN KEY(`tripId`) REFERENCES `trips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_trip_day_countries_tripId` ON `trip_day_countries` (`tripId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_trip_day_countries_tripId_localDate` ON `trip_day_countries` (`tripId`, `localDate`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_trip_day_countries_countryCode` ON `trip_day_countries` (`countryCode`)"
                )
            }
        }

        @Volatile
        private var INSTANCE: TravelLogDatabase? = null

        fun getInstance(context: Context): TravelLogDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TravelLogDatabase::class.java,
                    "travel_log.db"
                )
                    .addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
