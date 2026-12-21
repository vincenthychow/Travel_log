package com.travellog.app.ui.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.data.repository.MediaRepository
import com.travellog.app.domain.CurrencyConverter
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.domain.TripExpenseFilter
import com.travellog.app.domain.TripYearGroup
import com.travellog.app.domain.TripYearGrouper
import com.travellog.app.ui.components.BoardingPassCard
import com.travellog.app.ui.components.CountryStampChip
import com.travellog.app.ui.components.PerforatedDivider
import com.travellog.app.ui.components.PolaroidFrame
import com.travellog.app.ui.components.PolaroidStack
import com.travellog.app.ui.components.sceneForTrip
import com.travellog.app.ui.theme.LocalTravelPalette
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    trips: List<TripWithCountries>,
    allExpenses: List<ExpenseEntity>,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>,
    today: String = TimezoneClock.todayLocalDate(),
    mediaRepository: MediaRepository,
    onNewTrip: () -> Unit,
    onOpenTrip: (Long) -> Unit,
    onOpenDay: (Long, String) -> Unit,
    onQuickLogExpense: (TripWithCountries) -> Unit,
    onOpenSettings: () -> Unit
) {
    val p = LocalTravelPalette.current

    val expensesByTrip = remember(allExpenses) {
        allExpenses.filter { it.tripId != null }.groupBy { it.tripId!! }
    }

    // Load up to 2 cover photos per trip (includes app-imported media even without gallery permission)
    val importedMedia by mediaRepository.observeImportedMedia()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var tripPhotosMap by remember { mutableStateOf<Map<Long, List<String>>>(emptyMap()) }
    LaunchedEffect(trips, importedMedia) {
        if (trips.isNotEmpty()) {
            val map = mutableMapOf<Long, List<String>>()
            for (t in trips) {
                val items = mediaRepository.getMediaForRange(t.trip.startDate, t.trip.endDate, cameraOnly = true)
                if (items.isNotEmpty()) {
                    map[t.trip.id] = items.take(2).map { it.contentUri }
                }
            }
            tripPhotosMap = map
        }
    }

    val activeTrips = remember(trips, today) {
        trips.filter { today >= it.trip.startDate && today <= it.trip.endDate }
    }
    val upcomingTrips = remember(trips, today) {
        trips.filter { it.trip.startDate > today }.sortedBy { it.trip.startDate }
    }
    val pastTrips = remember(trips, today) {
        trips.filter { it.trip.endDate < today }.sortedByDescending { it.trip.endDate }
    }
    val yearGroups = remember(trips) {
        TripYearGrouper.groupByYear(
            trips = trips,
            startDateOf = { it.trip.startDate },
            endDateOf = { it.trip.endDate },
            idOf = { it.trip.id }
        )
    }
    var groupByYear by remember { mutableStateOf(true) }
    var expandedYears by remember { mutableStateOf<Set<Int>?>(null) }
    val currentYear = remember(today) {
        runCatching { LocalDate.parse(today).year }.getOrNull()
    }

    LaunchedEffect(yearGroups) {
        if (yearGroups.isNotEmpty() && expandedYears == null) {
            val defaultYear = if (currentYear != null && yearGroups.any { it.year == currentYear }) {
                currentYear
            } else {
                yearGroups.first().year
            }
            expandedYears = setOf(defaultYear)
        }
    }

    Scaffold(
        containerColor = p.paperBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.paperBase),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = null,
                            tint = p.hibiscus,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Travel Log",
                            style = MaterialTheme.typography.headlineMedium,
                            color = p.inkPrimary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = p.inkPrimary
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (activeTrips.isNotEmpty()) {
                item(key = "active_header") {
                    SectionLabel("ON THE ROAD TODAY")
                }
                items(activeTrips, key = { "active_${it.trip.id}" }) { active ->
                    val tripExpenses = TripExpenseFilter.inRange(
                        expensesByTrip[active.trip.id].orEmpty(),
                        active.trip.startDate,
                        active.trip.endDate
                    )
                    val todayExpenses = tripExpenses.filter { it.localDate == today }
                    val todayTotalHome = sumInHome(todayExpenses, homeCurrencyCode, usdRates)
                    val totalDays = TimezoneClock.tripDaysBetween(active.trip.startDate, active.trip.endDate).size
                    val dayIndex = (ChronoUnit.DAYS.between(
                        LocalDate.parse(active.trip.startDate),
                        LocalDate.parse(today)
                    ).toInt() + 1).coerceAtLeast(1)
                    val coverPhotos = tripPhotosMap[active.trip.id].orEmpty()

                    BoardingPassCard(
                        onClick = { onOpenTrip(active.trip.id) }
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = p.hibiscus,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = "✦ ACTIVE TRIP · DAY ${dayIndex.toString().padStart(2, '0')} OF ${totalDays.toString().padStart(2, '0')}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = TimezoneClock.formatStampDate(today),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = p.inkMuted
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = active.trip.name,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = p.inkPrimary
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    CountryChipRow(active)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (todayExpenses.isEmpty()) {
                                            "No expenses today yet"
                                        } else {
                                            "Today: ${todayExpenses.size} item(s) · ${CurrencyConverter.formatAmount(todayTotalHome, homeCurrencyCode)}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = p.inkMuted
                                    )
                                }
                                PolaroidStack(
                                    primaryPhotoUri = coverPhotos.getOrNull(0),
                                    secondaryPhotoUri = coverPhotos.getOrNull(1),
                                    tripId = active.trip.id
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onQuickLogExpense(active) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ReceiptLong,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Log Expense", color = Color.White)
                                }

                                OutlinedButton(
                                    onClick = { onOpenDay(active.trip.id, today) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, p.hairline),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = p.paperInset,
                                        contentColor = p.inkPrimary
                                    )
                                ) {
                                    Text("Today's Journal", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Plan New Trip Card
            item(key = "new_trip_cta") {
                OutlinedButton(
                    onClick = onNewTrip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.5.dp, p.terracotta.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = p.paperCard,
                        contentColor = p.terracotta
                    )
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Enter a New Trip",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            if (trips.isEmpty()) {
                item(key = "empty_passport") {
                    BoardingPassCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PolaroidStack(
                                primaryPhotoUri = null,
                                secondaryPhotoUri = null,
                                tripId = 0L
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Start Your Photo Travel Log",
                                style = MaterialTheme.typography.headlineSmall,
                                color = p.inkPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Create your first trip with up to 10 countries/regions, sync dates to Google Calendar, and bring together expenses, diaries, photos & route maps day by day.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = p.inkMuted
                            )
                        }
                    }
                }
            }

            if (trips.isNotEmpty()) {
                item(key = "trips_view_toggle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionLabel("TRIPS")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = groupByYear,
                                onClick = { groupByYear = true },
                                label = { Text("By Year") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = p.terracottaSoft,
                                    selectedLabelColor = p.terracotta
                                )
                            )
                            FilterChip(
                                selected = !groupByYear,
                                onClick = { groupByYear = false },
                                label = { Text("Upcoming / Past") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = p.terracottaSoft,
                                    selectedLabelColor = p.terracotta
                                )
                            )
                        }
                    }
                }

                if (groupByYear) {
                    val activeExpandedYears = expandedYears.orEmpty()
                    yearGroups.forEach { group ->
                        val isExpanded = group.year in activeExpandedYears
                        item(key = "year_header_${group.year}") {
                            YearGroupHeader(
                                group = group,
                                isExpanded = isExpanded,
                                onToggle = {
                                    val current = expandedYears.orEmpty()
                                    expandedYears = if (group.year in current) {
                                        current - group.year
                                    } else {
                                        current + group.year
                                    }
                                }
                            )
                        }
                        if (isExpanded) {
                            items(
                                items = group.trips,
                                key = { "year_${group.year}_trip_${it.trip.id}" }
                            ) { trip ->
                                val isUpcoming = trip.trip.startDate > today
                                TripArchiveCard(
                                    trip = trip,
                                    coverPhotoUri = tripPhotosMap[trip.trip.id]?.firstOrNull(),
                                    rotation = if (isUpcoming) -3f else 2.5f,
                                    expenses = expensesByTrip[trip.trip.id].orEmpty(),
                                    homeCurrencyCode = homeCurrencyCode,
                                    usdRates = usdRates,
                                    onClick = { onOpenTrip(trip.trip.id) }
                                )
                            }
                        }
                    }
                } else {
                    if (upcomingTrips.isNotEmpty()) {
                        item(key = "upcoming_header") {
                            SectionLabel("UPCOMING TRIPS")
                        }
                        items(upcomingTrips, key = { "up_${it.trip.id}" }) { trip ->
                            TripArchiveCard(
                                trip = trip,
                                coverPhotoUri = tripPhotosMap[trip.trip.id]?.firstOrNull(),
                                rotation = -3f,
                                expenses = expensesByTrip[trip.trip.id].orEmpty(),
                                homeCurrencyCode = homeCurrencyCode,
                                usdRates = usdRates,
                                onClick = { onOpenTrip(trip.trip.id) }
                            )
                        }
                    }

                    if (pastTrips.isNotEmpty()) {
                        item(key = "past_header") {
                            SectionLabel("PAST TRIPS")
                        }
                        items(pastTrips, key = { "past_${it.trip.id}" }) { trip ->
                            TripArchiveCard(
                                trip = trip,
                                coverPhotoUri = tripPhotosMap[trip.trip.id]?.firstOrNull(),
                                rotation = 2.5f,
                                expenses = expensesByTrip[trip.trip.id].orEmpty(),
                                homeCurrencyCode = homeCurrencyCode,
                                usdRates = usdRates,
                                onClick = { onOpenTrip(trip.trip.id) }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun YearGroupHeader(
    group: TripYearGroup<TripWithCountries>,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    val p = LocalTravelPalette.current
    val countLabel = "${group.trips.size} ${if (group.trips.size == 1) "Trip" else "Trips"}"
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(16.dp),
        color = p.paperCard,
        border = BorderStroke(1.dp, if (isExpanded) p.terracotta.copy(alpha = 0.45f) else p.hairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = group.year.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = p.inkPrimary
                )
                Surface(
                    color = if (isExpanded) p.terracottaSoft else p.paperInset,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = if (isExpanded) p.terracotta else p.inkMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Icon(
                imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (isExpanded) "Collapse ${group.year}" else "Expand ${group.year}",
                tint = if (isExpanded) p.terracotta else p.inkMuted
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val p = LocalTravelPalette.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = p.inkMuted,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CountryChipRow(trip: TripWithCountries) {
    val p = LocalTravelPalette.current
    val countries = trip.orderedCountries
    val visible = countries.take(5)
    val overflow = countries.size - visible.size

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        visible.forEach { c ->
            CountryStampChip(country = c)
        }
        if (overflow > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(p.paperInset)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "+$overflow more",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.inkMuted
                )
            }
        }
    }
}

@Composable
private fun TripArchiveCard(
    trip: TripWithCountries,
    coverPhotoUri: String?,
    rotation: Float,
    expenses: List<ExpenseEntity>,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>,
    onClick: () -> Unit
) {
    val p = LocalTravelPalette.current
    val daysCount = TimezoneClock.tripDaysBetween(trip.trip.startDate, trip.trip.endDate).size
    val inRangeExpenses = remember(expenses, trip.trip.startDate, trip.trip.endDate) {
        TripExpenseFilter.inRange(expenses, trip.trip.startDate, trip.trip.endDate)
    }
    val totalHome = remember(inRangeExpenses, homeCurrencyCode, usdRates) {
        sumInHome(inRangeExpenses, homeCurrencyCode, usdRates)
    }

    BoardingPassCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PolaroidFrame(
                photoUri = coverPhotoUri,
                fallbackScene = sceneForTrip(trip.trip.id),
                rotationDegrees = rotation,
                modifier = Modifier.size(width = 72.dp, height = 76.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = TimezoneClock.formatDateRange(trip.trip.startDate, trip.trip.endDate),
                    style = MaterialTheme.typography.labelMedium,
                    color = p.terracotta
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = trip.trip.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = p.inkPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                CountryChipRow(trip)
            }
        }

        PerforatedDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, bottom = 14.dp, top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "$daysCount ${if (daysCount == 1) "Day" else "Days"} · ${inRangeExpenses.size} Expenses",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
                if (trip.trip.calendarEventId != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = p.olive,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Google Calendar synced",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.olive
                        )
                    }
                }
            }
            Text(
                text = CurrencyConverter.formatAmount(totalHome, homeCurrencyCode),
                style = MaterialTheme.typography.titleLarge,
                color = p.inkPrimary
            )
        }
    }
}

fun sumInHome(
    expenses: List<ExpenseEntity>,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>
): Double = CurrencyConverter.sumExpensesInHome(expenses, homeCurrencyCode, usdRates)
