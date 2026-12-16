package io.atmos.weather.insights

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 跟昨天、去年比: today against yesterday (same hour, and the day's high) and against the same date
 * last year. Every figure comes from the same model (Open-Meteo forecast and its ERA5 archive), so a
 * difference is weather, not two different thermometers. Cached for three hours per place and day.
 */
object WeatherCompare {
    data class Result(val nowC: Double?, val sameHourYesterdayC: Double?, val highTodayC: Double?, val highYesterdayC: Double?,
                      val highLastYearC: Double?, val lowTodayC: Double?, val lowYesterdayC: Double?) {
        val vsYesterdayNow get() = diff(nowC, sameHourYesterdayC)
        val vsYesterdayHigh get() = diff(highTodayC, highYesterdayC)
        val vsLastYearHigh get() = diff(highTodayC, highLastYearC)
        val any get() = vsYesterdayNow != null || vsYesterdayHigh != null || vsLastYearHigh != null
    }

    private fun diff(a: Double?, b: Double?) = if (a != null && b != null) a - b else null

    /** "比昨天這時候冷 5°", "跟去年今天差不多": the plain sentence for one comparison. */
    fun phrase(delta: Double, against: String, warmWord: String = "暖", coolWord: String = "冷"): String {
        // The size of a difference in the user's unit (a 5 °C change is 9 °F).
        val d = io.atmos.weather.ui.Temp.gap(abs(delta))
        return when {
            abs(delta) < 1.0 -> "跟${against}差不多"
            delta > 0 -> "比${against}${warmWord} $d°"
            else -> "比${against}${coolWord} $d°"
        }
    }

    /** The headline: the comparison people feel most (now vs yesterday), else the day's high. */
    fun headline(r: Result): String? = r.vsYesterdayNow?.let { phrase(it, "昨天這時候") }
        ?: r.vsYesterdayHigh?.let { phrase(it, "昨天", "高", "低").replaceFirst("比昨天", "今天最高比昨天") }

    fun forecastUrl(lat: Double, lon: Double) = "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f".format(java.util.Locale.US, lat, lon) +
        "&hourly=temperature_2m&daily=temperature_2m_max,temperature_2m_min&past_days=1&forecast_days=1&timezone=auto"

    fun archiveUrl(lat: Double, lon: Double, day: LocalDate) = "https://archive-api.open-meteo.com/v1/archive?latitude=%.3f&longitude=%.3f".format(java.util.Locale.US, lat, lon) +
        "&start_date=$day&end_date=$day&daily=temperature_2m_max&timezone=auto"

    /** Parses the forecast reply (yesterday + today) for [now] in the place's own time. */
    fun parseForecast(raw: String, now: LocalDateTime): Result {
        val o = JSONObject(raw)
        val today = now.toLocalDate(); val yesterday = today.minusDays(1)
        var nowC: Double? = null; var thenC: Double? = null
        o.optJSONObject("hourly")?.let { h ->
            val times = h.optJSONArray("time"); val temps = h.optJSONArray("temperature_2m")
            if (times != null && temps != null) for (i in 0 until minOf(times.length(), temps.length())) {
                val at = runCatching { LocalDateTime.parse(times.getString(i)) }.getOrNull() ?: continue
                val v = temps.optDouble(i, Double.NaN).takeIf { it.isFinite() } ?: continue
                if (at.hour != now.hour) continue
                if (at.toLocalDate() == today) nowC = v else if (at.toLocalDate() == yesterday) thenC = v
            }
        }
        var hiT: Double? = null; var hiY: Double? = null; var loT: Double? = null; var loY: Double? = null
        o.optJSONObject("daily")?.let { d ->
            val times = d.optJSONArray("time"); val hi = d.optJSONArray("temperature_2m_max"); val lo = d.optJSONArray("temperature_2m_min")
            if (times != null) for (i in 0 until times.length()) {
                val day = runCatching { LocalDate.parse(times.getString(i)) }.getOrNull() ?: continue
                val h = hi?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() }; val l = lo?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() }
                if (day == today) { hiT = h; loT = l } else if (day == yesterday) { hiY = h; loY = l }
            }
        }
        return Result(nowC, thenC, hiT, hiY, null, loT, loY)
    }

    fun parseArchiveHigh(raw: String): Double? = JSONObject(raw).optJSONObject("daily")?.optJSONArray("temperature_2m_max")
        ?.optDouble(0, Double.NaN)?.takeIf { it.isFinite() }

    private fun get(url: String): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000; c.setRequestProperty("Accept", "application/json")
        try { if (c.responseCode in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null } finally { c.disconnect() }
    } catch (_: Exception) { null }

    suspend fun load(ctx: Context, lat: Double, lon: Double, zone: ZoneId, now: java.time.Instant = java.time.Instant.now()): Result? = withContext(Dispatchers.IO) {
        try {
            val local = now.atZone(zone).toLocalDateTime()
            val key = "cmp_%.2f_%.2f_%s_%d".format(java.util.Locale.US, lat, lon, local.toLocalDate(), local.hour)
            val prefs = ctx.getSharedPreferences("weather_compare", Context.MODE_PRIVATE)
            prefs.getString(key, null)?.let { cached -> return@withContext decode(cached) }
            val base = get(forecastUrl(lat, lon))?.let { parseForecast(it, local) } ?: return@withContext null
            // Last year's same date (29 February falls back to the 28th).
            val lastYear = runCatching { local.toLocalDate().minusYears(1) }.getOrNull()
            val past = lastYear?.let { get(archiveUrl(lat, lon, it))?.let(::parseArchiveHigh) }
            val result = base.copy(highLastYearC = past)
            prefs.edit().clear().putString(key, encode(result)).apply()
            result
        } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    private fun encode(r: Result) = listOf(r.nowC, r.sameHourYesterdayC, r.highTodayC, r.highYesterdayC, r.highLastYearC, r.lowTodayC, r.lowYesterdayC)
        .joinToString(",") { it?.toString() ?: "" }

    private fun decode(s: String): Result? {
        val v = s.split(',').map { it.toDoubleOrNull() }
        return if (v.size == 7) Result(v[0], v[1], v[2], v[3], v[4], v[5], v[6]) else null
    }
}
