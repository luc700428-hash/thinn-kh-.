package io.atmos.weather.ui

/**
 * Keeps the points of light at the display's own rate. A field may take up to [SHARE] of the time the display gives
 * for a picture; where a phone needs longer, its points stand a little further apart (never more than [MOST] times),
 * and the field goes on moving with every picture. Until 26.1.015 such a field moved 60 times a second instead.
 *
 * What a phone manages is found out once and holds for every field after it. One that turns out quick enough after
 * all (the first minutes after an update are slow on any phone) gets its points back with the next field, never in
 * the middle of one.
 */
internal class FieldPace {
    /** How much further apart than drawn up the points stand. */
    @Volatile var spread = 1f; private set
    private var mean = 0f; private var n = 0; private var easy = false

    /** A field opens: it begins to count anew. */
    fun open() { if (easy) { easy = false; spread = (spread / STEP).coerceAtLeast(1f) }; n = 0; mean = 0f }

    /** Working out one picture took [ns] of the [period] (both in nanoseconds). True when [spread] has changed. */
    fun took(ns: Long, period: Long): Boolean {
        val share = ns.toFloat() / period.coerceAtLeast(1L)
        mean = if (n == 0) share else mean + (share - mean) * .06f
        if (++n < SETTLE) return false
        if (mean > SHARE && spread < MOST) { spread = (spread * STEP).coerceAtMost(MOST); n = 0; easy = false; return true }
        easy = spread > 1f && n > SETTLE * 3 && mean < SHARE * .5f
        return false
    }
    companion object { const val SHARE = .28f; const val STEP = 1.14f; const val MOST = 1.3f; const val SETTLE = 90 }
}
