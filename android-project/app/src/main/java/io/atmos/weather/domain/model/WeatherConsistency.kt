package io.atmos.weather.domain.model

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Keeps the weather page saying one thing (r89).
 *
 * The big temperature and the sky come from the nearest real station (CWA observation), while the
 * 24-hour forecast comes from a model. Left alone, 「現在」 in the forecast showed the model's next
 * full hour (22° above, 24° in the strip; sunny above, a rain icon in the strip) and the curve jumped
 * away from the reading people were looking at. So, once per load:
 *  - the forecast starts with 「現在」 = exactly what the page shows now (temperature, feel, sky, wind);
 *  - model hours inside the next half hour are dropped (they would repeat 「現在」 with other numbers);
 *  - the model's error at this moment is carried into the next hours and fades out over six hours,
 *    so the curve leaves the observed value smoothly instead of jumping;
 *  - today's high and low always include the temperature being observed now.
 * Running it again changes nothing (the error it measures is then zero).
 */
object WeatherConsistency {
    private const val BLEND_HOURS = 6.0

    fun align(input: WeatherSnapshot): WeatherSnapshot {
        // Stations keep reporting the day's last UV reading after dark; at night it is 0.
        val w = if (!input.isDay && (input.currentUv ?: 0.0) > 0.0) input.copy(currentUv = 0.0) else input
        val now = maxOf(w.observedAt, w.forecastReferenceAt ?: w.observedAt)
        val hours = w.hourly.sortedBy { it.at }
        if (hours.isEmpty()) return withTodayRange(w)
        val modelNow = interpolate(hours, now) { it.temperatureC }
        val modelFeelNow = interpolate(hours, now) { it.feelsLikeC }
        val tempError = modelNow?.let { w.temperatureC - it }?.takeIf { it.isFinite() } ?: 0.0
        val feelError = if (w.feelsLikeC != null && modelFeelNow != null) w.feelsLikeC - modelFeelNow else tempError
        fun fade(at: Instant): Double {
            val h = Duration.between(now, at).toMinutes() / 60.0
            return if (h <= 0 || h >= BLEND_HOURS) 0.0 else 1.0 - h / BLEND_HOURS
        }
        val next = hours.firstOrNull { !it.at.isBefore(now) }
        val present = HourlyWeather(
            at = now,
            temperatureC = w.temperatureC,
            precipitationProbabilityPct = next?.precipitationProbabilityPct,
            uvIndex = w.currentUv ?: next?.uvIndex,
            snowfallProbabilityPct = next?.snowfallProbabilityPct,
            snowfallCm = next?.snowfallCm,
            freezingRainProbabilityPct = next?.freezingRainProbabilityPct,
            humidityPct = w.humidityPct ?: next?.humidityPct,
            windKmh = w.windKmh ?: next?.windKmh,
            weatherCode = w.weatherCode ?: code(w.condition) ?: next?.weatherCode,
            feelsLikeC = w.feelsLikeC ?: next?.feelsLikeC,
        )
        val later = hours.filter { it.at.isAfter(now.plus(Duration.ofMinutes(30))) || it.at.isBefore(now) }.map { h ->
            val k = fade(h.at)
            if (k == 0.0) h else h.copy(temperatureC = h.temperatureC?.plus(tempError * k), feelsLikeC = h.feelsLikeC?.plus(feelError * k))
        }
        val merged = (later.filter { it.at.isBefore(now) } + present + later.filter { it.at.isAfter(now) }).sortedBy { it.at }
        return withTodayRange(w.copy(hourly = merged))
    }

    /** Today's high and low never leave out what the thermometer says right now. */
    private fun withTodayRange(w: WeatherSnapshot): WeatherSnapshot {
        val t = w.temperatureC
        val zone = runCatching { ZoneId.of(w.timeZoneId) }.getOrNull() ?: ZoneId.systemDefault()
        val today = w.observedAt.atZone(zone).toLocalDate()
        val daily = w.daily.map { d ->
            if (d.date != today) d else d.copy(highC = d.highC?.let { maxOf(it, t) }, lowC = d.lowC?.let { minOf(it, t) })
        }
        return w.copy(maxTempC = w.maxTempC?.let { maxOf(it, t) }, minTempC = w.minTempC?.let { minOf(it, t) }, daily = daily)
    }

    private fun interpolate(hours: List<HourlyWeather>, at: Instant, value: (HourlyWeather) -> Double?): Double? {
        val known = hours.filter { value(it) != null }
        val after = known.firstOrNull { !it.at.isBefore(at) }
        val before = known.lastOrNull { it.at.isBefore(at) }
        if (after == null) return before?.let(value)
        if (before == null) return value(after)
        val span = Duration.between(before.at, after.at).toMillis().toDouble()
        if (span <= 0) return value(after)
        val k = Duration.between(before.at, at).toMillis() / span
        return value(before)!! + (value(after)!! - value(before)!!) * k
    }

    private fun code(c: WeatherCondition): Int? = when (c) {
        WeatherCondition.CLEAR -> 0; WeatherCondition.PARTLY_CLOUDY -> 2; WeatherCondition.CLOUDY -> 3
        WeatherCondition.FOG -> 45; WeatherCondition.RAIN -> 61; WeatherCondition.SNOW -> 71
        WeatherCondition.THUNDERSTORM -> 95; else -> null
    }
}
