package com.travellog.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.travellog.app.BuildConfig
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
import com.travellog.app.data.local.DayDiaryEntity
import com.travellog.app.data.local.DayThumbnailEntity
import com.travellog.app.data.local.DiaryLinkEntity
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.ImportedMediaEntity
import com.travellog.app.data.local.ThemeMode
import com.travellog.app.data.local.TravelLogDatabase
import com.travellog.app.data.local.TripCountryEntity
import com.travellog.app.data.local.TripDayCountryEntity
import com.travellog.app.data.local.TripEntity
import com.travellog.app.data.local.UserPreferences
import com.travellog.app.domain.BackupCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

enum class RestoreMode {
    MERGE,
    REPLACE
}

data class BackupEstimate(
    val tripsCount: Int,
    val expensesCount: Int,
    val importedMediaCount: Int,
    val importedMediaBytes: Long,
    val linkedCameraPhotosCount: Int,
    val linkedCameraPhotosBytes: Long
)

data class BackupExportReport(
    val tripsCount: Int,
    val expensesCount: Int,
    val mediaCount: Int,
    val archiveSizeBytes: Long
)

data class BackupImportReport(
    val tripsRestored: Int,
    val expensesRestored: Int,
    val mediaRestored: Int,
    val mode: RestoreMode
)

