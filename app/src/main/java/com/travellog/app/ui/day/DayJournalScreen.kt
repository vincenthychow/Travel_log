package com.travellog.app.ui.day

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.travellog.app.data.local.CountryEntity
import com.travellog.app.data.local.DiaryLinkEntity
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.data.repository.DayMediaItem
import com.travellog.app.data.repository.DiaryRepository
import com.travellog.app.data.repository.MediaRepository
import com.travellog.app.data.repository.OpenLinkResult
import com.travellog.app.data.repository.PlaceNameResolver
import com.travellog.app.domain.CurrencyConverter
import com.travellog.app.domain.DocxDiaryExporter
import com.travellog.app.domain.RouteClusterer
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.domain.TripExpenseFilter
import com.travellog.app.ui.components.BoardingPassCard
import com.travellog.app.ui.components.BrokenLinkRelinkDialog
import com.travellog.app.ui.components.CategoryBadgeCircle
import com.travellog.app.ui.components.CountryStampChip
import com.travellog.app.ui.components.EditorialRouteCard
import com.travellog.app.ui.components.LINKABLE_DOCUMENT_MIME_TYPES
import com.travellog.app.ui.components.LinkWebUrlDialog
import com.travellog.app.ui.components.LinkedDiaryRow
import com.travellog.app.ui.home.sumInHome
import com.travellog.app.ui.media.MediaViewerDialog
import com.travellog.app.ui.theme.LocalTravelPalette
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayJournalScreen(
    tripWithCountries: TripWithCountries,
    localDate: String,
    dayExpenses: List<ExpenseEntity>,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>,
    today: String = TimezoneClock.todayLocalDate(),
    mediaRepository: MediaRepository,
    diaryRepository: DiaryRepository,
    placeNameResolver: PlaceNameResolver,
    dayThumbnailUri: String? = null,
    onSetDayThumbnail: (String) -> Unit = {},
    onClearThumbnailByUri: (String) -> Unit = {},
    onBack: () -> Unit,
    onNavigateToDay: (String) -> Unit,
    onUpdateDayCountries: (List<String>) -> Unit = {},
    onAddExpense: () -> Unit,
    onEditExpense: (ExpenseEntity) -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val p = LocalTravelPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip = tripWithCountries.trip
    val canInputExpense = remember(trip.startDate, trip.endDate, today) {
        TripExpenseFilter.canInputExpense(trip.startDate, trip.endDate, today)
    }
    val dayCountries = remember(tripWithCountries, localDate) {
        tripWithCountries.countriesForDay(localDate)
    }

    val allDays = remember(trip.startDate, trip.endDate) {
        TimezoneClock.tripDaysBetween(trip.startDate, trip.endDate)
    }
    val dayIdx = allDays.indexOf(localDate).coerceAtLeast(0)
    val prevDay = allDays.getOrNull(dayIdx - 1)
    val nextDay = allDays.getOrNull(dayIdx + 1)

    var selectedTab by remember { mutableIntStateOf(0) }

    // Diary & Cloud Links state
    var diaryText by remember(trip.id, localDate) { mutableStateOf("") }
    var diaryLoaded by remember(trip.id, localDate) { mutableStateOf(false) }
    var diaryDirty by remember(trip.id, localDate) { mutableStateOf(false) }
    var diarySaving by remember(trip.id, localDate) { mutableStateOf(false) }
    var exportingDocx by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var urlEditTarget by remember { mutableStateOf<DiaryLinkEntity?>(null) }
    var relinkingTarget by remember { mutableStateOf<DiaryLinkEntity?>(null) }
    var brokenLinkPrompt by remember { mutableStateOf<Pair<DiaryLinkEntity, String>?>(null) }

    val dayLinks by diaryRepository.observeLinksForDay(trip.id, localDate)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(trip.id, localDate) {
        diaryLoaded = false
        val existing = diaryRepository.getDiaryForDay(trip.id, localDate)
        diaryText = existing?.content.orEmpty()
        diaryDirty = false
        diaryLoaded = true
    }

    LaunchedEffect(diaryText, diaryLoaded, diaryDirty) {
        if (!diaryLoaded || !diaryDirty) return@LaunchedEffect
        delay(800L)
        diarySaving = true
        diaryRepository.saveDiary(trip.id, localDate, diaryText)
        diaryDirty = false
        diarySaving = false
    }

    val exportDayDocxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DocxDiaryExporter.DOCX_MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            scope.launch {
                exportingDocx = true
                if (diaryDirty) {
                    diaryRepository.saveDiary(trip.id, localDate, diaryText)
                    diaryDirty = false
                }
                val doc = DocxDiaryExporter.buildSingleDayDocument(
                    tripWithCountries = tripWithCountries,
                    dayNumber = dayIdx + 1,
                    isoDate = localDate,
                    diaryText = diaryText,
                    dayExpenses = dayExpenses,
                    homeCurrencyCode = homeCurrencyCode,
                    usdRates = usdRates
                )
                diaryRepository.exportDocxToUri(uri, doc)
                    .onSuccess {
                        onShowMessage("Exported Day ${(dayIdx + 1).toString().padStart(2, '0')} diary (.docx)")
                    }
                    .onFailure { err ->
                        onShowMessage("Export failed: ${err.message ?: "Unable to write file"}")
                    }
                exportingDocx = false
            }
        }
    }

    val linkDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val replacingId = relinkingTarget?.id
        relinkingTarget = null
        if (uri != null) {
            scope.launch {
                val saved = diaryRepository.linkSafDocument(
                    tripId = trip.id,
                    dayDate = localDate,
                    uri = uri,
                    replacingLinkId = replacingId
                )
                val action = if (replacingId != null) "Re-linked" else "Linked"
                onShowMessage("$action \"${saved.displayName}\"")
            }
        }
    }

    // Media state
    var hasMediaPerm by remember { mutableStateOf(mediaRepository.hasMediaPermission()) }
    var cameraOnly by remember { mutableStateOf(true) }
    var mediaItems by remember { mutableStateOf<List<DayMediaItem>>(emptyList()) }
    var mediaLoading by remember { mutableStateOf(false) }
    var importingMedia by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    val importedMedia by mediaRepository.observeImportedMedia()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val mediaPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasMediaPerm = mediaRepository.hasMediaPermission()
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                importingMedia = true
                val report = mediaRepository.importMediaUris(
                    uris = uris,
                    tripId = trip.id,
                    tripStartDate = trip.startDate,
                    tripEndDate = trip.endDate,
                    fallbackDate = localDate
                )
                importingMedia = false
                mediaItems = mediaRepository.getMediaForDay(localDate, cameraOnly = cameraOnly)
                val msg = buildString {
                    append("Imported ${report.importedCount} item(s)")
                    if (report.autoSortedByExifCount > 0) {
                        append(" · ${report.autoSortedByExifCount} sorted by EXIF")
                    }
                    if (report.geotaggedCount > 0) {
                        append(" · ${report.geotaggedCount} geotagged")
                    }
                    if (report.failedCount > 0) {
                        append(" · ${report.failedCount} failed")
                    }
                }
                onShowMessage(msg)
            }
        }
    }

    LaunchedEffect(localDate, hasMediaPerm, cameraOnly, importedMedia) {
        mediaLoading = true
        mediaItems = mediaRepository.getMediaForDay(localDate, cameraOnly = cameraOnly)
        mediaLoading = false
    }

    val dayStops = remember(mediaItems) {
        RouteClusterer.clusterStops(mediaItems.mapNotNull { it.toGeotaggedOrNull() })
    }

    Scaffold(
        containerColor = p.paperBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.paperBase),
                navigationIcon = {
                    IconButton(onClick = {
                        if (diaryDirty) {
                            scope.launch {
                                diaryRepository.saveDiary(trip.id, localDate, diaryText)
                                diaryDirty = false
                                onBack()
                            }
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Day ${(dayIdx + 1).toString().padStart(2, '0')} · ${TimezoneClock.formatStampDate(localDate)}",
                            style = MaterialTheme.typography.titleLarge,
                            color = p.inkPrimary
                        )
                        Text(
                            text = TimezoneClock.formatFullDate(localDate),
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                    }
                },
                actions = {
                    IconButton(
                        enabled = prevDay != null,
                        onClick = {
                            prevDay?.let { target ->
                                if (diaryDirty) {
                                    scope.launch {
                                        diaryRepository.saveDiary(trip.id, localDate, diaryText)
                                        diaryDirty = false
                                        onNavigateToDay(target)
                                    }
                                } else {
                                    onNavigateToDay(target)
                                }
                            }
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = "Previous Day",
                            tint = if (prevDay != null) p.inkPrimary else p.inkMuted.copy(alpha = 0.3f)
                        )
                    }
                    IconButton(
                        enabled = nextDay != null,
                        onClick = {
                            nextDay?.let { target ->
                                if (diaryDirty) {
                                    scope.launch {
                                        diaryRepository.saveDiary(trip.id, localDate, diaryText)
                                        diaryDirty = false
                                        onNavigateToDay(target)
                                    }
                                } else {
                                    onNavigateToDay(target)
                                }
                            }
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "Next Day",
                            tint = if (nextDay != null) p.inkPrimary else p.inkMuted.copy(alpha = 0.3f)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val expenseTabTitle = if (dayExpenses.isEmpty()) "Expenses" else "Expenses (${dayExpenses.size})"
            val diaryTabTitle = if (dayLinks.isEmpty()) "Diary" else "Diary (${dayLinks.size})"
            val mediaTabTitle = if (mediaItems.isEmpty()) "Photos" else "Photos (${mediaItems.size})"

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = p.paperBase,
                contentColor = p.terracotta,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = p.terracotta
                    )
                }
            ) {
                listOf(expenseTabTitle, diaryTabTitle, mediaTabTitle).forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selectedTab == idx) p.terracotta else p.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> ExpensesDayTab(
                    tripCountries = tripWithCountries.orderedCountries,
                    selectedDayCountries = dayCountries,
                    tripStartDate = trip.startDate,
                    tripEndDate = trip.endDate,
                    today = today,
                    canInputExpense = canInputExpense,
                    dayExpenses = dayExpenses,
                    homeCurrencyCode = homeCurrencyCode,
                    usdRates = usdRates,
                    onUpdateDayCountries = onUpdateDayCountries,
                    onAddExpense = onAddExpense,
                    onEditExpense = onEditExpense
                )
                1 -> DiaryDayTab(
                    diaryText = diaryText,
                    diaryLoaded = diaryLoaded,
                    diaryDirty = diaryDirty,
                    diarySaving = diarySaving,
                    exportingDocx = exportingDocx,
                    dayLinks = dayLinks,
                    onDiaryChange = {
                        diaryText = it
                        diaryDirty = true
                    },
                    onSaveNow = {
                        scope.launch {
                            diarySaving = true
                            diaryRepository.saveDiary(trip.id, localDate, diaryText)
                            diaryDirty = false
                            diarySaving = false
                            onShowMessage("Diary saved")
                        }
                    },
                    onExportDocx = {
                        val fileName = DocxDiaryExporter.suggestedFileName(
                            tripTitle = trip.name,
                            dayDate = localDate
                        )
                        exportDayDocxLauncher.launch(fileName)
                    },
                    onLinkFile = {
                        relinkingTarget = null
                        linkDocLauncher.launch(LINKABLE_DOCUMENT_MIME_TYPES)
                    },
                    onLinkUrl = {
                        urlEditTarget = null
                        showUrlDialog = true
                    },
                    onOpenLink = { link ->
                        scope.launch {
                            when (val res = diaryRepository.openDiaryLink(context, link)) {
                                OpenLinkResult.Opened -> Unit
                                is OpenLinkResult.BrokenLink -> brokenLinkPrompt = link to res.reason
                                is OpenLinkResult.NoAppInstalled -> onShowMessage(res.message)
                            }
                        }
                    },
                    onUnlink = { link ->
                        scope.launch {
                            diaryRepository.deleteLink(link.id)
                            onShowMessage("Removed \"${link.displayName}\"")
                        }
                    }
                )
                else -> MediaAndMapDayTab(
                    hasMediaPerm = hasMediaPerm,
                    cameraOnly = cameraOnly,
                    mediaLoading = mediaLoading,
                    importingMedia = importingMedia,
                    mediaItems = mediaItems,
                    dayStops = dayStops,
                    placeNameResolver = placeNameResolver,
                    onRequestPermission = {
                        mediaPermLauncher.launch(mediaRepository.requiredMediaPermissions())
                    },
                    onImportPhotos = {
                        importLauncher.launch(arrayOf("image/*", "video/*"))
                    },
                    onToggleCameraOnly = { cameraOnly = it },
                    onOpenMedia = { idx -> viewerIndex = idx }
                )
            }
        }
    }

    viewerIndex?.let { startIdx ->
        MediaViewerDialog(
            items = mediaItems,
            initialIndex = startIdx,
            currentDayThumbnailUri = dayThumbnailUri,
            onSetAsDayThumbnail = { uri ->
                onSetDayThumbnail(uri)
                onShowMessage("Day thumbnail updated")
            },
            onDeleteImported = { importedId ->
                scope.launch {
                    val deletedUri = mediaRepository.deleteImportedMedia(importedId)
                    if (deletedUri != null) {
                        onClearThumbnailByUri(deletedUri)
                    }
                    mediaItems = mediaRepository.getMediaForDay(localDate, cameraOnly = cameraOnly)
                    onShowMessage("Imported item removed")
                }
            },
            onDismiss = { viewerIndex = null }
        )
    }

    if (showUrlDialog) {
        val editing = urlEditTarget
        LinkWebUrlDialog(
            initialLabel = editing?.displayName.orEmpty(),
            initialUrl = editing?.uriString.orEmpty(),
            title = if (editing != null) "Edit Cloud Share URL" else "Link Cloud Share URL",
            onDismiss = {
                showUrlDialog = false
                urlEditTarget = null
            },
            onSave = { label, url ->
                showUrlDialog = false
                urlEditTarget = null
                scope.launch {
                    val saved = diaryRepository.linkWebUrl(
                        tripId = trip.id,
                        dayDate = localDate,
                        label = label,
                        rawUrl = url,
                        replacingLinkId = editing?.id
                    )
                    onShowMessage(if (editing != null) "Updated \"${saved.displayName}\"" else "Linked \"${saved.displayName}\"")
                }
            }
        )
    }

    brokenLinkPrompt?.let { (brokenLink, reason) ->
        BrokenLinkRelinkDialog(
            link = brokenLink,
            reason = reason,
            onRelink = {
                brokenLinkPrompt = null
                if (brokenLink.isWebUrl) {
                    urlEditTarget = brokenLink
                    showUrlDialog = true
                } else {
                    relinkingTarget = brokenLink
                    linkDocLauncher.launch(LINKABLE_DOCUMENT_MIME_TYPES)
                }
            },
            onRemove = {
                brokenLinkPrompt = null
                scope.launch {
                    diaryRepository.deleteLink(brokenLink.id)
                    onShowMessage("Removed \"${brokenLink.displayName}\"")
                }
            },
            onDismiss = { brokenLinkPrompt = null }
        )
    }
}

