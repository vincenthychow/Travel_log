package com.travellog.app.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.travellog.app.data.local.ImportedMediaDao
import com.travellog.app.data.local.ImportedMediaEntity
import com.travellog.app.data.local.MediaLocationCacheDao
import com.travellog.app.data.local.MediaLocationCacheEntity
import com.travellog.app.domain.GeotaggedMedia
import com.travellog.app.domain.MediaMetadataParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

data class DayMediaItem(
    val mediaStoreId: Long,
    val mediaType: String, // IMAGE | VIDEO
    val contentUri: String,
    val displayName: String,
    val localDate: String,
    val localTime: String,
    val durationMs: Long,
    val latitude: Double?,
    val longitude: Double?,
    val relativePath: String,
    val isImported: Boolean = false,
    val importedId: Long? = null,
    val localFileName: String? = null
) {
    val isVideo: Boolean get() = mediaType == "VIDEO"
    val hasLocation: Boolean get() = latitude != null && longitude != null

    fun toGeotaggedOrNull(): GeotaggedMedia? {
        val lat = latitude ?: return null
        val lon = longitude ?: return null
        return GeotaggedMedia(
            id = mediaStoreId,
            mediaType = mediaType,
            localDate = localDate,
            localTime = localTime,
            latitude = lat,
            longitude = lon,
            contentUri = contentUri,
            displayName = displayName,
            durationMs = durationMs
        )
    }
}

data class MediaImportReport(
    val importedCount: Int,
    val autoSortedByExifCount: Int,
    val geotaggedCount: Int,
    val affectedDates: List<String>,
    val failedCount: Int
)

