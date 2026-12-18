package com.travellog.app

import com.travellog.app.domain.CountryCurrencyInfo
import com.travellog.app.domain.CurrencyConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class CurrencyConverterTest {

    @Test
    fun crossRateConvertsAccuratelyViaUsdPivot() {
        val usdRates = mapOf(
            "USD" to 1.0,
            "JPY" to 150.0,
            "HKD" to 7.8
        )
        val converted = CurrencyConverter.convert(1500.0, "JPY", "HKD", usdRates)
        assertNotNull(converted)
        assertEquals(78.0, converted!!, 0.001)
    }

    @Test
    fun formatsZeroDecimalAndStandardCurrenciesProperly() {
        assertEquals("¥1,450", CurrencyConverter.formatAmount(1450.0, "JPY"))
        assertEquals("HK$78.50", CurrencyConverter.formatAmount(78.5, "HKD"))
    }

    @Test
    fun distinctCurrencyOptionsDeduplicatesMultiCountryEuroTrips() {
        val countries = listOf(
            CountryCurrencyInfo("FR", "France", "EUR", "Euro", "€", "🇫🇷"),
            CountryCurrencyInfo("IT", "Italy", "EUR", "Euro", "€", "🇮🇹"),
            CountryCurrencyInfo("CH", "Switzerland", "CHF", "Swiss franc", "Fr.", "🇨🇭"),
            CountryCurrencyInfo("GB", "United Kingdom", "GBP", "British pound", "£", "🇬🇧")
        )
        val options = CurrencyConverter.distinctCurrencyOptions(countries)
        assertEquals(listOf("EUR", "CHF", "GBP"), options.map { it.currencyCode })
        assertEquals(listOf("🇫🇷", "🇮🇹"), options.first().countryFlags)
    }
}
