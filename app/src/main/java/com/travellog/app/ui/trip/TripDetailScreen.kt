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
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.travellog.app.data.local.DiaryLinkEntity
import com.travellog.app.data.local.DiaryLinkState
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.data.repository.DayMediaItem
import com.travellog.app.data.repository.MediaRepository
import com.travellog.app.domain.CurrencyConverter
import com.travellog.app.domain.RouteClusterer
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.ui.components.BoardingPassCard
import com.travellog.app.ui.components.CountryStampChip
import com.travellog.app.ui.components.EditorialRouteMapCard
import com.travellog.app.ui.components.GenericTravelCoverArt
import com.travellog.app.ui.components.PassportStampBadge
import com.travellog.app.ui.components.PerforatedDivider
import com.travellog.app.ui.components.PolaroidFrame
import com.travellog.app.ui.components.categoryVisual
import com.travellog.app.ui.components.sceneForTrip
import com.travellog.app.ui.home.sumInHome
import com.travellog.app.ui.theme.LocalTravelPalette

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripDetailScreen(
    tripWithCountries: TripWithCountries,
    expenses: List<ExpenseEntity>,
    diaryLinks: List<DiaryLinkEntity>,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>,
    mediaRepository: MediaRepository,
    onBack: () -> Unit,
    onEditTrip: () -> Unit,
    onDeleteTrip: () -> Unit,
    onOpenDay: (String) -> Unit,
    onQuickAddExpense: () -> Unit
) {
    val p = LocalTravelPalette.current
    val trip = tripWithCountries.trip
    val days = remember(trip.startDate, trip.endDate) {
        TimezoneClock.tripDaysBetween(trip.startDate, trip.endDate)
    }
    val today = remember { TimezoneClock.todayLocalDate() }

    var summaryExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var hasMediaPerm by remember { mutableStateOf(mediaRepository.hasMediaPermission()) }
    var tripMedia by remember { mutableStateOf<List<DayMediaItem>>(emptyList()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasMediaPerm = mediaRepository.hasMediaPermission()
    }

    LaunchedEffect(trip.id, trip.startDate, trip.endDate, hasMediaPerm) {
        if (hasMediaPerm) {
            tripMedia = mediaRepository.getMediaForRange(trip.startDate, trip.endDate, cameraOnly = true)
        }
    }

    val mediaByDay = remember(tripMedia) { tripMedia.groupBy { it.localDate } }
    val geotaggedStops = remember(tripMedia) {
        RouteClusterer.clusterStops(tripMedia.mapNotNull { it.toGeotaggedOrNull() })
    }
    val dayNumberMap = remember(days) {
        days.mapIndexed { idx, d -> d to (idx + 1) }.toMap()
    }

    val expensesByDay = remember(expenses) { expenses.groupBy { it.localDate } }
    val linkedDiariesByDay = remember(diaryLinks) {
        diaryLinks.filter { it.linkState == DiaryLinkState.LINKED }.groupBy { it.localDate }
    }

    val totalHome = remember(expenses, homeCurrencyCode, usdRates) {
        sumInHome(expenses, homeCurrencyCode, usdRates)
    }
    val totalsByLocalCurrency = remember(expenses) {
        expenses.groupBy { it.currencyCode }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
    }
    val totalsByCategory = remember(expenses, homeCurrencyCode, usdRates) {
        expenses.groupBy { it.category ?: "OTHER" }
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
            ExtendedFloatingActionButton(
                onClick = onQuickAddExpense,
                containerColor = p.terracotta,
                contentColor = Color.White,
                shape = RoundedCornerShape(50),
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("Expense") }
            )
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
                            .clickable { if (expenses.isNotEmpty()) summaryExpanded = !summaryExpanded }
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
                            if (expenses.isNotEmpty()) {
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
                                    text = "Allow Camera photo & video access to automatically link media and plot your trip route map.",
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
            } else if (geotaggedStops.isNotEmpty()) {
                item(key = "trip_route_map") {
                    val dayCountWithGps = geotaggedStops.map { it.localDate }.distinct().size
                    EditorialRouteMapCard(
                        title = "Trip Route Map",
                        subtitle = "${geotaggedStops.size} location stop(s) across $dayCountWithGps day(s) from Camera GPS",
                        stops = geotaggedStops,
                        dayLabelMap = dayNumberMap
                    )
                }
            }

            item(key = "timeline_header") {
                Text(
                    text = "DAY-BY-DAY ITINERARY (${days.size} DAYS)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = p.inkMuted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            itemsIndexed(days, key = { _, dayIso -> dayIso }) { idx, dayIso ->
                val dayNum = idx + 1
                val dayExpenses = expensesByDay[dayIso].orEmpty()
                val dayMedia = mediaByDay[dayIso].orEmpty()
                val dayDiary = linkedDiariesByDay[dayIso].orEmpty().firstOrNull()
                val dayTotalHome = sumInHome(dayExpenses, homeCurrencyCode, usdRates)

                BoardingPassCard(onClick = { onOpenDay(dayIso) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val firstDayPhoto = dayMedia.firstOrNull()?.contentUri
                        if (firstDayPhoto != null) {
                            PolaroidFrame(
                                photoUri = firstDayPhoto,
                                fallbackScene = sceneForTrip(trip.id, offset = dayNum),
                                rotationDegrees = if (dayNum % 2 == 0) 2.5f else -2.5f,
                                badgeText = "D$dayNum",
                                modifier = Modifier.size(62.dp)
                            )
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
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (dayExpenses.isEmpty()) "No expenses"
                                    else "${dayExpenses.size} exp · ${CurrencyConverter.formatAmount(dayTotalHome, homeCurrencyCode)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.inkMuted
                                )
                            }
                            if (dayMedia.isNotEmpty() || dayDiary != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (dayMedia.isNotEmpty()) {
                                        val photos = dayMedia.count { !it.isVideo }
                                        val videos = dayMedia.count { it.isVideo }
                                        val label = buildList {
                                            if (photos > 0) add("$photos photo${if (photos > 1) "s" else ""}")
                                            if (videos > 0) add("$videos video${if (videos > 1) "s" else ""}")
                                        }.joinToString(" · ")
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
                                    if (dayDiary != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(p.olive)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Outlined.Description,
                                                contentDescription = null,
                                                tint = p.olive,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "Diary",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = p.olive
                                            )
                                        }
                                    }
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
                Text("This removes \"${trip.name}\", all its logged expenses, and its synced Google Calendar event. Your photos and diary files remain untouched.")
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
}
