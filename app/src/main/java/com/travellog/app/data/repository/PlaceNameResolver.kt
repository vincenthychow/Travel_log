package com.travellog.app.data.repository

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.travellog.app.BuildConfig
import com.travellog.app.data.local.PlaceNameCacheDao
import com.travellog.app.data.local.PlaceNameCacheEntity
import com.travellog.app.domain.PlaceAddressParts
import com.travellog.app.domain.RouteStop
import com.travellog.app.domain.RouteTextFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class PlaceNameResolver(
    private val context: Context,
    private val cacheDao: PlaceNameCacheDao,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()
) {
    suspend fun resolveStopNames(stops: List<RouteStop>): Map<String, String> = withContext(Dispatchers.IO) {
        if (stops.isEmpty()) return@withContext emptyMap()

        val representativeByKey = linkedMapOf<String, Pair<Double, Double>>()
        for (stop in stops) {
            val key = RouteTextFormatter.coordCacheKey(stop.latitude, stop.longitude)
            if (key !in representativeByKey) {
                representativeByKey[key] = stop.latitude to stop.longitude
            }
        }

        val uniqueKeys = representativeByKey.keys.toList()
        val result = mutableMapOf<String, String>()

        uniqueKeys.chunked(500).forEach { chunk ->
            cacheDao.getByKeys(chunk).forEach { cached ->
                if (cached.placeName.isNotBlank()) {
                    result[cached.coordKey] = cached.placeName
                }
            }
        }

        val missingEntries = representativeByKey.entries.filter { it.key !in result }
        if (missingEntries.isEmpty()) return@withContext result

        val toCache = mutableListOf<PlaceNameCacheEntity>()
        val geocoder = if (Geocoder.isPresent()) Geocoder(context, Locale.getDefault()) else null
        var madeNominatimCall = false

        for ((key, coords) in missingEntries) {
            val (lat, lon) = coords
            var resolvedName = geocoder?.let { resolveWithAndroidGeocoder(it, lat, lon) }
            if (resolvedName == null) {
                if (madeNominatimCall) {
                    delay(1050L)
                }
                madeNominatimCall = true
                resolvedName = resolveWithNominatim(lat, lon)
            }

            if (resolvedName != null) {
                result[key] = resolvedName
                toCache.add(
                    PlaceNameCacheEntity(
                        coordKey = key,
                        placeName = resolvedName,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
            } else {
                result[key] = RouteTextFormatter.fallbackCoordLabel(lat, lon)
            }
        }

        if (toCache.isNotEmpty()) {
            cacheDao.upsertAll(toCache)
        }

        result
    }

    private suspend fun resolveWithAndroidGeocoder(
        geocoder: Geocoder,
        latitude: Double,
        longitude: Double
    ): String? {
        val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(4_000L) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        geocoder.getFromLocation(
                            latitude,
                            longitude,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (cont.isActive) {
                                        cont.resume(addresses.firstOrNull())
                                    }
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) {
                                        cont.resume(null)
                                    }
                                }
                            }
                        )
                    }.onFailure {
                        if (cont.isActive) {
                            cont.resume(null)
                        }
                    }
                }
            }
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }.getOrNull()
        }

        return address?.let { addr ->
            RouteTextFormatter.pickBestPlaceName(
                PlaceAddressParts(
                    subLocality = addr.subLocality,
                    subAdminArea = addr.subAdminArea,
                    locality = addr.locality,
                    featureName = addr.featureName,
                    thoroughfare = addr.thoroughfare,
                    adminArea = addr.adminArea,
                    countryName = addr.countryName
                )
            )
        }
    }

    private fun resolveWithNominatim(latitude: Double, longitude: Double): String? {
        val langTag = Locale.getDefault().toLanguageTag()
        val url = String.format(
            Locale.US,
            "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.6f&lon=%.6f&zoom=14&accept-language=%s",
            latitude,
            longitude,
            langTag
        )
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "TravelLog/${BuildConfig.VERSION_NAME}")
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                val root = JSONObject(body)
                val addr = root.optJSONObject("address")
                val parts = PlaceAddressParts(
                    subLocality = addr?.optNonBlank("suburb")
                        ?: addr?.optNonBlank("neighbourhood")
                        ?: addr?.optNonBlank("quarter")
                        ?: addr?.optNonBlank("hamlet"),
                    subAdminArea = addr?.optNonBlank("city_district")
                        ?: addr?.optNonBlank("county"),
                    locality = addr?.optNonBlank("city")
                        ?: addr?.optNonBlank("town")
                        ?: addr?.optNonBlank("village"),
                    featureName = root.optNonBlank("name"),
                    thoroughfare = addr?.optNonBlank("road"),
                    adminArea = addr?.optNonBlank("state"),
                    countryName = addr?.optNonBlank("country")
                )
                RouteTextFormatter.pickBestPlaceName(parts)
            }
        }.getOrNull()
    }

    private fun JSONObject.optNonBlank(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).trim().takeIf { it.isNotEmpty() } else null
}
