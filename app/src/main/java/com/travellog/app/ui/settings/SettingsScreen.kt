package com.travellog.app.ui.settings

import android.Manifest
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
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.travellog.app.BuildConfig
import com.travellog.app.data.local.AppSettings
import com.travellog.app.data.local.CountryEntity
import com.travellog.app.data.local.ThemeMode
import com.travellog.app.data.repository.CalendarSyncManager
import com.travellog.app.data.repository.CurrencyRepository
import com.travellog.app.data.repository.DeviceCalendar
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
                        text = "${allCountries.size} countries · $ratesCount currencies · Source: ${settings.currencySourceLabel}",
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
                                        refreshStatusMsg = "Updated ${rep.countriesCount} countries & ${rep.ratesCount} rates (${rep.sourceLabel})."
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
}
