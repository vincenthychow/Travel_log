package com.travellog.app.domain

import java.time.LocalDate

data class TripYearGroup<T>(
    val year: Int,
    val trips: List<T>
)

object TripYearGrouper {
    fun yearsCovered(startDateIso: String, endDateIso: String): List<Int> {
        val start = runCatching { LocalDate.parse(startDateIso) }.getOrNull() ?: return emptyList()
        val end = runCatching { LocalDate.parse(endDateIso) }.getOrNull()
        if (end == null || end.isBefore(start)) {
            return listOf(start.year)
        }
        return (start.year..end.year).toList()
    }

    fun <T> groupByYear(
        trips: List<T>,
        startDateOf: (T) -> String,
        endDateOf: (T) -> String,
        idOf: (T) -> Long
    ): List<TripYearGroup<T>> {
        if (trips.isEmpty()) return emptyList()

        val buckets = mutableMapOf<Int, MutableMap<Long, T>>()
        for (trip in trips) {
            val years = yearsCovered(startDateOf(trip), endDateOf(trip))
            val id = idOf(trip)
            for (year in years) {
                buckets.getOrPut(year) { linkedMapOf() }[id] = trip
            }
        }

        val comparator = compareByDescending<T> { startDateOf(it) }
            .thenByDescending { endDateOf(it) }
            .thenByDescending { idOf(it) }

        return buckets.entries
            .filter { it.value.isNotEmpty() }
            .sortedByDescending { it.key }
            .map { (year, map) ->
                TripYearGroup(
                    year = year,
                    trips = map.values.sortedWith(comparator)
                )
            }
    }
}
