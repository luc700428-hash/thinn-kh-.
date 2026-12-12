package io.atmos.weather.core

import kotlin.math.roundToInt

/** °C ↔ °F. Weather is kept in °C everywhere; numbers change only when shown. */
object TemperatureMath {
    /** Regions where °F is the everyday unit (used until someone chooses). */
    val fahrenheitRegions = setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW", "FM", "MH")
    fun regionPrefersFahrenheit(country: String?): Boolean = country?.uppercase() in fahrenheitRegions

    fun shown(c: Double, fahrenheit: Boolean): Int = (if (fahrenheit) c * 1.8 + 32 else c).roundToInt()
    /** A difference between two temperatures (溫差, 比昨天涼 3°): no offset. */
    fun gap(d: Double, fahrenheit: Boolean): Int = (if (fahrenheit) d * 1.8 else d).roundToInt()
    fun unit(fahrenheit: Boolean): String = if (fahrenheit) "°F" else "°C"

    private val celsius = Regex("(-?\\d+(?:\\.\\d+)?)\\s*°C")
    private val celsiusRange = Regex("(-?\\d+(?:\\.\\d+)?)(\\s*(?:[–~～]|到)\\s*)(-?\\d+(?:\\.\\d+)?)\\s*°C")
    /** "低於 4°C" → "低於 39°F" when Fahrenheit is chosen (°C is always a temperature, never an angle). */
    fun text(s: String, fahrenheit: Boolean): String = if (!fahrenheit || !s.contains("°C")) s else
        celsius.replace(celsiusRange.replace(s) { m ->
            "${shown(m.groupValues[1].toDouble(), true)}${m.groupValues[2]}${shown(m.groupValues[3].toDouble(), true)}°F"
        }) { m -> "${shown(m.groupValues[1].toDouble(), true)}°F" }
}
