package com.travellog.app

import com.travellog.app.domain.PlaceAddressParts
import com.travellog.app.domain.RouteTextFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteTextFormatterTest {

    @Test
    fun pickBestPlaceNamePrioritizesSubLocalityOverCity() {
        val parts = PlaceAddressParts(
            subLocality = "Sha Tin",
            subAdminArea = "Sha Tin District",
            locality = "Hong Kong",
            adminArea = "New Territories",
            countryName = "Hong Kong"
        )
        assertEquals("Sha Tin", RouteTextFormatter.pickBestPlaceName(parts))
    }

    @Test
    fun pickBestPlaceNameStripsDistrictSuffixFromSubAdminArea() {
        val parts = PlaceAddressParts(
            subLocality = null,
            subAdminArea = "Tuen Mun District",
            locality = "Hong Kong"
        )
        assertEquals("Tuen Mun", RouteTextFormatter.pickBestPlaceName(parts))
    }

    @Test
    fun pickBestPlaceNameRejectsNumericAndPlusCodeCandidates() {
        val parts = PlaceAddressParts(
            subLocality = "123",
            subAdminArea = "7P28+4X",
            locality = "   ",
            featureName = "22.396, 114.109",
            thoroughfare = "Des Voeux Road Central",
            countryName = "Hong Kong"
        )
        assertEquals("Des Voeux Road Central", RouteTextFormatter.pickBestPlaceName(parts))
    }

    @Test
    fun pickBestPlaceNameFallsBackToAdminOrCountryOrNull() {
        assertEquals(
            "Kyoto",
            RouteTextFormatter.pickBestPlaceName(
                PlaceAddressParts(adminArea = "Kyoto", countryName = "Japan")
            )
        )
        assertEquals(
            "Japan",
            RouteTextFormatter.pickBestPlaceName(
                PlaceAddressParts(countryName = "Japan")
            )
        )
        assertNull(
            RouteTextFormatter.pickBestPlaceName(
                PlaceAddressParts(subLocality = "  ", featureName = "999", thoroughfare = "88-1")
            )
        )
    }

    @Test
    fun collapseConsecutiveDuplicatesPreservesReturnVisitsAndUsesUnicodeArrow() {
        val raw = listOf("Sha Tin", "sha tin", "Tuen Mun", "Tuen Mun", "Central", "Sha Tin", "  ")
        assertEquals(
            listOf("Sha Tin", "Tuen Mun", "Central", "Sha Tin"),
            RouteTextFormatter.collapseConsecutivePlaces(raw)
        )
        assertEquals(
            "Sha Tin \u2192 Tuen Mun \u2192 Central \u2192 Sha Tin",
            RouteTextFormatter.formatRouteLine(raw)
        )
    }

    @Test
    fun coordCacheKeyAndFallbackUseLocaleUsRounding() {
        assertEquals("22.382,114.189", RouteTextFormatter.coordCacheKey(22.3821, 114.1889))
        assertEquals("22.382, 114.189", RouteTextFormatter.fallbackCoordLabel(22.3821, 114.1889))
    }
}
