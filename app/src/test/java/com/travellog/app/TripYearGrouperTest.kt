package com.travellog.app

import com.travellog.app.domain.TripYearGrouper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripYearGrouperTest {

    private data class FakeTrip(
        val id: Long,
        val name: String,
        val startDate: String,
        val endDate: String
    )

    @Test
    fun groupsSingleYearTripsSortedDescendingByYearAndStartDate() {
        val trips = listOf(
            FakeTrip(1L, "Spring Tokyo", "2026-04-01", "2026-04-07"),
            FakeTrip(2L, "Autumn Kyoto", "2026-10-12", "2026-10-18"),
            FakeTrip(3L, "Summer Seoul", "2024-07-02", "2024-07-10")
        )

        val groups = TripYearGrouper.groupByYear(
            trips = trips,
            startDateOf = { it.startDate },
            endDateOf = { it.endDate },
            idOf = { it.id }
        )

        // Only years with trips (2026 and 2024) are emitted; 2025 is omitted
        assertEquals(listOf(2026, 2024), groups.map { it.year })
        assertEquals(listOf(2L, 1L), groups[0].trips.map { it.id })
        assertEquals(listOf(3L), groups[1].trips.map { it.id })
    }

    @Test
    fun crossYearTripAppearsInBothYears() {
        val trips = listOf(
            FakeTrip(10L, "New Year Countdown", "2026-12-28", "2027-01-04"),
            FakeTrip(11L, "Spring Osaka", "2026-03-10", "2026-03-15")
        )

        val groups = TripYearGrouper.groupByYear(
            trips = trips,
            startDateOf = { it.startDate },
            endDateOf = { it.endDate },
            idOf = { it.id }
        )

        assertEquals(listOf(2027, 2026), groups.map { it.year })
        assertEquals(listOf(10L), groups[0].trips.map { it.id })
        assertEquals(listOf(10L, 11L), groups[1].trips.map { it.id })
    }

    @Test
    fun multiYearTripAppearsInEveryYearItSpans() {
        val trips = listOf(
            FakeTrip(20L, "Long Sabbatical", "2024-12-30", "2026-01-02")
        )

        val groups = TripYearGrouper.groupByYear(
            trips = trips,
            startDateOf = { it.startDate },
            endDateOf = { it.endDate },
            idOf = { it.id }
        )

        assertEquals(listOf(2026, 2025, 2024), groups.map { it.year })
        groups.forEach { assertEquals(listOf(20L), it.trips.map { t -> t.id }) }
    }

    @Test
    fun emptyInputReturnsEmptyList() {
        val groups = TripYearGrouper.groupByYear(
            trips = emptyList<FakeTrip>(),
            startDateOf = { it.startDate },
            endDateOf = { it.endDate },
            idOf = { it.id }
        )
        assertTrue(groups.isEmpty())
    }

    @Test
    fun yearsCoveredHandlesInvalidOrInvertedEndDate() {
        assertEquals(listOf(2026), TripYearGrouper.yearsCovered("2026-05-01", "2025-05-01"))
        assertEquals(listOf(2026), TripYearGrouper.yearsCovered("2026-05-01", "not-a-date"))
        assertTrue(TripYearGrouper.yearsCovered("bad-start", "2026-05-01").isEmpty())
    }
}
