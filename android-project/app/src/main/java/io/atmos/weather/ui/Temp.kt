package io.atmos.weather.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/**
 * Celsius or Fahrenheit. Weather is kept in °C everywhere; numbers are changed only when shown.
 * A temperature uses [of]; a difference between two (溫差, 比昨天涼 3°) uses [gap], which has no offset.
 * Text that says "°C" (advice, briefings, sea temperature) is changed by [text] where it is shown.
 */
object Temp {
    const val KEY = "temperature_unit"
    /** Read by screens, so they redraw when the unit changes. */
    var fahrenheit by mutableStateOf(false)
        private set

    fun init(context: Context) {
        // Until someone chooses, the phone's region decides (°F where that is the everyday unit).
        val chosen = context.getSharedPreferences("thinn_settings", 0).getString(KEY, null)
        fahrenheit = (chosen ?: if (java.util.Locale.getDefault().country in fahrenheitRegions) "F" else "C") == "F"
    }
    /** "auto" (the phone's region decides), "C" or "F". */
    fun choice(context: Context): String = context.getSharedPreferences("thinn_settings", 0).getString(KEY, null) ?: "auto"
    fun regionPrefersFahrenheit(): Boolean = java.util.Locale.getDefault().country in fahrenheitRegions
    fun choose(context: Context, choice: String) {
        val prefs = context.getSharedPreferences("thinn_settings", 0).edit()
        if (choice == "auto") prefs.remove(KEY) else prefs.putString(KEY, choice)
        prefs.apply()
        val f = if (choice == "auto") regionPrefersFahrenheit() else choice == "F"
        if (f != fahrenheit) set(context, f, remember = false) else fahrenheit = f
    }

    fun set(context: Context, useFahrenheit: Boolean, remember: Boolean = true) {
        if (remember) context.getSharedPreferences("thinn_settings", 0).edit().putString(KEY, if (useFahrenheit) "F" else "C").apply()
        fahrenheit = useFahrenheit
        // Widgets, the status chip and the notifications show temperatures too.
        runCatching { io.atmos.weather.widgets.WidgetSync.refreshCached(context.applicationContext) }
    }

    private val fahrenheitRegions = setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW", "FM", "MH")

    fun of(c: Double): Int = (if (fahrenheit) c * 1.8 + 32 else c).roundToInt()
    fun of(c: Int): Int = of(c.toDouble())
    fun of(c: Float): Int = of(c.toDouble())
    fun gap(d: Double): Int = (if (fahrenheit) d * 1.8 else d).roundToInt()
    fun gap(d: Int): Int = gap(d.toDouble())
    val unit: String get() = if (fahrenheit) "°F" else "°C"

    private val celsius = Regex("(-?\\d+(?:\\.\\d+)?)\\s*°C")
    private val celsiusRange = Regex("(-?\\d+(?:\\.\\d+)?)(\\s*(?:[–~～]|到)\\s*)(-?\\d+(?:\\.\\d+)?)\\s*°C")
    /** "低於 4°C" → "低於 39°F" when Fahrenheit is chosen (°C is always a temperature, never an angle). */
    fun text(s: String): String = if (!fahrenheit || !s.contains("°C")) s else
        celsius.replace(celsiusRange.replace(s) { m -> "${of(m.groupValues[1].toDouble())}${m.groupValues[2]}${of(m.groupValues[3].toDouble())}°F" }) { m ->
            "${of(m.groupValues[1].toDouble())}°F" }
}
