package android.compat
import android.app.Notification

/**
 * What may stand in the Dynamic Island and on the lock screen as a live activity, and for how long.
 *
 * Android keeps a notice for everything that goes on. Here only something that begins, comes nearer and ends has a place
 * there: a quake on its way, rain about to start, a drive, an alarm put off. What merely runs in the background (the
 * watch over the earthquake stations, a service at work) is shown nowhere: it would hold the island all day long.
 */
object Isle {
    /** [kind] picks the sign; the heavier of two has the island. [ends] in ms: it goes by itself then. [told]: it is an ordinary notice with a sound as well. */
    class Event(val kind: String, val weight: Int, val ends: Long, val told: Boolean)
    /** What [n] is here: an event, or nothing to be shown at all ([quiet]), or an ordinary notice (null). */
    class Verdict(val event: Event?, val quiet: Boolean)
    private const val MIN = 60_000L
    fun of(n: Notification, now: Long = java.lang.System.currentTimeMillis()): Verdict {
        if (!n.ongoing) return Verdict(null, false)
        val until = if (n.chronometer && n.`when` > now) n.`when` else 0L
        val gone = if (n.timeoutAfter > 0) now + n.timeoutAfter else 0L
        val wanted = n.extras.getBoolean("thinn.live", true)
        fun live(kind: String, weight: Int, ends: Long, told: Boolean) = Verdict(if (wanted) Event(kind, weight, ends, told) else null, !wanted && !told)
        return when (n.extras.getString("thinn.group")) {
            // Until the shaking is here and a little longer. It is always told aloud too: an activity makes no sound and cannot begin while the app is away.
            "EEW" -> live("quake", 100, if (until > 0) until + 45_000L else now + 90_000L, true)
            "CLOCK" -> if (until > 0) live("clock", 80, until, false) else Verdict(null, true)
            "DRIVING" -> live("drive", 70, now + 3 * MIN, false)
            // A shower counts down to its start and goes a quarter of an hour after it; what the person made a rule for stays its hour; the weather of the lock screen stays while it holds.
            "RAIN" -> if (until > 0) live("rain", 60, minOf(until + 15 * MIN, if (gone > 0) gone else Long.MAX_VALUE), true)
                else if (n.silent) live("weather", 10, if (gone > 0) gone else now + 75 * MIN, false) else live("rule", 40, if (gone > 0) gone else now + 60 * MIN, true)
            "WARNINGS" -> live("warning", 50, if (gone > 0) gone else now + 6 * 60 * MIN, false)
            // The minute one can try it with.
            null -> if (until > 0) live("clock", 20, until, false) else Verdict(null, true)
            else -> Verdict(null, true)
        }
    }
    /** Apple's phones and tablets do some things their own way (see phone_fix.py). */ val phone get() = Host.brand == "Apple"
    /** An iPhone with an island; others show the same on the lock screen. */
    val here get() = Host.hasIsland
}
