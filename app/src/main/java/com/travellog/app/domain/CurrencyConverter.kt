package com.travellog.app.domain

import com.travellog.app.data.local.ExpenseEntity
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

data class CurrencyOption(
    val currencyCode: String,
    val currencyName: String,
    val currencySymbol: String,
    val countryFlags: List<String>
)

object CurrencyConverter {
    private val ZERO_DECIMAL_CURRENCIES = setOf(
        "JPY", "KRW", "VND", "IDR", "CLP", "ISK", "PYG", "RWF",
        "UGX", "BIF", "DJF", "GNF", "KMF", "MGA", "VUV", "XAF", "XOF", "XPF"
    )

    private val COMMON_SYMBOLS = mapOf(
        "USD" to "$",
        "EUR" to "€",
        "GBP" to "£",
        "JPY" to "¥",
        "CNY" to "¥",
        "HKD" to "HK$",
        "TWD" to "NT$",
        "KRW" to "₩",
        "THB" to "฿",
        "SGD" to "S$",
        "AUD" to "A$",
        "CAD" to "C$",
        "CHF" to "CHF",
        "VND" to "₫",
        "MYR" to "RM",
        "IDR" to "Rp",
        "PHP" to "₱",
        "INR" to "₹"
    )

    fun symbolFor(currencyCode: String, fallbackSymbol: String? = null): String {
        val upper = currencyCode.uppercase(Locale.US)
        return COMMON_SYMBOLS[upper]
            ?: fallbackSymbol?.takeIf { it.isNotBlank() }
            ?: upper
    }

    /**
     * Computes exchange rate `1 fromCurrency = X toCurrency` using USD as pivot.
     * Returns 1.0 if currencies match or if rate data is missing.
     */
    fun crossRate(
        fromCurrency: String,
        toCurrency: String,
        usdRates: Map<String, Double>
    ): Double? {
        val from = fromCurrency.uppercase(Locale.US)
        val to = toCurrency.uppercase(Locale.US)
        if (from == to) return 1.0
        val fromPerUsd = if (from == "USD") 1.0 else usdRates[from] ?: return null
        val toPerUsd = if (to == "USD") 1.0 else usdRates[to] ?: return null
        if (fromPerUsd <= 0.0 || toPerUsd <= 0.0) return null
        return toPerUsd / fromPerUsd
    }

    fun convert(
        amount: Double,
        fromCurrency: String,
        toCurrency: String,
        usdRates: Map<String, Double>
    ): Double? {
        val rate = crossRate(fromCurrency, toCurrency, usdRates) ?: return null
        return amount * rate
    }

    fun formatAmount(
        amount: Double,
        currencyCode: String,
        symbolOverride: String? = null,
        includeCode: Boolean = false
    ): String {
        val upper = currencyCode.uppercase(Locale.US)
        val symbols = DecimalFormatSymbols(Locale.US)
        val pattern = if (upper in ZERO_DECIMAL_CURRENCIES) "#,##0" else "#,##0.00"
        val formatted = DecimalFormat(pattern, symbols).format(amount)
        val sym = symbolFor(upper, symbolOverride)
        val prefix = if (sym.length <= 3 && !sym.all { it.isLetter() }) sym else "$sym "
        return if (includeCode && sym != upper) "$prefix$formatted $upper" else "$prefix$formatted"
    }

    fun distinctCurrencyOptions(
        countryInfos: List<CountryCurrencyInfo>
    ): List<CurrencyOption> {
        val grouped = linkedMapOf<String, MutableList<CountryCurrencyInfo>>()
        for (info in countryInfos) {
            val code = info.currencyCode.uppercase(Locale.US)
            grouped.getOrPut(code) { mutableListOf() }.add(info)
        }
        return grouped.map { (code, items) ->
            val first = items.first()
            CurrencyOption(
                currencyCode = code,
                currencyName = first.currencyName,
                currencySymbol = symbolFor(code, first.currencySymbol),
                countryFlags = items.map { it.flagEmoji }.distinct()
            )
        }
    }

    fun currencyOptionsForDay(
        tripCountries: List<CountryCurrencyInfo>,
        dayCountries: List<CountryCurrencyInfo>
    ): List<CurrencyOption> {
        val source = if (dayCountries.isNotEmpty()) dayCountries else tripCountries
        return distinctCurrencyOptions(source)
    }

    /**
     * Returns an expense's home-currency value using the frozen exchange rate saved at entry time.
     * Refreshed live rates are only used if the user switches [displayHomeCurrencyCode] away from
     * [savedHomeCurrencyCode].
     */
    fun expenseHomeAmount(
        amount: Double,
        currencyCode: String,
        savedRateToHome: Double,
        savedHomeCurrencyCode: String,
        displayHomeCurrencyCode: String,
        usdRates: Map<String, Double>
    ): Double = when {
        currencyCode.equals(displayHomeCurrencyCode, ignoreCase = true) -> amount
        savedHomeCurrencyCode.equals(displayHomeCurrencyCode, ignoreCase = true) -> amount * savedRateToHome
        else -> convert(amount, currencyCode, displayHomeCurrencyCode, usdRates) ?: (amount * savedRateToHome)
    }

    fun sumExpensesInHome(
        expenses: List<ExpenseEntity>,
        displayHomeCurrencyCode: String,
        usdRates: Map<String, Double>
    ): Double = expenses.sumOf { exp ->
        expenseHomeAmount(
            amount = exp.amount,
            currencyCode = exp.currencyCode,
            savedRateToHome = exp.rateToHomeCurrency,
            savedHomeCurrencyCode = exp.homeCurrencyCode,
            displayHomeCurrencyCode = displayHomeCurrencyCode,
            usdRates = usdRates
        )
    }
}

data class CountryCurrencyInfo(
    val countryCode: String,
    val countryName: String,
    val currencyCode: String,
    val currencyName: String,
    val currencySymbol: String,
    val flagEmoji: String
)
