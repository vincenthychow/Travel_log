package com.travellog.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.travellog.app.data.local.AppSettings
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripWithCountries
import com.travellog.app.domain.CurrencyConverter
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.domain.TripExpenseFilter
import com.travellog.app.ui.day.DayJournalScreen
import com.travellog.app.ui.expense.QuickExpenseSheet
import com.travellog.app.ui.home.HomeScreen
import com.travellog.app.ui.settings.SettingsScreen
import com.travellog.app.ui.theme.TravelLogTheme
import com.travellog.app.ui.trip.CreateEditTripScreen
import com.travellog.app.ui.trip.TripDetailScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var todayDate by mutableStateOf(TimezoneClock.todayLocalDate())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as TravelLogApp).container
        setContent {
            val settings by container.preferences.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            TravelLogTheme(themeMode = settings.themeMode) {
                TravelLogRoot(
                    container = container,
                    settings = settings,
                    today = todayDate
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        todayDate = TimezoneClock.todayLocalDate()
        val container = (application as TravelLogApp).container
        lifecycleScope.launch(Dispatchers.IO) {
            container.currencyRepository.refreshOnAppOpen()
        }
    }
}

private data class ExpenseSheetRequest(
    val trip: TripWithCountries,
    val initialLocalDate: String? = null,
    val existingExpense: ExpenseEntity? = null
)

@Composable
private fun TravelLogRoot(
    container: AppContainer,
    settings: AppSettings,
    today: String
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val trips by container.tripRepository.observeAllTrips()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allExpenses by container.expenseRepository.observeAllExpenses()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allCountries by container.currencyRepository.observeCountries()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val usdRates by container.currencyRepository.observeUsdRatesMap()
        .collectAsStateWithLifecycle(initialValue = emptyMap())

    var expenseSheetReq by remember { mutableStateOf<ExpenseSheetRequest?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding().coerceAtLeast(0.dp))
        ) {
            NavHost(
                navController = navController,
                startDestination = "home"
            ) {
                composable("home") {
                    HomeScreen(
                        trips = trips,
                        allExpenses = allExpenses,
                        homeCurrencyCode = settings.homeCurrencyCode,
                        usdRates = usdRates,
                        today = today,
                        mediaRepository = container.mediaRepository,
                        onNewTrip = { navController.navigate("trip_editor/-1") },
                        onOpenTrip = { tripId -> navController.navigate("trip_detail/$tripId") },
                        onOpenDay = { tripId, date -> navController.navigate("day_journal/$tripId/$date") },
                        onQuickLogExpense = { trip ->
                            if (TripExpenseFilter.canInputExpense(trip.trip.startDate, trip.trip.endDate, today)) {
                                expenseSheetReq = ExpenseSheetRequest(trip = trip)
                            }
                        },
                        onOpenSettings = { navController.navigate("settings") }
                    )
                }

                composable(
                    route = "trip_editor/{tripId}",
                    arguments = listOf(navArgument("tripId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val tripId = backStackEntry.arguments?.getLong("tripId") ?: -1L
                    val existing = trips.firstOrNull { it.trip.id == tripId }
                    val existingTripExpenses = remember(allExpenses, existing) {
                        if (existing != null) allExpenses.filter { it.tripId == existing.trip.id } else emptyList()
                    }
                    CreateEditTripScreen(
                        existingTrip = existing,
                        existingTripExpenses = existingTripExpenses,
                        allCountries = allCountries,
                        settings = settings,
                        calendarSyncManager = container.calendarSyncManager,
                        onSave = { existingId, name, startDate, endDate, codes, syncCal, calId, dayCountries ->
                            scope.launch {
                                val savedId = container.tripRepository.saveTrip(
                                    existingId = existingId,
                                    name = name,
                                    startDate = startDate,
                                    endDate = endDate,
                                    countryCodes = codes,
                                    syncToCalendar = syncCal,
                                    calendarId = calId,
                                    dayCountryCodes = dayCountries
                                )
                                navController.popBackStack()
                                if (existingId == null) {
                                    navController.navigate("trip_detail/$savedId")
                                }
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "trip_detail/{tripId}",
                    arguments = listOf(navArgument("tripId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val tripId = backStackEntry.arguments?.getLong("tripId") ?: return@composable
                    val tripWithCountries = trips.firstOrNull { it.trip.id == tripId }
                    if (tripWithCountries != null) {
                        val tripExpenses = remember(allExpenses, tripId) {
                            allExpenses.filter { it.tripId == tripId }
                        }
                        val dayThumbnails by container.tripRepository.observeDayThumbnails(tripId)
                            .collectAsStateWithLifecycle(initialValue = emptyMap())

                        TripDetailScreen(
                            tripWithCountries = tripWithCountries,
                            expenses = tripExpenses,
                            homeCurrencyCode = settings.homeCurrencyCode,
                            usdRates = usdRates,
                            today = today,
                            mediaRepository = container.mediaRepository,
                            diaryRepository = container.diaryRepository,
                            placeNameResolver = container.placeNameResolver,
                            dayThumbnails = dayThumbnails,
                            onSelectDayThumbnail = { dayIso, uri ->
                                scope.launch {
                                    container.tripRepository.setDayThumbnail(tripId, dayIso, uri)
                                }
                            },
                            onClearDayThumbnail = { dayIso ->
                                scope.launch {
                                    container.tripRepository.clearDayThumbnail(tripId, dayIso)
                                }
                            },
                            onBack = { navController.popBackStack() },
                            onEditTrip = { navController.navigate("trip_editor/$tripId") },
                            onDeleteTrip = {
                                scope.launch {
                                    container.tripRepository.deleteTrip(tripId)
                                    navController.popBackStack()
                                }
                            },
                            onOpenDay = { date ->
                                navController.navigate("day_journal/$tripId/$date")
                            },
                            onQuickAddExpense = {
                                if (TripExpenseFilter.canInputExpense(
                                        tripWithCountries.trip.startDate,
                                        tripWithCountries.trip.endDate,
                                        today
                                    )
                                ) {
                                    expenseSheetReq = ExpenseSheetRequest(trip = tripWithCountries)
                                }
                            },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }

                composable(
                    route = "day_journal/{tripId}/{localDate}",
                    arguments = listOf(
                        navArgument("tripId") { type = NavType.LongType },
                        navArgument("localDate") { type = NavType.StringType }
                    )
                ) { backStackEntry ->
                    val tripId = backStackEntry.arguments?.getLong("tripId") ?: return@composable
                    val localDate = backStackEntry.arguments?.getString("localDate") ?: return@composable
                    val tripWithCountries = trips.firstOrNull { it.trip.id == tripId }
                    if (tripWithCountries != null) {
                        val dayExpenses = remember(allExpenses, tripId, localDate) {
                            allExpenses.filter { it.tripId == tripId && it.localDate == localDate }
                                .sortedWith(compareBy({ it.localTime }, { it.id }))
                        }
                        val dayThumbnailUri by container.tripRepository.observeDayThumbnail(tripId, localDate)
                            .collectAsStateWithLifecycle(initialValue = null)
                        DayJournalScreen(
                            tripWithCountries = tripWithCountries,
                            localDate = localDate,
                            dayExpenses = dayExpenses,
                            homeCurrencyCode = settings.homeCurrencyCode,
                            usdRates = usdRates,
                            today = today,
                            mediaRepository = container.mediaRepository,
                            diaryRepository = container.diaryRepository,
                            placeNameResolver = container.placeNameResolver,
                            dayThumbnailUri = dayThumbnailUri,
                            onSetDayThumbnail = { uri ->
                                scope.launch {
                                    container.tripRepository.setDayThumbnail(tripId, localDate, uri)
                                }
                            },
                            onClearThumbnailByUri = { uri ->
                                scope.launch {
                                    container.tripRepository.clearThumbnailsForMediaUri(uri)
                                }
                            },
                            onBack = { navController.popBackStack() },
                            onNavigateToDay = { nextDate ->
                                navController.navigate("day_journal/$tripId/$nextDate") {
                                    popUpTo("day_journal/$tripId/$localDate") { inclusive = true }
                                }
                            },
                            onUpdateDayCountries = { codes ->
                                scope.launch {
                                    container.tripRepository.updateDayCountries(tripId, localDate, codes)
                                }
                            },
                            onAddExpense = {
                                if (TripExpenseFilter.canInputExpense(
                                        tripWithCountries.trip.startDate,
                                        tripWithCountries.trip.endDate,
                                        today
                                    )
                                ) {
                                    expenseSheetReq = ExpenseSheetRequest(
                                        trip = tripWithCountries,
                                        initialLocalDate = localDate
                                    )
                                }
                            },
                            onEditExpense = { exp ->
                                if (TripExpenseFilter.canInputExpense(
                                        tripWithCountries.trip.startDate,
                                        tripWithCountries.trip.endDate,
                                        today
                                    )
                                ) {
                                    expenseSheetReq = ExpenseSheetRequest(
                                        trip = tripWithCountries,
                                        initialLocalDate = localDate,
                                        existingExpense = exp
                                    )
                                }
                            },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }

                composable("settings") {
                    SettingsScreen(
                        settings = settings,
                        allCountries = allCountries,
                        ratesCount = usdRates.size,
                        currencyRepository = container.currencyRepository,
                        calendarSyncManager = container.calendarSyncManager,
                        backupRepository = container.backupRepository,
                        onSetHomeCurrency = { code ->
                            scope.launch { container.preferences.setHomeCurrency(code) }
                        },
                        onSetDefaultCalendar = { id, name ->
                            scope.launch { container.preferences.setDefaultCalendar(id, name) }
                        },
                        onSetThemeMode = { mode ->
                            scope.launch { container.preferences.setThemeMode(mode) }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }

    expenseSheetReq?.let { req ->
        QuickExpenseSheet(
            trip = req.trip,
            homeCurrencyCode = settings.homeCurrencyCode,
            usdRates = usdRates,
            today = today,
            initialLocalDate = req.initialLocalDate,
            existingExpense = req.existingExpense,
            onSave = { existingId, amount, currencyCode, purpose, category, ts ->
                scope.launch {
                    val saveResult = runCatching {
                        container.expenseRepository.saveExpense(
                            existingId = existingId,
                            tripId = req.trip.trip.id,
                            amount = amount,
                            currencyCode = currencyCode,
                            purpose = purpose,
                            category = category,
                            frozenTimestamp = ts
                        )
                    }
                    expenseSheetReq = null
                    saveResult.onSuccess {
                        val formatted = CurrencyConverter.formatAmount(amount, currencyCode)
                        snackbarHostState.showSnackbar("Stamped · $formatted")
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.message ?: "Unable to save expense")
                    }
                }
            },
            onDelete = { id ->
                scope.launch {
                    container.expenseRepository.deleteExpense(id)
                    expenseSheetReq = null
                    snackbarHostState.showSnackbar("Expense removed")
                }
            },
            onDismiss = { expenseSheetReq = null }
        )
    }
}
