package com.travellog.app.ui.trip

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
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
import com.travellog.app.ui.components.CountryStampChip
import com.travellog.app.ui.components.DayThumbnailPickerDialog
import com.travellog.app.ui.components.EditorialRouteCard
import com.travellog.app.ui.components.GenericTravelCoverArt
import com.travellog.app.ui.components.LINKABLE_DOCUMENT_MIME_TYPES
import com.travellog.app.ui.components.LinkWebUrlDialog
import com.travellog.app.ui.components.LinkedDiaryRow
import com.travellog.app.ui.components.PassportStampBadge
import com.travellog.app.ui.components.PerforatedDivider
import com.travellog.app.ui.components.PolaroidFrame
import com.travellog.app.ui.components.categoryVisual
import com.travellog.app.ui.components.sceneForTrip
import com.travellog.app.ui.home.sumInHome
import com.travellog.app.ui.theme.LocalTravelPalette
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripDetailScreen(
    tripWithCountries: TripWithCountries,
    expenses: List<ExpenseEntity>,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>,
    today: String = TimezoneClock.todayLocalDate(),
    mediaRepository: MediaRepository,
    diaryRepository: DiaryRepository,
    placeNameResolver: PlaceNameResolver,
    dayThumbnails: Map<String, String> = emptyMap(),
    onSelectDayThumbnail: (String, String) -> Unit = { _, _ -> },
    onClearDayThumbnail: (String) -> Unit = {},
    onBack: () -> Unit,
    onEditTrip: () -> Unit,
    onDeleteTrip: () -> Unit,
    onOpenDay: (String) -> Unit,
    onQuickAddExpense: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val p = LocalTravelPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip = tripWithCountries.trip
    val days = remember(trip.startDate, trip.endDate) {
        TimezoneClock.tripDaysBetween(trip.startDate, trip.endDate)
    }
    val canInputExpense = remember(trip.startDate, trip.endDate, today) {
        TripExpenseFilter.canInputExpense(trip.startDate, trip.endDate, today)
    }

    var summaryExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var thumbnailPickerDay by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var exportingDocx by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var urlEditTarget by remember { mutableStateOf<DiaryLinkEntity?>(null) }
    var relinkingTarget by remember { mutableStateOf<DiaryLinkEntity?>(null) }
    var brokenLinkPrompt by remember { mutableStateOf<Pair<DiaryLinkEntity, String>?>(null) }

    val tripDiaries by diaryRepository.observeDiariesForTrip(trip.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val tripLinks by diaryRepository.observeLinksForTrip(trip.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val diariesByDate = remember(tripDiaries) {
        tripDiaries.associate { it.dayDate to it.content }
    }
    val linkCountsByDate = remember(tripLinks) {
        tripLinks.filter { !it.dayDate.isNullOrBlank() }.groupingBy { it.dayDate!! }.eachCount()
    }

    var hasMediaPerm by remember { mutableStateOf(mediaRepository.hasMediaPermission()) }
    var importingMedia by remember { mutableStateOf(false) }
    var tripMedia by remember { mutableStateOf<List<DayMediaItem>>(emptyList()) }
    val importedMedia by mediaRepository.observeImportedMedia()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val exportTripDocxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DocxDiaryExporter.DOCX_MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            scope.launch {
                exportingDocx = true
                val doc = DocxDiaryExporter.buildFullTripDocument(
                    tripWithCountries = tripWithCountries,
                    diariesByDate = diariesByDate,
                    tripExpenses = expenses,
                    homeCurrencyCode = homeCurrencyCode,
                    usdRates = usdRates
                )
                diaryRepository.exportDocxToUri(uri, doc)
                    .onSuccess {
                        onShowMessage("Exported full trip diary (.docx)")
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
        val target = relinkingTarget
        relinkingTarget = null
        if (uri != null) {
            scope.launch {
                val saved = diaryRepository.linkSafDocument(
                    tripId = trip.id,
                    dayDate = target?.dayDate,
                    uri = uri,
                    replacingLinkId = target?.id
                )
                onShowMessage(if (target != null) "Re-linked \"${saved.displayName}\"" else "Linked \"${saved.displayName}\"")
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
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
                val fallback = if (today in trip.startDate..trip.endDate) today else trip.startDate
                val report = mediaRepository.importMediaUris(
                    uris = uris,
                    tripId = trip.id,
                    tripStartDate = trip.startDate,
                    tripEndDate = trip.endDate,
                    fallbackDate = fallback
                )
                importingMedia = false
                tripMedia = mediaRepository.getMediaForRange(trip.startDate, trip.endDate, cameraOnly = true)
                val msg = buildString {
                    append("Imported ${report.importedCount} item(s)")
                    if (report.affectedDates.isNotEmpty()) {
                        append(" across ${report.affectedDates.size} day(s)")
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

    LaunchedEffect(trip.id, trip.startDate, trip.endDate, hasMediaPerm, importedMedia) {
        tripMedia = mediaRepository.getMediaForRange(trip.startDate, trip.endDate, cameraOnly = true)
    }

    val mediaByDay = remember(tripMedia) { tripMedia.groupBy { it.localDate } }
    val geotaggedStops = remember(tripMedia) {
        RouteClusterer.clusterStops(tripMedia.mapNotNull { it.toGeotaggedOrNull() })
    }
    val dayNumberMap = remember(days) {
        days.mapIndexed { idx, d -> d to (idx + 1) }.toMap()
    }

    val inRangeExpenses = remember(expenses, trip.startDate, trip.endDate) {
        TripExpenseFilter.inRange(expenses, trip.startDate, trip.endDate)
    }
    val expensesByDay = remember(inRangeExpenses) { inRangeExpenses.groupBy { it.localDate } }

    val totalHome = remember(inRangeExpenses, homeCurrencyCode, usdRates) {
        sumInHome(inRangeExpenses, homeCurrencyCode, usdRates)
    }
    val totalsByLocalCurrency = remember(inRangeExpenses) {
        inRangeExpenses.groupBy { it.currencyCode }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
    }
    val totalsByCategory = remember(inRangeExpenses, homeCurrencyCode, usdRates) {
        inRangeExpenses.groupBy { it.category ?: "OTHER" }
            .mapValues { (_, list) -> sumInHome(list, homeCurrencyCode, usdRates) }
            .entries.sortedByDescending { it.value }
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
                    Text(
                        text = trip.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = p.inkPrimary,
                        maxLines = 1
                    )
                },
                actions = {
                    IconButton(onClick = onEditTrip) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit Trip", tint = p.inkPrimary)
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete Trip", tint = p.error)
                    }
                }
            )
        },
        floatingActionButton = {
            if (canInputExpense) {
                ExtendedFloatingActionButton(
                    onClick = onQuickAddExpense,
                    containerColor = p.terracotta,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(50),
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text("Expense") }
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Trip Header & Spending Summary Card
            item(key = "trip_header") {
                val heroPhotoUri = tripMedia.firstOrNull()?.contentUri
                BoardingPassCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                    ) {
                        if (!heroPhotoUri.isNullOrBlank()) {
                            AsyncImage(
                                model = android.net.Uri.parse(heroPhotoUri),
                                contentDescription = trip.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            GenericTravelCoverArt(
                                scene = sceneForTrip(trip.id),
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.08f),
                                            Color.Black.copy(alpha = 0.78f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(18.dp)
                        ) {
                            Text(
                                text = TimezoneClock.formatDateRange(trip.startDate, trip.endDate),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = trip.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                        }
                        if (trip.calendarEventId != null) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Calendar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tripWithCountries.orderedCountries.forEach {
                                CountryStampChip(country = it)
                            }
                        }
                    }

                    PerforatedDivider()

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (inRangeExpenses.isNotEmpty()) summaryExpanded = !summaryExpanded }
                            .padding(start = 18.dp, end = 18.dp, bottom = 16.dp, top = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "TRIP SPENDING ($homeCurrencyCode)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.inkMuted
                                )
                                Text(
                                    text = CurrencyConverter.formatAmount(totalHome, homeCurrencyCode),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = p.inkPrimary
                                )
                            }
                            if (inRangeExpenses.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (summaryExpanded) "Hide Breakdown" else "Breakdown",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = p.terracotta
                                    )
                                    Icon(
                                        imageVector = if (summaryExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        tint = p.terracotta
                                    )
                                }
                            }
                        }

                        if (totalsByLocalCurrency.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                totalsByLocalCurrency.forEach { (code, sum) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(p.paperInset)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = CurrencyConverter.formatAmount(sum, code, includeCode = true),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = p.inkPrimary
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = summaryExpanded && totalsByCategory.isNotEmpty()) {
                            Column(modifier = Modifier.padding(top = 14.dp)) {
                                HorizontalDivider(color = p.hairline)
                                Spacer(modifier = Modifier.height(10.dp))
                                totalsByCategory.forEach { (catKey, catHomeSum) ->
                                    val vis = categoryVisual(catKey)
                                    val pct = if (totalHome > 0.0) (catHomeSum / totalHome).toFloat().coerceIn(0f, 1f) else 0f
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(vis.label, style = MaterialTheme.typography.bodySmall, color = p.inkPrimary)
                                        Text(
                                            CurrencyConverter.formatAmount(catHomeSum, homeCurrencyCode),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = p.inkMuted
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { pct },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(50)),
                                        color = vis.color,
                                        trackColor = p.paperInset
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Trip Route Map (from geotagged photos & videos across days)
            if (!hasMediaPerm) {
                item(key = "media_perm_banner") {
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
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = p.terracotta)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Allow Camera access to auto-link photos, or import files directly with EXIF sorting.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.inkMuted
                                )
                            }
                            TextButton(
                                onClick = { permissionLauncher.launch(mediaRepository.requiredMediaPermissions()) }
                            ) {
                                Text("Allow", color = p.terracotta)
                            }
                        }
                    }
                }
            }

            if (geotaggedStops.isNotEmpty()) {
                item(key = "trip_route_text") {
                    val dayCountWithGps = geotaggedStops.map { it.localDate }.distinct().size
                    EditorialRouteCard(
                        title = "Trip Route",
                        subtitle = "${geotaggedStops.size} geotagged stop(s) across $dayCountWithGps day(s)",
                        stops = geotaggedStops,
                        placeNameResolver = placeNameResolver,
                        dayLabelMap = dayNumberMap
                    )
                }
            }

            item(key = "trip_diary_docs") {
                val writtenDaysCount = tripDiaries.count { it.content.isNotBlank() }
                val summaryMeta = buildList {
                    if (writtenDaysCount > 0) {
                        add("$writtenDaysCount diary ${if (writtenDaysCount == 1) "day" else "days"}")
                    }
                    if (tripLinks.isNotEmpty()) {
                        add("${tripLinks.size} linked ${if (tripLinks.size == 1) "doc" else "docs"}")
                    }
                }.joinToString(" · ").ifEmpty { "Write daily notes in Day View, export .docx, or link cloud docs" }

                BoardingPassCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Book,
                                contentDescription = null,
                                tint = p.terracotta,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "TRIP DIARY & CLOUD DOCS",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = p.inkMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = summaryMeta,
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                val fileName = DocxDiaryExporter.suggestedFileName(
                                    tripTitle = trip.name,
                                    startDate = trip.startDate,
                                    endDate = trip.endDate
                                )
                                exportTripDocxLauncher.launch(fileName)
                            },
                            enabled = !exportingDocx,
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
                                Text("Export Full Trip (.docx)", color = Color.White)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    relinkingTarget = null
                                    linkDocLauncher.launch(LINKABLE_DOCUMENT_MIME_TYPES)
                                },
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
                                onClick = {
                                    urlEditTarget = null
                                    showUrlDialog = true
                                },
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

                        if (tripLinks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                tripLinks.forEach { link ->
                                    LinkedDiaryRow(
                                        link = link,
                                        showDayScope = true,
                                        onOpen = {
                                            scope.launch {
                                                when (val res = diaryRepository.openDiaryLink(context, link)) {
                                                    OpenLinkResult.Opened -> Unit
                                                    is OpenLinkResult.BrokenLink -> brokenLinkPrompt = link to res.reason
                                                    is OpenLinkResult.NoAppInstalled -> onShowMessage(res.message)
                                                }
                                            }
                                        },
                                        onUnlink = {
                                            scope.launch {
                                                diaryRepository.deleteLink(link.id)
                                                onShowMessage("Removed \"${link.displayName}\"")
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "timeline_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "DAY-BY-DAY ITINERARY (${days.size} DAYS)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = p.inkMuted
                    )
                    TextButton(
                        enabled = !importingMedia,
                        onClick = { importLauncher.launch(arrayOf("image/*", "video/*")) }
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
            }

            itemsIndexed(days, key = { _, dayIso -> dayIso }) { idx, dayIso ->
                val dayNum = idx + 1
                val dayExpenses = expensesByDay[dayIso].orEmpty()
                val dayMedia = mediaByDay[dayIso].orEmpty()
                val dayCountries = tripWithCountries.countriesForDay(dayIso)
                val dayTotalHome = sumInHome(dayExpenses, homeCurrencyCode, usdRates)
                val hasDayDiary = !diariesByDate[dayIso].isNullOrBlank()
                val dayLinkCount = linkCountsByDate[dayIso] ?: 0

                BoardingPassCard(onClick = { onOpenDay(dayIso) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val savedCustomUri = dayThumbnails[dayIso]?.takeIf { uriStr ->
                            !uriStr.startsWith("file://") ||
                                (android.net.Uri.parse(uriStr).path?.let { File(it).exists() } ?: false)
                        }
                        val defaultPhotoUri = dayMedia.firstOrNull { !it.isVideo }?.contentUri
                            ?: dayMedia.firstOrNull()?.contentUri
                        val displayThumbnailUri = savedCustomUri ?: defaultPhotoUri
                        if (displayThumbnailUri != null) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clickable { thumbnailPickerDay = dayNum to dayIso }
                            ) {
                                PolaroidFrame(
                                    photoUri = displayThumbnailUri,
                                    fallbackScene = sceneForTrip(trip.id, offset = dayNum),
                                    rotationDegrees = if (dayNum % 2 == 0) 2.5f else -2.5f,
                                    badgeText = "D$dayNum",
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Change day thumbnail",
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        } else {
                            PassportStampBadge(
                                dayNumber = dayNum,
                                shortDateLabel = TimezoneClock.formatStampDate(dayIso),
                                isToday = dayIso == today
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = TimezoneClock.formatFullDate(dayIso),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = p.inkPrimary
                            )
                            if (dayCountries.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = dayCountries.joinToString(" · ") { "${it.flagEmoji} ${it.name}" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.terracotta
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (dayExpenses.isEmpty()) "No expenses"
                                else "${dayExpenses.size} exp · ${CurrencyConverter.formatAmount(dayTotalHome, homeCurrencyCode)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.inkMuted
                            )
                            if (dayMedia.isNotEmpty()) {
                                val photos = dayMedia.count { !it.isVideo }
                                val videos = dayMedia.count { it.isVideo }
                                val label = buildList {
                                    if (photos > 0) add("$photos photo${if (photos > 1) "s" else ""}")
                                    if (videos > 0) add("$videos video${if (videos > 1) "s" else ""}")
                                }.joinToString(" · ")
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoLibrary,
                                        contentDescription = null,
                                        tint = p.brass,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                                }
                            }
                            if (hasDayDiary || dayLinkCount > 0) {
                                val diaryMeta = buildList {
                                    if (hasDayDiary) add("Diary note")
                                    if (dayLinkCount > 0) add("$dayLinkCount linked ${if (dayLinkCount == 1) "doc" else "docs"}")
                                }.joinToString(" · ")
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Book,
                                        contentDescription = null,
                                        tint = p.olive,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(diaryMeta, style = MaterialTheme.typography.labelSmall, color = p.olive)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Trip?") },
            text = {
                Text("This removes \"${trip.name}\" and its synced Google Calendar event. Your logged expenses, photos, and videos are kept safely, and creating another trip covering those dates later will automatically link those expenses back in.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteTrip()
                    }
                ) { Text("Delete", color = p.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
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
                        dayDate = editing?.dayDate,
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

    thumbnailPickerDay?.let { (dayNum, dayIso) ->
        val dayMedia = mediaByDay[dayIso].orEmpty()
        val hasCustomThumbnail = dayThumbnails[dayIso] != null
        DayThumbnailPickerDialog(
            dayNumber = dayNum,
            localDate = dayIso,
            currentThumbnailUri = dayThumbnails[dayIso]
                ?: dayMedia.firstOrNull { !it.isVideo }?.contentUri
                ?: dayMedia.firstOrNull()?.contentUri,
            initialDayMedia = dayMedia,
            hasMediaPermission = hasMediaPerm,
            mediaRepository = mediaRepository,
            onSelectThumbnail = { uri ->
                onSelectDayThumbnail(dayIso, uri)
                thumbnailPickerDay = null
                onShowMessage("Day thumbnail updated")
            },
            onResetDefault = if (hasCustomThumbnail) {
                {
                    onClearDayThumbnail(dayIso)
                    thumbnailPickerDay = null
                    onShowMessage("Day thumbnail reset to default")
                }
            } else {
                null
            },
            onDismiss = { thumbnailPickerDay = null }
        )
    }
}
