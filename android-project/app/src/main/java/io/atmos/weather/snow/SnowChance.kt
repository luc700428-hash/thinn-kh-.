package io.atmos.weather.snow

import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 降雪機率. The forecast service gives one for North America only, so elsewhere it is worked out: how likely
 * it is to be wet at all, times how likely that falls as snow, which the wet-bulb temperature near the ground
 * decides (half and half at about 1 degree). An estimate, and called so wherever it is shown.
 */
object SnowChance {
    /** Stull (2011): from air temperature and relative humidity at the ground. */
    fun wetBulb(t: Double, rh: Double): Double { val h = rh.coerceIn(5.0, 99.0); return t * atan(.151977 * sqrt(h + 8.313659)) + atan(t + h) - atan(h - 1.676331) + .00391838 * h.pow(1.5) * atan(.023101 * h) - 4.686035 }
    /** The share that comes down as snow, 0…1. */ fun share(t: Double, rh: Double): Double = part(wetBulb(t, rh), 1.0, 2.3)
    /** The share that is ice of any kind, 冰霰 with it: that still comes at a degree or two more. */ fun iceShare(t: Double, rh: Double): Double = part(wetBulb(t, rh), 2.3, 2.3)
    private fun part(w: Double, half: Double, steep: Double): Double = (1 / (1 + exp((w - half) * steep))).let { if (it < .02) 0.0 else it }
    private fun pct(share: Double, wet: Int): Int = (share * wet / 5).roundToInt() * 5

    /** For one hour, in steps of five; null when something needed is unknown. [cm]: snow the model itself expects. */
    fun of(t: Double?, rh: Int?, wet: Int?, cm: Double? = null): Int? { if (t == null || wet == null || !t.isFinite()) return null; val s = maxOf(share(t, (rh ?: 85).toDouble()), if ((cm ?: 0.0) > 0 && t < 3) .6 else 0.0); return pct(s, wet.coerceIn(0, 100)) }
    fun ice(t: Double?, rh: Int?, wet: Int?): Int? = if (t == null || wet == null || !t.isFinite()) null else pct(iceShare(t, (rh ?: 85).toDouble()), wet.coerceIn(0, 100))
}
