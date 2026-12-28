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
import io.atmos.weather.data.DataPace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The look with the app closed, one for everything: the rain, the official warnings, the earthquake reports and the
 * widgets. A job of Android's comes every fifteen minutes at the most, and is put off for an hour and more by a
 * sleeping phone; a clock that also goes in the phone's sleep starts the look by itself, every ten minutes, just
 * after new measurements are out (26.1.016). In quiet hours somebody has set, the rain is not looked for; when
 * nothing else is wanted either, the clock waits for their end.
 */
object RainWatch {
    private const val FILE = "rain_watch"
    /** Echoes within this many kilometres make it worth reading everything there is. */
    private const val AROUND = 70.0
    /** Nothing out to here: no rain within the hour. */
    private const val FAR = 160.0
    @Volatile var near = false
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    /** When the rain was last looked for, 0 for never. */ fun lastAt(c: Context): Long = prefs(c).getLong("at", 0L)
    /** One look at a time: the job and the clock may both come. */
    fun claim(c: Context, now: Long = System.currentTimeMillis()): Boolean = claim(c, "at", 4, now)
    /** Whether [what] is due, not having been looked at for [minutes]; it then counts as looked at now. */
    fun claim(c: Context, what: String, minutes: Int, now: Long = System.currentTimeMillis()): Boolean = synchronized(this) { val last = prefs(c).getLong(what, 0L); if (last in (now - minutes * 60_000L)..now) return false; prefs(c).edit().putLong(what, now).commit(); true }

    /** When to look next: pure. [quiet]: the hours in which nothing at all is wanted. */
    internal fun next(now: ZonedDateTime, quiet: Pair<java.time.LocalTime, java.time.LocalTime>?): ZonedDateTime {
        // Never two within five minutes, wherever between two marks the last one was.
        val ms = now.toInstant().toEpochMilli(); val t = Instant.ofEpochMilli(DataPace.next(ms + 5 * DataPace.MINUTE, DataPace.WEATHER)).atZone(now.zone); if (quiet == null || !ComfortMessages.quiet(t.toLocalTime(), quiet.first, quiet.second)) return t
        val end = t.toLocalDate().atTime(quiet.second).atZone(t.zone); return if (end.isAfter(t)) end else end.plusDays(1) }
    private fun intent(c: Context) = PendingIntent.getBroadcast(c, 39180, Intent(c, RainWatchReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun arm(ctx: Context) { val c = ctx.applicationContext; runCatching { val clock = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val rain = ComfortMessages.Smart.RAIN_SOON in ComfortStore.smart(c); val more = io.atmos.weather.permission.PermissionGuide.canNotify(c) || io.atmos.weather.widgets.WidgetSync.shown(c); if (!rain && !more) { clock.cancel(intent(c)); return }
        val at = next(ZonedDateTime.now(ZoneId.systemDefault()), if (!more && ComfortStore.quietOn(c)) ComfortStore.quiet(c) else null)
        // To the minute where the person allowed it (準時鬧鐘); otherwise Android may let it wait for several more.
        if (clock.canScheduleExactAlarms()) clock.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), intent(c)) else clock.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), intent(c)) } }
    /** What the clock looks at besides the rain. One that fails keeps none of the others from it. */
    internal suspend fun rest(c: Context) {
        suspend fun calmly(f: suspend () -> Unit) { try { withTimeoutOrNull(40_000L) { f() } } catch (e: CancellationException) { throw e } catch (_: Exception) { } }
        if (claim(c, "warnings", 8)) calmly { io.atmos.weather.alerts.CwaAlertWorker.check(c) }
        if (claim(c, "reports", 8)) calmly { io.atmos.weather.earthquake.EarthquakeReportWorker.check(c) }
        if (claim(c, "widgets", io.atmos.weather.widgets.WidgetSync.rest(c))) calmly { io.atmos.weather.widgets.WeatherWidgetWorker.look(c, asked = false) }
    }
    internal fun look(ctx: Context) { WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork("thinn_rain_watch", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ComfortWorker>().setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).setInputData(Data.Builder().putString("kind", "rain").build()).build()) }

    /**
     * Is there rain on the newest radar picture round here? Asked even when no forecast knows of any: rain
     * nobody expected was never looked for before. On a paid connection, and with nothing on the last picture for
     * [FAR] kilometres around, the next one (270 KB) is loaded after twenty minutes, not ten: rain does not come that fast.
     */
    suspend fun echoNear(c: Context, lat: Double, lon: Double, now: Instant): Boolean { if (!RainNowcast.covers(lat, lon)) return true
        val age = now.toEpochMilli() - prefs(c).getLong("glance", 0L); if (paid(c) && age in 0 until 19 * 60_000L && !prefs(c).getBoolean("glance_far", true)) return false
        val f = RainRadar.glance(now) ?: return true; prefs(c).edit().putLong("glance", now.toEpochMilli()).putBoolean("glance_far", echo(f.dbz, lat, lon, within = FAR)).apply(); return echo(f.dbz, lat, lon) }
    /** On mobile data, or another connection that is paid for by what goes over it. */
    fun paid(c: Context): Boolean = runCatching { (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered }.getOrDefault(true)
    internal fun echo(dbz: ByteArray, lat: Double, lon: Double, least: Int = 12, within: Double = AROUND): Boolean { val cx = RainNowcast.cellX(lon).toInt(); val cy = RainNowcast.cellY(lat).toInt(); val r = (within / 1.3).toInt(); var n = 0
        for (y in maxOf(0, cy - r)..minOf(RainNowcast.H - 1, cy + r)) for (x in maxOf(0, cx - r)..minOf(RainNowcast.W - 1, cx + r)) if (dbz[y * RainNowcast.W + x] >= least && ++n >= 6) return true; return false }
}
class RainWatchReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent?) { runCatching { RainWatch.look(c) }; RainWatch.arm(c) } }
