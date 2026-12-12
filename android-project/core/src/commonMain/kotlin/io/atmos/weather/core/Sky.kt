package io.atmos.weather.core

enum class SkyDeco { SUN, STARS, CLOUDS, RAIN, SNOW, MIST, NONE }

/** A sky to paint behind a place: two ARGB colors (top → bottom) and what to draw on it. */
data class SkyLook(val top: Long, val bottom: Long, val deco: SkyDeco)

/** Clear and vivid skies per weather and time of day, so every place is told apart at a glance. */
fun skyLook(condition: WeatherCondition?, day: Boolean): SkyLook {
    if (condition == null) return SkyLook(0xFF3A4E66, 0xFF5B7390, SkyDeco.NONE)
    return when (condition) {
        WeatherCondition.CLEAR -> if (day) SkyLook(0xFF1E7FE0, 0xFF63BDF6, SkyDeco.SUN) else SkyLook(0xFF0A1433, 0xFF26407F, SkyDeco.STARS)
        WeatherCondition.PARTLY_CLOUDY -> if (day) SkyLook(0xFF3D86C9, 0xFF8DBCE3, SkyDeco.CLOUDS) else SkyLook(0xFF131D3C, 0xFF39497A, SkyDeco.STARS)
        WeatherCondition.CLOUDY -> if (day) SkyLook(0xFF5F738B, 0xFF9AACBF, SkyDeco.CLOUDS) else SkyLook(0xFF242C3A, 0xFF4A5568, SkyDeco.CLOUDS)
        WeatherCondition.RAIN, WeatherCondition.FREEZING_RAIN, WeatherCondition.SLEET ->
            if (day) SkyLook(0xFF3B5670, 0xFF6C8AA4, SkyDeco.RAIN) else SkyLook(0xFF17212E, 0xFF34465A, SkyDeco.RAIN)
        WeatherCondition.THUNDERSTORM, WeatherCondition.HAIL -> SkyLook(0xFF231C3D, 0xFF574A82, SkyDeco.RAIN)
        WeatherCondition.SNOW -> if (day) SkyLook(0xFF7FA6CF, 0xFFC9DDF1, SkyDeco.SNOW) else SkyLook(0xFF2E3D58, 0xFF5F7595, SkyDeco.SNOW)
        WeatherCondition.FOG, WeatherCondition.HAZE, WeatherCondition.DUST, WeatherCondition.DUST_STORM ->
            if (day) SkyLook(0xFF7D868F, 0xFFB8BFC5, SkyDeco.MIST) else SkyLook(0xFF353B42, 0xFF5B6269, SkyDeco.MIST)
        WeatherCondition.UNKNOWN -> SkyLook(0xFF3A4E66, 0xFF5B7390, SkyDeco.NONE)
    }
}
