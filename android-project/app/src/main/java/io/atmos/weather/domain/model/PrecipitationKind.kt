package io.atmos.weather.domain.model

/**
 * What is falling, so rain and snow are never mixed up. Taiwan's high mountains get snow, sleet,
 * graupel (霰) and the odd hailstorm, so every probability and amount says which one it means:
 * rain is measured in millimetres of water, snow in centimetres of snow on the ground.
 *
 * From the WMO weather code first (51–57 drizzle, 61–67 rain, 71–77 snow, 80–82 showers, 85–86 snow
 * showers, 96/99 hail), then the temperature and forecast snowfall settle the borderline cases.
 */
enum class PrecipitationKind(val noun: String, val probabilityLabel: String, val amountLabel: String, val unit: String) {
    RAIN("雨", "降雨機率", "降雨量", "毫米"),
    DRIZZLE("毛毛雨", "降雨機率", "降雨量", "毫米"),
    SNOW("雪", "降雪機率", "降雪量", "公分"),
    SLEET("雨夾雪", "降水機率", "降水量", "毫米"),
    GRAUPEL("霰", "降霰機率", "降霰量", "公分"),
    HAIL("冰雹", "冰雹機率", "降水量", "毫米"),
    FREEZING_RAIN("凍雨", "凍雨機率", "降水量", "毫米");

    /** Anything frozen or freezing: roads and paths can ice over. */
    val icy get() = this != RAIN && this != DRIZZLE

    companion object {
        fun of(code: Int?, temperatureC: Double? = null, snowfallCm: Double? = null): PrecipitationKind {
            val t = temperatureC ?: 10.0
            val snowing = (snowfallCm ?: 0.0) > 0.0
            return when (code) {
                56, 57, 66, 67 -> FREEZING_RAIN
                77 -> GRAUPEL
                71, 73, 75, 85, 86 -> if (t >= 3.0 && !snowing) SLEET else SNOW
                96, 99 -> HAIL
                51, 53, 55 -> if (t <= 0.0 && snowing) SNOW else DRIZZLE
                61, 63, 65, 80, 81, 82 -> when { snowing && t <= 0.5 -> SNOW; snowing && t <= 2.5 -> SLEET; else -> RAIN }
                else -> when { snowing && t <= 0.5 -> SNOW; snowing -> SLEET; else -> RAIN }
            }
        }
        fun of(condition: WeatherCondition, temperatureC: Double?, snowfallCm: Double? = null): PrecipitationKind = when (condition) {
            WeatherCondition.SNOW -> SNOW
            WeatherCondition.SLEET -> SLEET
            WeatherCondition.HAIL -> HAIL
            WeatherCondition.FREEZING_RAIN -> FREEZING_RAIN
            else -> of(null, temperatureC, snowfallCm)
        }
        fun of(hour: HourlyWeather): PrecipitationKind = of(hour.weatherCode, hour.temperatureC, hour.snowfallCm)
    }
}
