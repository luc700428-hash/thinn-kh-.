package io.atmos.weather.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.atmos.weather.core.Phone
import io.atmos.weather.core.Prefs
import io.atmos.weather.core.TemperatureMath

/**
 * Celsius or Fahrenheit. Weather is kept in °C everywhere; numbers are changed only when shown.
 * A temperature uses [of]; a difference between two (溫差, 比昨天涼 3°) uses [gap], which has no offset.
 * Text that says "°C" (advice, briefings, sea temperature) is changed by [text] where it is shown.
 * Shared by the Android and iPhone apps.
 */
object Temp {
    const val KEY = "temperature_unit"
    private val prefs get() = Prefs("thinn_settings")
    /** Read by screens, so they redraw when the unit changes. */
    var fahrenheit by mutableStateOf(false)
        private set
    /** Told when the unit changes (Android refreshes its widgets, notifications and status chip). */
    var onUnitChanged: (() -> Unit)? = null

    fun init() {
        // Until someone chooses, the phone's region decides (°F where that is the everyday unit).
        val chosen = prefs.getString(KEY, null)
        fahrenheit = (chosen ?: if (regionPrefersFahrenheit()) "F" else "C") == "F"
    }
    /** "auto" (the phone's region decides), "C" or "F". */
    fun choice(): String = prefs.getString(KEY, null) ?: "auto"
    fun regionPrefersFahrenheit(): Boolean = TemperatureMath.regionPrefersFahrenheit(Phone.region())
    fun choose(choice: String) {
        prefs.edit { if (choice == "auto") remove(KEY) else putString(KEY, choice) }
        val f = if (choice == "auto") regionPrefersFahrenheit() else choice == "F"
        if (f != fahrenheit) set(f, remember = false) else fahrenheit = f
    }

    fun set(useFahrenheit: Boolean, remember: Boolean = true) {
        if (remember) prefs.edit { putString(KEY, if (useFahrenheit) "F" else "C") }
        fahrenheit = useFahrenheit
        runCatching { onUnitChanged?.invoke() }
    }

    fun of(c: Double): Int = TemperatureMath.shown(c, fahrenheit)
    fun of(c: Int): Int = of(c.toDouble())
    fun of(c: Float): Int = of(c.toDouble())
    /**
     * A low-to-high range: "-9° ~ -7°", "3° ~ 12°". A dash between the numbers read as "--7"
     * whenever the high was below zero, so ranges use a spaced tilde and a degree on each end.
     * Callers add the final "°".
     */
    fun span(lo: Double, hi: Double): String = "${of(lo)}° ~ ${of(hi)}"
    fun span(lo: Int, hi: Int): String = span(lo.toDouble(), hi.toDouble())
    fun span(lo: Float, hi: Float): String = span(lo.toDouble(), hi.toDouble())
    fun gap(d: Double): Int = TemperatureMath.gap(d, fahrenheit)
    fun gap(d: Int): Int = gap(d.toDouble())
    val unit: String get() = TemperatureMath.unit(fahrenheit)

    /** "低於 4°C" → "低於 39°F" when Fahrenheit is chosen (°C is always a temperature, never an angle). */
    fun text(s: String): String = TemperatureMath.text(s, fahrenheit)
}
