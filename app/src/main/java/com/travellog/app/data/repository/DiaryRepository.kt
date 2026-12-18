package com.travellog.app.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.system.Os
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.travellog.app.data.local.DiaryLinkDao
import com.travellog.app.data.local.DiaryLinkEntity
import com.travellog.app.data.local.DiaryLinkState
import com.travellog.app.data.local.DiaryStorageType
import com.travellog.app.data.local.DiarySyncStatus
import com.travellog.app.data.local.TripEntity
import com.travellog.app.data.remote.OneDriveGraphClient
import com.travellog.app.domain.DiaryDateMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.MessageDigest

data class FolderFileEntry(
    val fileRef: String,
    val fileName: String,
    val storageType: String,
    val lastModifiedEpochMs: Long,
    val webUrl: String? = null
)

data class ResolvedDayDiary(
    val link: DiaryLinkEntity?,
    val isMatchedByDate: Boolean = false,
    val isRenameRecovered: Boolean = false,
    val webUrl: String? = null,
    val errorMessage: String? = null
)

class DiaryRepository(
    private val context: Context,
    private val diaryLinkDao: DiaryLinkDao,
    private val oneDriveClient: OneDriveGraphClient
) {
    fun observeLinksForTrip(tripId: Long): Flow<List<DiaryLinkEntity>> =
        diaryLinkDao.observeLinksForTrip(tripId)

    suspend fun loadDayDiary(trip: TripEntity, localDate: String): ResolvedDayDiary =
        withContext(Dispatchers.IO) {
            if (trip.diaryStorageType == DiaryStorageType.NONE || trip.diaryFolderRef.isNullOrBlank()) {
                return@withContext ResolvedDayDiary(link = null)
            }

            val dayLinks = diaryLinkDao.getLinksForDay(trip.id, localDate)
                .filter { it.storageType == trip.diaryStorageType }

            val activeLink = dayLinks.firstOrNull { it.linkState == DiaryLinkState.LINKED }
            if (activeLink != null) {
                return@withContext resolveExistingLink(trip, activeLink)
            }

            // User explicitly unlinked certain fileRefs — skip those during auto-matching
            val unlinkedRefs = dayLinks
                .filter { it.linkState == DiaryLinkState.UNLINKED }
                .map { it.fileRef }
                .toSet()

            // If user explicitly unlinked everything on this day and hasn't relinked yet,
            // only skip auto-matching for the unlinked refs.
            return@withContext runCatching {
                val files = listFolderFiles(trip)
                val match = files.firstOrNull { entry ->
                    entry.fileRef !in unlinkedRefs && DiaryDateMatcher.matchesDate(entry.fileName, localDate)
                } ?: return@withContext ResolvedDayDiary(link = null)

                val linked = linkFileToDay(
                    trip = trip,
                    localDate = localDate,
                    entry = match,
                    isExplicitlyLinked = false
                )
                ResolvedDayDiary(
                    link = linked,
                    isMatchedByDate = true,
                    webUrl = match.webUrl
                )
            }.getOrElse { err ->
                ResolvedDayDiary(link = null, errorMessage = err.message)
            }
        }

    private suspend fun resolveExistingLink(
        trip: TripEntity,
        link: DiaryLinkEntity
    ): ResolvedDayDiary {
        if (link.storageType == DiaryStorageType.ONEDRIVE) {
            return resolveOneDriveLink(link)
        }
        return resolveSafLink(trip, link)
    }

    private suspend fun resolveOneDriveLink(link: DiaryLinkEntity): ResolvedDayDiary {
        var current = link
        var renamed = false
        var webUrl: String? = null
        var error: String? = null

        try {
            val remoteMeta = oneDriveClient.getItemById(link.fileRef)
            if (remoteMeta == null) {
                return ResolvedDayDiary(
                    link = current,
                    errorMessage = "Diary file was deleted or moved from OneDrive. Tap Relink to choose another file."
                )
            }
            webUrl = remoteMeta.webUrl
            if (remoteMeta.name != current.fileName) {
                current = current.copy(fileName = remoteMeta.name)
                diaryLinkDao.updateLink(current)
                renamed = true
            }
            if (DiaryDateMatcher.isEditableTextFile(current.fileName) &&
                current.syncStatus != DiarySyncStatus.PENDING_UPLOAD
            ) {
                val text = oneDriveClient.downloadTextContent(current.fileRef)
                current = current.copy(
                    cachedContent = text,
                    syncStatus = DiarySyncStatus.SYNCED,
                    lastModifiedEpochMs = System.currentTimeMillis()
                )
                diaryLinkDao.updateLink(current)
            }
        } catch (e: Exception) {
            // Offline: serve cachedContent seamlessly
            if (current.cachedContent == null && DiaryDateMatcher.isEditableTextFile(current.fileName)) {
                error = "Offline and no local cache yet: ${e.message}"
            }
        }
        return ResolvedDayDiary(
            link = current,
            isMatchedByDate = !current.isExplicitlyLinked,
            isRenameRecovered = renamed,
            webUrl = webUrl,
            errorMessage = error
        )
    }

    private suspend fun resolveSafLink(trip: TripEntity, link: DiaryLinkEntity): ResolvedDayDiary {
        val uri = Uri.parse(link.fileRef)
        val doc = DocumentFile.fromSingleUri(context, uri)
        if (doc != null && doc.exists()) {
            val currentName = doc.name ?: link.fileName
            var updated = link
            var renamed = false
            if (currentName != link.fileName) {
                updated = updated.copy(fileName = currentName)
                renamed = true
            }
            val content = if (DiaryDateMatcher.isEditableTextFile(currentName)) {
                readSafText(uri)
            } else null
            updated = updated.copy(
                cachedContent = content ?: updated.cachedContent,
                lastModifiedEpochMs = doc.lastModified()
            )
            diaryLinkDao.updateLink(updated)
            return ResolvedDayDiary(
                link = updated,
                isMatchedByDate = !updated.isExplicitlyLinked,
                isRenameRecovered = renamed
            )
        }

        // File missing at stored URI (commonly happens after external rename on Android SAF!).
        // Attempt rename recovery via inode first, then content fingerprint inside trip's folder.
        val treeUri = trip.diaryFolderRef?.let { Uri.parse(it) }
            ?: return ResolvedDayDiary(link = link, errorMessage = "Folder link missing. Please relink.")
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: return ResolvedDayDiary(link = link, errorMessage = "Cannot access local folder.")

        val candidates = tree.listFiles().filter { it.isFile && DiaryDateMatcher.isSupportedDiaryFile(it.name.orEmpty()) }
        var recoveredDoc: DocumentFile? = null

        if (!link.fileInode.isNullOrBlank()) {
            recoveredDoc = candidates.firstOrNull { cand ->
                readInode(cand.uri) == link.fileInode
            }
        }
        if (recoveredDoc == null && !link.contentFingerprint.isNullOrBlank()) {
            recoveredDoc = candidates.firstOrNull { cand ->
                computeFingerprint(cand.uri) == link.contentFingerprint
            }
        }

        if (recoveredDoc != null) {
            val newName = recoveredDoc.name ?: link.fileName
            val content = if (DiaryDateMatcher.isEditableTextFile(newName)) readSafText(recoveredDoc.uri) else null
            val recovered = link.copy(
                fileRef = recoveredDoc.uri.toString(),
                fileName = newName,
                fileInode = readInode(recoveredDoc.uri) ?: link.fileInode,
                contentFingerprint = computeFingerprint(recoveredDoc.uri) ?: link.contentFingerprint,
                cachedContent = content ?: link.cachedContent,
                lastModifiedEpochMs = recoveredDoc.lastModified()
            )
            diaryLinkDao.updateLink(recovered)
            return ResolvedDayDiary(
                link = recovered,
                isMatchedByDate = !recovered.isExplicitlyLinked,
                isRenameRecovered = true
            )
        }

        return ResolvedDayDiary(
            link = link,
            errorMessage = "Linked file '${link.fileName}' could not be found. Tap Relink to choose another file."
        )
    }

    suspend fun listFolderFiles(trip: TripEntity): List<FolderFileEntry> = withContext(Dispatchers.IO) {
        val folderRef = trip.diaryFolderRef ?: return@withContext emptyList()
        when (trip.diaryStorageType) {
            DiaryStorageType.LOCAL_SAF -> {
                val tree = DocumentFile.fromTreeUri(context, Uri.parse(folderRef))
                    ?: return@withContext emptyList()
                tree.listFiles()
                    .filter { it.isFile && DiaryDateMatcher.isSupportedDiaryFile(it.name.orEmpty()) }
                    .map { doc ->
                        FolderFileEntry(
                            fileRef = doc.uri.toString(),
                            fileName = doc.name ?: "Diary",
                            storageType = DiaryStorageType.LOCAL_SAF,
                            lastModifiedEpochMs = doc.lastModified()
                        )
                    }
                    .sortedBy { it.fileName.lowercase() }
            }
            DiaryStorageType.ONEDRIVE -> {
                oneDriveClient.listChildren(folderRef, foldersOnly = false)
                    .filter { !it.isFolder && DiaryDateMatcher.isSupportedDiaryFile(it.name) }
                    .map { item ->
                        FolderFileEntry(
                            fileRef = item.id,
                            fileName = item.name,
                            storageType = DiaryStorageType.ONEDRIVE,
                            lastModifiedEpochMs = System.currentTimeMillis(),
                            webUrl = item.webUrl
                        )
                    }
            }
            else -> emptyList()
        }
    }

    suspend fun linkFileToDay(
        trip: TripEntity,
        localDate: String,
        entry: FolderFileEntry,
        isExplicitlyLinked: Boolean = true
    ): DiaryLinkEntity = withContext(Dispatchers.IO) {
        val existingDayLinks = diaryLinkDao.getLinksForDay(trip.id, localDate)
        // Demote any old LINKED records on this day so only one primary link is active
        existingDayLinks.filter { it.linkState == DiaryLinkState.LINKED && it.fileRef != entry.fileRef }
            .forEach { old ->
                diaryLinkDao.updateLink(old.copy(linkState = DiaryLinkState.UNLINKED))
            }

        val matchingExisting = existingDayLinks.firstOrNull { it.fileRef == entry.fileRef }
        val inode: String?
        val fingerprint: String?
        val content: String?

        if (entry.storageType == DiaryStorageType.LOCAL_SAF) {
            val uri = Uri.parse(entry.fileRef)
            inode = readInode(uri)
            fingerprint = computeFingerprint(uri)
            content = if (DiaryDateMatcher.isEditableTextFile(entry.fileName)) readSafText(uri) else null
        } else {
            inode = null
            fingerprint = null
            content = if (DiaryDateMatcher.isEditableTextFile(entry.fileName)) {
                runCatching { oneDriveClient.downloadTextContent(entry.fileRef) }.getOrNull()
            } else null
        }

        val linkEntity = DiaryLinkEntity(
            id = matchingExisting?.id ?: 0L,
            tripId = trip.id,
            localDate = localDate,
            storageType = entry.storageType,
            fileRef = entry.fileRef,
            fileName = entry.fileName,
            fileInode = inode,
            contentFingerprint = fingerprint,
            linkState = DiaryLinkState.LINKED,
            isExplicitlyLinked = isExplicitlyLinked,
            cachedContent = content ?: matchingExisting?.cachedContent,
            syncStatus = DiarySyncStatus.SYNCED,
            lastModifiedEpochMs = System.currentTimeMillis()
        )
        val newId = diaryLinkDao.upsertLink(linkEntity)
        linkEntity.copy(id = if (linkEntity.id == 0L) newId else linkEntity.id)
    }

    suspend fun unlinkDay(linkId: Long) = withContext(Dispatchers.IO) {
        val link = diaryLinkDao.getLinkById(linkId) ?: return@withContext
        diaryLinkDao.updateLink(
            link.copy(linkState = DiaryLinkState.UNLINKED)
        )
    }

    suspend fun createNewDayDiary(
        trip: TripEntity,
        localDate: String,
        initialHeader: String
    ): Result<DiaryLinkEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val folderRef = trip.diaryFolderRef ?: error("Choose a diary folder first.")
            val fileName = DiaryDateMatcher.defaultNewDiaryFileName(localDate)
            when (trip.diaryStorageType) {
                DiaryStorageType.LOCAL_SAF -> {
                    val tree = DocumentFile.fromTreeUri(context, Uri.parse(folderRef))
                        ?: error("Cannot access local diary folder.")
                    val existing = tree.findFile(fileName)
                    val doc = existing ?: tree.createFile("text/markdown", fileName)
                        ?: error("Failed to create $fileName in selected folder.")
                    if (existing == null) {
                        writeSafText(doc.uri, initialHeader)
                    }
                    linkFileToDay(
                        trip = trip,
                        localDate = localDate,
                        entry = FolderFileEntry(
                            fileRef = doc.uri.toString(),
                            fileName = doc.name ?: fileName,
                            storageType = DiaryStorageType.LOCAL_SAF,
                            lastModifiedEpochMs = doc.lastModified()
                        ),
                        isExplicitlyLinked = true
                    )
                }
                DiaryStorageType.ONEDRIVE -> {
                    val created = oneDriveClient.createTextFileInFolder(folderRef, fileName, initialHeader)
                    linkFileToDay(
                        trip = trip,
                        localDate = localDate,
                        entry = FolderFileEntry(
                            fileRef = created.id,
                            fileName = created.name,
                            storageType = DiaryStorageType.ONEDRIVE,
                            lastModifiedEpochMs = System.currentTimeMillis(),
                            webUrl = created.webUrl
                        ),
                        isExplicitlyLinked = true
                    )
                }
                else -> error("Choose a diary folder first.")
            }
        }
    }

    suspend fun saveDiaryContent(link: DiaryLinkEntity, newText: String): Result<DiaryLinkEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (link.storageType) {
                    DiaryStorageType.LOCAL_SAF -> {
                        val uri = Uri.parse(link.fileRef)
                        writeSafText(uri, newText)
                        val updated = link.copy(
                            cachedContent = newText,
                            fileInode = readInode(uri) ?: link.fileInode,
                            contentFingerprint = computeFingerprint(uri) ?: link.contentFingerprint,
                            syncStatus = DiarySyncStatus.SYNCED,
                            lastModifiedEpochMs = System.currentTimeMillis()
                        )
                        diaryLinkDao.updateLink(updated)
                        updated
                    }
                    DiaryStorageType.ONEDRIVE -> {
                        val pending = link.copy(
                            cachedContent = newText,
                            syncStatus = DiarySyncStatus.PENDING_UPLOAD,
                            lastModifiedEpochMs = System.currentTimeMillis()
                        )
                        diaryLinkDao.updateLink(pending)
                        try {
                            oneDriveClient.uploadTextContent(link.fileRef, newText)
                            val synced = pending.copy(syncStatus = DiarySyncStatus.SYNCED)
                            diaryLinkDao.updateLink(synced)
                            synced
                        } catch (_: Exception) {
                            // Keep offline edit safely in PENDING_UPLOAD state
                            pending
                        }
                    }
                    else -> error("Unsupported diary storage type")
                }
            }
        }

    suspend fun syncPendingUploads(): Int = withContext(Dispatchers.IO) {
        val pending = diaryLinkDao.getPendingUploads()
        var syncedCount = 0
        for (item in pending) {
            if (item.storageType != DiaryStorageType.ONEDRIVE) continue
            val text = item.cachedContent ?: continue
            val ok = runCatching {
                oneDriveClient.uploadTextContent(item.fileRef, text)
            }.isSuccess
            if (ok) {
                diaryLinkDao.updateLink(item.copy(syncStatus = DiarySyncStatus.SYNCED))
                syncedCount++
            }
        }
        syncedCount
    }

    suspend fun openDocxExternally(activityContext: Context, link: DiaryLinkEntity): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val docxMime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                when (link.storageType) {
                    DiaryStorageType.LOCAL_SAF -> {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(Uri.parse(link.fileRef), docxMime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        }
                        withContext(Dispatchers.Main) {
                            activityContext.startActivity(Intent.createChooser(intent, "Open ${link.fileName}"))
                        }
                    }
                    DiaryStorageType.ONEDRIVE -> {
                        val localFile = oneDriveClient.downloadBinaryToCache(link.fileRef, link.fileName)
                        val contentUri = FileProvider.getUriForFile(
                            activityContext,
                            "${activityContext.packageName}.fileprovider",
                            localFile
                        )
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(contentUri, docxMime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        withContext(Dispatchers.Main) {
                            activityContext.startActivity(Intent.createChooser(intent, "Open ${link.fileName}"))
                        }
                    }
                }
            }
        }

    private fun readSafText(uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
    }.getOrNull()

    private fun writeSafText(uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
            it.write(text)
        } ?: error("Cannot write to file")
    }

    private fun readInode(uri: Uri): String? = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val stat = Os.fstat(pfd.fileDescriptor)
            "${stat.st_dev}:${stat.st_ino}"
        }
    }.getOrNull()

    private fun computeFingerprint(uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(4096)
            val read = input.read(buf)
            if (read <= 0) return@use "empty"
            val digest = MessageDigest.getInstance("SHA-256").digest(buf.copyOf(read))
            digest.joinToString("") { "%02x".format(it) }
        }
    }.getOrNull()
}
