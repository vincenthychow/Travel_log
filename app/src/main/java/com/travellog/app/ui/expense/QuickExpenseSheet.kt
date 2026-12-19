package com.travellog.app.ui.expense

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travellog.app.data.local.ExpenseCategory
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.domain.CountryCurrencyInfo
import com.travellog.app.domain.CurrencyConverter
import com.travellog.app.domain.FrozenTimestamp
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.domain.TripExpenseFilter
import com.travellog.app.ui.components.categoryVisual
import com.travellog.app.ui.theme.FrauncesFamily
import com.travellog.app.ui.theme.LocalTravelPalette
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickExpenseSheet(
    trip: TripWithCountries,
    homeCurrencyCode: String,
    usdRates: Map<String, Double>,
    today: String = TimezoneClock.todayLocalDate(),
    initialLocalDate: String? = null,
    existingExpense: ExpenseEntity? = null,
    onSave: (
        existingId: Long?,
        amount: Double,
        currencyCode: String,
        purpose: String,
        category: String?,
        timestamp: FrozenTimestamp
    ) -> Unit,
    onDelete: ((Long) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val p = LocalTravelPalette.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var frozenTs by remember(existingExpense, initialLocalDate) {
        val now = TimezoneClock.captureNow()
        mutableStateOf(
            when {
                existingExpense != null -> FrozenTimestamp(
                    localDate = existingExpense.localDate,
                    localTime = existingExpense.localTime,
                    capturedZoneId = existingExpense.capturedZoneId,
                    capturedUtcOffset = existingExpense.capturedUtcOffset
                )
                !initialLocalDate.isNullOrBlank() && initialLocalDate != now.localDate -> now.copy(
                    localDate = initialLocalDate
                )
                else -> now
            }
        )
    }

    val dayCountries = remember(trip, frozenTs.localDate) {
        trip.countriesForDay(frozenTs.localDate)
    }
    val currencyOptions = remember(trip, frozenTs.localDate) {
        val tripInfos = trip.orderedCountries.map {
            CountryCurrencyInfo(
                countryCode = it.code,
                countryName = it.name,
                currencyCode = it.currencyCode,
                currencyName = it.currencyName,
                currencySymbol = it.currencySymbol,
                flagEmoji = it.flagEmoji
            )
        }
        val dayInfos = dayCountries.map {
            CountryCurrencyInfo(
                countryCode = it.code,
                countryName = it.name,
                currencyCode = it.currencyCode,
                currencyName = it.currencyName,
                currencySymbol = it.currencySymbol,
                flagEmoji = it.flagEmoji
            )
        }
        CurrencyConverter.currencyOptionsForDay(tripInfos, dayInfos)
    }

    var amountText by remember(existingExpense) {
        mutableStateOf(
            existingExpense?.amount?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var selectedCurrency by remember(existingExpense, trip, initialLocalDate) {
        mutableStateOf(
            when {
                existingExpense != null && currencyOptions.any { it.currencyCode == existingExpense.currencyCode } ->
                    existingExpense.currencyCode
                currencyOptions.size == 1 ->
                    currencyOptions.first().currencyCode
                else ->
                    trip.trip.lastUsedCurrencyCode?.takeIf { code ->
                        currencyOptions.any { it.currencyCode == code }
                    }
                        ?: currencyOptions.firstOrNull()?.currencyCode
                        ?: homeCurrencyCode
            }
        )
    }
    LaunchedEffect(currencyOptions) {
        if (currencyOptions.size == 1) {
            selectedCurrency = currencyOptions.first().currencyCode
        } else if (currencyOptions.isNotEmpty() && currencyOptions.none { it.currencyCode == selectedCurrency }) {
            selectedCurrency = trip.trip.lastUsedCurrencyCode?.takeIf { code ->
                currencyOptions.any { it.currencyCode == code }
            } ?: currencyOptions.first().currencyCode
        }
    }

    var purpose by remember(existingExpense) { mutableStateOf(existingExpense?.purpose ?: "") }
    var selectedCategory by remember(existingExpense) { mutableStateOf(existingExpense?.category) }

    var currencyDropdownExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val parsedAmount = amountText.toDoubleOrNull()
    val convertedPreview = remember(parsedAmount, selectedCurrency, homeCurrencyCode, usdRates, existingExpense) {
        if (parsedAmount == null || parsedAmount <= 0.0) {
            null
        } else if (
            existingExpense != null &&
            existingExpense.currencyCode.equals(selectedCurrency, ignoreCase = true) &&
            existingExpense.homeCurrencyCode.equals(homeCurrencyCode, ignoreCase = true)
        ) {
            parsedAmount * existingExpense.rateToHomeCurrency
        } else {
            CurrencyConverter.convert(parsedAmount, selectedCurrency, homeCurrencyCode, usdRates)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.paperCard,
        contentColor = p.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (existingExpense != null) "Edit Expense" else "Stamp Expense",
                        style = MaterialTheme.typography.headlineSmall,
                        color = p.inkPrimary
                    )
                    Text(
                        text = if (dayCountries.isNotEmpty()) {
                            "${trip.trip.name} · ${dayCountries.joinToString(", ") { "${it.flagEmoji} ${it.name}" }}"
                        } else {
                            trip.trip.name
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = p.inkMuted
                    )
                }
                if (existingExpense != null && onDelete != null) {
                    IconButton(onClick = { onDelete(existingExpense.id) }) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete Expense",
                            tint = p.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Amount + Currency Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        if (raw.isEmpty() || raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            amountText = raw
                            errorText = null
                        }
                    },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            "0.00",
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FrauncesFamily),
                            color = p.inkMuted.copy(alpha = 0.4f)
                        )
                    },
                    textStyle = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = FrauncesFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = p.inkPrimary
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.terracotta,
                        unfocusedBorderColor = p.hairline,
                        focusedContainerColor = p.paperInset,
                        unfocusedContainerColor = p.paperInset
                    )
                )

                // Currency selector (locked if 1 country currency, dropdown if >1)
                val activeOpt = currencyOptions.firstOrNull { it.currencyCode == selectedCurrency }
                val canSwitchCurrency = currencyOptions.size > 1
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.paperInset)
                            .border(1.dp, p.hairline, RoundedCornerShape(14.dp))
                            .then(
                                if (canSwitchCurrency) Modifier.clickable { currencyDropdownExpanded = true }
                                else Modifier
                            )
                            .padding(horizontal = 14.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val flags = activeOpt?.countryFlags?.take(2)?.joinToString("") ?: ""
                        if (flags.isNotEmpty()) {
                            Text(text = flags, fontSize = 16.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = selectedCurrency,
                            style = MaterialTheme.typography.labelLarge,
                            color = p.inkPrimary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (canSwitchCurrency) Icons.Outlined.ArrowDropDown else Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = p.inkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = currencyDropdownExpanded,
                        onDismissRequest = { currencyDropdownExpanded = false }
                    ) {
                        currencyOptions.forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Text("${opt.countryFlags.joinToString("")}  ${opt.currencyCode} (${opt.currencySymbol}) · ${opt.currencyName}")
                                },
                                onClick = {
                                    selectedCurrency = opt.currencyCode
                                    currencyDropdownExpanded = false
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            )
                        }
                    }
                }
            }

            if (convertedPreview != null && selectedCurrency != homeCurrencyCode) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "≈ ${CurrencyConverter.formatAmount(convertedPreview, homeCurrencyCode, includeCode = true)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = p.olive
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = purpose,
                onValueChange = {
                    purpose = it
                    errorText = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Purpose (e.g. Matcha & lunch at Uji)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.terracotta,
                    unfocusedBorderColor = p.hairline,
                    focusedContainerColor = p.paperBase,
                    unfocusedContainerColor = p.paperBase
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Category (optional)",
                style = MaterialTheme.typography.labelSmall,
                color = p.inkMuted
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpenseCategory.entries.forEach { cat ->
                    val selected = selectedCategory == cat.name
                    val vis = categoryVisual(cat.name)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedCategory = if (selected) null else cat.name
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        label = { Text(cat.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = vis.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = vis.color.copy(alpha = 0.16f),
                            selectedLabelColor = vis.color,
                            selectedLeadingIconColor = vis.color
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (selected) vis.color.copy(alpha = 0.6f) else p.hairline
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Frozen Destination Time Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.paperInset)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = p.inkMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "${TimezoneClock.formatMediumDate(frozenTs.localDate)} · ${frozenTs.localTime} (${frozenTs.displayOffsetLabel})",
                            style = MaterialTheme.typography.labelMedium,
                            color = p.inkPrimary
                        )
                        Text(
                            text = "Frozen destination local time (won't shift across time zones)",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = p.inkMuted
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit date/time",
                            tint = p.terracotta,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (errorText != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = errorText!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.error
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (!TripExpenseFilter.canInputExpense(trip.trip.startDate, trip.trip.endDate, today)) {
                        errorText = "Expenses can only be logged during active trip dates (${trip.trip.startDate} to ${trip.trip.endDate})."
                        return@Button
                    }
                    if (!TripExpenseFilter.isDateWithinTrip(frozenTs.localDate, trip.trip.startDate, trip.trip.endDate)) {
                        errorText = "Selected date must be within trip dates (${trip.trip.startDate} to ${trip.trip.endDate})."
                        return@Button
                    }
                    val amt = amountText.toDoubleOrNull()
                    if (amt == null || amt <= 0.0) {
                        errorText = "Please enter an amount greater than 0."
                        return@Button
                    }
                    if (purpose.isBlank()) {
                        errorText = "Please enter what this expense was for."
                        return@Button
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSave(
                        existingExpense?.id,
                        amt,
                        selectedCurrency,
                        purpose.trim(),
                        selectedCategory,
                        frozenTs
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.terracotta),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = if (existingExpense != null) "Update Expense" else "Record Expense",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(frozenTs.localDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val tripStartMillis = runCatching {
            LocalDate.parse(trip.trip.startDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val tripEndMillis = runCatching {
            LocalDate.parse(trip.trip.endDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val dpState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val dateStr = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    return TripExpenseFilter.isDateWithinTrip(dateStr, trip.trip.startDate, trip.trip.endDate)
                }

                override fun isSelectableYear(year: Int): Boolean {
                    val startYear = tripStartMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).year }
                    val endYear = tripEndMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).year }
                    return (startYear == null || year >= startYear) && (endYear == null || year <= endYear)
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dpState.selectedDateMillis?.let { ms ->
                            val newDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            val curTime = runCatching { LocalTime.parse(frozenTs.localTime) }.getOrDefault(LocalTime.NOON)
                            val zone = runCatching { ZoneId.of(frozenTs.capturedZoneId) }.getOrDefault(ZoneId.systemDefault())
                            frozenTs = TimezoneClock.fromLocal(newDate, curTime, zone)
                        }
                        showDatePicker = false
                        showTimePicker = true
                    }
                ) { Text("Next: Time", color = p.terracotta) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = dpState)
        }
    }

    if (showTimePicker) {
        val parsedTime = runCatching { LocalTime.parse(frozenTs.localTime) }.getOrDefault(LocalTime.NOON)
        val tpState = rememberTimePickerState(
            initialHour = parsedTime.hour,
            initialMinute = parsedTime.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Set Local Time") },
            text = { TimePicker(state = tpState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val date = runCatching { LocalDate.parse(frozenTs.localDate) }.getOrDefault(LocalDate.now())
                        val time = LocalTime.of(tpState.hour, tpState.minute)
                        val zone = runCatching { ZoneId.of(frozenTs.capturedZoneId) }.getOrDefault(ZoneId.systemDefault())
                        frozenTs = TimezoneClock.fromLocal(date, time, zone)
                        showTimePicker = false
                    }
                ) { Text("Apply", color = p.terracotta) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }
}
