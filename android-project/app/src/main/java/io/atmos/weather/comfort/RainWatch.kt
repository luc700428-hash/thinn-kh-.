package io.atmos.weather.comfort

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import io.atmos.weather.comfort.rain.RainNowcast
import io.atmos.weather.comfort.rain.RainRadar
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Keeps an eye on the rain while the app is closed. The fifteen-minute job alone is put off for an hour
 * and more by a sleeping phone; a clock that also goes in the phone's sleep starts the look by itself:
 * every ten minutes while rain is about, otherwise every fifteen, and not at all in the quiet hours.
 */
object RainWatch {
    private const val FILE = "rain_watch"
    /** Echoes within this many kilometres make it worth reading everything there is. */
    private const val AROUND = 70.0
    @Volatile var near = false
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    /** When the rain was last looked for, 0 for never. */ fun lastAt(c: Context): Long = prefs(c).getLong("at", 0L)
    /** One look at a time: the job and the clock may both come. */
    fun claim(c: Context, now: Long = System.currentTimeMillis()): Boolean = synchronized(this) { val last = lastAt(c); if (last in (now - 4 * 60_000L)..now) return false; prefs(c).edit().putLong("at", now).commit(); true }

    /** When to look next: pure. */
    internal fun next(now: ZonedDateTime, about: Boolean, quiet: Pair<java.time.LocalTime, java.time.LocalTime>?): ZonedDateTime { val t = now.plusMinutes(if (about) 10 else 15); if (quiet == null || !ComfortMessages.quiet(t.toLocalTime(), quiet.first, quiet.second)) return t
        val end = t.toLocalDate().atTime(quiet.second).atZone(t.zone); return if (end.isAfter(t)) end else end.plusDays(1) }
    private fun intent(c: Context) = PendingIntent.getBroadcast(c, 39180, Intent(c, RainWatchReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun arm(ctx: Context) { val c = ctx.applicationContext; runCatching { val clock = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager; if (ComfortMessages.Smart.RAIN_SOON !in ComfortStore.smart(c)) { clock.cancel(intent(c)); return }
        val at = next(ZonedDateTime.now(ZoneId.systemDefault()), near, if (ComfortStore.quietOn(c)) ComfortStore.quiet(c) else null); clock.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), intent(c)) } }
    internal fun look(ctx: Context) { WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork("thinn_rain_watch", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ComfortWorker>().setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).setInputData(Data.Builder().putString("kind", "rain").build()).build()) }

    /**
     * Is there rain on the newest radar picture round here? Asked even when no forecast knows of any: rain
     * nobody expected was never looked for before. On a paid connection a picture (270 KB) is loaded every half hour at most.
     */
    suspend fun echoNear(c: Context, lat: Double, lon: Double, now: Instant): Boolean { if (!RainNowcast.covers(lat, lon)) return true
        val paid = runCatching { (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered }.getOrDefault(true); if (paid && now.toEpochMilli() - prefs(c).getLong("glance", 0L) in 0 until 28 * 60_000L) return false
        val f = RainRadar.glance(now) ?: return true; prefs(c).edit().putLong("glance", now.toEpochMilli()).apply(); return echo(f.dbz, lat, lon) }
    internal fun echo(dbz: ByteArray, lat: Double, lon: Double, least: Int = 12): Boolean { val cx = RainNowcast.cellX(lon).toInt(); val cy = RainNowcast.cellY(lat).toInt(); val r = (AROUND / 1.3).toInt(); var n = 0
        for (y in maxOf(0, cy - r)..minOf(RainNowcast.H - 1, cy + r)) for (x in maxOf(0, cx - r)..minOf(RainNowcast.W - 1, cx + r)) if (dbz[y * RainNowcast.W + x] >= least && ++n >= 6) return true; return false }
}
class RainWatchReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent?) { runCatching { RainWatch.look(c) }; RainWatch.arm(c) } }
