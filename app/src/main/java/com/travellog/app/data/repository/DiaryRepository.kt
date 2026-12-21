package com.travellog.app.data.repository

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.travellog.app.data.local.DayDiaryEntity
import com.travellog.app.data.local.DiaryDao
import com.travellog.app.data.local.DiaryLinkEntity
import com.travellog.app.domain.DocxDiaryDocument
import com.travellog.app.domain.DocxDiaryExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale

sealed interface OpenLinkResult {
    data object Opened : OpenLinkResult
    data class BrokenLink(val reason: String) : OpenLinkResult
    data class NoAppInstalled(val message: String) : OpenLinkResult
}

class DiaryRepository(
    private val context: Context,
    private val diaryDao: DiaryDao
) {
    fun observeDiariesForTrip(tripId: Long): Flow<List<DayDiaryEntity>> =
        diaryDao.observeDiariesForTrip(tripId)

    fun observeDiaryForDay(tripId: Long, dayDate: String): Flow<DayDiaryEntity?> =
        diaryDao.observeDiaryForDay(tripId, dayDate)

    suspend fun getDiariesForTrip(tripId: Long): List<DayDiaryEntity> =
        diaryDao.getDiariesForTrip(tripId)

    suspend fun getDiaryForDay(tripId: Long, dayDate: String): DayDiaryEntity? =
        diaryDao.getDiaryForDay(tripId, dayDate)

    suspend fun saveDiary(tripId: Long, dayDate: String, content: String) {
        if (content.isBlank()) {
            diaryDao.deleteDiaryForDay(tripId, dayDate)
        } else {
            diaryDao.upsertDiary(
                DayDiaryEntity(
                    tripId = tripId,
                    dayDate = dayDate,
                    content = content,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun observeLinksForTrip(tripId: Long): Flow<List<DiaryLinkEntity>> =
        diaryDao.observeLinksForTrip(tripId)

    fun observeLinksForDay(tripId: Long, dayDate: String): Flow<List<DiaryLinkEntity>> =
        diaryDao.observeLinksForDay(tripId, dayDate)

    suspend fun deleteLink(linkId: Long) {
        diaryDao.deleteLinkById(linkId)
    }

    /**
     * Generates a pure-Kotlin `.docx` file and writes it directly to the SAF destination [uri]
     * using `contentResolver.openOutputStream(uri, "wt")` on [Dispatchers.IO].
     */
    suspend fun exportDocxToUri(
        uri: Uri,
        document: DocxDiaryDocument
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = DocxDiaryExporter.exportToBytes(document)
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw IOException("Unable to open destination file for writing.")
            stream.use { out ->
                out.write(bytes)
                out.flush()
            }
            bytes.size.toLong()
        }
    }

    /**
     * Links a SAF document URI (e.g., `.docx`, `.pdf`, `.txt`, `.md`, Google Docs),
     * queries [OpenableColumns.DISPLAY_NAME], attempts to persist read permission inside
     * a `try/catch (SecurityException)`, and saves (or replaces) the link in Room.
     */
    suspend fun linkSafDocument(
        tripId: Long,
        dayDate: String?,
        uri: Uri,
        replacingLinkId: Long? = null
    ): DiaryLinkEntity = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some providers (e.g. transient pickers) do not support persistable URI grants.
            // Still save the link and handle revoked access gracefully when opening.
        }

        val displayName = queryDisplayName(uri)
        val mimeType = resolveMimeType(uri, displayName)
        val now = System.currentTimeMillis()

        if (replacingLinkId != null) {
            val updated = DiaryLinkEntity(
                id = replacingLinkId,
                tripId = tripId,
                dayDate = dayDate,
                displayName = displayName,
                uriString = uri.toString(),
                mimeType = mimeType,
                isWebUrl = false,
                linkedAtEpochMs = now
            )
            diaryDao.updateLink(updated)
            updated
        } else {
            val entity = DiaryLinkEntity(
                tripId = tripId,
                dayDate = dayDate,
                displayName = displayName,
                uriString = uri.toString(),
                mimeType = mimeType,
                isWebUrl = false,
                linkedAtEpochMs = now
            )
            val id = diaryDao.insertLink(entity)
            entity.copy(id = id)
        }
    }

    suspend fun linkWebUrl(
        tripId: Long,
        dayDate: String?,
        label: String,
        rawUrl: String,
        replacingLinkId: Long? = null
    ): DiaryLinkEntity = withContext(Dispatchers.IO) {
        val trimmedUrl = rawUrl.trim()
        val normalizedUrl = if (
            trimmedUrl.startsWith("http://", ignoreCase = true) ||
            trimmedUrl.startsWith("https://", ignoreCase = true)
        ) {
            trimmedUrl
        } else {
            "https://$trimmedUrl"
        }

        val fallbackLabel = runCatching {
            Uri.parse(normalizedUrl).host?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: normalizedUrl
        val finalLabel = label.trim().ifEmpty { fallbackLabel }
        val now = System.currentTimeMillis()

        if (replacingLinkId != null) {
            val updated = DiaryLinkEntity(
                id = replacingLinkId,
                tripId = tripId,
                dayDate = dayDate,
                displayName = finalLabel,
                uriString = normalizedUrl,
                mimeType = "text/uri-list",
                isWebUrl = true,
                linkedAtEpochMs = now
            )
            diaryDao.updateLink(updated)
            updated
        } else {
            val entity = DiaryLinkEntity(
                tripId = tripId,
                dayDate = dayDate,
                displayName = finalLabel,
                uriString = normalizedUrl,
                mimeType = "text/uri-list",
                isWebUrl = true,
                linkedAtEpochMs = now
            )
            val id = diaryDao.insertLink(entity)
            entity.copy(id = id)
        }
    }

    /**
     * Opens a linked document or web share URL safely.
     * Catches [SecurityException] and [FileNotFoundException] when a cloud file is moved,
     * deleted, or has revoked permissions so the UI can prompt the user to re-link it.
     */
    suspend fun openDiaryLink(
        activityContext: Context,
        link: DiaryLinkEntity
    ): OpenLinkResult {
        val uri = try {
            Uri.parse(link.uriString)
        } catch (e: Exception) {
            return OpenLinkResult.BrokenLink("This link URL appears to be invalid.")
        }

        if (link.isWebUrl) {
            return withContext(Dispatchers.Main) {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, uri)
                    activityContext.startActivity(intent)
                    OpenLinkResult.Opened
                } catch (_: ActivityNotFoundException) {
                    OpenLinkResult.NoAppInstalled("No browser app found to open this link.")
                } catch (_: SecurityException) {
                    OpenLinkResult.BrokenLink("Permission to open this link was denied.")
                } catch (_: IllegalArgumentException) {
                    OpenLinkResult.BrokenLink("This link address is no longer valid.")
                }
            }
        }

        // Verify SAF document accessibility before launching an external viewer
        val checkError = withContext(Dispatchers.IO) {
            try {
                if (link.mimeType.startsWith("application/vnd.google-apps.")) {
                    val cursor = context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null
                    )
                    val exists = cursor?.use { it.moveToFirst() } ?: false
                    if (!exists) {
                        throw FileNotFoundException("Google Drive document not found.")
                    }
                } else {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw FileNotFoundException("Document could not be opened.")
                    input.use { }
                }
                null
            } catch (_: SecurityException) {
                OpenLinkResult.BrokenLink(
                    "Access to \"${link.displayName}\" was revoked or expired. Please re-link it."
                )
            } catch (_: FileNotFoundException) {
                OpenLinkResult.BrokenLink(
                    "\"${link.displayName}\" could not be found. It may have been moved or deleted."
                )
            } catch (e: Exception) {
                OpenLinkResult.BrokenLink(
                    "Unable to open \"${link.displayName}\": ${e.message ?: "File unavailable"}."
                )
            }
        }

        if (checkError != null) return checkError

        return withContext(Dispatchers.Main) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, link.mimeType.ifBlank { "*/*" })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                activityContext.startActivity(intent)
                OpenLinkResult.Opened
            } catch (_: SecurityException) {
                OpenLinkResult.BrokenLink(
                    "Access to \"${link.displayName}\" was revoked or expired. Please re-link it."
                )
            } catch (_: FileNotFoundException) {
                OpenLinkResult.BrokenLink(
                    "\"${link.displayName}\" could not be found. It may have been moved or deleted."
                )
            } catch (_: ActivityNotFoundException) {
                OpenLinkResult.NoAppInstalled(
                    "No app installed to open this file type (${link.mimeType.ifBlank { "document" }})."
                )
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String {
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
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        val name = cursor.getString(idx)?.trim()
                        if (!name.isNullOrEmpty()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Linked Document"
    }

    private fun resolveMimeType(uri: Uri, displayName: String): String {
        val reported = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!reported.isNullOrBlank() && reported != "application/octet-stream") {
            return reported
        }
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "docx" -> DocxDiaryExporter.DOCX_MIME_TYPE
            "doc" -> "application/msword"
            "pdf" -> "application/pdf"
            "md", "markdown" -> "text/markdown"
            "txt" -> "text/plain"
            else -> reported ?: "application/octet-stream"
        }
    }
}
