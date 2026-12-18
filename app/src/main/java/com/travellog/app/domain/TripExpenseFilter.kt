package com.travellog.app.domain

import com.travellog.app.data.local.ExpenseEntity

/**
 * Pure JVM helper for filtering and reconciling trip expenses against a trip's ISO date bounds.
 */
object TripExpenseFilter {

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