class MediaRepository(
    private val context: Context,
    private val cacheDao: MediaLocationCacheDao,
    private val importedMediaDao: ImportedMediaDao
) {
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    fun observeImportedMedia(): Flow<List<ImportedMediaEntity>> = importedMediaDao.observeAll()

    fun importedMediaDir(): File = File(context.filesDir, "imported_media").apply { mkdirs() }

    fun importedFileFor(fileName: String): File = File(importedMediaDir(), fileName)

    fun requiredMediaPermissions(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(Manifest.permission.ACCESS_MEDIA_LOCATION)
        }
    }.toTypedArray()

    fun hasMediaPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasLocationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_MEDIA_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun getMediaForDay(localDate: String, cameraOnly: Boolean): List<DayMediaItem> =
        getMediaForRange(localDate, localDate, cameraOnly)
            .filter { it.localDate == localDate }

    suspend fun getGeotaggedMediaForRange(
        startDate: String,
        endDate: String,
        cameraOnly: Boolean
    ): List<GeotaggedMedia> = getMediaForRange(startDate, endDate, cameraOnly)
        .filter { it.localDate in startDate..endDate }
        .mapNotNull { it.toGeotaggedOrNull() }

    suspend fun getMediaForRange(
        startDate: String,
        endDate: String,
        cameraOnly: Boolean
    ): List<DayMediaItem> = withContext(Dispatchers.IO) {
        val start = runCatching { LocalDate.parse(startDate) }.getOrNull() ?: return@withContext emptyList()
        val end = runCatching { LocalDate.parse(endDate) }.getOrNull() ?: start

        val items = mutableListOf<DayMediaItem>()

        // 1. Always merge app-imported media (does not require gallery permissions)
        val imported = importedMediaDao.getForRange(startDate, endDate)
        for (entity in imported) {
            val file = importedFileFor(entity.fileName)
            if (file.exists()) {
                items.add(
                    DayMediaItem(
                        mediaStoreId = -entity.id,
                        mediaType = entity.mediaType,
                        contentUri = Uri.fromFile(file).toString(),
                        displayName = entity.displayName,
                        localDate = entity.localDate,
                        localTime = entity.localTime,
                        durationMs = entity.durationMs,
                        latitude = entity.latitude,
                        longitude = entity.longitude,
                        relativePath = "Imported",
                        isImported = true,
                        importedId = entity.id,
                        localFileName = entity.fileName
                    )
                )
            }
        }

        // 2. Query MediaStore if permission is granted
        if (hasMediaPermission()) {
            // Wide ±36h window around target dates so any timezone offset still matches in SQL,
            // then filtered strictly by EXIF / metadata local date.
            val zone = ZoneId.systemDefault()
            val windowStartMs = start.minusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
            val windowEndMs = end.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()

            val rawCandidates = mutableListOf<RawCandidate>()
            rawCandidates += queryMediaStore(
                uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                isVideo = false,
                windowStartMs = windowStartMs,
                windowEndMs = windowEndMs,
                cameraOnly = cameraOnly
            )
            rawCandidates += queryMediaStore(
                uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                isVideo = true,
                windowStartMs = windowStartMs,
                windowEndMs = windowEndMs,
                cameraOnly = cameraOnly
            )

            if (rawCandidates.isNotEmpty()) {
                val hasLocPerm = hasLocationPermission()
                val existingCache = cacheDao.getByIds(rawCandidates.map { it.id }).associateBy { it.mediaStoreId }
                val toCache = mutableListOf<MediaLocationCacheEntity>()

                for (cand in rawCandidates) {
                    val cached = existingCache[cand.id]
                    val cacheValid = cached != null &&
                        cached.dateModifiedSec == cand.dateModifiedSec &&
                        (cached.latitude != null || !hasLocPerm || cached.locationPermGranted)
                    val resolved = if (cacheValid) {
                        cached!!
                    } else {
                        val parsed = extractLocalMetadata(cand, hasLocPerm)
                        toCache.add(parsed)
                        parsed
                    }
                    if (resolved.localDate in startDate..endDate) {
                        items.add(
                            DayMediaItem(
                                mediaStoreId = resolved.mediaStoreId,
                                mediaType = resolved.mediaType,
                                contentUri = resolved.contentUri,
                                displayName = resolved.displayName,
                                localDate = resolved.localDate,
                                localTime = resolved.localTime,
                                durationMs = resolved.durationMs,
                                latitude = resolved.latitude,
                                longitude = resolved.longitude,
                                relativePath = resolved.relativePath
                            )
                        )
                    }
                }

                if (toCache.isNotEmpty()) {
                    cacheDao.upsertAll(toCache)
                }
            }
        }

        items.sortedWith(compareBy<DayMediaItem> { it.localDate }.thenBy { it.localTime }.thenBy { it.mediaStoreId })
    }

    /**
     * Imports user-selected photos/videos via SAF into app-private storage, extracts EXIF/metadata
     * timestamps and GPS coordinates, and auto-sorts each item into the matching trip day when within
     * [tripStartDate]..[tripEndDate] (otherwise falling back to [fallbackDate]).
     */
    suspend fun importMediaUris(
        uris: List<Uri>,
        tripId: Long?,
        tripStartDate: String?,
        tripEndDate: String?,
        fallbackDate: String
    ): MediaImportReport = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext MediaImportReport(0, 0, 0, emptyList(), 0)
        }

        val dir = importedMediaDir()
        var importedCount = 0
        var autoSortedCount = 0
        var geotaggedCount = 0
        var failedCount = 0
        val affectedDates = linkedSetOf<String>()

        for (uri in uris) {
            val result = runCatching {
                val (displayName, mimeType) = resolveUriDisplayInfo(uri)
                val isVideo = mimeType.startsWith("video/", ignoreCase = true) ||
                    displayName.substringAfterLast('.', "").lowercase(Locale.US) in setOf("mp4", "mov", "m4v", "mkv", "3gp", "webm")
                val mediaType = if (isVideo) "VIDEO" else "IMAGE"
                val ext = resolveExtension(displayName, mimeType, isVideo)
                val fileName = "imp_${UUID.randomUUID().toString().replace("-", "")}.$ext"
                val destFile = File(dir, fileName)

                val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                    true
                } ?: false

                if (!copied || !destFile.exists() || destFile.length() == 0L) {
                    runCatching { destFile.delete() }
                    throw IllegalStateException("Could not copy selected media")
                }

                val meta = extractFileMetadata(destFile, mediaType, displayName)
                val (assignedDate, matchedByExif) = MediaMetadataParser.resolveImportedLocalDate(
                    extractedDate = meta.extractedDate,
                    fallbackDate = fallbackDate,
                    tripStartDate = tripStartDate,
                    tripEndDate = tripEndDate
                )

                val entity = ImportedMediaEntity(
                    tripId = tripId,
                    mediaType = mediaType,
                    fileName = fileName,
                    displayName = displayName,
                    mimeType = mimeType,
                    localDate = assignedDate,
                    localTime = meta.extractedTime ?: "12:00",
                    latitude = meta.latitude,
                    longitude = meta.longitude,
                    durationMs = meta.durationMs,
                    fileSizeBytes = destFile.length(),
                    importedAtEpochMs = System.currentTimeMillis()
                )
                importedMediaDao.insert(entity)

                affectedDates.add(assignedDate)
                if (matchedByExif) autoSortedCount++
                if (meta.latitude != null && meta.longitude != null) geotaggedCount++
                true
            }

            if (result.isSuccess) {
                importedCount++
            } else {
                failedCount++
            }
        }

        MediaImportReport(
            importedCount = importedCount,
            autoSortedByExifCount = autoSortedCount,
            geotaggedCount = geotaggedCount,
            affectedDates = affectedDates.sorted(),
            failedCount = failedCount
        )
    }

    suspend fun deleteImportedMedia(importedId: Long): String? = withContext(Dispatchers.IO) {
        val existing = importedMediaDao.getById(importedId) ?: return@withContext null
        val file = importedFileFor(existing.fileName)
        val uriString = Uri.fromFile(file).toString()
        if (file.exists()) {
            runCatching { file.delete() }
        }
        importedMediaDao.deleteById(importedId)
        uriString
    }

    /**
     * Returns unique linked MediaStore camera images (excluding videos and app-imported media)
     * across the provided date ranges for optional backup bundling and size estimation.
     */
    suspend fun getLinkedCameraImagesForRanges(
        ranges: List<Pair<String, String>>
    ): List<DayMediaItem> = withContext(Dispatchers.IO) {
        if (!hasMediaPermission() || ranges.isEmpty()) return@withContext emptyList()
        val byId = linkedMapOf<Long, DayMediaItem>()
        for ((start, end) in ranges) {
            val items = getMediaForRange(start, end, cameraOnly = true)
            for (item in items) {
                if (!item.isVideo && !item.isImported) {
                    byId[item.mediaStoreId] = item
                }
            }
        }
        byId.values.toList()
    }

    private data class RawCandidate(
        val id: Long,
        val mediaType: String,
        val contentUri: Uri,
        val displayName: String,
        val dateTakenMs: Long,
        val dateModifiedSec: Long,
        val durationMs: Long,
        val relativePath: String
    )

    private data class ExtractedFileMeta(
        val extractedDate: String?,
        val extractedTime: String?,
        val latitude: Double?,
        val longitude: Double?,
        val durationMs: Long
    )

    private fun extractFileMetadata(
        file: File,
        mediaType: String,
        displayName: String
    ): ExtractedFileMeta {
        var extractedDate: String? = null
        var extractedTime: String? = null
        var lat: Double? = null
        var lon: Double? = null
        var durationMs = 0L

        if (mediaType == "IMAGE") {
            runCatching {
                val exif = ExifInterface(file.absolutePath)
                val rawDt = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                MediaMetadataParser.parseExifDateTime(rawDt)?.let { (d, t) ->
                    extractedDate = d
                    extractedTime = t
                }
                val latLon = exif.latLong
                if (latLon != null && latLon.size == 2 && (latLon[0] != 0.0 || latLon[1] != 0.0)) {
                    lat = latLon[0]
                    lon = latLon[1]
                }
            }
        } else {
            val mmr = MediaMetadataRetriever()
            runCatching {
                mmr.setDataSource(file.absolutePath)
                val rawLoc = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
                MediaMetadataParser.parseIso6709Location(rawLoc)?.let { (parsedLat, parsedLon) ->
                    lat = parsedLat
                    lon = parsedLon
                }
                val rawDur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                durationMs = rawDur?.toLongOrNull() ?: 0L
                val rawDate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                MediaMetadataParser.parseVideoDate(rawDate, longitude = lon)?.let { (d, t) ->
                    extractedDate = d
                    extractedTime = t
                }
            }
            runCatching { mmr.release() }
        }

        if (extractedDate == null) {
            MediaMetadataParser.parseFilenameDateTime(displayName)?.let { (d, t) ->
                extractedDate = d
                if (extractedTime == null && t != null) {
                    extractedTime = t
                }
            }
        }

        return ExtractedFileMeta(
            extractedDate = extractedDate,
            extractedTime = extractedTime,
            latitude = lat,
            longitude = lon,
            durationMs = durationMs
        )
    }

    private fun resolveUriDisplayInfo(uri: Uri): Pair<String, String> {
        var displayName: String? = null
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx)
                }
            }
        }
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "media"
        return (displayName?.takeIf { it.isNotBlank() } ?: fallbackName) to mime
    }

    private fun resolveExtension(displayName: String, mimeType: String, isVideo: Boolean): String {
        val fromName = displayName.substringAfterLast('.', "")
            .lowercase(Locale.US)
            .filter { it.isLetterOrDigit() }
        if (fromName.isNotEmpty() && fromName.length <= 5 && displayName.contains('.')) {
            return fromName
        }
        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?.lowercase(Locale.US)
            ?.takeIf { it.isNotBlank() }
        return fromMime ?: if (isVideo) "mp4" else "jpg"
    }

    private fun queryMediaStore(
        uri: Uri,
        isVideo: Boolean,
        windowStartMs: Long,
        windowEndMs: Long,
        cameraOnly: Boolean
    ): List<RawCandidate> {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.MediaColumns.DATA)
            }
            if (isVideo) {
                add(MediaStore.Video.VideoColumns.DURATION)
            }
        }.toTypedArray()

        val startSec = windowStartMs / 1000L
        val endSec = windowEndMs / 1000L

        val selectionParts = mutableListOf(
            "((${MediaStore.MediaColumns.DATE_TAKEN} BETWEEN ? AND ?) OR (${MediaStore.MediaColumns.DATE_TAKEN} IS NULL AND ${MediaStore.MediaColumns.DATE_ADDED} BETWEEN ? AND ?))"
        )
        val args = mutableListOf(
            windowStartMs.toString(),
            windowEndMs.toString(),
            startSec.toString(),
            endSec.toString()
        )

        if (cameraOnly) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                selectionParts.add(
                    "(${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?)"
                )
                args.add("DCIM/Camera%")
                args.add("DCIM/100%")
            } else {
                @Suppress("DEPRECATION")
                selectionParts.add("${MediaStore.MediaColumns.DATA} LIKE ?")
                args.add("%/DCIM/Camera/%")
            }
        }

        val out = mutableListOf<RawCandidate>()
        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                selectionParts.joinToString(" AND "),
                args.toTypedArray(),
                "${MediaStore.MediaColumns.DATE_TAKEN} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val takenIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
                val addedIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val modIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val pathIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                }
                val durIdx = if (isVideo) cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION) else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val takenMs = cursor.getLong(takenIdx).let {
                        if (it > 0L) it else cursor.getLong(addedIdx) * 1000L
                    }
                    out.add(
                        RawCandidate(
                            id = id,
                            mediaType = if (isVideo) "VIDEO" else "IMAGE",
                            contentUri = ContentUris.withAppendedId(uri, id),
                            displayName = cursor.getString(nameIdx) ?: "Media",
                            dateTakenMs = takenMs,
                            dateModifiedSec = cursor.getLong(modIdx),
                            durationMs = if (durIdx >= 0) cursor.getLong(durIdx) else 0L,
                            relativePath = if (pathIdx >= 0) cursor.getString(pathIdx).orEmpty() else ""
                        )
                    )
                }
            }
        }
        return out
    }

    private fun extractLocalMetadata(
        cand: RawCandidate,
        hasLocPerm: Boolean
    ): MediaLocationCacheEntity {
        val accessUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasLocPerm) {
            runCatching { MediaStore.setRequireOriginal(cand.contentUri) }.getOrDefault(cand.contentUri)
        } else {
            cand.contentUri
        }

        var localDate: String? = null
        var localTime: String? = null
        var lat: Double? = null
        var lon: Double? = null

        if (cand.mediaType == "IMAGE") {
            runCatching {
                context.contentResolver.openInputStream(accessUri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    val rawDt = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                    MediaMetadataParser.parseExifDateTime(rawDt)?.let { (d, t) ->
                        localDate = d
                        localTime = t
                    }
                    val latLon = exif.latLong
                    if (latLon != null && latLon.size == 2 && (latLon[0] != 0.0 || latLon[1] != 0.0)) {
                        lat = latLon[0]
                        lon = latLon[1]
                    }
                }
            }
        } else {
            val mmr = MediaMetadataRetriever()
            runCatching {
                mmr.setDataSource(context, accessUri)
                val rawLoc = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
                MediaMetadataParser.parseIso6709Location(rawLoc)?.let { (parsedLat, parsedLon) ->
                    lat = parsedLat
                    lon = parsedLon
                }
                val rawDate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                MediaMetadataParser.parseVideoDate(rawDate, longitude = lon)?.let { (d, t) ->
                    localDate = d
                    localTime = t
                }
            }
            runCatching { mmr.release() }
        }

        // Filename fallback (e.g. IMG_20261220_143500.jpg)
        if (localDate == null) {
            MediaMetadataParser.parseFilenameDateTime(cand.displayName)?.let { (d, t) ->
                localDate = d
                if (t != null) {
                    localTime = t
                }
            }
        }

        // Final fallback: DATE_TAKEN in system zone
        if (localDate == null || localTime == null) {
            val zdt = Instant.ofEpochMilli(cand.dateTakenMs).atZone(ZoneId.systemDefault())
            if (localDate == null) localDate = zdt.toLocalDate().toString()
            if (localTime == null) localTime = zdt.toLocalTime().format(timeFormat)
        }

        return MediaLocationCacheEntity(
            mediaStoreId = cand.id,
            mediaType = cand.mediaType,
            dateModifiedSec = cand.dateModifiedSec,
            localDate = localDate!!,
            localTime = localTime!!,
            latitude = lat,
            longitude = lon,
            durationMs = cand.durationMs,
            relativePath = cand.relativePath,
            displayName = cand.displayName,
            contentUri = cand.contentUri.toString(),
            locationPermGranted = hasLocPerm
        )
    }
}
