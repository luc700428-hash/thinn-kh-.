package io.atmos.weather.insights

import io.atmos.weather.domain.model.HourlyWeather
import io.atmos.weather.domain.model.WeatherSnapshot
import java.time.Instant
import kotlin.math.atan
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 熱傷害指數 (WBGT, wet-bulb globe temperature) estimated from the forecast: air temperature,
 * humidity, wind and the sun (UV index as its strength). WBGT = 0.7 × natural wet bulb + 0.2 × globe
 * + 0.1 × air. The wet bulb comes from Stull's formula; the globe warms with the sun and cools in
 * the wind. Levels follow Taiwan's heat-injury scale: 低 < 27, 注意 27–30.9, 警戒 31–32.9, 危險 ≥ 33.
 * An estimate, so it is always labelled as one.
 */
object HeatStress {
    enum class Level(val word: String, val color: Long, val advice: String) {
        LOW("低", 0xFF34C759, "熱傷害風險低，正常活動即可"),
        CAUTION("注意", 0xFFFFCC00, "長時間在戶外要多喝水、適時休息"),
        WARNING("警戒", 0xFFFF9500, "避免正午曝曬，戶外工作每小時休息"),
        DANGER("危險", 0xFFFF3B30, "盡量待在陰涼處，暫停激烈的戶外活動");
    }

    fun level(wbgt: Double): Level = when {
        wbgt >= 33 -> Level.DANGER
        wbgt >= 31 -> Level.WARNING
        wbgt >= 27 -> Level.CAUTION
        else -> Level.LOW
    }

    /** Stull (2011) wet-bulb temperature, °C, for RH in % (valid about 5–99 %, −20–50 °C). */
    fun wetBulb(t: Double, rh: Double): Double {
        val r = rh.coerceIn(5.0, 99.0)
        return t * atan(0.151977 * sqrt(r + 8.313659)) + atan(t + r) - atan(r - 1.676331) +
            0.00391838 * r.pow(1.5) * atan(0.023101 * r) - 4.686035
    }

    /** WBGT in °C, or null when temperature or humidity is missing. [uv] null means no sun (night or unknown). */
    fun wbgt(t: Double?, rh: Double?, windKmh: Double?, uv: Double?): Double? {
        if (t == null || rh == null || !t.isFinite() || !rh.isFinite()) return null
        val wind = ((windKmh ?: 7.2) / 3.6).coerceAtLeast(0.0)
        val sun = ((uv ?: 0.0) / 10.0).coerceIn(0.0, 1.0)
        val cooling = (1.0 - 0.05 * (wind - 1.0).coerceIn(0.0, 8.0))
        val globe = t + 8.0 * sun * cooling
        val natural = wetBulb(t, rh) + 0.15 * (globe - t)
        return 0.7 * natural + 0.2 * globe + 0.1 * t
    }

    data class Reading(val at: Instant, val wbgt: Double) { val level get() = level(wbgt) }

    /** Now (from the observation) and the coming [hours] (from the forecast). */
    fun now(w: WeatherSnapshot): Reading? =
        wbgt(w.temperatureC, w.humidityPct?.toDouble(), w.windKmh, w.currentUv)?.let { Reading(w.observedAt, it) }

    fun ahead(w: WeatherSnapshot, from: Instant, hours: Int = 12): List<Reading> =
        w.hourly.filter { !it.at.isBefore(from.minusSeconds(1800)) && it.at.isBefore(from.plusSeconds(hours * 3600L)) }
            .mapNotNull { h -> of(h)?.let { Reading(h.at, it) } }

    fun of(h: HourlyWeather): Double? = wbgt(h.temperatureC, h.humidityPct?.toDouble(), h.windKmh, h.uvIndex)

    /** The highest reading of the rest of today (now included). */
    fun peakToday(w: WeatherSnapshot, now: Instant, zone: java.time.ZoneId): Reading? {
        val day = now.atZone(zone).toLocalDate()
        return (listOfNotNull(now(w)) + w.hourly.filter { !it.at.isBefore(now) && it.at.atZone(zone).toLocalDate() == day }
            .mapNotNull { h -> of(h)?.let { Reading(h.at, it) } }).maxByOrNull { it.wbgt }
    }
}
