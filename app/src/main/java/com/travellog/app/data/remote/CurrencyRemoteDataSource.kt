package com.travellog.app.data.remote

import com.travellog.app.data.local.CountryEntity
import com.travellog.app.data.local.ExchangeRateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

class CurrencyRemoteDataSource(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchCountries(): List<CountryEntity> = withContext(Dispatchers.IO) {
        val urls = listOf(
            "https://raw.githubusercontent.com/mledoze/countries/master/countries.json",
            "https://cdn.jsdelivr.net/npm/world-countries@latest/countries.json"
        )
        var lastError: Exception? = null
        for (url in urls) {
            try {
                val body = getString(url)
                val parsed = parseCountriesArray(body)
                if (parsed.isNotEmpty()) return@withContext parsed
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Unable to fetch country/region currency catalog")
    }

    suspend fun fetchUsdRates(): Pair<String, List<ExchangeRateEntity>> = withContext(Dispatchers.IO) {
        // Primary: Open ExchangeRate-API (~166 currencies, no key)
        try {
            val body = getString("https://open.er-api.com/v6/latest/USD")
            val root = json.parseToJsonElement(body).jsonObject
            val ratesObj = root["rates"]?.jsonObject
            if (ratesObj != null && ratesObj.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val list = ratesObj.entries.mapNotNull { (code, elem) ->
                    val rate = elem.jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                    if (rate <= 0.0) return@mapNotNull null
                    ExchangeRateEntity(
                        currencyCode = code.uppercase(Locale.US),
                        rateFromUsd = rate,
                        source = "Open ExchangeRate-API",
                        updatedAtEpochMs = now
                    )
                }
                if (list.isNotEmpty()) return@withContext "Open ExchangeRate-API" to list
            }
        } catch (_: Exception) {
            // Fall through to ECB Frankfurter
        }

        // Fallback: Frankfurter / European Central Bank
        val body = getString("https://api.frankfurter.dev/v1/latest?base=USD")
        val root = json.parseToJsonElement(body).jsonObject
        val ratesObj = root["rates"]?.jsonObject
            ?: throw IOException("Exchange rate payload missing rates")
        val now = System.currentTimeMillis()
        val list = ratesObj.entries.mapNotNull { (code, elem) ->
            val rate = elem.jsonPrimitive.doubleOrNull ?: return@mapNotNull null
            if (rate <= 0.0) return@mapNotNull null
            ExchangeRateEntity(
                currencyCode = code.uppercase(Locale.US),
                rateFromUsd = rate,
                source = "ECB (Frankfurter)",
                updatedAtEpochMs = now
            )
        }.toMutableList()
        if (list.none { it.currencyCode == "USD" }) {
            list.add(ExchangeRateEntity("USD", 1.0, "ECB (Frankfurter)", now))
        }
        "ECB (Frankfurter)" to list
    }

    private fun parseCountriesArray(raw: String): List<CountryEntity> {
        val now = System.currentTimeMillis()
        val arr = json.parseToJsonElement(raw).jsonArray
        return arr.mapNotNull { elem ->
            val obj = elem.jsonObject
            val code = obj["cca2"]?.jsonPrimitive?.content?.uppercase(Locale.US) ?: return@mapNotNull null
            val commonName = obj["name"]?.jsonObject?.get("common")?.jsonPrimitive?.content?.trim()
                ?: return@mapNotNull null
            val currenciesObj = obj["currencies"]?.jsonObject ?: return@mapNotNull null
            val firstEntry = currenciesObj.entries.firstOrNull() ?: return@mapNotNull null
            val currCode = firstEntry.key.uppercase(Locale.US)
            val currMeta = firstEntry.value.jsonObject
            val currName = currMeta["name"]?.jsonPrimitive?.content ?: currCode
            val currSymbol = currMeta["symbol"]?.jsonPrimitive?.content ?: currCode
            CountryEntity(
                code = code,
                name = commonName,
                currencyCode = currCode,
                currencyName = currName,
                currencySymbol = currSymbol,
                flagEmoji = toFlagEmoji(code),
                updatedAtEpochMs = now
            )
        }.sortedBy { it.name }
    }

    private fun getString(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TravelLogAndroid/1.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} from $url")
            return resp.body?.string() ?: throw IOException("Empty response from $url")
        }
    }

    companion object {
        fun toFlagEmoji(countryCode: String): String {
            if (countryCode.length != 2 || !countryCode.all { it.isLetter() }) return "🏳️"
            val first = Character.toChars(0x1F1E6 + (countryCode[0].uppercaseChar() - 'A'))
            val second = Character.toChars(0x1F1E6 + (countryCode[1].uppercaseChar() - 'A'))
            return String(first) + String(second)
        }
    }
}
