package com.travellog.app

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.travellog.app.data.local.TravelLogDatabase
import com.travellog.app.data.local.UserPreferences
import com.travellog.app.data.remote.CurrencyRemoteDataSource
import com.travellog.app.data.repository.BackupRepository
import com.travellog.app.data.repository.CalendarSyncManager
import com.travellog.app.data.repository.CurrencyRepository
import com.travellog.app.data.repository.DiaryRepository
import com.travellog.app.data.repository.ExpenseRepository
import com.travellog.app.data.repository.MediaRepository
import com.travellog.app.data.repository.TripRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import java.io.File

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: TravelLogDatabase = TravelLogDatabase.getInstance(appContext)
    val preferences: UserPreferences = UserPreferences(appContext)

    private val currencyRemote = CurrencyRemoteDataSource()
    val calendarSyncManager = CalendarSyncManager(appContext)

    val currencyRepository = CurrencyRepository(
        context = appContext,
        countryDao = database.countryDao(),
        exchangeRateDao = database.exchangeRateDao(),
        prefs = preferences,
        remote = currencyRemote
    )

    val tripRepository = TripRepository(
        tripDao = database.tripDao(),
        countryDao = database.countryDao(),
        expenseDao = database.expenseDao(),
        calendarSyncManager = calendarSyncManager
    )

    val expenseRepository = ExpenseRepository(
        expenseDao = database.expenseDao(),
        tripDao = database.tripDao(),
        currencyRepository = currencyRepository,
        prefs = preferences
    )

    val mediaRepository = MediaRepository(
        context = appContext,
        cacheDao = database.mediaLocationCacheDao(),
        importedMediaDao = database.importedMediaDao()
    )

    val diaryRepository = DiaryRepository(
        context = appContext,
        diaryDao = database.diaryDao()
    )

    val backupRepository = BackupRepository(
        context = appContext,
        database = database,
        prefs = preferences,
        mediaRepository = mediaRepository
    )
}

class TravelLogApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // Configure OSMDroid tile cache & user agent cleanly
        Configuration.getInstance().apply {
            userAgentValue = "$packageName/${BuildConfig.VERSION_NAME}"
            osmdroidBasePath = File(cacheDir, "osmdroid").apply { mkdirs() }
            osmdroidTileCache = File(osmdroidBasePath, "tiles").apply { mkdirs() }
        }

        appScope.launch {
            container.currencyRepository.ensureSeeded()
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
}