@Composable
private fun DiaryDayTab(
    diaryText: String,
    diaryLoaded: Boolean,
    diaryDirty: Boolean,
    diarySaving: Boolean,
    exportingDocx: Boolean,
    dayLinks: List<DiaryLinkEntity>,
    onDiaryChange: (String) -> Unit,
    onSaveNow: () -> Unit,
    onExportDocx: () -> Unit,
    onLinkFile: () -> Unit,
    onLinkUrl: () -> Unit,
    onOpenLink: (DiaryLinkEntity) -> Unit,
    onUnlink: (DiaryLinkEntity) -> Unit
) {
    val p = LocalTravelPalette.current
    val statusText = when {
        !diaryLoaded -> "Loading..."
        diarySaving -> "Saving..."
        diaryDirty -> "Unsaved changes"
        diaryText.isNotBlank() -> "Saved locally"
        else -> "Auto-saves as you write"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "diary_editor_card") {
            BoardingPassCard(showTopAccent = true) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Book,
                                contentDescription = null,
                                tint = p.terracotta,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "DAILY DIARY",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = p.inkMuted
                            )
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (diaryDirty) p.terracotta else p.inkMuted
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = diaryText,
                        onValueChange = onDiaryChange,
                        enabled = diaryLoaded,
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 6,
                        maxLines = 14,
                        placeholder = {
                            Text(
                                "Write today's highlights, favorite places, food notes, or travel reflections...",
                                color = p.inkMuted.copy(alpha = 0.7f)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.terracotta,
                            unfocusedBorderColor = p.hairline,
                            focusedContainerColor = p.paperBase,
                            unfocusedContainerColor = p.paperBase
                        )
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            enabled = diaryLoaded && !diarySaving && diaryDirty,
                            onClick = onSaveNow
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Save,
                                contentDescription = null,
                                tint = if (diaryDirty) p.terracotta else p.inkMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (diarySaving) "Saving..." else "Save Now",
                                color = if (diaryDirty) p.terracotta else p.inkMuted
                            )
                        }
                    }
                }
            }
        }

        item(key = "docx_export_and_link_card") {
            BoardingPassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "EXPORT & CLOUD DRIVE LINKING",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = p.inkMuted
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Save this day's diary & expenses as a formatted Word (.docx) file to Google Drive, OneDrive, or device storage — or link an existing document.",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkMuted
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onExportDocx,
                        enabled = !exportingDocx && diaryLoaded,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                        shape = RoundedCornerShape(50)
                    ) {
                        if (exportingDocx) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Exporting...", color = Color.White)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export Day (.docx)", color = Color.White)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onLinkFile,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = p.terracotta,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Link File", color = p.terracotta, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onLinkUrl,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                tint = p.olive,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Link URL", color = p.olive, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (dayLinks.isNotEmpty()) {
            item(key = "linked_docs_header") {
                Text(
                    text = "LINKED DOCUMENTS (${dayLinks.size})",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = p.inkMuted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(dayLinks, key = { "link_${it.id}" }) { link ->
                LinkedDiaryRow(
                    link = link,
                    showDayScope = false,
                    onOpen = { onOpenLink(link) },
                    onUnlink = { onUnlink(link) }
                )
            }
        } else {
            item(key = "no_links_hint") {
                Text(
                    text = "No documents linked to this day yet. Link .docx, .pdf, .txt, .md, Google Docs, or paste a share link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpensesDayTab(
    tripCountries: List<CountryEntity>,
    selectedDayCountries: List<CountryEntity>,
    tripStartDate: String,
    tripEndDate: String,
    today: String,
    canInputExpense: Boolean,
    dayExpenses: List<ExpenseEntity>,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>,
    onUpdateDayCountries: (List<String>) -> Unit,
    onAddExpense: () -> Unit,
    onEditExpense: (ExpenseEntity) -> Unit
) {
    val p = LocalTravelPalette.current
    val dayHomeTotal = remember(dayExpenses, homeCurrencyCode, usdRates) {
        sumInHome(dayExpenses, homeCurrencyCode, usdRates)
    }
    val localTotals = remember(dayExpenses) {
        dayExpenses.groupBy { it.currencyCode }.mapValues { (_, list) -> list.sumOf { it.amount } }
    }
    var dayCountryMenuOpen by remember { mutableStateOf(false) }
    val selectedCodes = remember(selectedDayCountries) { selectedDayCountries.map { it.code } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (tripCountries.isNotEmpty()) {
            item(key = "day_countries") {
                BoardingPassCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = p.terracotta,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "COUNTRIES/REGIONS FOR THIS DAY (OPTIONAL)",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.inkMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Box {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(p.paperInset)
                                    .border(1.dp, p.hairline, RoundedCornerShape(10.dp))
                                    .clickable { dayCountryMenuOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (selectedDayCountries.isEmpty()) {
                                        "All trip countries/regions (optional)"
                                    } else {
                                        selectedDayCountries.joinToString(", ") { "${it.flagEmoji} ${it.name}" }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selectedDayCountries.isEmpty()) p.inkMuted else p.inkPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDropDown,
                                    contentDescription = "Select countries/regions for this day",
                                    tint = p.inkMuted
                                )
                            }

                            DropdownMenu(
                                expanded = dayCountryMenuOpen,
                                onDismissRequest = { dayCountryMenuOpen = false }
                            ) {
                                tripCountries.forEach { country ->
                                    val isSelected = country.code in selectedCodes
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = null,
                                                colors = CheckboxDefaults.colors(checkedColor = p.terracotta)
                                            )
                                        },
                                        text = {
                                            Text("${country.flagEmoji}  ${country.name} (${country.currencyCode})")
                                        },
                                        onClick = {
                                            val updated = if (isSelected) {
                                                selectedCodes.filterNot { it == country.code }
                                            } else {
                                                selectedCodes + country.code
                                            }
                                            onUpdateDayCountries(updated)
                                        }
                                    )
                                }
                                HorizontalDivider(color = p.hairline)
                                if (selectedCodes.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Clear selection", color = p.inkMuted) },
                                        onClick = {
                                            onUpdateDayCountries(emptyList())
                                            dayCountryMenuOpen = false
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Done", color = p.terracotta, fontWeight = FontWeight.SemiBold) },
                                    onClick = { dayCountryMenuOpen = false }
                                )
                            }
                        }

                        if (selectedDayCountries.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                selectedDayCountries.forEach { country ->
                                    CountryStampChip(
                                        country = country,
                                        onRemove = {
                                            onUpdateDayCountries(selectedCodes.filterNot { it == country.code })
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "day_total") {
            BoardingPassCard(showTopAccent = true) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "DAY SPENDING ($homeCurrencyCode)",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.inkMuted
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = CurrencyConverter.formatAmount(dayHomeTotal, homeCurrencyCode),
                        style = MaterialTheme.typography.headlineMedium,
                        color = p.inkPrimary
                    )
                    if (localTotals.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            localTotals.forEach { (code, amt) ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(p.paperInset)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = CurrencyConverter.formatAmount(amt, code, includeCode = true),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = p.inkPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (dayExpenses.isEmpty()) {
            item(key = "no_expenses") {
                BoardingPassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No expenses recorded for this day", style = MaterialTheme.typography.titleMedium, color = p.inkPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        val emptyHint = when {
                            canInputExpense -> "Tap below to log an expense with frozen destination time."
                            today < tripStartDate -> "This trip hasn't started yet. Expense input opens on ${TimezoneClock.formatMediumDate(tripStartDate)}."
                            else -> "This trip has ended. Expense input is closed."
                        }
                        Text(
                            emptyHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                    }
                }
            }
        } else {
            items(dayExpenses, key = { it.id }) { exp ->
                val homeAmt = CurrencyConverter.expenseHomeAmount(
                    amount = exp.amount,
                    currencyCode = exp.currencyCode,
                    savedRateToHome = exp.rateToHomeCurrency,
                    savedHomeCurrencyCode = exp.homeCurrencyCode,
                    displayHomeCurrencyCode = homeCurrencyCode,
                    usdRates = usdRates
                )
                BoardingPassCard(onClick = if (canInputExpense) ({ onEditExpense(exp) }) else null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryBadgeCircle(categoryKey = exp.category)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = exp.purpose,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = p.inkPrimary
                            )
                            Text(
                                text = "${exp.localTime} · UTC${exp.capturedUtcOffset}",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.inkMuted
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = CurrencyConverter.formatAmount(exp.amount, exp.currencyCode),
                                style = MaterialTheme.typography.titleMedium,
                                color = p.inkPrimary
                            )
                            if (exp.currencyCode != homeCurrencyCode) {
                                Text(
                                    text = "≈ ${CurrencyConverter.formatAmount(homeAmt, homeCurrencyCode)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.inkMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        if (canInputExpense) {
            item(key = "add_expense_btn") {
                Button(
                    onClick = onAddExpense,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Expense for This Day", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun MediaAndMapDayTab(
    hasMediaPerm: Boolean,
    cameraOnly: Boolean,
    mediaLoading: Boolean,
    importingMedia: Boolean,
    mediaItems: List<DayMediaItem>,
    dayStops: List<com.travellog.app.domain.RouteStop>,
    placeNameResolver: PlaceNameResolver,
    onRequestPermission: () -> Unit,
    onImportPhotos: () -> Unit,
    onToggleCameraOnly: (Boolean) -> Unit,
    onOpenMedia: (Int) -> Unit
) {
    val p = LocalTravelPalette.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasMediaPerm && mediaItems.isEmpty()) {
            item(key = "perm_card") {
                BoardingPassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = p.terracotta, modifier = Modifier.size(36.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Link Camera Photos & Videos", style = MaterialTheme.typography.titleMedium, color = p.inkPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Grant gallery access to auto-display photos taken on this day, or import photos directly with EXIF timestamp & GPS sorting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onRequestPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text("Grant Access", color = Color.White)
                            }
                            TextButton(
                                enabled = !importingMedia,
                                onClick = onImportPhotos
                            ) {
                                if (importingMedia) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = p.terracotta, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text("Import Photos", color = p.terracotta)
                            }
                        }
                    }
                }
            }
            return@LazyColumn
        }

        if (!hasMediaPerm && mediaItems.isNotEmpty()) {
            item(key = "compact_perm_banner") {
                BoardingPassCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = p.terracotta, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Link Camera Roll to also show device photos from this day.",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.inkMuted
                            )
                        }
                        TextButton(onClick = onRequestPermission) {
                            Text("Allow", color = p.terracotta)
                        }
                    }
                }
            }
        }

        item(key = "album_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (cameraOnly) "Camera Album (DCIM)" else "All Device Albums",
                        style = MaterialTheme.typography.titleSmall,
                        color = p.inkPrimary
                    )
                    TextButton(
                        enabled = !importingMedia,
                        onClick = onImportPhotos
                    ) {
                        if (importingMedia) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = p.terracotta,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Importing...", color = p.terracotta, style = MaterialTheme.typography.labelLarge)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.FileUpload,
                                contentDescription = null,
                                tint = p.terracotta,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Import Photos", color = p.terracotta, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (hasMediaPerm) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = cameraOnly,
                            onClick = { onToggleCameraOnly(true) },
                            label = { Text("Camera") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = p.terracottaSoft,
                                selectedLabelColor = p.terracotta
                            )
                        )
                        FilterChip(
                            selected = !cameraOnly,
                            onClick = { onToggleCameraOnly(false) },
                            label = { Text("All Albums") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = p.terracottaSoft,
                                selectedLabelColor = p.terracotta
                            )
                        )
                    }
                }
            }
        }

        if (dayStops.isNotEmpty()) {
            item(key = "day_route_text") {
                EditorialRouteCard(
                    title = "Day Route",
                    subtitle = "From today's geotagged photos",
                    stops = dayStops,
                    placeNameResolver = placeNameResolver
                )
            }
        }

        if (mediaLoading) {
            item(key = "loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = p.terracotta)
                }
            }
        } else if (mediaItems.isEmpty()) {
            item(key = "empty_media") {
                BoardingPassCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No photos or videos found for this day", style = MaterialTheme.typography.titleMedium, color = p.inkPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (cameraOnly) "Try switching to 'All Albums' if items are in another folder." else "Capture photos or videos on this date to see them here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                    }
                }
            }
        } else {
            if (mediaItems.size >= 3) {
                item(key = "bento_collage") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MediaThumbTile(
                            item = mediaItems[0],
                            onClick = { onOpenMedia(0) },
                            modifier = Modifier
                                .weight(2f)
                                .fillMaxSize()
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MediaThumbTile(
                                item = mediaItems[1],
                                onClick = { onOpenMedia(1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                            MediaThumbTile(
                                item = mediaItems[2],
                                onClick = { onOpenMedia(2) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }

            val remainingOffset = if (mediaItems.size >= 3) 3 else 0
            val gridRows = mediaItems.drop(remainingOffset).chunked(3)
            items(gridRows.size) { rowIdx ->
                val rowItems = gridRows[rowIdx]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEachIndexed { colIdx, item ->
                        val flatIndex = remainingOffset + rowIdx * 3 + colIdx
                        MediaThumbTile(
                            item = item,
                            onClick = { onOpenMedia(flatIndex) },
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                        )
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaThumbTile(
    item: DayMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalTravelPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, p.hairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = Uri.parse(item.contentUri),
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (item.isVideo) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.70f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Video",
                    tint = p.brass,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = formatDuration(item.durationMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color.White
                )
            }
        }
        if (item.hasLocation) {
            Icon(
                imageVector = Icons.Outlined.LocationOn,
                contentDescription = "Has GPS",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(14.dp)
            )
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}
