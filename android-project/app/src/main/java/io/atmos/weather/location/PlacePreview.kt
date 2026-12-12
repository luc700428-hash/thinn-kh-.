package io.atmos.weather.location

import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.data.remote.conditionFromWmo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** What a place looks like right now, for the cards in the places list and search results. */
data class PlaceNow(val temperature: Int, val code: Int, val day: Boolean, val high: Int?, val low: Int?, val utcOffsetSeconds: Int) {
    val condition: WeatherCondition get() = conditionFromWmo(code)
}

/**
 * Current weather for many places in one Open-Meteo request (a model preview, like the iOS places
 * list), kept for 15 minutes. The full forecast, with official Taiwan data, opens when a place is chosen.
 */
object PlacePreview {
    private const val KEEP_MS = 15 * 60_000L
    private class Kept(val at: Long, val now: PlaceNow)
    private val kept = ConcurrentHashMap<String, Kept>()

    /** For tests and previews: what a place shows without asking the network. */
    internal fun seed(p: GeoPoint, now: PlaceNow) { kept[key(p)] = Kept(System.currentTimeMillis(), now) }

    fun key(p: GeoPoint) = "%.2f,%.2f".format(Locale.US, p.latitude, p.longitude)
    fun cached(p: GeoPoint): PlaceNow? = kept[key(p)]?.takeIf { System.currentTimeMillis() - it.at < KEEP_MS }?.now

    /** Loads what is not cached yet (at most 40 places a request) and returns everything known. */
    suspend fun load(http: OkHttpClient, points: List<GeoPoint>): Map<String, PlaceNow> = withContext(Dispatchers.IO) {
        val missing = points.distinctBy(::key).filter { cached(it) == null }.take(40)
        if (missing.isNotEmpty()) runCatching {
            val lat = missing.joinToString(",") { "%.3f".format(Locale.US, it.latitude) }
            val lon = missing.joinToString(",") { "%.3f".format(Locale.US, it.longitude) }
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) return@use
                parse(r.body?.string().orEmpty()).forEachIndexed { i, now -> if (now != null && i < missing.size) kept[key(missing[i])] = Kept(System.currentTimeMillis(), now) }
            }
        }
        points.mapNotNull { p -> cached(p)?.let { key(p) to it } }.toMap()
    }

    /** One object for one place, an array for several (Open-Meteo's shape). */
    internal fun parse(text: String): List<PlaceNow?> {
        val t = text.trim(); if (t.isEmpty()) return emptyList()
        val items = if (t.startsWith("[")) JSONArray(t).let { a -> List(a.length()) { a.optJSONObject(it) } } else listOf(JSONObject(t))
        return items.map { o ->
            val cur = o?.optJSONObject("current") ?: return@map null
            val temp = cur.optDouble("temperature_2m", Double.NaN).takeIf { it.isFinite() } ?: return@map null
            val daily = o.optJSONObject("daily")
            fun first(name: String) = daily?.optJSONArray(name)?.optDouble(0, Double.NaN)?.takeIf { it.isFinite() }?.let { Math.round(it).toInt() }
            PlaceNow(Math.round(temp).toInt(), cur.optInt("weather_code", -1), cur.optInt("is_day", 1) == 1,
                first("temperature_2m_max"), first("temperature_2m_min"), o.optInt("utc_offset_seconds", 8 * 3600))
        }
    }
}
