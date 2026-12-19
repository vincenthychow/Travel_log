package com.travellog.app.domain

import com.travellog.app.data.local.ExpenseEntity

/**
 * Pure JVM helper for filtering and reconciling trip expenses against a trip's ISO date bounds.
 */
object TripExpenseFilter {

    /**
     * Returns true when [today] falls inclusively within [startDate]..[endDate],
     * meaning expense input/editing is currently allowed for this trip.
     */
    fun canInputExpense(
        startDate: String,
        endDate: String,
        today: String
    ): Boolean = today >= startDate && today <= endDate

    /**
     * Returns true when [localDate] falls inclusively within [startDate]..[endDate].
     */
    fun isDateWithinTrip(
        localDate: String,
        startDate: String,
        endDate: String
    ): Boolean = localDate >= startDate && localDate <= endDate

    /**
     * Sanitizes optional per-day country assignments: keeps only dates within [startDate]..[endDate],
     * filters each list to codes present in [tripCountryCodes], deduplicates preserving order,
     * and omits empty days.
     */
    fun sanitizeDayCountries(
        dayCountries: Map<String, List<String>>,
        startDate: String,
        endDate: String,
        tripCountryCodes: List<String>
    ): Map<String, List<String>> {
        val allowedCodes = tripCountryCodes.toSet()
        val result = linkedMapOf<String, List<String>>()
        dayCountries.entries
            .filter { (date, _) -> isDateWithinTrip(date, startDate, endDate) }
            .sortedBy { it.key }
            .forEach { (date, codes) ->
                val cleaned = codes.filter { it in allowedCodes }.distinct()
                if (cleaned.isNotEmpty()) {
                    result[date] = cleaned
                }
            }
        return result
    }

    /**
     * Returns expenses whose [ExpenseEntity.localDate] falls inclusively within [startDate]..[endDate].
     */
    fun inRange(
        expenses: List<ExpenseEntity>,
        startDate: String,
        endDate: String
    ): List<ExpenseEntity> = expenses.filter { exp ->
        exp.localDate >= startDate && exp.localDate <= endDate
    }

    /**
     * Returns expenses whose [ExpenseEntity.localDate] falls outside [startDate]..[endDate].
     */
    fun outsideRange(
        expenses: List<ExpenseEntity>,
        startDate: String,
        endDate: String
    ): List<ExpenseEntity> = expenses.filter { exp ->
        exp.localDate < startDate || exp.localDate > endDate
    }

    /**
     * Simulates trip date reconciliation: detaches expenses belonging to [tripId] that fall outside
     * [startDate]..[endDate] (`tripId = null`) and attaches unlinked expenses (`tripId == null`)
     * within [startDate]..[endDate] to [tripId].
     */
    fun reconcileOnTripUpdate(
        allExpenses: List<ExpenseEntity>,
        tripId: Long,
        startDate: String,
        endDate: String
    ): List<ExpenseEntity> = allExpenses.map { exp ->
        when {
            exp.tripId == tripId && (exp.localDate < startDate || exp.localDate > endDate) ->
                exp.copy(tripId = null)
            exp.tripId == null && exp.localDate >= startDate && exp.localDate <= endDate ->
                exp.copy(tripId = tripId)
            else -> exp
        }
    }
}
