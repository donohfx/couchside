package com.conreo.couchytv.data

import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

@Immutable
data class Weather(
    val temp: Int,
    val high: Int,
    val low: Int,
    val code: Int,
    val isDay: Boolean,
) {
    val description: String get() = describe(code)
}

@Immutable
data class Place(val label: String, val lat: Double, val lon: Double)

/** Current conditions and place search from Open-Meteo (free, no key, CC BY 4.0). */
object WeatherSource {
    private const val MIN_INTERVAL_MS = 20 * 60_000L

    @Volatile private var last: Weather? = null
    @Volatile private var lastKey = ""
    @Volatile private var fetchedAt = 0L

    fun cached(lat: Double?, lon: Double?): Weather? = last.takeIf { lastKey == "$lat,$lon" }

    /** Blocking. Null without a location; the cached value if fresh or the request fails. */
    fun get(lat: Double?, lon: Double?): Weather? {
        if (lat == null || lon == null) return null
        val key = "$lat,$lon"
        if (key == lastKey && last != null && System.currentTimeMillis() - fetchedAt < MIN_INTERVAL_MS) return last
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,is_day" +
            "&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto"
        runCatching {
            val root = Json.parseToJsonElement(httpGet(url)).jsonObject
            val cur = root["current"] as JsonObject
            val daily = root["daily"] as JsonObject
            Weather(
                temp = cur["temperature_2m"]!!.jsonPrimitive.double.roundToInt(),
                high = daily["temperature_2m_max"]!!.jsonArray[0].jsonPrimitive.double.roundToInt(),
                low = daily["temperature_2m_min"]!!.jsonArray[0].jsonPrimitive.double.roundToInt(),
                code = cur["weather_code"]!!.jsonPrimitive.int,
                isDay = cur["is_day"]!!.jsonPrimitive.int == 1,
            )
        }.onSuccess {
            last = it
            lastKey = key
            fetchedAt = System.currentTimeMillis()
        }.onFailure { Log.w(TAG, "weather fetch failed", it) }
        return last.takeIf { lastKey == key }
    }

    /** Blocking. Up to 8 places matching [query]; empty on no match or error. */
    fun search(query: String): List<Place> = runCatching {
        val q = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        val root = Json.parseToJsonElement(
            httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=8&format=json")
        ).jsonObject
        root["results"]?.jsonArray.orEmpty().map { el ->
            val o = el.jsonObject
            fun str(k: String) = o[k]?.jsonPrimitive?.contentOrNull
            Place(
                label = listOfNotNull(str("name"), str("admin1"), str("country"))
                    .distinct().joinToString(", "),
                lat = o["latitude"]!!.jsonPrimitive.double,
                lon = o["longitude"]!!.jsonPrimitive.double,
            )
        }
    }.onFailure { Log.w(TAG, "place search failed", it) }.getOrDefault(emptyList())

    private const val TAG = "CouchyWeather"

    private fun httpGet(url: String): String =
        (URL(url).openConnection() as HttpURLConnection).run {
            connectTimeout = 8000
            readTimeout = 8000
            try { inputStream.use { it.readBytes().decodeToString() } } finally { disconnect() }
        }
}

/** WMO weather interpretation codes, as Open-Meteo documents them. */
private fun describe(code: Int) = when (code) {
    0 -> "Clear"
    1 -> "Mostly clear"
    2 -> "Partly cloudy"
    3 -> "Overcast"
    45, 48 -> "Fog"
    51, 53, 55 -> "Drizzle"
    56, 57 -> "Freezing drizzle"
    61 -> "Light rain"
    63 -> "Rain"
    65 -> "Heavy rain"
    66, 67 -> "Freezing rain"
    71 -> "Light snow"
    73 -> "Snow"
    75 -> "Heavy snow"
    77 -> "Snow grains"
    80, 81 -> "Showers"
    82 -> "Heavy showers"
    85, 86 -> "Snow showers"
    95 -> "Thunderstorm"
    96, 99 -> "Thunderstorm, hail"
    else -> ""
}
