package io.atmos.weather.ui

import kotlin.math.pow

/** What moves with the phone itself (the sky one points it at, the camera's level): read often, moved once for every picture of the display. */
internal object SensorPace {
    /** Two hundred readings a second, the most Android gives an app that has no permission of its own for it. */
    const val MICROS = 5_000
    /** The part of the way to go in [dt] seconds so that a thing goes [part] of it in [per] seconds, whatever the refresh rate. */
    fun share(part: Float, per: Float, dt: Float): Float = if (dt <= 0f) 0f else 1f - (1f - part).pow(dt.coerceAtMost(.1f) / per)
}
