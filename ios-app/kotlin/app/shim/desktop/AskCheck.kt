package android.compat
import javax.swing.SwingUtilities
/** Prints what Siri would say. */
object AskCheck { @JvmStatic fun main(a: Array<String>) { SwingUtilities.invokeAndWait { startApp() }; Thread.sleep(9000); kotlinx.coroutines.runBlocking { for (k in listOf("weather", "rain", "bring", "air", "warning", "quake")) println("SIRI $k: " + Ask.answer(k)) }
    val now = java.lang.System.currentTimeMillis(); fun n(g: String?, at: Long = 0, out: Long = 0, silent: Boolean = false) = android.app.Notification().also { it.ongoing = true; it.silent = silent; if (at > 0) { it.chronometer = true; it.`when` = now + at }; it.timeoutAfter = out; g?.let { x -> it.extras.putString("thinn.group", x) } }
    for ((s, x) in listOf("quake in 20 s" to n("EEW", 20_000, 120_000), "quake here" to n("EEW"), "watching" to n("MONITOR"), "service" to n(null), "rain in 10 min" to n("RAIN", 600_000, 3600_000), "lock screen weather" to n("RAIN", 0, 4_500_000, true), "own rule" to n("RAIN", 0, 3600_000), "warning" to n("WARNINGS", 0, 7200_000), "driving" to n("DRIVING"), "snooze" to n("CLOCK", 300_000), "ringing" to n("CLOCK"))) Isle.of(x, now).let { v -> println("ISLE $s: " + (v.event?.let { "${it.kind} weight ${it.weight} for ${(it.ends - now) / 1000} s told ${it.told}" } ?: if (v.quiet) "nothing" else "notice")) }
    Runtime.getRuntime().halt(0) } }
