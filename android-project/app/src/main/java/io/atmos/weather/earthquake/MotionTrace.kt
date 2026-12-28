package io.atmos.weather.earthquake

/** The last seconds of what the phone's own accelerometer felt, each reading with its moment, so that the line can slide between two of them. */
internal class MotionTrace {
    private val at = LongArray(MOST); private val felt = FloatArray(MOST); private var first = 0; private var said = 0L
    var size = 0; private set
    fun clear() { size = 0; first = 0 }
    fun add(time: Long, motion: Float) {
        if (size == MOST) { first = (first + 1) % MOST; size-- }
        val k = (first + size) % MOST; at[k] = time; felt[k] = if (said++ % 2 == 0L) motion else -motion; size++
    }
    /** 0 at the left edge, 1 at the right, which a reading enters from outside [LATE] after it was taken. */
    fun place(i: Int, now: Long): Float = 1f - (now - LATE - at[(first + i) % MOST]) / WINDOW
    /** Up and down in turn, and the same for as long as it is seen. */
    fun swing(i: Int): Float = felt[(first + i) % MOST]
    companion object { const val MOST = 96; const val WINDOW = 4.2e9f; const val LATE = 90_000_000L }
}
