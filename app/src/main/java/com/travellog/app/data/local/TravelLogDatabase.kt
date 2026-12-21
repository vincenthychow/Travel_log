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
        MediaLocationCacheEntity::class,
        ImportedMediaEntity::class,
        DayDiaryEntity::class,
        DiaryLinkEntity::class,
        DayThumbnailEntity::class,
        PlaceNameCacheEntity::class
    ],
    version = 7,
    exportSchema = true
)
abstract class TravelLogDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun countryDao(): CountryDao
    abstract fun exchangeRateDao(): ExchangeRateDao
    abstract fun mediaLocationCacheDao(): MediaLocationCacheDao
    abstract fun importedMediaDao(): ImportedMediaDao
    abstract fun diaryDao(): DiaryDao
    abstract fun placeNameCacheDao(): PlaceNameCacheDao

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

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `media_location_cache` ADD COLUMN `locationPermGranted` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `imported_media` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER,
                        `mediaType` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `localDate` TEXT NOT NULL,
                        `localTime` TEXT NOT NULL,
                        `latitude` REAL,
                        `longitude` REAL,
                        `durationMs` INTEGER NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `importedAtEpochMs` INTEGER NOT NULL,
                        FOREIGN KEY(`tripId`) REFERENCES `trips`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_imported_media_tripId` ON `imported_media` (`tripId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_imported_media_localDate` ON `imported_media` (`localDate`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_imported_media_fileName` ON `imported_media` (`fileName`)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `day_diaries` (
                        `tripId` INTEGER NOT NULL,
                        `dayDate` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`tripId`, `dayDate`),
                        FOREIGN KEY(`tripId`) REFERENCES `trips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_day_diaries_tripId` ON `day_diaries` (`tripId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `diary_links` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER NOT NULL,
                        `dayDate` TEXT,
                        `displayName` TEXT NOT NULL,
                        `uriString` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `isWebUrl` INTEGER NOT NULL,
                        `linkedAtEpochMs` INTEGER NOT NULL,
                        FOREIGN KEY(`tripId`) REFERENCES `trips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_diary_links_tripId` ON `diary_links` (`tripId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_diary_links_tripId_dayDate` ON `diary_links` (`tripId`, `dayDate`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trip_day_thumbnails` (
                        `tripId` INTEGER NOT NULL,
                        `localDate` TEXT NOT NULL,
                        `mediaUri` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`tripId`, `localDate`),
                        FOREIGN KEY(`tripId`) REFERENCES `trips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_trip_day_thumbnails_tripId` ON `trip_day_thumbnails` (`tripId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `place_name_cache` (
                        `coordKey` TEXT NOT NULL,
                        `placeName` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`coordKey`)
                    )
                    """.trimIndent()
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
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
