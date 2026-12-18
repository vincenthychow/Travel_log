package com.travellog.app.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.travellog.app.data.local.MediaLocationCacheDao
import com.travellog.app.data.local.MediaLocationCacheEntity
import com.travellog.app.domain.GeotaggedMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.regex.Pattern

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
    val relativePath: String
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

class MediaRepository(
    private val context: Context,
    private val cacheDao: MediaLocationCacheDao
) {
    private val exifFormat = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.US)
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val filenameDateRegex = Pattern.compile("(?:IMG|VID|PXL|MVIMG)[_-]?(\\d{4})(\\d{2})(\\d{2})(?:[_-](\\d{2})(\\d{2}))?")
    private val iso6709Regex = Pattern.compile("([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)")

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
        if (!hasMediaPermission()) return@withContext emptyList()

        val start = runCatching { LocalDate.parse(startDate) }.getOrNull() ?: return@withContext emptyList()
        val end = runCatching { LocalDate.parse(endDate) }.getOrNull() ?: start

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

        if (rawCandidates.isEmpty()) return@withContext emptyList()

        val existingCache = cacheDao.getByIds(rawCandidates.map { it.id }).associateBy { it.mediaStoreId }
        val toCache = mutableListOf<MediaLocationCacheEntity>()
        val items = mutableListOf<DayMediaItem>()

        for (cand in rawCandidates) {
            val cached = existingCache[cand.id]
            val resolved = if (cached != null && cached.dateModifiedSec == cand.dateModifiedSec) {
                cached
            } else {
                val parsed = extractLocalMetadata(cand)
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

        items.sortedWith(compareBy<DayMediaItem> { it.localDate }.thenBy { it.localTime }.thenBy { it.mediaStoreId })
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

    private fun extractLocalMetadata(cand: RawCandidate): MediaLocationCacheEntity {
        val accessUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasLocationPermission()) {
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
                    if (!rawDt.isNullOrBlank()) {
                        runCatching {
                            val ldt = java.time.LocalDateTime.parse(rawDt.trim(), exifFormat)
                            localDate = ldt.toLocalDate().toString()
                            localTime = ldt.toLocalTime().format(timeFormat)
                        }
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
                if (!rawLoc.isNullOrBlank()) {
                    val m = iso6709Regex.matcher(rawLoc)
                    if (m.find()) {
                        val parsedLat = m.group(1)?.toDoubleOrNull()
                        val parsedLon = m.group(2)?.toDoubleOrNull()
                        if (parsedLat != null && parsedLon != null && (parsedLat != 0.0 || parsedLon != 0.0)) {
                            lat = parsedLat
                            lon = parsedLon
                        }
                    }
                }
                val rawDate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                if (!rawDate.isNullOrBlank()) {
                    // Format often "20261220T063500.000Z" (UTC) — convert if Z, else parse literal
                    parseVideoDate(rawDate)?.let { (d, t) ->
                        localDate = d
                        localTime = t
                    }
                }
            }
            runCatching { mmr.release() }
        }

        // Filename fallback (e.g. IMG_20261220_143500.jpg)
        if (localDate == null) {
            val m = filenameDateRegex.matcher(cand.displayName)
            if (m.find()) {
                localDate = "${m.group(1)}-${m.group(2)}-${m.group(3)}"
                val hh = m.group(4)
                val mm = m.group(5)
                if (hh != null && mm != null) {
                    localTime = "$hh:$mm"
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
            contentUri = cand.contentUri.toString()
        )
    }

    private fun parseVideoDate(raw: String): Pair<String, String>? {
        val clean = raw.trim()
        return runCatching {
            if (clean.endsWith("Z")) {
                val noFrac = clean.substringBefore('.') + "Z"
                val fmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.US).withZone(ZoneId.of("UTC"))
                val instant = Instant.from(fmt.parse(noFrac))
                val zdt = instant.atZone(ZoneId.systemDefault())
                zdt.toLocalDate().toString() to zdt.toLocalTime().format(timeFormat)
            } else {
                null
            }
        }.getOrNull()
    }
}
