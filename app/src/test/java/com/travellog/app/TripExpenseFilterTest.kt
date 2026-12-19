package com.travellog.app

import com.travellog.app.data.local.ExpenseEntity
import com.travellog.app.domain.TripExpenseFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripExpenseFilterTest {

    private fun expense(
        id: Long,
        tripId: Long?,
        localDate: String,
        amount: Double = 10.0
    ): ExpenseEntity = ExpenseEntity(
        id = id,
        tripId = tripId,
        localDate = localDate,
        localTime = "12:00",
        capturedZoneId = "UTC",
        capturedUtcOffset = "+00:00",
        amount = amount,
        currencyCode = "USD",
        purpose = "Test #$id",
        category = "FOOD",
        rateToHomeCurrency = 1.0,
        homeCurrencyCode = "USD",
        createdAtEpochMs = 1_000L + id
    )

    @Test
    fun outsideRangeDetectsExpensesWhenTripDatesShrink() {
        val tripExpenses = listOf(
            expense(1L, tripId = 1L, localDate = "2026-10-01", amount = 25.0),
            expense(2L, tripId = 1L, localDate = "2026-10-02", amount = 30.0),
            expense(3L, tripId = 1L, localDate = "2026-10-03", amount = 45.0),
            expense(4L, tripId = 1L, localDate = "2026-10-05", amount = 60.0),
            expense(5L, tripId = 1L, localDate = "2026-10-05", amount = 15.0)
        )

        // Shrink trip from Oct 1..Oct 5 down to Oct 2..Oct 3
        val outside = TripExpenseFilter.outsideRange(tripExpenses, "2026-10-02", "2026-10-03")
        val inside = TripExpenseFilter.inRange(tripExpenses, "2026-10-02", "2026-10-03")

        assertEquals(listOf(1L, 4L, 5L), outside.map { it.id })
        assertEquals(2, outside.map { it.localDate }.distinct().size)
        assertEquals(listOf(2L, 3L), inside.map { it.id })
    }

    @Test
    fun shrinkingDatesPreservesExcludedExpensesWithNullTripIdAndStopsCountingThem() {
        val allExpenses = listOf(
            expense(1L, tripId = 1L, localDate = "2026-10-01", amount = 25.0),
            expense(2L, tripId = 1L, localDate = "2026-10-02", amount = 30.0),
            expense(3L, tripId = 1L, localDate = "2026-10-03", amount = 45.0),
            expense(4L, tripId = 2L, localDate = "2026-10-01", amount = 99.0)
        )

        val reconciled = TripExpenseFilter.reconcileOnTripUpdate(
            allExpenses = allExpenses,
            tripId = 1L,
            startDate = "2026-10-02",
            endDate = "2026-10-03"
        )

        // All 4 expenses are preserved (none deleted)
        assertEquals(4, reconciled.size)

        val excluded = reconciled.first { it.id == 1L }
        assertNull(excluded.tripId)

        // Trip 1 only counts in-range expenses (2 and 3)
        val trip1Counted = TripExpenseFilter.inRange(
            reconciled.filter { it.tripId == 1L },
            "2026-10-02",
            "2026-10-03"
        )
        assertEquals(listOf(2L, 3L), trip1Counted.map { it.id })
        assertEquals(75.0, trip1Counted.sumOf { it.amount }, 0.0001)

        // Unrelated Trip 2 expense remains untouched
        assertEquals(2L, reconciled.first { it.id == 4L }.tripId)
    }

    @Test
    fun reEditingTripToIncludeExcludedDaysRelinksAndRecountsExpenses() {
        val afterShrink = listOf(
            expense(1L, tripId = null, localDate = "2026-10-01", amount = 25.0),
            expense(2L, tripId = 1L, localDate = "2026-10-02", amount = 30.0),
            expense(3L, tripId = 1L, localDate = "2026-10-03", amount = 45.0),
            expense(4L, tripId = null, localDate = "2026-10-05", amount = 60.0),
            // Expense belonging to another trip in the expanded range should NOT be stolen
            expense(5L, tripId = 99L, localDate = "2026-10-01", amount = 50.0)
        )

        // Re-expand Trip 1 back to Oct 1..Oct 5
        val relinked = TripExpenseFilter.reconcileOnTripUpdate(
            allExpenses = afterShrink,
            tripId = 1L,
            startDate = "2026-10-01",
            endDate = "2026-10-05"
        )

        val trip1Expenses = relinked.filter { it.tripId == 1L }
        assertEquals(listOf(1L, 2L, 3L, 4L), trip1Expenses.map { it.id })
        assertEquals(160.0, trip1Expenses.sumOf { it.amount }, 0.0001)
        assertEquals(99L, relinked.first { it.id == 5L }.tripId)
    }

    @Test
    fun deletingTripAndCreatingNewTripCoveringDatesRelinksAndCountsExpenses() {
        // Simulate deleting Trip 1 (ForeignKey.SET_NULL sets tripId = null on its expenses)
        val afterTripDelete = listOf(
            expense(1L, tripId = null, localDate = "2026-11-10", amount = 40.0),
            expense(2L, tripId = null, localDate = "2026-11-12", amount = 60.0),
            expense(3L, tripId = null, localDate = "2026-11-15", amount = 80.0)
        )

        // User creates a new Trip 10 covering Nov 10..Nov 13
        val afterNewTrip = TripExpenseFilter.reconcileOnTripUpdate(
            allExpenses = afterTripDelete,
            tripId = 10L,
            startDate = "2026-11-10",
            endDate = "2026-11-13"
        )

        val newTripExpenses = TripExpenseFilter.inRange(
            afterNewTrip.filter { it.tripId == 10L },
            "2026-11-10",
            "2026-11-13"
        )
        assertEquals(listOf(1L, 2L), newTripExpenses.map { it.id })
        assertEquals(100.0, newTripExpenses.sumOf { it.amount }, 0.0001)

        // Expense outside the new trip's dates remains preserved with tripId = null
        val stillUnlinked = afterNewTrip.first { it.id == 3L }
        assertNull(stillUnlinked.tripId)
        assertTrue(TripExpenseFilter.outsideRange(listOf(stillUnlinked), "2026-11-10", "2026-11-13").size == 1)
    }

    @Test
    fun canInputExpenseAllowsOnlyActiveTripDatesInclusive() {
        val start = "2026-12-20"
        val end = "2026-12-25"

        assertFalse(TripExpenseFilter.canInputExpense(start, end, today = "2026-12-19"))
        assertTrue(TripExpenseFilter.canInputExpense(start, end, today = "2026-12-20"))
        assertTrue(TripExpenseFilter.canInputExpense(start, end, today = "2026-12-22"))
        assertTrue(TripExpenseFilter.canInputExpense(start, end, today = "2026-12-25"))
        assertFalse(TripExpenseFilter.canInputExpense(start, end, today = "2026-12-26"))
    }

    @Test
    fun isDateWithinTripChecksInclusiveBounds() {
        val start = "2026-12-20"
        val end = "2026-12-25"

        assertFalse(TripExpenseFilter.isDateWithinTrip("2026-12-19", start, end))
        assertTrue(TripExpenseFilter.isDateWithinTrip("2026-12-20", start, end))
        assertTrue(TripExpenseFilter.isDateWithinTrip("2026-12-23", start, end))
        assertTrue(TripExpenseFilter.isDateWithinTrip("2026-12-25", start, end))
        assertFalse(TripExpenseFilter.isDateWithinTrip("2026-12-26", start, end))
    }

    @Test
    fun sanitizeDayCountriesFiltersDatesAndInvalidCountriesAndEmptyDays() {
        val raw = mapOf(
            "2026-12-19" to listOf("JP"),                    // outside trip range -> dropped
            "2026-12-20" to listOf("JP", "KR", "JP", "FR"),  // FR not in trip, JP duplicated -> [JP, KR]
            "2026-12-21" to listOf("FR"),                    // all invalid -> dropped
            "2026-12-22" to emptyList(),                     // empty -> dropped
            "2026-12-23" to listOf("KR"),                    // valid
            "2026-12-26" to listOf("KR")                     // outside trip range -> dropped
        )

        val cleaned = TripExpenseFilter.sanitizeDayCountries(
            dayCountries = raw,
            startDate = "2026-12-20",
            endDate = "2026-12-25",
            tripCountryCodes = listOf("JP", "KR")
        )

        assertEquals(
            mapOf(
                "2026-12-20" to listOf("JP", "KR"),
                "2026-12-23" to listOf("KR")
            ),
            cleaned
        )
    }
}
