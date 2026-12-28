package io.atmos.weather.data

/**
 * How often every kind of data is asked for again（2026-12-27：資料都依照 10 分鐘更新一次為主，即時的 3 或 5 分鐘）。
 * What is measured carries every full ten minutes and is published some seven minutes later, so the app asks just
 * after that: what is shown is then the newest there is, and nothing is loaded twice.
 *
 * Earthquake warnings, the live monitor and driving go by a pace of their own, far quicker than this.
 */
object DataPace {
    /** Minutes between two looks at the weather, unless the person chose otherwise (資料更新頻率). */ const val WEATHER = 10
    /** Is it raining, when does it begin, when does it stop, while rain is about: the rain radars take a picture every two minutes. */ const val RAIN = 3
    /** Official warnings and earthquake reports. */ const val OFFICIAL = 5
    const val MINUTE = 60_000L
    private const val TEN = 10 * MINUTE
    /** Seven and a half minutes past each full ten minutes the gauges (5:45) and the radar mosaic (6:50 to 7:20) are out. */
    internal const val OUT = 450_000L

    /** The last moment by [now] at which new measurements came out. */
    internal fun mark(now: Long): Long = Math.floorDiv(now - OUT, TEN) * TEN + OUT
    /** Has anything new come out since [read]? Also when the clock was put back. */
    fun newer(read: Long, now: Long): Boolean = read > now + MINUTE || mark(now) > read
    /** When to look next after [last], every [minutes]: whole tens go by the moment new measurements are out. */
    internal fun next(last: Long, minutes: Int): Long = if (minutes % 10 == 0) mark(last + (minutes - 10) * MINUTE) + TEN else last + minutes * MINUTE
    /**
     * Milliseconds until the weather is to be asked for again. [shown]: when what is shown was read, null for nothing;
     * [asked]: when it was asked for last. After an answer that brought nothing new it waits for two minutes, no less.
     */
    fun pause(shown: Long?, asked: Long, now: Long, minutes: Int): Long {
        val due = if (shown == null || shown > now + MINUTE) now else next(shown, minutes)
        return maxOf(due, if (asked in 1..now) asked + 2 * MINUTE else now).minus(now).coerceIn(0L, 130 * MINUTE)
    }
}
