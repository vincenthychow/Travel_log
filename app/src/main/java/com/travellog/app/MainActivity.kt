package com.travellog.app

import android.content.Intent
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
import androidx.compose.runtime.LaunchedEffect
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
import com.travellog.app.ui.day.DayJournalScreen
import com.travellog.app.ui.expense.QuickExpenseSheet
import com.travellog.app.ui.home.HomeScreen
import com.travellog.app.ui.settings.SettingsScreen
import com.travellog.app.ui.theme.TravelLogTheme
import com.travellog.app.ui.trip.CreateEditTripScreen
import com.travellog.app.ui.trip.TripDetailScreen
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val authMessageFlow = MutableSharedFlow<String>(extraBufferCapacity = 4)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleOAuthIntent(intent)

        val container = (application as TravelLogApp).container
        setContent {
            val settings by container.preferences.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            TravelLogTheme(themeMode = settings.themeMode) {
                TravelLogRoot(
                    container = container,
                    settings = settings,
                    authMessages = authMessageFlow
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "travellog" && data.host == "auth" && data.path == "/onedrive") {
            val container = (application as TravelLogApp).container
            lifecycleScope.launch {
                container.oneDriveClient.handleAuthRedirect(data)
                    .onSuccess { email ->
                        authMessageFlow.tryEmit("OneDrive connected: $email")
                    }
                    .onFailure { err ->
                        authMessageFlow.tryEmit(err.message ?: "OneDrive sign-in failed")
                    }
            }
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
    authMessages: MutableSharedFlow<String>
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

    LaunchedEffect(Unit) {
        authMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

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
                        mediaRepository = container.mediaRepository,
                        onNewTrip = { navController.navigate("trip_editor/-1") },
                        onOpenTrip = { tripId -> navController.navigate("trip_detail/$tripId") },
                        onOpenDay = { tripId, date -> navController.navigate("day_journal/$tripId/$date") },
                        onQuickLogExpense = { trip ->
                            expenseSheetReq = ExpenseSheetRequest(trip = trip)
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
                    CreateEditTripScreen(
                        existingTrip = existing,
                        allCountries = allCountries,
                        settings = settings,
                        calendarSyncManager = container.calendarSyncManager,
                        oneDriveClient = container.oneDriveClient,
                        onOpenSettingsForOneDrive = { navController.navigate("settings") },
                        onSave = { existingId, name, startDate, endDate, codes, syncCal, calId, storageType, folderRef, folderName ->
                            scope.launch {
                                val savedId = container.tripRepository.saveTrip(
                                    existingId = existingId,
                                    name = name,
                                    startDate = startDate,
                                    endDate = endDate,
                                    countryCodes = codes,
                                    syncToCalendar = syncCal,
                                    calendarId = calId,
                                    diaryStorageType = storageType,
                                    diaryFolderRef = folderRef,
                                    diaryFolderDisplayName = folderName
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
                        val diaryLinks by container.diaryRepository.observeLinksForTrip(tripId)
                            .collectAsStateWithLifecycle(initialValue = emptyList())

                        TripDetailScreen(
                            tripWithCountries = tripWithCountries,
                            expenses = tripExpenses,
                            diaryLinks = diaryLinks,
                            homeCurrencyCode = settings.homeCurrencyCode,
                            usdRates = usdRates,
                            mediaRepository = container.mediaRepository,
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
                                expenseSheetReq = ExpenseSheetRequest(trip = tripWithCountries)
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
                        DayJournalScreen(
                            tripWithCountries = tripWithCountries,
                            localDate = localDate,
                            dayExpenses = dayExpenses,
                            homeCurrencyCode = settings.homeCurrencyCode,
                            usdRates = usdRates,
                            settings = settings,
                            mediaRepository = container.mediaRepository,
                            diaryRepository = container.diaryRepository,
                            oneDriveClient = container.oneDriveClient,
                            onBack = { navController.popBackStack() },
                            onNavigateToDay = { nextDate ->
                                navController.navigate("day_journal/$tripId/$nextDate") {
                                    popUpTo("day_journal/$tripId/$localDate") { inclusive = true }
                                }
                            },
                            onAddExpense = {
                                expenseSheetReq = ExpenseSheetRequest(
                                    trip = tripWithCountries,
                                    initialLocalDate = localDate
                                )
                            },
                            onEditExpense = { exp ->
                                expenseSheetReq = ExpenseSheetRequest(
                                    trip = tripWithCountries,
                                    initialLocalDate = localDate,
                                    existingExpense = exp
                                )
                            },
                            onUpdateDiaryFolder = { type, ref, name ->
                                scope.launch {
                                    container.tripRepository.updateDiaryFolder(tripId, type, ref, name)
                                }
                            },
                            onOpenSettingsForOneDrive = { navController.navigate("settings") }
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
                        oneDriveClient = container.oneDriveClient,
                        onSetHomeCurrency = { code ->
                            scope.launch { container.preferences.setHomeCurrency(code) }
                        },
                        onSetDefaultCalendar = { id, name ->
                            scope.launch { container.preferences.setDefaultCalendar(id, name) }
                        },
                        onSetThemeMode = { mode ->
                            scope.launch { container.preferences.setThemeMode(mode) }
                        },
                        onSaveOneDriveClientId = { cid ->
                            scope.launch { container.preferences.setOneDriveClientId(cid) }
                        },
                        onSignOutOneDrive = {
                            scope.launch { container.preferences.clearOneDriveAuth() }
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
            initialLocalDate = req.initialLocalDate,
            existingExpense = req.existingExpense,
            onSave = { existingId, amount, currencyCode, purpose, category, ts ->
                scope.launch {
                    container.expenseRepository.saveExpense(
                        existingId = existingId,
                        tripId = req.trip.trip.id,
                        amount = amount,
                        currencyCode = currencyCode,
                        purpose = purpose,
                        category = category,
                        frozenTimestamp = ts
                    )
                    expenseSheetReq = null
                    val formatted = CurrencyConverter.formatAmount(amount, currencyCode)
                    snackbarHostState.showSnackbar("Stamped · $formatted")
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
