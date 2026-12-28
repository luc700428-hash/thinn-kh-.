package io.atmos.weather.widgets.game.three

import kotlin.math.min

/**
 * Keeps the game's world at the display's own rate, 120, 144 or 165 pictures a second. When a picture takes the
 * chip longer than the display gives for one, the world is painted step by step a little coarser and with less
 * beside the point: the beams of light and the soft distance go first, then the shadows are painted with every
 * second picture, last the outlines of what stands in crowds. Until 26.1.015 there was one step only, and after it
 * the whole world moved with every second picture of the display.
 *
 * Only when all of that is not enough does it take every second beat, evenly, which looks calmer than one long and
 * one short; it tries the full rate again with the next visit.
 */
internal class StagePace {
    /** How far down [FINE] and [LEAN] this phone is. */ @Volatile var step = 0; private set
    @Volatile var half = false; private set
    /** The time the display gives for one picture, in seconds. */ @Volatile var beat = 1f / 60f; private set
    private var slow = 0f; private var calm = 0f; private var good = 0f; private var tries = 0; private var late = 1f
    /** The part of the picture's width and height that is painted. */ val fine: Float get() = FINE[step]
    /** What is left away: 1 beams and soft distance, 2 shadows with every second picture, 3 outlines of crowds. */ val lean: Int get() = LEAN[step]

    /** The display runs at [rate] now. */ fun display(rate: Float) { if (rate in 20f..500f) beat = 1f / rate }
    /** What this phone could keep up with last time. */ fun recall(step: Int, half: Boolean) { this.step = step.coerceIn(0, LAST); this.half = half && beat < QUICK }

    /** [dt] seconds went by between two pictures. True when something has changed. */
    fun took(dt: Float): Boolean {
        if (dt > .2f) { calm = 0f; return false }
        if (!half && dt < beat * .9f) beat += (dt - beat) * .2f
        val due = if (half) beat * 2f else beat; calm += dt; if (calm < 1.2f) return false
        late += (dt / due - late) * .06f; slow += ((if (dt > due * 1.45f) 1f else 0f) - slow) * .05f
        if (slow > .35f && (step < LAST || !half && beat < QUICK)) {
            if (step < LAST) step = min(LAST, step + if (late > 1.8f) 2 else 1) else half = true
            slow = 0f; late = 1f; calm = .5f; good = 0f; if (tries > 0) tries = 3; return true
        }
        if (slow < .05f && (step > 0 || half) && tries < 3) { good += dt; if (good > 8f) { good = 0f; tries++; if (half) half = false else step--; return true } } else good = 0f
        return false
    }
    companion object {
        val FINE = floatArrayOf(1f, .88f, .78f, .70f, .62f, .56f, .50f); val LEAN = intArrayOf(0, 0, 0, 1, 1, 2, 3); val LAST = FINE.lastIndex
        /** A display quicker than this is a fast one. */ const val QUICK = 1f / 80f
    }
}
