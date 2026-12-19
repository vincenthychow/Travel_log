package com.travellog.app.data.repository

import com.travellog.app.data.local.ExpenseDao
import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.data.local.TripDao
import com.travellog.app.data.local.UserPreferences
import com.travellog.app.domain.FrozenTimestamp
import com.travellog.app.domain.TimezoneClock
import com.travellog.app.domain.TripExpenseFilter
import kotlinx.coroutines.flow.Flow
import java.time.Clock

class ExpenseRepository(
    private val expenseDao: ExpenseDao,
    private val tripDao: TripDao,
    private val currencyRepository: CurrencyRepository,
    private val prefs: UserPreferences,
    private val clock: Clock = Clock.systemDefaultZone()
) {
    fun observeAllExpenses(): Flow<List<ExpenseEntity>> = expenseDao.observeAllExpenses()

    fun observeExpensesForTrip(tripId: Long): Flow<List<ExpenseEntity>> =
        expenseDao.observeExpensesForTrip(tripId)

    fun observeExpensesForDay(tripId: Long, localDate: String): Flow<List<ExpenseEntity>> =
        expenseDao.observeExpensesForDay(tripId, localDate)

    suspend fun saveExpense(
        existingId: Long?,
        tripId: Long,
        amount: Double,
        currencyCode: String,
        purpose: String,
        category: String?,
        frozenTimestamp: FrozenTimestamp
    ): Long {
        val trip = tripDao.getTripById(tripId)
            ?: throw IllegalStateException("Trip not found")
        val today = TimezoneClock.todayLocalDate(clock)
        if (!TripExpenseFilter.canInputExpense(trip.startDate, trip.endDate, today)) {
            throw IllegalStateException("Expenses can only be added or edited during an active trip (${trip.startDate} to ${trip.endDate}).")
        }
        if (!TripExpenseFilter.isDateWithinTrip(frozenTimestamp.localDate, trip.startDate, trip.endDate)) {
            throw IllegalStateException("Expense date must fall within trip dates (${trip.startDate} to ${trip.endDate}).")
        }

        val existing = existingId?.let { expenseDao.getExpenseById(it) }
        val homeCurrency = existing?.homeCurrencyCode ?: prefs.current().homeCurrencyCode
        val rateToHome = if (existing != null && existing.currencyCode.equals(currencyCode, ignoreCase = true)) {
            existing.rateToHomeCurrency
        } else {
            currencyRepository.getRateToHome(currencyCode, homeCurrency)
        }

        val entity = ExpenseEntity(
            id = existing?.id ?: 0L,
            tripId = tripId,
            localDate = frozenTimestamp.localDate,
            localTime = frozenTimestamp.localTime,
            capturedZoneId = frozenTimestamp.capturedZoneId,
            capturedUtcOffset = frozenTimestamp.capturedUtcOffset,
            amount = amount,
            currencyCode = currencyCode.uppercase(),
            purpose = purpose.trim(),
            category = category,
            rateToHomeCurrency = rateToHome,
            homeCurrencyCode = homeCurrency,
            createdAtEpochMs = existing?.createdAtEpochMs ?: System.currentTimeMillis()
        )
        val id = expenseDao.insertExpense(entity)
        tripDao.updateLastUsedCurrency(tripId, currencyCode.uppercase())
        return id
    }

    suspend fun deleteExpense(expenseId: Long) {
        expenseDao.deleteExpenseById(expenseId)
    }
}
