package com.travellog.app.data.repository

import android.content.Context
import com.travellog.app.data.local.CountryDao
import com.travellog.app.data.local.CountryEntity
import com.travellog.app.data.local.ExchangeRateDao
import com.travellog.app.data.local.ExchangeRateEntity
import com.travellog.app.data.local.UserPreferences
import com.travellog.app.data.remote.CurrencyRemoteDataSource
import com.travellog.app.domain.CurrencyConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

data class CurrencyRefreshReport(
    val countriesCount: Int,
    val ratesCount: Int,
    val sourceLabel: String
)

class CurrencyRepository(
    private val context: Context,
    private val countryDao: CountryDao,
    private val exchangeRateDao: ExchangeRateDao,
    private val prefs: UserPreferences,
    private val remote: CurrencyRemoteDataSource
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeCountries(): Flow<List<CountryEntity>> = countryDao.observeAllCountries()

    fun observeUsdRatesMap(): Flow<Map<String, Double>> =
        exchangeRateDao.observeAllRates().map { list ->
            list.associate { it.currencyCode to it.rateFromUsd }
        }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (countryDao.countCountries() > 0 && exchangeRateDao.countRates() > 0) return@withContext
        val raw = context.assets.open("countries_currencies_seed.json").bufferedReader().use { it.readText() }
        val root = json.parseToJsonElement(raw).jsonObject
        val now = System.currentTimeMillis()
        val source = root["source"]?.jsonPrimitive?.content ?: "Built-in Seed"

        val countries = root["countries"]?.jsonArray?.mapNotNull { elem ->
            val obj = elem.jsonObject
            CountryEntity(
                code = obj["code"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                currencyCode = obj["currencyCode"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                currencyName = obj["currencyName"]?.jsonPrimitive?.content ?: "",
                currencySymbol = obj["currencySymbol"]?.jsonPrimitive?.content ?: "",
                flagEmoji = obj["flagEmoji"]?.jsonPrimitive?.content ?: "🏳️",
                updatedAtEpochMs = now
            )
        }.orEmpty()

        val rates = root["usdRates"]?.jsonObject?.entries?.mapNotNull { (code, elem) ->
            val v = elem.jsonPrimitive.doubleOrNull ?: return@mapNotNull null
            ExchangeRateEntity(
                currencyCode = code.uppercase(Locale.US),
                rateFromUsd = v,
                source = source,
                updatedAtEpochMs = now
            )
        }.orEmpty()

        if (countries.isNotEmpty()) countryDao.upsertCountries(countries)
        if (rates.isNotEmpty()) exchangeRateDao.upsertRates(rates)
        if (prefs.current().lastCurrencySyncMs == 0L) {
            prefs.updateCurrencySyncMeta(now, "$source (Seed)")
        }
    }

    suspend fun refreshIfStale(maxAgeMs: Long = 24L * 60L * 60L * 1000L) {
        val last = prefs.current().lastCurrencySyncMs
        if (System.currentTimeMillis() - last > maxAgeMs) {
            runCatching { forceRefresh() }
        }
    }

    suspend fun forceRefresh(): Result<CurrencyRefreshReport> = runCatching {
        val countries = remote.fetchCountries()
        val (sourceLabel, rates) = remote.fetchUsdRates()
        if (countries.isNotEmpty()) countryDao.upsertCountries(countries)
        if (rates.isNotEmpty()) exchangeRateDao.upsertRates(rates)
        val now = System.currentTimeMillis()
        prefs.updateCurrencySyncMeta(now, sourceLabel)
        CurrencyRefreshReport(
            countriesCount = countries.size,
            ratesCount = rates.size,
            sourceLabel = sourceLabel
        )
    }

    suspend fun getRateToHome(fromCurrency: String, homeCurrency: String): Double {
        val ratesMap = exchangeRateDao.getAllRates().associate { it.currencyCode to it.rateFromUsd }
        return CurrencyConverter.crossRate(fromCurrency, homeCurrency, ratesMap) ?: 1.0
    }
}
