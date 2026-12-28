package io.atmos.weather.life

/**
 * How loud a recording was, a bar for every twentieth of a second of it. Each bar has a place of its own on the
 * recording's time, so all of them slide evenly with every picture of the display, however late one of them was read.
 */
internal class LevelTrail {
    private val level = FloatArray(MOST); private var read = 0L
    fun clear() { level.fill(0f); read = 0L }
    /** The recording is [beats] bars long now: whatever bar is due and not there yet is as loud as [now]. */
    fun listen(beats: Double, now: () -> Float) { if (read + 1 > beats) return; val v = now(); while (read + 1 <= beats) { read++; level[(read % MOST).toInt()] = v } }
    /** How many beats until the next bar is due. */
    fun rest(beats: Double): Double = (read + 1 - beats).coerceAtLeast(0.0)
    /** The bar number [i], silent where there is none. */
    fun at(i: Long): Float = if (i in 1..read && i > read - MOST) level[(i % MOST).toInt()] else 0f
    /** The number of the first bar to be drawn, and how many bars left of the left edge it stands: from there one after the other. */
    fun first(beats: Double): Long = kotlin.math.floor(beats - LATE).toLong() - SHOWN
    fun place(i: Long, beats: Double): Float = (SHOWN - 1 + i - (beats - LATE)).toFloat()
    companion object {
        /** Bars seen at once. */ const val SHOWN = 90
        private const val MOST = SHOWN + 8
        /** A bar comes in from the right edge this many beats after it was due: by then it has been read. */ const val LATE = 1.6
        const val BEAT_NANOS = 50_000_000.0
    }
}
