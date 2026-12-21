package com.travellog.app.ui.settings

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.travellog.app.BuildConfig
import com.travellog.app.data.local.AppSettings
import com.travellog.app.data.local.CountryEntity
import com.travellog.app.data.local.ThemeMode
import com.travellog.app.data.repository.BackupEstimate
import com.travellog.app.data.repository.BackupRepository
import com.travellog.app.data.repository.CalendarSyncManager
import com.travellog.app.data.repository.CurrencyRepository
import com.travellog.app.data.repository.DeviceCalendar
import com.travellog.app.data.repository.RestoreMode
import com.travellog.app.ui.components.BoardingPassCard
import com.travellog.app.ui.theme.LocalTravelPalette
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    allCountries: List<CountryEntity>,
    ratesCount: Int,
    currencyRepository: CurrencyRepository,
    calendarSyncManager: CalendarSyncManager,
    backupRepository: BackupRepository,
    onSetHomeCurrency: (String) -> Unit,
    onSetDefaultCalendar: (Long?, String?) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onBack: () -> Unit
) {
    val p = LocalTravelPalette.current
    val scope = rememberCoroutineScope()

    var refreshingRates by remember { mutableStateOf(false) }
    var refreshStatusMsg by remember { mutableStateOf<String?>(null) }
    var showHomeCurrencyDialog by remember { mutableStateOf(false) }
    var showCalendarDialog by remember { mutableStateOf(false) }
    var calendars by remember { mutableStateOf<List<DeviceCalendar>>(emptyList()) }

    // Backup & Restore state
    var backupEstimate by remember { mutableStateOf<BackupEstimate?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var backupStatusMsg by remember { mutableStateOf<String?>(null) }
    var backupStatusIsError by remember { mutableStateOf(false) }

    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf("") }
    var pendingExportIncludeCamera by remember { mutableStateOf(false) }

    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }

    val exportDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pwd = pendingExportPassword
        val includeCam = pendingExportIncludeCamera
        pendingExportPassword = ""
        if (uri != null && pwd.isNotEmpty()) {
            scope.launch {
                backupBusy = true
                backupStatusMsg = null
                backupStatusIsError = false
                backupRepository.exportEncryptedBackup(
                    destinationUri = uri,
                    password = pwd.toCharArray(),
                    includeCameraPhotos = includeCam
                ).onSuccess { report ->
                    backupStatusMsg = "Exported ${report.tripsCount} trip(s), ${report.expensesCount} expense(s), ${report.mediaCount} media (${formatBytes(report.archiveSizeBytes)})."
                    backupStatusIsError = false
                }.onFailure { err ->
                    backupStatusMsg = "Export failed: ${err.message ?: "Unknown error"}"
                    backupStatusIsError = true
                }
                backupBusy = false
            }
        }
    }

    val importDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            showImportDialog = true
        }
    }

    val calendarPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            scope.launch {
                calendars = calendarSyncManager.listWritableCalendars()
                showCalendarDialog = true
            }
        }
    }

    LaunchedEffect(Unit) {
        if (calendarSyncManager.hasCalendarPermissions()) {
            calendars = calendarSyncManager.listWritableCalendars()
        }
        backupEstimate = backupRepository.estimateBackup()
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
                        text = "Settings & Sync",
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
            // Currency & Live Rates
            BoardingPassCard(showTopAccent = true) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CurrencyExchange, contentDescription = null, tint = p.terracotta)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Currency & Exchange Rates", style = MaterialTheme.typography.titleMedium, color = p.inkPrimary)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showHomeCurrencyDialog = true }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Home Currency", style = MaterialTheme.typography.titleSmall, color = p.inkPrimary)
                            Text("Trip totals are converted to this currency", style = MaterialTheme.typography.bodySmall, color = p.inkMuted)
                        }
                        Text(settings.homeCurrencyCode, style = MaterialTheme.typography.titleMedium, color = p.terracotta)
                    }

                    HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 10.dp))

                    val lastSyncText = if (settings.lastCurrencySyncMs > 0L) {
                        SimpleDateFormat("d MMM yyyy, HH:mm", Locale.ENGLISH).format(Date(settings.lastCurrencySyncMs))
                    } else "Never"

                    Text(
                        text = "${allCountries.size} countries/regions · $ratesCount currencies · Source: ${settings.currencySourceLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkMuted
                    )
                    Text(
                        text = "Last updated: $lastSyncText",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.inkMuted
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Currency list and exchange rates update automatically each time the app opens. New rates apply only to newly logged expenses and never alter previous days.",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkMuted
                    )

                    if (refreshStatusMsg != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(refreshStatusMsg!!, style = MaterialTheme.typography.bodySmall, color = p.olive)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = {
                            scope.launch {
                                refreshingRates = true
                                refreshStatusMsg = null
                                currencyRepository.forceRefresh()
                                    .onSuccess { rep ->
                                        refreshStatusMsg = "Updated ${rep.countriesCount} countries/regions & ${rep.ratesCount} rates (${rep.sourceLabel})."
                                    }
                                    .onFailure {
                                        refreshStatusMsg = "Update failed: ${it.message ?: "Check connection"}"
                                    }
                                refreshingRates = false
                            }
                        },
                        enabled = !refreshingRates,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                        shape = RoundedCornerShape(50)
                    ) {
                        if (refreshingRates) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Updating...", color = Color.White)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh Currency & Rates Now", color = Color.White)
                        }
                    }
                }
            }

            // Encrypted Backup & Restore
            BoardingPassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = p.terracotta)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Encrypted Backup & Restore", style = MaterialTheme.typography.titleMedium, color = p.inkPrimary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Export an AES-256 encrypted .tlog archive containing your trips, expenses, settings, and imported media. Save directly to Google Drive, OneDrive, or local storage via Android's file picker.",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkMuted
                    )
                    backupEstimate?.let { est ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${est.tripsCount} trip(s) · ${est.expensesCount} expense(s) · ${est.importedMediaCount} imported (${formatBytes(est.importedMediaBytes)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted
                        )
                    }
                    if (backupStatusMsg != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = backupStatusMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (backupStatusIsError) p.error else p.olive
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                scope.launch {
                                    backupEstimate = backupRepository.estimateBackup()
                                    showExportDialog = true
                                }
                            },
                            enabled = !backupBusy,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                            shape = RoundedCornerShape(50)
                        ) {
                            if (backupBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.Upload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export", color = Color.White)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                importDocLauncher.launch(arrayOf("*/*"))
                            },
                            enabled = !backupBusy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, tint = p.terracotta, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import", color = p.terracotta)
                        }
                    }
                }
            }

            // Google Calendar Default
            BoardingPassCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (calendarSyncManager.hasCalendarPermissions()) {
                                scope.launch {
                                    calendars = calendarSyncManager.listWritableCalendars()
                                    showCalendarDialog = true
                                }
                            } else {
                                calendarPermLauncher.launch(
                                    arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                                )
                            }
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = p.olive)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Default Google Calendar", style = MaterialTheme.typography.titleSmall, color = p.inkPrimary)
                            Text(
                                text = settings.defaultCalendarName ?: "Tap to choose calendar",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.inkMuted
                            )
                        }
                    }
                    Text("Select", style = MaterialTheme.typography.labelLarge, color = p.terracotta)
                }
            }

            // Theme Appearance
            BoardingPassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Palette, contentDescription = null, tint = p.brass)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Journal Appearance", style = MaterialTheme.typography.titleMedium, color = p.inkPrimary)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSetThemeMode(mode) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                colors = RadioButtonDefaults.colors(selectedColor = p.terracotta)
                            )
                            Text(mode.label, style = MaterialTheme.typography.bodyMedium, color = p.inkPrimary)
                        }
                    }
                }
            }

            Text(
                text = "Travel Log v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = p.inkMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showHomeCurrencyDialog) {
        val distinctCurrencies = remember(allCountries) {
            allCountries.map { it.currencyCode to it.currencyName }.distinctBy { it.first }.sortedBy { it.first }
        }
        var q by remember { mutableStateOf("") }
        val filtered = remember(distinctCurrencies, q) {
            val lq = q.trim().lowercase()
            if (lq.isEmpty()) distinctCurrencies
            else distinctCurrencies.filter { (code, name) ->
                code.lowercase().contains(lq) || name.lowercase().contains(lq)
            }
        }
        AlertDialog(
            onDismissRequest = { showHomeCurrencyDialog = false },
            title = { Text("Choose Home Currency") },
            text = {
                Column {
                    OutlinedTextField(
                        value = q,
                        onValueChange = { q = it },
                        placeholder = { Text("Search HKD, USD, EUR...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(filtered, key = { it.first }) { (code, name) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSetHomeCurrency(code)
                                        showHomeCurrencyDialog = false
                                    }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(code, style = MaterialTheme.typography.titleSmall, color = p.inkPrimary)
                                Text(name, style = MaterialTheme.typography.bodySmall, color = p.inkMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHomeCurrencyDialog = false }) { Text("Close") }
            }
        )
    }

    if (showCalendarDialog) {
        AlertDialog(
            onDismissRequest = { showCalendarDialog = false },
            title = { Text("Choose Default Calendar") },
            text = {
                if (calendars.isEmpty()) {
                    Text("No writable Google or device calendars found on this phone.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        items(calendars, key = { it.id }) { cal ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSetDefaultCalendar(cal.id, "${cal.displayName} (${cal.accountName})")
                                        showCalendarDialog = false
                                    }
                                    .padding(vertical = 10.dp)
                            ) {
                                Column {
                                    Text(cal.displayName, style = MaterialTheme.typography.titleSmall, color = p.inkPrimary)
                                    Text(cal.accountName, style = MaterialTheme.typography.bodySmall, color = p.inkMuted)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCalendarDialog = false }) { Text("Close") }
            }
        )
    }

    if (showExportDialog) {
        ExportBackupDialog(
            estimate = backupEstimate,
            onDismiss = { showExportDialog = false },
            onConfirm = { password, includeCamera ->
                showExportDialog = false
                pendingExportPassword = password
                pendingExportIncludeCamera = includeCamera
                val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                exportDocLauncher.launch("TravelLog_Backup_$dateStamp.tlog")
            }
        )
    }

    if (showImportDialog && pendingImportUri != null) {
        ImportBackupDialog(
            onDismiss = {
                showImportDialog = false
                pendingImportUri = null
            },
            onConfirm = { password, mode ->
                val uri = pendingImportUri
                showImportDialog = false
                pendingImportUri = null
                if (uri != null) {
                    scope.launch {
                        backupBusy = true
                        backupStatusMsg = null
                        backupStatusIsError = false
                        backupRepository.importEncryptedBackup(
                            sourceUri = uri,
                            password = password.toCharArray(),
                            mode = mode
                        ).onSuccess { report ->
                            val modeLabel = if (report.mode == RestoreMode.REPLACE) "Replaced" else "Merged"
                            backupStatusMsg = "$modeLabel: ${report.tripsRestored} trip(s), ${report.expensesRestored} expense(s), ${report.mediaRestored} media item(s)."
                            backupStatusIsError = false
                            backupEstimate = backupRepository.estimateBackup()
                        }.onFailure { err ->
                            backupStatusMsg = "Restore failed: ${err.message ?: "Incorrect passphrase or invalid file"}"
                            backupStatusIsError = true
                        }
                        backupBusy = false
                    }
                }
            }
        )
    }
}

@Composable
private fun ExportBackupDialog(
    estimate: BackupEstimate?,
    onDismiss: () -> Unit,
    onConfirm: (password: String, includeCameraPhotos: Boolean) -> Unit
) {
    val p = LocalTravelPalette.current
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var includeCamera by remember { mutableStateOf(false) }

    val cameraCount = estimate?.linkedCameraPhotosCount ?: 0
    val cameraBytes = estimate?.linkedCameraPhotosBytes ?: 0L
    val canIncludeCamera = cameraCount > 0

    val errorMsg = when {
        password.isNotEmpty() && password.length < 6 -> "Passphrase must be at least 6 characters"
        confirmPassword.isNotEmpty() && password != confirmPassword -> "Passphrases do not match"
        else -> null
    }
    val canSubmit = password.length >= 6 && password == confirmPassword

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export Encrypted Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Choose a passphrase to encrypt this backup. Remember it — Travel Log cannot recover your data without it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.inkMuted
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Passphrase (min 6 chars)") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPassword) "Hide passphrase" else "Show passphrase"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm Passphrase") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg, style = MaterialTheme.typography.labelSmall, color = p.error)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = canIncludeCamera) { includeCamera = !includeCamera },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = includeCamera,
                        onCheckedChange = if (canIncludeCamera) ({ includeCamera = it }) else null,
                        enabled = canIncludeCamera,
                        colors = CheckboxDefaults.colors(checkedColor = p.terracotta)
                    )
                    Column {
                        Text(
                            text = "Include linked Camera photos",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (canIncludeCamera) p.inkPrimary else p.inkMuted
                        )
                        Text(
                            text = if (canIncludeCamera) {
                                "$cameraCount photo(s) · ~${formatBytes(cameraBytes)}"
                            } else {
                                "No linked camera photos available (or gallery permission not granted)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = p.inkMuted
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSubmit,
                onClick = { onConfirm(password, includeCamera && canIncludeCamera) }
            ) {
                Text("Choose Location", color = if (canSubmit) p.terracotta else p.inkMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ImportBackupDialog(
    onDismiss: () -> Unit,
    onConfirm: (password: String, mode: RestoreMode) -> Unit
) {
    val p = LocalTravelPalette.current
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(RestoreMode.MERGE) }

    val canSubmit = password.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Encrypted Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Backup Passphrase") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPassword) "Hide passphrase" else "Show passphrase"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Restore Mode", style = MaterialTheme.typography.labelMedium, color = p.inkPrimary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { mode = RestoreMode.MERGE },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = mode == RestoreMode.MERGE,
                        onClick = { mode = RestoreMode.MERGE },
                        colors = RadioButtonDefaults.colors(selectedColor = p.terracotta)
                    )
                    Column {
                        Text("Merge (Recommended)", style = MaterialTheme.typography.bodySmall, color = p.inkPrimary)
                        Text("Adds missing trips, expenses & media without deleting current data.", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { mode = RestoreMode.REPLACE },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = mode == RestoreMode.REPLACE,
                        onClick = { mode = RestoreMode.REPLACE },
                        colors = RadioButtonDefaults.colors(selectedColor = p.error)
                    )
                    Column {
                        Text("Replace All Data", style = MaterialTheme.typography.bodySmall, color = p.error)
                        Text("Deletes all current trips, expenses & imported media first.", style = MaterialTheme.typography.labelSmall, color = p.inkMuted)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSubmit,
                onClick = { onConfirm(password, mode) }
            ) {
                Text(
                    text = if (mode == RestoreMode.REPLACE) "Replace & Restore" else "Merge Backup",
                    color = if (!canSubmit) p.inkMuted else if (mode == RestoreMode.REPLACE) p.error else p.terracotta
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
