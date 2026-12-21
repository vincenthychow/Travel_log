package com.travellog.app.ui.trip

import android.Manifest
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.travellog.app.data.local.AppSettings
import com.travellog.app.data.local.CountryEntity
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.data.repository.CalendarSyncManager
import com.travellog.app.data.repository.DeviceCalendar
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.domain.TripExpenseFilter
import com.travellog.app.ui.components.BoardingPassCard
import com.travellog.app.ui.components.CountryPickerSheet
import com.travellog.app.ui.components.CountryStampChip
import com.travellog.app.ui.theme.LocalTravelPalette
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateEditTripScreen(
    existingTrip: TripWithCountries?,
    existingTripExpenses: List<ExpenseEntity> = emptyList(),
    allCountries: List<CountryEntity>,
    settings: AppSettings,
    calendarSyncManager: CalendarSyncManager,
    onSave: (
        existingId: Long?,
        name: String,
        startDate: String,
        endDate: String,
        countryCodes: List<String>,
        syncToCalendar: Boolean,
        calendarId: Long?,
        dayCountryCodes: Map<String, List<String>>
    ) -> Unit,
    onBack: () -> Unit
) {
    val p = LocalTravelPalette.current
    val scope = rememberCoroutineScope()

    var name by remember(existingTrip) { mutableStateOf(existingTrip?.trip?.name ?: "") }
    var startDate by remember(existingTrip) {
        mutableStateOf(existingTrip?.trip?.startDate ?: TimezoneClock.todayLocalDate())
    }
    var endDate by remember(existingTrip) {
        mutableStateOf(
            existingTrip?.trip?.endDate
                ?: LocalDate.parse(TimezoneClock.todayLocalDate()).plusDays(4).toString()
        )
    }
    var selectedCodes by remember(existingTrip) {
        mutableStateOf<List<String>>(existingTrip?.orderedCountries?.map { it.code } ?: emptyList())
    }
    var dayCountryCodes by remember(existingTrip) {
        mutableStateOf<Map<String, List<String>>>(existingTrip?.dayCountryCodesMap ?: emptyMap())
    }
    val initialDaysCount = remember(startDate, endDate) {
        TimezoneClock.tripDaysBetween(startDate, endDate).size
    }
    var dayCountriesExpanded by remember { mutableStateOf(initialDaysCount <= 14) }
    var openDayMenuDate by remember { mutableStateOf<String?>(null) }

    var syncToCalendar by remember(existingTrip) {
        mutableStateOf(existingTrip?.trip?.calendarId != null)
    }
    var calendars by remember { mutableStateOf<List<DeviceCalendar>>(emptyList()) }
    var selectedCalendarId by remember(existingTrip, settings) {
        mutableStateOf(existingTrip?.trip?.calendarId ?: settings.defaultCalendarId)
    }
    var calendarMenuOpen by remember { mutableStateOf(false) }

    var showCountryPicker by remember { mutableStateOf(false) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    var showOutsideRangeWarning by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val outsideExpenses = remember(existingTrip, existingTripExpenses, startDate, endDate) {
        if (existingTrip != null) {
            TripExpenseFilter.outsideRange(existingTripExpenses, startDate, endDate)
        } else {
            emptyList()
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.all { it }
        if (granted) {
            scope.launch {
                val list = calendarSyncManager.listWritableCalendars()
                calendars = list
                if (selectedCalendarId == null) {
                    selectedCalendarId = list.firstOrNull()?.id
                }
            }
        } else {
            syncToCalendar = false
        }
    }

    LaunchedEffect(syncToCalendar) {
        if (syncToCalendar && calendarSyncManager.hasCalendarPermissions()) {
            val list = calendarSyncManager.listWritableCalendars()
            calendars = list
            if (selectedCalendarId == null) {
                selectedCalendarId = list.firstOrNull()?.id
            }
        }
    }

    val countryMap = remember(allCountries) { allCountries.associateBy { it.code } }
    val selectedCountries = remember(selectedCodes, countryMap) {
        selectedCodes.mapNotNull { countryMap[it] }
    }
    val tripDays = remember(startDate, endDate) {
        TimezoneClock.tripDaysBetween(startDate, endDate)
    }
    val daysCount = tripDays.size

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
                        text = if (existingTrip != null) "Edit Trip" else "Plan New Trip",
                        style = MaterialTheme.typography.headlineSmall,
                        color = p.inkPrimary
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Trip Name
            BoardingPassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("TRIP NAME", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            validationError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("e.g. Autumn in Kyoto & Seoul") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.terracotta,
                            unfocusedBorderColor = p.hairline
                        )
                    )
                }
            }

            // Destinations (1–10 Countries)
            BoardingPassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DESTINATIONS (${selectedCodes.size} / 10)",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted
                        )
                        TextButton(onClick = { showCountryPicker = true }) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = p.terracotta, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Choose Countries/Regions", color = p.terracotta)
                        }
                    }

                    if (selectedCountries.isEmpty()) {
                        Text(
                            text = "Select 1 to 10 countries/regions. Currencies for expenses will automatically match your destinations.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.inkMuted
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            selectedCountries.forEach { country ->
                                CountryStampChip(
                                    country = country,
                                    onRemove = {
                                        val updatedCodes = selectedCodes.filterNot { it == country.code }
                                        selectedCodes = updatedCodes
                                        dayCountryCodes = TripExpenseFilter.sanitizeDayCountries(
                                            dayCountryCodes,
                                            startDate,
                                            endDate,
                                            updatedCodes
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Dates
            BoardingPassCard(onClick = { showDateRangePicker = true }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.DateRange,
                            contentDescription = null,
                            tint = p.terracotta
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("DATES", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = TimezoneClock.formatDateRange(startDate, endDate),
                                style = MaterialTheme.typography.titleMedium,
                                color = p.inkPrimary
                            )
                        }
                    }
                    Text(
                        text = "$daysCount ${if (daysCount == 1) "day" else "days"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = p.olive
                    )
                }
            }

            // Optional Countries by Day
            if (selectedCountries.isNotEmpty()) {
                BoardingPassCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { dayCountriesExpanded = !dayCountriesExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "COUNTRIES/REGIONS BY DAY (OPTIONAL)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.inkMuted
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Optional: assign one or more trip countries/regions to each day to filter expense currencies.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.inkMuted
                                )
                            }
                            Icon(
                                imageVector = if (dayCountriesExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (dayCountriesExpanded) "Collapse" else "Expand",
                                tint = p.terracotta
                            )
                        }

                        if (dayCountriesExpanded) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                tripDays.forEachIndexed { idx, dayIso ->
                                    val assignedCodes = dayCountryCodes[dayIso].orEmpty()
                                        .filter { it in selectedCodes }
                                    val assignedCountries = assignedCodes.mapNotNull { countryMap[it] }

                                    Column {
                                        Text(
                                            text = "Day ${(idx + 1).toString().padStart(2, '0')} · ${TimezoneClock.formatStampDate(dayIso)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = p.inkPrimary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(p.paperInset)
                                                    .border(1.dp, p.hairline, RoundedCornerShape(10.dp))
                                                    .clickable { openDayMenuDate = dayIso }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (assignedCountries.isEmpty()) {
                                                        "All trip countries/regions (optional)"
                                                    } else {
                                                        assignedCountries.joinToString(", ") { "${it.flagEmoji} ${it.name}" }
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (assignedCountries.isEmpty()) p.inkMuted else p.inkPrimary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Icon(
                                                    imageVector = Icons.Outlined.ArrowDropDown,
                                                    contentDescription = "Choose countries/regions for day ${idx + 1}",
                                                    tint = p.inkMuted
                                                )
                                            }

                                            DropdownMenu(
                                                expanded = openDayMenuDate == dayIso,
                                                onDismissRequest = { openDayMenuDate = null }
                                            ) {
                                                selectedCountries.forEach { country ->
                                                    val isSelected = country.code in assignedCodes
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
                                                            val nextList = if (isSelected) {
                                                                assignedCodes.filterNot { it == country.code }
                                                            } else {
                                                                assignedCodes + country.code
                                                            }
                                                            val nextMap = dayCountryCodes.toMutableMap()
                                                            if (nextList.isEmpty()) {
                                                                nextMap.remove(dayIso)
                                                            } else {
                                                                nextMap[dayIso] = nextList
                                                            }
                                                            dayCountryCodes = nextMap
                                                        }
                                                    )
                                                }
                                                HorizontalDivider(color = p.hairline)
                                                if (assignedCodes.isNotEmpty()) {
                                                    DropdownMenuItem(
                                                        text = { Text("Clear", color = p.inkMuted) },
                                                        onClick = {
                                                            dayCountryCodes = dayCountryCodes - dayIso
                                                            openDayMenuDate = null
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text("Done", color = p.terracotta) },
                                                    onClick = { openDayMenuDate = null }
                                                )
                                            }
                                        }

                                        if (assignedCountries.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                assignedCountries.forEach { country ->
                                                    CountryStampChip(
                                                        country = country,
                                                        onRemove = {
                                                            val nextList = assignedCodes.filterNot { it == country.code }
                                                            val nextMap = dayCountryCodes.toMutableMap()
                                                            if (nextList.isEmpty()) {
                                                                nextMap.remove(dayIso)
                                                            } else {
                                                                nextMap[dayIso] = nextList
                                                            }
                                                            dayCountryCodes = nextMap
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Google Calendar One-Way Push
            BoardingPassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = p.olive
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Sync to Google Calendar",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = p.inkPrimary
                                )
                                Text(
                                    text = "Pushes trip dates automatically to your phone calendar",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.inkMuted
                                )
                            }
                        }
                        Switch(
                            checked = syncToCalendar,
                            onCheckedChange = { enabled ->
                                syncToCalendar = enabled
                                if (enabled && !calendarSyncManager.hasCalendarPermissions()) {
                                    calendarPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_CALENDAR,
                                            Manifest.permission.WRITE_CALENDAR
                                        )
                                    )
                                }
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = p.olive)
                        )
                    }

                    if (syncToCalendar && calendars.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val chosen = calendars.firstOrNull { it.id == selectedCalendarId } ?: calendars.first()
                        selectedCalendarId = chosen.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(p.paperInset)
                                .clickable { calendarMenuOpen = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${chosen.displayName} (${chosen.accountName})",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.inkPrimary
                            )
                            Text("Change", style = MaterialTheme.typography.labelLarge, color = p.terracotta)

                            DropdownMenu(
                                expanded = calendarMenuOpen,
                                onDismissRequest = { calendarMenuOpen = false }
                            ) {
                                calendars.forEach { cal ->
                                    DropdownMenuItem(
                                        text = {
                                            Text("${cal.displayName} · ${cal.accountName}")
                                        },
                                        onClick = {
                                            selectedCalendarId = cal.id
                                            calendarMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.error
                )
            }

            Button(
                onClick = {
                    if (name.isBlank()) {
                        validationError = "Please enter a trip name."
                        return@Button
                    }
                    if (selectedCodes.isEmpty()) {
                        validationError = "Please select at least 1 destination country/region."
                        return@Button
                    }
                    if (existingTrip != null && outsideExpenses.isNotEmpty()) {
                        showOutsideRangeWarning = true
                        return@Button
                    }
                    val cleanedDayCountries = TripExpenseFilter.sanitizeDayCountries(
                        dayCountries = dayCountryCodes,
                        startDate = startDate,
                        endDate = endDate,
                        tripCountryCodes = selectedCodes
                    )
                    onSave(
                        existingTrip?.trip?.id,
                        name.trim(),
                        startDate,
                        endDate,
                        selectedCodes,
                        syncToCalendar,
                        selectedCalendarId,
                        cleanedDayCountries
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = if (existingTrip != null) "Save Trip Changes" else "Create Trip",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showCountryPicker) {
        CountryPickerSheet(
            allCountries = allCountries,
            selectedCodes = selectedCodes,
            maxSelections = 10,
            onToggleCountry = { country ->
                val updatedCodes = if (country.code in selectedCodes) {
                    selectedCodes.filterNot { it == country.code }
                } else if (selectedCodes.size < 10) {
                    selectedCodes + country.code
                } else {
                    selectedCodes
                }
                selectedCodes = updatedCodes
                dayCountryCodes = TripExpenseFilter.sanitizeDayCountries(
                    dayCountryCodes,
                    startDate,
                    endDate,
                    updatedCodes
                )
            },
            onDismiss = { showCountryPicker = false }
        )
    }

    if (showDateRangePicker) {
        val startMs = runCatching { LocalDate.parse(startDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        val endMs = runCatching { LocalDate.parse(endDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        val rangeState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = startMs,
            initialSelectedEndDateMillis = endMs
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = rangeState.selectedStartDateMillis
                        val e = rangeState.selectedEndDateMillis ?: s
                        if (s != null && e != null) {
                            startDate = Instant.ofEpochMilli(s).atZone(ZoneOffset.UTC).toLocalDate().toString()
                            endDate = Instant.ofEpochMilli(e).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        }
                        showDateRangePicker = false
                    }
                ) { Text("Apply", color = p.terracotta) }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) { Text("Cancel") }
            }
        ) {
            DateRangePicker(
                state = rangeState,
                modifier = Modifier.height(480.dp)
            )
        }
    }

    if (showOutsideRangeWarning) {
        val expenseCount = outsideExpenses.size
        val dayCount = outsideExpenses.map { it.localDate }.distinct().size
        AlertDialog(
            onDismissRequest = { showOutsideRangeWarning = false },
            title = { Text("Expenses Outside New Dates") },
            text = {
                Text(
                    text = "$expenseCount expense${if (expenseCount == 1) "" else "s"} across $dayCount day${if (dayCount == 1) "" else "s"} fall outside the updated trip dates.\n\nThey will NOT be deleted, and they will NOT be counted toward this trip's total while outside those dates. They will automatically link back and count again if you edit this trip or create another trip covering those days later."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOutsideRangeWarning = false
                        val cleanedDayCountries = TripExpenseFilter.sanitizeDayCountries(
                            dayCountries = dayCountryCodes,
                            startDate = startDate,
                            endDate = endDate,
                            tripCountryCodes = selectedCodes
                        )
                        onSave(
                            existingTrip?.trip?.id,
                            name.trim(),
                            startDate,
                            endDate,
                            selectedCodes,
                            syncToCalendar,
                            selectedCalendarId,
                            cleanedDayCountries
                        )
                    }
                ) {
                    Text("Update Trip", color = p.terracotta)
                }
            },
            dismissButton = {
                TextButton(onClick = { showOutsideRangeWarning = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