class BackupRepository(
    private val context: Context,
    private val database: TravelLogDatabase,
    private val prefs: UserPreferences,
    private val mediaRepository: MediaRepository
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun estimateBackup(): BackupEstimate = withContext(Dispatchers.IO) {
        val trips = database.tripDao().getAllTrips()
        val expenses = database.expenseDao().getAllExpenses()
        val imported = database.importedMediaDao().getAll()
        val importedBytes = imported.sumOf { item ->
            val file = mediaRepository.importedFileFor(item.fileName)
            if (file.exists()) file.length() else 0L
        }

        val cameraImages = if (mediaRepository.hasMediaPermission() && trips.isNotEmpty()) {
            mediaRepository.getLinkedCameraImagesForRanges(trips.map { it.startDate to it.endDate })
        } else {
            emptyList()
        }
        val cameraBytes = cameraImages.sumOf { item ->
            queryContentSize(Uri.parse(item.contentUri))
        }

        BackupEstimate(
            tripsCount = trips.size,
            expensesCount = expenses.size,
            importedMediaCount = imported.size,
            importedMediaBytes = importedBytes,
            linkedCameraPhotosCount = cameraImages.size,
            linkedCameraPhotosBytes = cameraBytes
        )
    }

    suspend fun exportEncryptedBackup(
        destinationUri: Uri,
        password: CharArray,
        includeCameraPhotos: Boolean
    ): Result<BackupExportReport> = withContext(Dispatchers.IO) {
        var tempZip: File? = null
        try {
            val tripDao = database.tripDao()
            val expenseDao = database.expenseDao()
            val importedDao = database.importedMediaDao()
            val diaryDao = database.diaryDao()

            val settings = prefs.current()
            val trips = tripDao.getAllTrips()
            val tripCountries = tripDao.getAllTripCountries()
            val tripDayCountries = tripDao.getAllTripDayCountries()
            val expenses = expenseDao.getAllExpenses()
            val dayDiaries = diaryDao.getAllDiaries()
            val diaryLinks = diaryDao.getAllLinks()
            val dayThumbnails = tripDao.getAllDayThumbnails()
            val importedItems = importedDao.getAll().filter {
                mediaRepository.importedFileFor(it.fileName).exists()
            }

            val cameraMediaMeta = mutableListOf<BackupImportedMedia>()
            val cameraSources = mutableListOf<Pair<String, Uri>>()
            if (includeCameraPhotos && mediaRepository.hasMediaPermission() && trips.isNotEmpty()) {
                val cameraImages = mediaRepository.getLinkedCameraImagesForRanges(
                    trips.map { it.startDate to it.endDate }
                )
                for (item in cameraImages) {
                    val uri = Uri.parse(item.contentUri)
                    val ext = item.displayName.substringAfterLast('.', "jpg")
                        .lowercase(Locale.US)
                        .filter { it.isLetterOrDigit() }
                        .takeIf { it.isNotEmpty() && it.length <= 5 && item.displayName.contains('.') }
                        ?: "jpg"
                    val archiveName = "cam_${item.mediaStoreId}.$ext"
                    val matchedTripId = trips.firstOrNull { item.localDate in it.startDate..it.endDate }?.id
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val size = queryContentSize(uri)
                    cameraMediaMeta.add(
                        BackupImportedMedia(
                            id = 0L,
                            tripId = matchedTripId,
                            mediaType = "IMAGE",
                            fileName = archiveName,
                            displayName = item.displayName,
                            mimeType = mime,
                            localDate = item.localDate,
                            localTime = item.localTime,
                            latitude = item.latitude,
                            longitude = item.longitude,
                            durationMs = 0L,
                            fileSizeBytes = size,
                            importedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                    cameraSources.add(archiveName to uri)
                }
            }

            val payload = BackupPayload(
                schemaVersion = 1,
                exportedAtEpochMs = System.currentTimeMillis(),
                appVersionName = BuildConfig.VERSION_NAME,
                settings = BackupSettings(
                    homeCurrencyCode = settings.homeCurrencyCode,
                    themeMode = settings.themeMode.name
                ),
                trips = trips.map {
                    BackupTrip(
                        id = it.id,
                        name = it.name,
                        startDate = it.startDate,
                        endDate = it.endDate,
                        lastUsedCurrencyCode = it.lastUsedCurrencyCode,
                        createdAtEpochMs = it.createdAtEpochMs
                    )
                },
                tripCountries = tripCountries.map {
                    BackupTripCountry(
                        tripId = it.tripId,
                        countryCode = it.countryCode,
                        sortOrder = it.sortOrder
                    )
                },
                tripDayCountries = tripDayCountries.map {
                    BackupTripDayCountry(
                        tripId = it.tripId,
                        localDate = it.localDate,
                        countryCode = it.countryCode,
                        sortOrder = it.sortOrder
                    )
                },
                expenses = expenses.map {
                    BackupExpense(
                        id = it.id,
                        tripId = it.tripId,
                        localDate = it.localDate,
                        localTime = it.localTime,
                        capturedZoneId = it.capturedZoneId,
                        capturedUtcOffset = it.capturedUtcOffset,
                        amount = it.amount,
                        currencyCode = it.currencyCode,
                        purpose = it.purpose,
                        category = it.category,
                        rateToHomeCurrency = it.rateToHomeCurrency,
                        homeCurrencyCode = it.homeCurrencyCode,
                        createdAtEpochMs = it.createdAtEpochMs
                    )
                },
                importedMedia = importedItems.map {
                    BackupImportedMedia(
                        id = it.id,
                        tripId = it.tripId,
                        mediaType = it.mediaType,
                        fileName = it.fileName,
                        displayName = it.displayName,
                        mimeType = it.mimeType,
                        localDate = it.localDate,
                        localTime = it.localTime,
                        latitude = it.latitude,
                        longitude = it.longitude,
                        durationMs = it.durationMs,
                        fileSizeBytes = it.fileSizeBytes,
                        importedAtEpochMs = it.importedAtEpochMs
                    )
                },
                cameraMedia = cameraMediaMeta,
                dayDiaries = dayDiaries.map {
                    BackupDayDiary(
                        tripId = it.tripId,
                        dayDate = it.dayDate,
                        content = it.content,
                        updatedAtEpochMs = it.updatedAtEpochMs
                    )
                },
                diaryLinks = diaryLinks.map {
                    BackupDiaryLink(
                        id = it.id,
                        tripId = it.tripId,
                        dayDate = it.dayDate,
                        displayName = it.displayName,
                        uriString = it.uriString,
                        mimeType = it.mimeType,
                        isWebUrl = it.isWebUrl,
                        linkedAtEpochMs = it.linkedAtEpochMs
                    )
                },
                tripDayThumbnails = dayThumbnails.map {
                    BackupTripDayThumbnail(
                        tripId = it.tripId,
                        localDate = it.localDate,
                        mediaUri = it.mediaUri,
                        updatedAtEpochMs = it.updatedAtEpochMs
                    )
                }
            )

            tempZip = File.createTempFile("tlog_export_", ".zip", context.cacheDir)
            var mediaWritten = 0

            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip))).use { zos ->
                // 1. Versioned JSON manifest
                val jsonBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
                zos.putNextEntry(ZipEntry(BACKUP_JSON_ENTRY))
                zos.write(jsonBytes)
                zos.closeEntry()

                // 2. App-imported media files
                for (item in importedItems) {
                    val file = mediaRepository.importedFileFor(item.fileName)
                    if (!file.exists()) continue
                    zos.putNextEntry(ZipEntry("$MEDIA_DIR_PREFIX${item.fileName}"))
                    file.inputStream().use { input ->
                        input.copyTo(zos, bufferSize = 64 * 1024)
                    }
                    zos.closeEntry()
                    mediaWritten++
                }

                // 3. Optional linked camera photos
                for ((archiveName, uri) in cameraSources) {
                    val copied = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            zos.putNextEntry(ZipEntry("$MEDIA_DIR_PREFIX$archiveName"))
                            input.copyTo(zos, bufferSize = 64 * 1024)
                            zos.closeEntry()
                            true
                        } ?: false
                    }.getOrDefault(false)
                    if (copied) mediaWritten++
                }
            }

            // 4. Encrypt temp ZIP straight to the SAF destination stream
            val outputStream = context.contentResolver.openOutputStream(destinationUri)
                ?: throw IOException("Unable to open destination file for writing")
            outputStream.use { out ->
                BufferedInputStream(FileInputStream(tempZip)).use { input ->
                    BackupCrypto.encryptStream(input, BufferedOutputStream(out), password)
                }
            }

            val archiveSize = queryContentSize(destinationUri).takeIf { it > 0L } ?: tempZip.length()
            Result.success(
                BackupExportReport(
                    tripsCount = trips.size,
                    expensesCount = expenses.size,
                    mediaCount = mediaWritten,
                    archiveSizeBytes = archiveSize
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempZip?.let { runCatching { it.delete() } }
        }
    }

    suspend fun importEncryptedBackup(
        sourceUri: Uri,
        password: CharArray,
        mode: RestoreMode
    ): Result<BackupImportReport> = withContext(Dispatchers.IO) {
        var tempZip: File? = null
        try {
            tempZip = File.createTempFile("tlog_import_", ".zip", context.cacheDir)
            val inputStream = context.contentResolver.openInputStream(sourceUri)
                ?: throw IOException("Unable to open selected backup file")
            inputStream.use { input ->
                BufferedOutputStream(FileOutputStream(tempZip)).use { out ->
                    BackupCrypto.decryptStream(BufferedInputStream(input), out, password)
                }
            }

            val importedDir = mediaRepository.importedMediaDir()
            val importedDirCanonical = importedDir.canonicalPath + File.separator

            val payload: BackupPayload
            val extractedFilesByArchiveName = mutableMapOf<String, File>()

            ZipFile(tempZip).use { zip ->
                val jsonEntry = zip.getEntry(BACKUP_JSON_ENTRY)
                    ?: throw IOException("Backup archive is missing $BACKUP_JSON_ENTRY")
                val rawJson = zip.getInputStream(jsonEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                payload = json.decodeFromString<BackupPayload>(rawJson)

                if (payload.schemaVersion > 1) {
                    throw IOException("Backup schema version ${payload.schemaVersion} is newer than this app supports")
                }

                // Determine all expected media items (imported + optionally bundled camera photos)
                val allMediaMeta = payload.importedMedia + payload.cameraMedia
                val validNames = allMediaMeta.map { it.fileName }.toSet()

                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (!name.startsWith(MEDIA_DIR_PREFIX)) continue

                    val rawFileName = name.removePrefix(MEDIA_DIR_PREFIX)
                    if (rawFileName.isBlank() || rawFileName.contains('/') || rawFileName.contains('\\') || rawFileName.contains("..")) {
                        throw SecurityException("Invalid media path in backup archive: $name")
                    }
                    if (rawFileName !in validNames) continue

                    // Choose destination filename (avoid clobbering existing files in MERGE mode)
                    val targetName = if (mode == RestoreMode.MERGE && File(importedDir, rawFileName).exists()) {
                        val ext = rawFileName.substringAfterLast('.', "jpg")
                        "imp_${UUID.randomUUID().toString().replace("-", "")}.$ext"
                    } else if (mode == RestoreMode.REPLACE) {
                        val ext = rawFileName.substringAfterLast('.', "jpg")
                        "imp_${UUID.randomUUID().toString().replace("-", "")}.$ext"
                    } else {
                        rawFileName
                    }

                    val targetFile = File(importedDir, targetName)
                    if (!targetFile.canonicalPath.startsWith(importedDirCanonical)) {
                        throw SecurityException("Blocked unsafe path traversal entry: $name")
                    }

                    zip.getInputStream(entry).use { zin ->
                        targetFile.outputStream().use { fout ->
                            zin.copyTo(fout, bufferSize = 64 * 1024)
                        }
                    }
                    extractedFilesByArchiveName[rawFileName] = targetFile
                }
            }

            val oldFilesToDeleteAfterReplace = if (mode == RestoreMode.REPLACE) {
                database.importedMediaDao().getAll()
                    .map { mediaRepository.importedFileFor(it.fileName) }
                    .filter { it.exists() }
            } else {
                emptyList()
            }

            val tripDao = database.tripDao()
            val expenseDao = database.expenseDao()
            val importedDao = database.importedMediaDao()
            val cacheDao = database.mediaLocationCacheDao()
            val diaryDao = database.diaryDao()

            var tripsRestored = 0
            var expensesRestored = 0
            var mediaRestored = 0

            database.withTransaction {
                if (mode == RestoreMode.REPLACE) {
                    diaryDao.deleteAllLinks()
                    diaryDao.deleteAllDiaries()
                    tripDao.deleteAllDayThumbnails()
                    importedDao.deleteAll()
                    expenseDao.deleteAllExpenses()
                    tripDao.deleteAllTrips()
                    cacheDao.deleteAll()
                }

                val existingTrips = if (mode == RestoreMode.MERGE) tripDao.getAllTrips() else emptyList()
                val existingTripKeyToId = existingTrips.associateBy(
                    keySelector = { Triple(it.name.trim().lowercase(Locale.US), it.startDate, it.endDate) },
                    valueTransform = { it.id }
                ).toMutableMap()

                val tripIdMap = mutableMapOf<Long, Long>()
                val countriesByTrip = payload.tripCountries.groupBy { it.tripId }
                val dayCountriesByTrip = payload.tripDayCountries.groupBy { it.tripId }

                for (bt in payload.trips) {
                    val key = Triple(bt.name.trim().lowercase(Locale.US), bt.startDate, bt.endDate)
                    val matchedId = if (mode == RestoreMode.MERGE) existingTripKeyToId[key] else null
                    if (matchedId != null) {
                        tripIdMap[bt.id] = matchedId
                    } else {
                        val newId = tripDao.insertTrip(
                            TripEntity(
                                id = 0L,
                                name = bt.name,
                                startDate = bt.startDate,
                                endDate = bt.endDate,
                                calendarId = null,
                                calendarEventId = null,
                                lastUsedCurrencyCode = bt.lastUsedCurrencyCode,
                                createdAtEpochMs = bt.createdAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                            )
                        )
                        tripIdMap[bt.id] = newId
                        existingTripKeyToId[key] = newId
                        tripsRestored++

                        val cLinks = countriesByTrip[bt.id].orEmpty()
                            .sortedBy { it.sortOrder }
                            .map { TripCountryEntity(tripId = newId, countryCode = it.countryCode, sortOrder = it.sortOrder) }
                        if (cLinks.isNotEmpty()) {
                            tripDao.insertTripCountries(cLinks)
                        }

                        val dcLinks = dayCountriesByTrip[bt.id].orEmpty()
                            .sortedBy { it.sortOrder }
                            .map {
                                TripDayCountryEntity(
                                    tripId = newId,
                                    localDate = it.localDate,
                                    countryCode = it.countryCode,
                                    sortOrder = it.sortOrder
                                )
                            }
                        if (dcLinks.isNotEmpty()) {
                            tripDao.insertTripDayCountries(dcLinks)
                        }
                    }
                }

                // Restore expenses with dedup in MERGE mode
                val existingExpenseKeys = if (mode == RestoreMode.MERGE) {
                    expenseDao.getAllExpenses().mapTo(mutableSetOf()) { expenseDedupKey(it.localDate, it.localTime, it.amount, it.currencyCode, it.purpose) }
                } else {
                    mutableSetOf()
                }
                val newExpenses = mutableListOf<ExpenseEntity>()
                for (be in payload.expenses) {
                    val dedupKey = expenseDedupKey(be.localDate, be.localTime, be.amount, be.currencyCode, be.purpose)
                    if (mode == RestoreMode.MERGE && dedupKey in existingExpenseKeys) continue
                    val mappedTripId = be.tripId?.let { tripIdMap[it] }
                    newExpenses.add(
                        ExpenseEntity(
                            id = 0L,
                            tripId = mappedTripId,
                            localDate = be.localDate,
                            localTime = be.localTime,
                            capturedZoneId = be.capturedZoneId,
                            capturedUtcOffset = be.capturedUtcOffset,
                            amount = be.amount,
                            currencyCode = be.currencyCode,
                            purpose = be.purpose,
                            category = be.category,
                            rateToHomeCurrency = be.rateToHomeCurrency,
                            homeCurrencyCode = be.homeCurrencyCode,
                            createdAtEpochMs = be.createdAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                        )
                    )
                    existingExpenseKeys.add(dedupKey)
                }
                if (newExpenses.isNotEmpty()) {
                    expenseDao.insertExpenses(newExpenses)
                    expensesRestored = newExpenses.size
                }

                // Restore imported + bundled camera media with dedup in MERGE mode
                val existingMediaKeys = if (mode == RestoreMode.MERGE) {
                    importedDao.getAll().mapTo(mutableSetOf()) { mediaDedupKey(it.localDate, it.localTime, it.displayName, it.fileSizeBytes) }
                } else {
                    mutableSetOf()
                }
                val newMedia = mutableListOf<ImportedMediaEntity>()
                val allMediaMeta = payload.importedMedia + payload.cameraMedia
                for (bm in allMediaMeta) {
                    val extracted = extractedFilesByArchiveName[bm.fileName] ?: continue
                    val actualSize = extracted.length()
                    val dedupKey = mediaDedupKey(bm.localDate, bm.localTime, bm.displayName, bm.fileSizeBytes.takeIf { it > 0L } ?: actualSize)
                    if (mode == RestoreMode.MERGE && dedupKey in existingMediaKeys) {
                        runCatching { extracted.delete() }
                        continue
                    }
                    val mappedTripId = bm.tripId?.let { tripIdMap[it] }
                    newMedia.add(
                        ImportedMediaEntity(
                            id = 0L,
                            tripId = mappedTripId,
                            mediaType = bm.mediaType,
                            fileName = extracted.name,
                            displayName = bm.displayName,
                            mimeType = bm.mimeType,
                            localDate = bm.localDate,
                            localTime = bm.localTime,
                            latitude = bm.latitude,
                            longitude = bm.longitude,
                            durationMs = bm.durationMs,
                            fileSizeBytes = actualSize,
                            importedAtEpochMs = bm.importedAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                        )
                    )
                    existingMediaKeys.add(dedupKey)
                }
                if (newMedia.isNotEmpty()) {
                    importedDao.insertAll(newMedia)
                    mediaRestored = newMedia.size
                }

                // Restore day diaries (keep latest or add missing in MERGE mode)
                if (payload.dayDiaries.isNotEmpty()) {
                    val existingDiaries = if (mode == RestoreMode.MERGE) {
                        diaryDao.getAllDiaries().associateBy { it.tripId to it.dayDate }
                    } else {
                        emptyMap()
                    }
                    val diariesToUpsert = mutableListOf<DayDiaryEntity>()
                    for (bd in payload.dayDiaries) {
                        val mappedTripId = tripIdMap[bd.tripId] ?: continue
                        val existing = existingDiaries[mappedTripId to bd.dayDate]
                        if (existing == null || bd.updatedAtEpochMs > existing.updatedAtEpochMs) {
                            diariesToUpsert.add(
                                DayDiaryEntity(
                                    tripId = mappedTripId,
                                    dayDate = bd.dayDate,
                                    content = bd.content,
                                    updatedAtEpochMs = bd.updatedAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                                )
                            )
                        }
                    }
                    if (diariesToUpsert.isNotEmpty()) {
                        diaryDao.upsertDiaries(diariesToUpsert)
                    }
                }

                // Restore diary links with dedup in MERGE mode
                if (payload.diaryLinks.isNotEmpty()) {
                    val existingLinkKeys = if (mode == RestoreMode.MERGE) {
                        diaryDao.getAllLinks().mapTo(mutableSetOf()) {
                            Triple(it.tripId, it.dayDate, it.uriString)
                        }
                    } else {
                        mutableSetOf()
                    }
                    val linksToInsert = mutableListOf<DiaryLinkEntity>()
                    for (bl in payload.diaryLinks) {
                        val mappedTripId = tripIdMap[bl.tripId] ?: continue
                        val key = Triple(mappedTripId, bl.dayDate, bl.uriString)
                        if (mode == RestoreMode.MERGE && key in existingLinkKeys) continue
                        linksToInsert.add(
                            DiaryLinkEntity(
                                id = 0L,
                                tripId = mappedTripId,
                                dayDate = bl.dayDate,
                                displayName = bl.displayName,
                                uriString = bl.uriString,
                                mimeType = bl.mimeType,
                                isWebUrl = bl.isWebUrl,
                                linkedAtEpochMs = bl.linkedAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                            )
                        )
                        existingLinkKeys.add(key)
                    }
                    if (linksToInsert.isNotEmpty()) {
                        diaryDao.insertLinks(linksToInsert)
                    }
                }

                // Restore custom day thumbnails (keep latest or add missing in MERGE mode)
                if (payload.tripDayThumbnails.isNotEmpty()) {
                    val existingThumbnails = if (mode == RestoreMode.MERGE) {
                        tripDao.getAllDayThumbnails().associateBy { it.tripId to it.localDate }
                    } else {
                        emptyMap()
                    }
                    val thumbnailsToUpsert = mutableListOf<DayThumbnailEntity>()
                    for (bt in payload.tripDayThumbnails) {
                        val mappedTripId = tripIdMap[bt.tripId] ?: continue
                        val resolvedUri = if (bt.mediaUri.startsWith("file://")) {
                            val fileName = runCatching { Uri.parse(bt.mediaUri).lastPathSegment }.getOrNull()
                            val extracted = fileName?.let { extractedFilesByArchiveName[it] }
                            if (extracted != null) Uri.fromFile(extracted).toString() else bt.mediaUri
                        } else {
                            bt.mediaUri
                        }
                        val existing = existingThumbnails[mappedTripId to bt.localDate]
                        if (existing == null || bt.updatedAtEpochMs > existing.updatedAtEpochMs) {
                            thumbnailsToUpsert.add(
                                DayThumbnailEntity(
                                    tripId = mappedTripId,
                                    localDate = bt.localDate,
                                    mediaUri = resolvedUri,
                                    updatedAtEpochMs = bt.updatedAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                                )
                            )
                        }
                    }
                    if (thumbnailsToUpsert.isNotEmpty()) {
                        tripDao.upsertDayThumbnails(thumbnailsToUpsert)
                    }
                }
            }

            if (mode == RestoreMode.REPLACE) {
                prefs.setHomeCurrency(payload.settings.homeCurrencyCode)
                runCatching { ThemeMode.valueOf(payload.settings.themeMode) }.getOrNull()?.let {
                    prefs.setThemeMode(it)
                }
                val newFileNames = extractedFilesByArchiveName.values.mapTo(mutableSetOf()) { it.name }
                for (oldFile in oldFilesToDeleteAfterReplace) {
                    if (oldFile.name !in newFileNames) {
                        runCatching { oldFile.delete() }
                    }
                }
            }

            Result.success(
                BackupImportReport(
                    tripsRestored = tripsRestored,
                    expensesRestored = expensesRestored,
                    mediaRestored = mediaRestored,
                    mode = mode
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempZip?.let { runCatching { it.delete() } }
        }
    }

    private fun queryContentSize(uri: Uri): Long {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        val size = cursor.getLong(idx)
                        if (size > 0L) return size
                    }
                }
            }
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        }.getOrDefault(0L)
    }

    private fun expenseDedupKey(
        localDate: String,
        localTime: String,
        amount: Double,
        currencyCode: String,
        purpose: String
    ): String = "$localDate|$localTime|${"%.4f".format(Locale.US, amount)}|${currencyCode.uppercase(Locale.US)}|${purpose.trim().lowercase(Locale.US)}"

    private fun mediaDedupKey(
        localDate: String,
        localTime: String,
        displayName: String,
        fileSizeBytes: Long
    ): String = "$localDate|$localTime|${displayName.trim().lowercase(Locale.US)}|$fileSizeBytes"

    companion object {
        private const val BACKUP_JSON_ENTRY = "backup.json"
        private const val MEDIA_DIR_PREFIX = "media/"
    }
}
