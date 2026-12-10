package io.atmos.weather

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Finds what freezes the app. A background thread knocks on the main thread a few times a second;
 * when the main thread does not answer for [STALL_MS] it notes what the main thread is doing at that
 * moment (its stack). The longest recent freezes are kept on the phone only, and the diagnostics page
 * can copy them, so a "sometimes it stops scrolling" report comes with the exact cause.
 */
object MainThreadWatch {
    private const val STALL_MS = 700L
    private const val PREFS = "thinn_crash_diagnostics"
    private const val KEY = "main_thread_stalls"
    @Volatile private var started = false
    @Volatile private var answeredAt = 0L

    fun start(ctx: Context) {
        if (started || android.os.Build.FINGERPRINT == "robolectric") return
        started = true
        val app = ctx.applicationContext
        val main = Handler(Looper.getMainLooper())
        val mainThread = Looper.getMainLooper().thread
        val beat = Runnable { answeredAt = SystemClock.uptimeMillis() }
        Thread({
            var asked = 0L
            var stallStack: Array<StackTraceElement>? = null
            var stallStart = 0L
            while (true) {
                try { Thread.sleep(200) } catch (_: InterruptedException) { return@Thread }
                val now = SystemClock.uptimeMillis()
                if (answeredAt >= asked) {
                    // Answered: if a freeze just ended, record how long it lasted.
                    stallStack?.let { stack -> record(app, now - stallStart, stack); stallStack = null }
                    asked = now
                    main.post(beat)
                } else if (stallStack == null && now - asked >= STALL_MS) {
                    stallStart = asked
                    stallStack = mainThread.stackTrace
                }
            }
        }, "thinn-main-watch").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }

    /** One freeze: when, how long, and the main thread's stack trimmed to the useful frames. */
    private fun record(ctx: Context, durationMs: Long, stack: Array<StackTraceElement>) {
        // A phone waking from sleep or a paused debugger also "freezes": skip absurd lengths.
        if (durationMs > 60_000L) return
        val frames = stack.take(40).joinToString("\n") { "  at $it" }
        val entry = "${java.time.Instant.now()} · ${durationMs} ms\n$frames"
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val kept = prefs.getString(KEY, null).orEmpty().split("\n\n===\n\n").filter { it.isNotBlank() }
            // Keep the five longest freezes; a newer one of the same length wins.
            val merged = (listOf(entry) + kept).sortedByDescending { durationOf(it) }.take(5)
            prefs.edit().putString(KEY, merged.joinToString("\n\n===\n\n")).apply()
        }
    }

    private fun durationOf(entry: String): Long = Regex("""· (\d+) ms""").find(entry)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

    /** The recorded freezes, longest first, with the app version; null when there are none. */
    fun report(ctx: Context): String? {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)?.takeIf { it.isNotBlank() } ?: return null
        return "thinn-khì ${BuildConfig.VERSION_NAME} · ${BuildConfig.THINN_BUILD_SHA.take(12)} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MODEL}\n\n$raw"
    }

    fun count(ctx: Context): Int = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        ?.split("\n\n===\n\n")?.count { it.isNotBlank() } ?: 0

    fun clear(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply() }
}
