package io.atmos.weather.isle

/**
 * Keeps the island at the display's own rate, 120, 144 or 165 pictures a second. When the pictures take longer than the
 * display gives for one, they are painted a little coarser (never below [LEAST] of the screen's points) rather than less often.
 */
internal class Pace {
    /** The part of the screen's width and height that is painted. */ var scale = 1f; private set
    private var mean = 0f; private var n = 0
    /** One picture took [spent] seconds, the display gives [period]. True when [scale] has changed. */
    fun took(spent: Float, period: Float): Boolean { if (spent > .25f) return false; mean = if (n == 0) spent else mean + (spent - mean) * .06f; if (++n < SETTLE) return false
        if (mean > period * .94f && scale > LEAST) { scale = (scale * .87f).coerceAtLeast(LEAST); n = 0; return true }; return false }
    /** After something heavy was handed over the count begins again. */ fun rest() { n = 0 }
    companion object { const val LEAST = .62f; const val SETTLE = 70 }
}
