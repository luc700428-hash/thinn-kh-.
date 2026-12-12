package io.atmos.weather.core

/** A place on Earth (WGS84). Shared by the Android and iPhone apps. */
data class GeoPoint(val latitude: Double, val longitude: Double)

enum class WeatherCondition { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, HAZE, DUST, DUST_STORM, RAIN, FREEZING_RAIN, SLEET, SNOW, HAIL, THUNDERSTORM, UNKNOWN }

/** Open-Meteo / WMO weather code → condition. */
fun wmoCondition(code: Int?): WeatherCondition = when (code) {
    0 -> WeatherCondition.CLEAR
    1, 2 -> WeatherCondition.PARTLY_CLOUDY
    3 -> WeatherCondition.CLOUDY
    45, 48 -> WeatherCondition.FOG
    56, 57, 66, 67 -> WeatherCondition.FREEZING_RAIN
    77 -> WeatherCondition.SLEET
    in 51..55, in 61..65, in 80..82 -> WeatherCondition.RAIN
    in 71..75, 85, 86 -> WeatherCondition.SNOW
    96, 99 -> WeatherCondition.HAIL
    95 -> WeatherCondition.THUNDERSTORM
    else -> WeatherCondition.UNKNOWN
}

/** Short Traditional Chinese name of a condition (translated where it is drawn). */
fun conditionLabel(c: WeatherCondition, day: Boolean = true): String = when (c) {
    WeatherCondition.CLEAR -> if (day) "晴朗" else "晴朗夜晚"
    WeatherCondition.PARTLY_CLOUDY -> "晴時多雲"
    WeatherCondition.CLOUDY -> "多雲"
    WeatherCondition.FOG -> "有霧"
    WeatherCondition.HAZE -> "霾"
    WeatherCondition.DUST, WeatherCondition.DUST_STORM -> "揚塵"
    WeatherCondition.RAIN -> "降雨"
    WeatherCondition.SNOW -> "下雪"
    WeatherCondition.THUNDERSTORM -> "雷雨"
    WeatherCondition.SLEET -> "雨夾雪"
    WeatherCondition.FREEZING_RAIN -> "凍雨"
    WeatherCondition.HAIL -> "冰雹"
    WeatherCondition.UNKNOWN -> "等待同步"
}
