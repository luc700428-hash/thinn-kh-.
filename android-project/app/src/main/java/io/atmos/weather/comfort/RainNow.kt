package io.atmos.weather.comfort

import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.domain.model.WeatherSnapshot
import java.time.Instant

/**
 * r120: one answer to 「現在有沒有下雨」 for every part of the app. The 即時降雨 card, the home
 * page's rain line, the 「雨來了」 notification, the sky and its animation, and the widgets all
 * read the same blend of the 15-minute forecast and the nearest rain gauges, so one cannot say
 * 「1 分鐘後開始下雨」 while another says 陰 and a third already shows rain.
 */
object RainNow {
    /**
     * Rain gauges are read only by the real app (set by the weather page and the notification
     * worker), so tests never depend on whether it happens to be raining in Taiwan.
     */
    @Volatile var useGauges = false

    suspend fun outlook(lat: Double, lon: Double, now: Instant = Instant.now(), gauges: Boolean = useGauges): RainSoon.Outlook? {
        val forecast = RainSoon.fetch(lat, lon)?.let { RainSoon.outlook(it, now) }
        val reading = if (gauges) RainGauges.read(lat, lon, now) else null
        return RainSoon.blend(forecast, reading?.observed, now, reading?.waves.orEmpty())
    }

    private val wet = setOf(WeatherCondition.RAIN, WeatherCondition.THUNDERSTORM, WeatherCondition.HAIL,
        WeatherCondition.SLEET, WeatherCondition.FREEZING_RAIN, WeatherCondition.SNOW)

    /**
     * The sky shown on the home page and widgets when it is raining now but the forecast or the
     * station's last hourly report still says 陰 or 多雲. Temperatures and the rest stay as measured;
     * a sky already showing rain, snow or a storm is left alone, and so is near-freezing air
     * (it might be snow or sleet, which the gauges cannot tell apart).
     */
    fun applyTo(w: WeatherSnapshot, o: RainSoon.Outlook?): WeatherSnapshot {
        if (o == null || !o.rainingNow || w.condition in wet || w.temperatureC <= 2.0) return w
        val mmPerHour = maxOf(o.observed?.takeIf { it.raining }?.mmPerHour ?: 0.0, (o.slots.firstOrNull()?.mm ?: 0.0) * 4)
        val (code, label) = when {
            mmPerHour >= 15 -> 65 to "大雨"
            mmPerHour >= 4 -> 63 to "中雨"
            mmPerHour >= 1 -> 61 to "小雨"
            else -> 51 to "毛毛雨"
        }
        return w.copy(condition = WeatherCondition.RAIN, weatherCode = code, observationDescription = label)
    }
}
