package com.travellog.app

import com.travellog.app.data.local.ExpenseEntity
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

    @Test
    fun currencyOptionsForDayReturnsSingleFixedCurrencyWhenOneCountrySpecified() {
        val jp = CountryCurrencyInfo("JP", "Japan", "JPY", "Japanese yen", "¥", "🇯🇵")
        val kr = CountryCurrencyInfo("KR", "South Korea", "KRW", "South Korean won", "₩", "🇰🇷")
        val th = CountryCurrencyInfo("TH", "Thailand", "THB", "Thai baht", "฿", "🇹🇭")

        val options = CurrencyConverter.currencyOptionsForDay(
            tripCountries = listOf(jp, kr, th),
            dayCountries = listOf(kr)
        )
        assertEquals(listOf("KRW"), options.map { it.currencyCode })
    }

    @Test
    fun currencyOptionsForDayReturnsSubsetDropdownWhenMultipleCountriesSpecified() {
        val fr = CountryCurrencyInfo("FR", "France", "EUR", "Euro", "€", "🇫🇷")
        val ch = CountryCurrencyInfo("CH", "Switzerland", "CHF", "Swiss franc", "Fr.", "🇨🇭")
        val gb = CountryCurrencyInfo("GB", "United Kingdom", "GBP", "British pound", "£", "🇬🇧")

        val options = CurrencyConverter.currencyOptionsForDay(
            tripCountries = listOf(fr, ch, gb),
            dayCountries = listOf(fr, ch)
        )
        assertEquals(listOf("EUR", "CHF"), options.map { it.currencyCode })
    }

    @Test
    fun currencyOptionsForDayFallsBackToAllTripCountriesWhenUnspecified() {
        val fr = CountryCurrencyInfo("FR", "France", "EUR", "Euro", "€", "🇫🇷")
        val ch = CountryCurrencyInfo("CH", "Switzerland", "CHF", "Swiss franc", "Fr.", "🇨🇭")

        val options = CurrencyConverter.currencyOptionsForDay(
            tripCountries = listOf(fr, ch),
            dayCountries = emptyList()
        )
        assertEquals(listOf("EUR", "CHF"), options.map { it.currencyCode })
    }

    @Test
    fun refreshedExchangeRatesNeverAlterPreviousDaysExpenses() {
        // Day 1 expense saved when 1 JPY = 0.050 HKD -> 1000 JPY = 50.0 HKD
        val day1Expense = ExpenseEntity(
            id = 1L,
            tripId = 1L,
            localDate = "2026-12-20",
            localTime = "12:00",
            capturedZoneId = "Asia/Tokyo",
            capturedUtcOffset = "+09:00",
            amount = 1000.0,
            currencyCode = "JPY",
            purpose = "Ramen",
            category = "FOOD",
            rateToHomeCurrency = 0.050,
            homeCurrencyCode = "HKD"
        )
        // App reopens on Day 2 with updated exchange rate: 1 USD = 100 JPY, 1 USD = 8.0 HKD => 1 JPY = 0.080 HKD
        val updatedUsdRates = mapOf("USD" to 1.0, "JPY" to 100.0, "HKD" to 8.0)
        val day2Rate = CurrencyConverter.crossRate("JPY", "HKD", updatedUsdRates)!!
        val day2Expense = ExpenseEntity(
            id = 2L,
            tripId = 1L,
            localDate = "2026-12-21",
            localTime = "12:00",
            capturedZoneId = "Asia/Tokyo",
            capturedUtcOffset = "+09:00",
            amount = 1000.0,
            currencyCode = "JPY",
            purpose = "Sushi",
            category = "FOOD",
            rateToHomeCurrency = day2Rate,
            homeCurrencyCode = "HKD"
        )

        val day1Home = CurrencyConverter.expenseHomeAmount(
            amount = day1Expense.amount,
            currencyCode = day1Expense.currencyCode,
            savedRateToHome = day1Expense.rateToHomeCurrency,
            savedHomeCurrencyCode = day1Expense.homeCurrencyCode,
            displayHomeCurrencyCode = "HKD",
            usdRates = updatedUsdRates
        )
        val day2Home = CurrencyConverter.expenseHomeAmount(
            amount = day2Expense.amount,
            currencyCode = day2Expense.currencyCode,
            savedRateToHome = day2Expense.rateToHomeCurrency,
            savedHomeCurrencyCode = day2Expense.homeCurrencyCode,
            displayHomeCurrencyCode = "HKD",
            usdRates = updatedUsdRates
        )

        assertEquals(50.0, day1Home, 0.0001)
        assertEquals(80.0, day2Home, 0.0001)
        assertEquals(
            130.0,
            CurrencyConverter.sumExpensesInHome(listOf(day1Expense, day2Expense), "HKD", updatedUsdRates),
            0.0001
        )
    }
}
