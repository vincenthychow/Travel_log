package com.travellog.app.ui.day

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.documentfile.provider.DocumentFile
import coil.compose.AsyncImage
import com.travellog.app.data.local.AppSettings
import com.travellog.app.data.local.DiaryLinkEntity
import com.travellog.app.data.local.DiaryStorageType
import com.travellog.app.data.local.DiarySyncStatus
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.data.remote.OneDriveGraphClient
import com.travellog.app.data.repository.DayMediaItem
import com.travellog.app.data.repository.DiaryRepository
import com.travellog.app.data.repository.FolderFileEntry
import com.travellog.app.data.repository.MediaRepository
import com.travellog.app.data.repository.ResolvedDayDiary
import com.travellog.app.domain.CurrencyConverter
import com.travellog.app.domain.DiaryDateMatcher
import com.travellog.app.domain.RouteClusterer
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.ui.components.BoardingPassCard
import com.travellog.app.ui.components.CategoryBadgeCircle
import com.travellog.app.ui.components.EditorialRouteMapCard
import com.travellog.app.ui.components.OneDriveFolderDialog
import com.travellog.app.ui.diary.DiaryEditorDialog
import com.travellog.app.ui.diary.SimpleMarkdownReader
import com.travellog.app.ui.home.sumInHome
import com.travellog.app.ui.media.MediaViewerDialog
import com.travellog.app.ui.theme.LocalTravelPalette
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DayJournalScreen(
    tripWithCountries: TripWithCountries,
    localDate: String,
    dayExpenses: List<ExpenseEntity>,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>,
    settings: AppSettings,
    mediaRepository: MediaRepository,
    diaryRepository: DiaryRepository,
    oneDriveClient: OneDriveGraphClient,
    onBack: () -> Unit,
    onNavigateToDay: (String) -> Unit,
    onAddExpense: () -> Unit,
    onEditExpense: (ExpenseEntity) -> Unit,
    onUpdateDiaryFolder: (storageType: String, folderRef: String, displayName: String) -> Unit,
    onOpenSettingsForOneDrive: () -> Unit
) {
    val context = LocalContext.current
    val p = LocalTravelPalette.current
    val scope = rememberCoroutineScope()
    val trip = tripWithCountries.trip

    val allDays = remember(trip.startDate, trip.endDate) {
        TimezoneClock.tripDaysBetween(trip.startDate, trip.endDate)
    }
    val dayIdx = allDays.indexOf(localDate).coerceAtLeast(0)
    val prevDay = allDays.getOrNull(dayIdx - 1)
    val nextDay = allDays.getOrNull(dayIdx + 1)

    var selectedTab by remember { mutableIntStateOf(0) }

    // Media state
    var hasMediaPerm by remember { mutableStateOf(mediaRepository.hasMediaPermission()) }
    var cameraOnly by remember { mutableStateOf(true) }
    var mediaItems by remember { mutableStateOf<List<DayMediaItem>>(emptyList()) }
    var mediaLoading by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasMediaPerm = mediaRepository.hasMediaPermission()
    }

    LaunchedEffect(localDate, hasMediaPerm, cameraOnly) {
        if (hasMediaPerm) {
            mediaLoading = true
            mediaItems = mediaRepository.getMediaForDay(localDate, cameraOnly = cameraOnly)
            mediaLoading = false
        }
    }

    // Diary state
    var diaryLoading by remember { mutableStateOf(false) }
    var resolvedDiary by remember { mutableStateOf(ResolvedDayDiary(null)) }
    var diaryEditorMode by remember { mutableStateOf<Pair<DiaryLinkEntity, Boolean>?>(null) }
    var diarySaving by remember { mutableStateOf(false) }
    var showRelinkPicker by remember { mutableStateOf(false) }
    var folderFiles by remember { mutableStateOf<List<FolderFileEntry>>(emptyList()) }
    var folderFilesLoading by remember { mutableStateOf(false) }
    var showOneDrivePicker by remember { mutableStateOf(false) }
    var diaryActionMessage by remember { mutableStateOf<String?>(null) }

    val safFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val display = DocumentFile.fromTreeUri(context, uri)?.name ?: "Local Folder"
            onUpdateDiaryFolder(DiaryStorageType.LOCAL_SAF, uri.toString(), display)
        }
    }

    LaunchedEffect(trip.id, localDate, trip.diaryStorageType, trip.diaryFolderRef) {
        diaryLoading = true
        diaryActionMessage = null
        resolvedDiary = diaryRepository.loadDayDiary(trip, localDate)
        diaryLoading = false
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
                    IconButton(onClick = onBack) {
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
                        onClick = { prevDay?.let(onNavigateToDay) }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = "Previous Day",
                            tint = if (prevDay != null) p.inkPrimary else p.inkMuted.copy(alpha = 0.3f)
                        )
                    }
                    IconButton(
                        enabled = nextDay != null,
                        onClick = { nextDay?.let(onNavigateToDay) }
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
            val mediaTabTitle = if (mediaItems.isEmpty()) "Photos" else "Photos (${mediaItems.size})"
            val expenseTabTitle = if (dayExpenses.isEmpty()) "Expenses" else "Expenses (${dayExpenses.size})"
            val diaryTabTitle = if (resolvedDiary.link != null) "Diary ●" else "Diary"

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
                listOf(expenseTabTitle, mediaTabTitle, diaryTabTitle).forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selectedTab == idx) p.terracotta else p.inkMuted
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> ExpensesDayTab(
                    dayExpenses = dayExpenses,
                    homeCurrencyCode = homeCurrencyCode,
                    usdRates = usdRates,
                    onAddExpense = onAddExpense,
                    onEditExpense = onEditExpense
                )
                1 -> MediaAndMapDayTab(
                    hasMediaPerm = hasMediaPerm,
                    cameraOnly = cameraOnly,
                    mediaLoading = mediaLoading,
                    mediaItems = mediaItems,
                    dayStops = dayStops,
                    onRequestPermission = {
                        mediaPermLauncher.launch(mediaRepository.requiredMediaPermissions())
                    },
                    onToggleCameraOnly = { cameraOnly = it },
                    onOpenMedia = { idx -> viewerIndex = idx }
                )
                2 -> DiaryDayTab(
                    trip = trip,
                    localDate = localDate,
                    settings = settings,
                    diaryLoading = diaryLoading,
                    resolvedDiary = resolvedDiary,
                    actionMessage = diaryActionMessage,
                    onPickLocalFolder = { safFolderLauncher.launch(null) },
                    onPickOneDriveFolder = {
                        if (settings.isOneDriveSignedIn) showOneDrivePicker = true
                        else onOpenSettingsForOneDrive()
                    },
                    onOpenEditor = { link, editMode -> diaryEditorMode = link to editMode },
                    onOpenDocx = { link ->
                        scope.launch {
                            diaryRepository.openDocxExternally(context, link).onFailure {
                                diaryActionMessage = it.message ?: "No app found to open .docx"
                            }
                        }
                    },
                    onCreateNewDiary = {
                        scope.launch {
                            diaryLoading = true
                            val header = "# ${TimezoneClock.formatFullDate(localDate)}\n\n"
                            diaryRepository.createNewDayDiary(trip, localDate, header)
                                .onSuccess { created ->
                                    resolvedDiary = ResolvedDayDiary(created)
                                    diaryEditorMode = created to true
                                }
                                .onFailure {
                                    diaryActionMessage = it.message ?: "Could not create diary file"
                                }
                            diaryLoading = false
                        }
                    },
                    onOpenRelink = {
                        showRelinkPicker = true
                        scope.launch {
                            folderFilesLoading = true
                            folderFiles = runCatching { diaryRepository.listFolderFiles(trip) }
                                .getOrElse {
                                    diaryActionMessage = it.message
                                    emptyList()
                                }
                            folderFilesLoading = false
                        }
                    },
                    onUnlink = { link ->
                        scope.launch {
                            diaryRepository.unlinkDay(link.id)
                            resolvedDiary = ResolvedDayDiary(null)
                            diaryActionMessage = "Diary unlinked from this day (your file was kept safely)."
                        }
                    },
                    onSyncPending = {
                        scope.launch {
                            diaryLoading = true
                            diaryRepository.syncPendingUploads()
                            resolvedDiary = diaryRepository.loadDayDiary(trip, localDate)
                            diaryLoading = false
                        }
                    }
                )
            }
        }
    }

    viewerIndex?.let { startIdx ->
        MediaViewerDialog(
            items = mediaItems,
            initialIndex = startIdx,
            onDismiss = { viewerIndex = null }
        )
    }

    diaryEditorMode?.let { (link, editMode) ->
        DiaryEditorDialog(
            link = link,
            initialEditMode = editMode,
            saving = diarySaving,
            onSave = { newText ->
                scope.launch {
                    diarySaving = true
                    diaryRepository.saveDiaryContent(link, newText)
                        .onSuccess { saved ->
                            resolvedDiary = resolvedDiary.copy(link = saved)
                            diaryEditorMode = saved to false
                        }
                        .onFailure {
                            diaryActionMessage = it.message ?: "Failed to save diary"
                        }
                    diarySaving = false
                }
            },
            onDismiss = { diaryEditorMode = null }
        )
    }

    if (showRelinkPicker) {
        AlertDialog(
            onDismissRequest = { showRelinkPicker = false },
            title = { Text("Link Day to a Diary File") },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 340.dp)
                ) {
                    when {
                        folderFilesLoading -> {
                            CircularProgressIndicator(
                                color = p.terracotta,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        folderFiles.isEmpty() -> {
                            Text(
                                text = "No .md, .txt, or .docx files found in the selected folder.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = p.inkMuted
                            )
                        }
                        else -> {
                            LazyColumn {
                                items(folderFiles, key = { it.fileRef }) { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                showRelinkPicker = false
                                                scope.launch {
                                                    diaryLoading = true
                                                    val linked = diaryRepository.linkFileToDay(
                                                        trip = trip,
                                                        localDate = localDate,
                                                        entry = entry,
                                                        isExplicitlyLinked = true
                                                    )
                                                    resolvedDiary = ResolvedDayDiary(
                                                        link = linked,
                                                        isMatchedByDate = false,
                                                        webUrl = entry.webUrl
                                                    )
                                                    diaryLoading = false
                                                }
                                            }
                                            .padding(vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Description,
                                            contentDescription = null,
                                            tint = p.olive
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = entry.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = p.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    HorizontalDivider(color = p.hairline.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRelinkPicker = false }) { Text("Close") }
            }
        )
    }

    if (showOneDrivePicker) {
        OneDriveFolderDialog(
            client = oneDriveClient,
            onSelectFolder = { folderId, displayPath ->
                showOneDrivePicker = false
                onUpdateDiaryFolder(DiaryStorageType.ONEDRIVE, folderId, displayPath)
            },
            onDismiss = { showOneDrivePicker = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpensesDayTab(
    dayExpenses: List<ExpenseEntity>,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>,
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                        Text(
                            "Tap below to log an expense with frozen destination time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                    }
                }
            }
        } else {
            items(dayExpenses, key = { it.id }) { exp ->
                val homeAmt = if (exp.currencyCode == homeCurrencyCode) {
                    exp.amount
                } else {
                    CurrencyConverter.convert(exp.amount, exp.currencyCode, homeCurrencyCode, usdRates)
                        ?: (exp.amount * exp.rateToHomeCurrency)
                }
                BoardingPassCard(onClick = { onEditExpense(exp) }) {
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

@Composable
private fun MediaAndMapDayTab(
    hasMediaPerm: Boolean,
    cameraOnly: Boolean,
    mediaLoading: Boolean,
    mediaItems: List<DayMediaItem>,
    dayStops: List<com.travellog.app.domain.RouteStop>,
    onRequestPermission: () -> Unit,
    onToggleCameraOnly: (Boolean) -> Unit,
    onOpenMedia: (Int) -> Unit
) {
    val p = LocalTravelPalette.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasMediaPerm) {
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
                            "Grant access to automatically display photos & videos taken on this day and plot their GPS locations on a route map.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onRequestPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Grant Access", color = Color.White)
                        }
                    }
                }
            }
            return@LazyColumn
        }

        item(key = "album_filter") {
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

        if (dayStops.isNotEmpty()) {
            item(key = "day_route_map") {
                EditorialRouteMapCard(
                    title = "Day Route Map",
                    subtitle = "${dayStops.size} location stop(s) from today's photos & videos",
                    stops = dayStops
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
            // Bento Hero Collage for the first 3 media items when >= 3 exist
            if (mediaItems.size >= 3) {
                item(key = "bento_collage") {
                    val m0 = mediaItems[0]
                    val m1 = mediaItems[1]
                    val m2 = mediaItems[2]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MediaThumbTile(
                            item = m0,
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
                                item = m1,
                                onClick = { onOpenMedia(1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                            MediaThumbTile(
                                item = m2,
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

@Composable
private fun DiaryDayTab(
    trip: com.travellog.app.data.local.TripEntity,
    localDate: String,
    settings: AppSettings,
    diaryLoading: Boolean,
    resolvedDiary: ResolvedDayDiary,
    actionMessage: String?,
    onPickLocalFolder: () -> Unit,
    onPickOneDriveFolder: () -> Unit,
    onOpenEditor: (DiaryLinkEntity, Boolean) -> Unit,
    onOpenDocx: (DiaryLinkEntity) -> Unit,
    onCreateNewDiary: () -> Unit,
    onOpenRelink: () -> Unit,
    onUnlink: (DiaryLinkEntity) -> Unit,
    onSyncPending: () -> Unit
) {
    val p = LocalTravelPalette.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (trip.diaryStorageType == DiaryStorageType.NONE || trip.diaryFolderRef.isNullOrBlank()) {
            item(key = "choose_folder") {
                BoardingPassCard(showTopAccent = true) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Connect Your Trip Diary Folder", style = MaterialTheme.typography.titleLarge, color = p.inkPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Pick a OneDrive folder or a local folder on your phone. Travel Log automatically matches dated files and keeps links intact even if you rename them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onPickLocalFolder,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Local Folder")
                            }
                            OutlinedButton(
                                onClick = onPickOneDriveFolder,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Outlined.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (settings.isOneDriveSignedIn) "OneDrive" else "Connect OneDrive")
                            }
                        }
                    }
                }
            }
            return@LazyColumn
        }

        item(key = "folder_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.paperInset)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (trip.diaryStorageType == DiaryStorageType.ONEDRIVE) Icons.Outlined.Cloud else Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = p.olive,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = trip.diaryFolderDisplayName ?: "Diary Folder",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = if (trip.diaryStorageType == DiaryStorageType.ONEDRIVE) onPickOneDriveFolder else onPickLocalFolder
                ) {
                    Text("Change", color = p.terracotta)
                }
            }
        }

        if (actionMessage != null) {
            item(key = "action_msg") {
                Surface(
                    color = p.brassSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = actionMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        if (diaryLoading) {
            item(key = "diary_loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = p.terracotta)
                }
            }
            return@LazyColumn
        }

        val link = resolvedDiary.link
        if (link == null) {
            item(key = "no_diary_linked") {
                BoardingPassCard {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "No diary linked to ${TimezoneClock.formatMediumDate(localDate)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = p.inkPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Create a new Markdown diary (${DiaryDateMatcher.defaultNewDiaryFileName(localDate)}) or link any existing file in your folder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onCreateNewDiary,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Diary (${DiaryDateMatcher.defaultNewDiaryFileName(localDate)})", color = Color.White)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onOpenRelink,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, p.hairline)
                        ) {
                            Icon(Icons.Outlined.Link, contentDescription = null, tint = p.inkPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Link Existing File from Folder", color = p.inkPrimary)
                        }
                    }
                }
            }
        } else {
            item(key = "linked_diary_card") {
                BoardingPassCard(showTopAccent = true) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = p.oliveSoft,
                                shape = RoundedCornerShape(50)
                            ) {
                                val badgeLabel = when {
                                    resolvedDiary.isRenameRecovered -> "Link kept after rename"
                                    resolvedDiary.isMatchedByDate -> "Matched by date"
                                    else -> "Linked to this day"
                                }
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.olive,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }

                            if (link.syncStatus == DiarySyncStatus.PENDING_UPLOAD) {
                                TextButton(onClick = onSyncPending) {
                                    Icon(Icons.Outlined.Sync, contentDescription = null, tint = p.terracotta, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Sync Pending", color = p.terracotta)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = link.fileName,
                            style = MaterialTheme.typography.titleLarge,
                            color = p.inkPrimary
                        )

                        if (resolvedDiary.errorMessage != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = resolvedDiary.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = p.error
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (DiaryDateMatcher.isEditableTextFile(link.fileName)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(p.paperBase)
                                    .border(1.dp, p.hairline, RoundedCornerShape(12.dp))
                                    .clickable { onOpenEditor(link, false) }
                                    .padding(14.dp)
                            ) {
                                SimpleMarkdownReader(
                                    content = link.cachedContent.orEmpty().lines().take(12).joinToString("\n")
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onOpenEditor(link, true) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Write / Edit", color = Color.White)
                                }
                            }
                        } else {
                            Button(
                                onClick = { onOpenDocx(link) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Document in Word / External App", color = Color.White)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = p.hairline)
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = onOpenRelink) {
                                Icon(Icons.Outlined.Link, contentDescription = null, tint = p.inkPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Relink Other File", color = p.inkPrimary)
                            }
                            TextButton(onClick = { onUnlink(link) }) {
                                Icon(Icons.Outlined.LinkOff, contentDescription = null, tint = p.error, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Unlink", color = p.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}
