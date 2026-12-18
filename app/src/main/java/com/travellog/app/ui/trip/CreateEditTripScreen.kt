package com.travellog.app.ui.trip

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.travellog.app.data.local.AppSettings
import com.travellog.app.data.local.CountryEntity
import com.travellog.app.data.local.DiaryStorageType
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.data.remote.OneDriveGraphClient
import com.travellog.app.data.repository.CalendarSyncManager
import com.travellog.app.data.repository.DeviceCalendar
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.ui.components.BoardingPassCard
import com.travellog.app.ui.components.CountryPickerSheet
import com.travellog.app.ui.components.CountryStampChip
import com.travellog.app.ui.components.OneDriveFolderDialog
import com.travellog.app.ui.theme.LocalTravelPalette
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateEditTripScreen(
    existingTrip: TripWithCountries?,
    allCountries: List<CountryEntity>,
    settings: AppSettings,
    calendarSyncManager: CalendarSyncManager,
    oneDriveClient: OneDriveGraphClient,
    onOpenSettingsForOneDrive: () -> Unit,
    onSave: (
        existingId: Long?,
        name: String,
        startDate: String,
        endDate: String,
        countryCodes: List<String>,
        syncToCalendar: Boolean,
        calendarId: Long?,
        diaryStorageType: String,
        diaryFolderRef: String?,
        diaryFolderDisplayName: String?
    ) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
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

    var syncToCalendar by remember(existingTrip) {
        mutableStateOf(existingTrip?.trip?.calendarId != null)
    }
    var calendars by remember { mutableStateOf<List<DeviceCalendar>>(emptyList()) }
    var selectedCalendarId by remember(existingTrip, settings) {
        mutableStateOf(existingTrip?.trip?.calendarId ?: settings.defaultCalendarId)
    }
    var calendarMenuOpen by remember { mutableStateOf(false) }

    var diaryStorageType by remember(existingTrip) {
        mutableStateOf(existingTrip?.trip?.diaryStorageType ?: DiaryStorageType.NONE)
    }
    var diaryFolderRef by remember(existingTrip) { mutableStateOf(existingTrip?.trip?.diaryFolderRef) }
    var diaryFolderName by remember(existingTrip) { mutableStateOf(existingTrip?.trip?.diaryFolderDisplayName) }

    var showCountryPicker by remember { mutableStateOf(false) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    var showOneDrivePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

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
            diaryStorageType = DiaryStorageType.LOCAL_SAF
            diaryFolderRef = uri.toString()
            diaryFolderName = display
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
    val daysCount = remember(startDate, endDate) {
        TimezoneClock.tripDaysBetween(startDate, endDate).size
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
                            Text("Choose Countries", color = p.terracotta)
                        }
                    }

                    if (selectedCountries.isEmpty()) {
                        Text(
                            text = "Select 1 to 10 countries. Currencies for expenses will automatically match your destinations.",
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
                                        selectedCodes = selectedCodes.filterNot { it == country.code }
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

            // Diary Folder Selection (Optional)
            BoardingPassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "TRIP DIARY FOLDER (OPTIONAL)",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.inkMuted
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (diaryStorageType == DiaryStorageType.NONE || diaryFolderName.isNullOrBlank()) {
                            "Choose a OneDrive or local phone folder where this trip's daily diaries live."
                        } else {
                            val kind = if (diaryStorageType == DiaryStorageType.ONEDRIVE) "OneDrive" else "Local Folder"
                            "$kind: $diaryFolderName"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (diaryStorageType == DiaryStorageType.NONE) p.inkMuted else p.olive
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { safFolderLauncher.launch(null) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (diaryStorageType == DiaryStorageType.LOCAL_SAF) p.olive else p.hairline
                            )
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Local Folder")
                        }
                        OutlinedButton(
                            onClick = {
                                if (settings.isOneDriveSignedIn) {
                                    showOneDrivePicker = true
                                } else {
                                    onOpenSettingsForOneDrive()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (diaryStorageType == DiaryStorageType.ONEDRIVE) p.olive else p.hairline
                            )
                        ) {
                            Icon(Icons.Outlined.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (settings.isOneDriveSignedIn) "OneDrive" else "Connect OneDrive")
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
                        validationError = "Please select at least 1 destination country."
                        return@Button
                    }
                    onSave(
                        existingTrip?.trip?.id,
                        name.trim(),
                        startDate,
                        endDate,
                        selectedCodes,
                        syncToCalendar,
                        selectedCalendarId,
                        diaryStorageType,
                        diaryFolderRef,
                        diaryFolderName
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
                selectedCodes = if (country.code in selectedCodes) {
                    selectedCodes.filterNot { it == country.code }
                } else if (selectedCodes.size < 10) {
                    selectedCodes + country.code
                } else {
                    selectedCodes
                }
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

    if (showOneDrivePicker) {
        OneDriveFolderDialog(
            client = oneDriveClient,
            onSelectFolder = { folderId, displayPath ->
                diaryStorageType = DiaryStorageType.ONEDRIVE
                diaryFolderRef = folderId
                diaryFolderName = displayPath
                showOneDrivePicker = false
            },
            onDismiss = { showOneDrivePicker = false }
        )
    }
}
