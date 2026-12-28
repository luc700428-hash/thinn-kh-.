package io.atmos.weather.comfort

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.atmos.weather.AppContainer
import io.atmos.weather.MainActivity
import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.domain.repository.WeatherLoadResult
import io.atmos.weather.notifications.ThinnNotificationChannels
import io.atmos.weather.notifications.WeatherNotificationDispatcher
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.permission.PermissionGuide
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** On-device settings for the r18 comfort features. No account, nothing leaves the phone. */
object ComfortStore {
    private fun p(ctx: Context) = ctx.getSharedPreferences("thinn_comfort_v18", Context.MODE_PRIVATE)
    data class Daily(val enabled: Boolean, val hour: Int, val minute: Int)
    data class Commute(val enabled: Boolean, val outHour: Int, val outMinute: Int, val backHour: Int, val backMinute: Int, val weekdays: Int)
    data class Place(val name: String, val lat: Double, val lon: Double) {
        fun city(id: String) = WeatherCity(id, name, GeoPoint(lat, lon))
    }

    fun morning(ctx: Context) = Daily(p(ctx).getBoolean("morning_on", false), p(ctx).getInt("morning_h", 7), p(ctx).getInt("morning_m", 0))
    fun evening(ctx: Context) = Daily(p(ctx).getBoolean("evening_on", false), p(ctx).getInt("evening_h", 21), p(ctx).getInt("evening_m", 0))
    fun setMorning(ctx: Context, d: Daily) { p(ctx).edit().putBoolean("morning_on", d.enabled).putInt("morning_h", d.hour).putInt("morning_m", d.minute).apply(); ComfortScheduler.reschedule(ctx) }
    fun setEvening(ctx: Context, d: Daily) { p(ctx).edit().putBoolean("evening_on", d.enabled).putInt("evening_h", d.hour).putInt("evening_m", d.minute).apply(); ComfortScheduler.reschedule(ctx) }

    /** r24: 雨來了 and 空氣品質 are on unless the user turned them off. */
    private val defaultOn = setOf(ComfortMessages.Smart.RAIN_SOON, ComfortMessages.Smart.AIR_BAD)
    fun smart(ctx: Context): Set<ComfortMessages.Smart> = ComfortMessages.Smart.entries.filter { p(ctx).getBoolean("smart_${it.name}", it in defaultOn) }.toSet()
    fun setSmart(ctx: Context, s: ComfortMessages.Smart, on: Boolean) { p(ctx).edit().putBoolean("smart_${s.name}", on).apply(); ComfortScheduler.reschedule(ctx) }
    // r123: quiet hours to the minute (set on the same hour:minute wheel as the alarm).
    fun quiet(ctx: Context): Pair<LocalTime, LocalTime> = p(ctx).let {
        LocalTime.of(it.getInt("quiet_from_h", 22).coerceIn(0, 23), it.getInt("quiet_from_m", 0).coerceIn(0, 59)) to
            LocalTime.of(it.getInt("quiet_to_h", 7).coerceIn(0, 23), it.getInt("quiet_to_m", 0).coerceIn(0, 59))
    }
    /**
     * Whether there are quiet hours at all. 26.1.015: only for who wants them (asked for by the owner on
     * 2026-12-27, when it poured at night and nothing was said); hours somebody has set by hand still hold.
     */
    fun quietOn(ctx: Context): Boolean = p(ctx).let { it.getBoolean("quiet_on", it.contains("quiet_from_h") || it.contains("quiet_to_h")) }
    fun setQuietOn(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("quiet_on", on).apply()
    fun quietNow(ctx: Context, time: LocalTime = LocalTime.now()): Boolean = quietOn(ctx) && quiet(ctx).let { (a, b) -> ComfortMessages.quiet(time, a, b) }
    /** Rain that has begun without having been told of before: once for each spell of rain. */
    fun claimRainNow(ctx: Context, now: Long = System.currentTimeMillis()): Boolean {
        val seen = p(ctx).getLong("rain_seen_at", 0L); p(ctx).edit().putLong("rain_seen_at", now).apply()
        // The last check saw rain too: the same spell. And 雨來了 was said a moment ago: it has been told.
        if (seen in 1..now && now - seen < 50 * 60_000L && p(ctx).getBoolean("rain_now_told", false)) return false
        p(ctx).edit().putBoolean("rain_now_told", true).apply()
        val soon = p(ctx).getLong("rain_soon_at", 0L); if (soon in 1..now && now - soon < 90 * 60_000L) return false
        p(ctx).edit().putLong("rain_soon_at", now).apply(); return true
    }
    fun setQuiet(ctx: Context, fromHour: Int, toHour: Int) = setQuiet(ctx, LocalTime.of(fromHour.coerceIn(0, 23), 0), LocalTime.of(toHour.coerceIn(0, 23), 0))
    fun setQuiet(ctx: Context, from: LocalTime, to: LocalTime) = p(ctx).edit().putInt("quiet_from_h", from.hour).putInt("quiet_from_m", from.minute)
        .putInt("quiet_to_h", to.hour).putInt("quiet_to_m", to.minute).apply()
    /** One alert of each kind per day, so nothing nags. */
    /** Rain can come and go several times a day: at most one 雨來了 every three hours. */
    /** 即時通知 › 通知設定: how early, how heavy, how often, and whether to say when it stops. */
    /** r123: every time is set on a wheel: [leadMinutes] and [stopMinutes] 1–60, [gapMinutes] 1–60 minutes or 2–12 hours. */
    data class RainPrefs(val leadMinutes: Int = 30, val level: Int = 0, val gapMinutes: Int = 60, val stopAlert: Boolean = true, val stopMinutes: Int = 20) {
        val minMmPerHour get() = when (level) { 2 -> 15.0; 1 -> 4.0; else -> 0.8 }
    }
    fun rainPrefs(ctx: Context) = p(ctx).let {
        RainPrefs(it.getInt("rain_lead_min", 30).coerceIn(1, 60), it.getInt("rain_level", 0), it.getInt("rain_gap_min", it.getInt("rain_gap_h", 1) * 60).coerceIn(1, 720),
            it.getBoolean("rain_stop_alert", true), it.getInt("rain_stop_min", 20).coerceIn(1, 60))
    }
    fun setRainPrefs(ctx: Context, r: RainPrefs) = p(ctx).edit().putInt("rain_lead_min", r.leadMinutes).putInt("rain_level", r.level)
        .putInt("rain_gap_min", r.gapMinutes).putBoolean("rain_stop_alert", r.stopAlert).putInt("rain_stop_min", r.stopMinutes).apply()
    fun claimRainStop(ctx: Context, now: Long = System.currentTimeMillis()): Boolean {
        val last = p(ctx).getLong("rain_stop_at", 0L)
        if (last in 1..now && now - last < 2 * 3600_000L) return false
        p(ctx).edit().putLong("rain_stop_at", now).apply(); return true
    }

    fun claimRain(ctx: Context, now: Long = System.currentTimeMillis()): Boolean {
        val last = p(ctx).getLong("rain_soon_at", 0L)
        val gap = rainPrefs(ctx).gapMinutes.coerceIn(1, 720)
        if (last in 1..now && now - last < gap * 60_000L) return false
        p(ctx).edit().putLong("rain_soon_at", now).putString("smart_sent_RAIN_SOON", LocalDate.now().toString()).apply(); return true
    }

    /**
     * r121: each band of rain the gauges see coming (第一波、第二波…) gets its own notice, once:
     * a band counts as already told when one arriving within 20 minutes of it was. It also counts
     * as the 「雨來了」 for the person's gap setting, so the forecast does not repeat it.
     */
    fun claimRainWave(ctx: Context, arrivesAt: Long, now: Long = System.currentTimeMillis()): Boolean {
        val told = p(ctx).getString("rain_waves", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }
            .filter { now - it < 6 * 3600_000L }
        if (told.any { kotlin.math.abs(it - arrivesAt) < 20 * 60_000L }) return false
        p(ctx).edit().putString("rain_waves", (told + arrivesAt).takeLast(12).joinToString(","))
            .putLong("rain_soon_at", now).putString("smart_sent_RAIN_SOON", LocalDate.now().toString()).apply()
        return true
    }

    fun claimSmart(ctx: Context, s: ComfortMessages.Smart, day: LocalDate): Boolean {
        val key = "smart_sent_${s.name}"
        if (p(ctx).getString(key, "") == day.toString()) return false
        p(ctx).edit().putString(key, day.toString()).apply(); return true
    }

    fun place(ctx: Context, key: String): Place? = runCatching {
        val o = JSONObject(p(ctx).getString("place_$key", null) ?: return null)
        Place(o.getString("name"), o.getDouble("lat"), o.getDouble("lon")).takeIf { it.lat.isFinite() && it.lon.isFinite() }
    }.getOrNull()
    fun setPlace(ctx: Context, key: String, place: Place?) {
        if (place == null) p(ctx).edit().remove("place_$key").apply()
        else p(ctx).edit().putString("place_$key", JSONObject().put("name", place.name).put("lat", place.lat).put("lon", place.lon).toString()).apply()
        ComfortScheduler.reschedule(ctx)
    }
    fun commute(ctx: Context) = Commute(p(ctx).getBoolean("commute_on", false), p(ctx).getInt("commute_out_h", 8), p(ctx).getInt("commute_out_m", 0),
        p(ctx).getInt("commute_back_h", 18), p(ctx).getInt("commute_back_m", 0), p(ctx).getInt("commute_days", 31))
    fun setCommute(ctx: Context, c: Commute) {
        p(ctx).edit().putBoolean("commute_on", c.enabled).putInt("commute_out_h", c.outHour).putInt("commute_out_m", c.outMinute)
            .putInt("commute_back_h", c.backHour).putInt("commute_back_m", c.backMinute).putInt("commute_days", c.weekdays).apply()
        ComfortScheduler.reschedule(ctx)
    }

    /** The phone's current place: last GPS fix, else the chosen city. */
    fun current(ctx: Context): WeatherCity? {
        val prefs = ctx.getSharedPreferences("atmos_settings", Context.MODE_PRIVATE)
        val gps = prefs.contains("gps_lat") && prefs.contains("gps_lon")
        val lat = Double.fromBits(prefs.getLong(if (gps) "gps_lat" else "lat", 0L))
        val lon = Double.fromBits(prefs.getLong(if (gps) "gps_lon" else "lon", 0L))
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0 || (lat == 0.0 && lon == 0.0)) return null
        val name = (if (gps) prefs.getString("gps_name", "目前位置") else prefs.getString("city_name", "目前城市")) ?: "目前位置"
        return io.atmos.weather.location.LocationLabels.city(WeatherCity("comfort", name, GeoPoint(lat, lon)))
    }
}

object ComfortScheduler {
    private const val SMART = "thinn_comfort_smart"
    /** Next wall-clock occurrence of [hour]:[minute] on one of [weekdays] (bit 0 = Monday). */
    fun next(now: ZonedDateTime, hour: Int, minute: Int, weekdays: Int = 127): ZonedDateTime? {
        for (d in 0..7) {
            val day = now.toLocalDate().plusDays(d.toLong())
            if (weekdays and (1 shl (day.dayOfWeek.value - 1)) == 0) continue
            val t = day.atTime(hour, minute).atZone(now.zone)
            if (t.isAfter(now.plusSeconds(30))) return t
        }
        return null
    }
    private fun once(ctx: Context, name: String, kind: String, at: ZonedDateTime?) {
        val wm = WorkManager.getInstance(ctx)
        if (at == null) { wm.cancelUniqueWork(name); return }
        val delay = (at.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1000L)
        wm.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ComfortWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putString("kind", kind).putLong("planned", at.toInstant().toEpochMilli()).build()).build())
    }
    /** Looks at the rain right away, once: when the quiet hours were just turned off. */
    fun checkNow(ctx: Context) { val app = ctx.applicationContext; if (ComfortStore.smart(app).isNotEmpty()) once(app, "thinn_comfort_now", "smart", ZonedDateTime.now(ZoneId.systemDefault()).plusSeconds(3)) }
    fun reschedule(ctx: Context) {
        val app = ctx.applicationContext
        runCatching {
            val now = ZonedDateTime.now(ZoneId.systemDefault())
            val m = ComfortStore.morning(app); val e = ComfortStore.evening(app); val c = ComfortStore.commute(app)
            once(app, "thinn_comfort_morning", "morning", if (m.enabled) next(now, m.hour, m.minute) else null)
            once(app, "thinn_comfort_evening", "evening", if (e.enabled) next(now, e.hour, e.minute) else null)
            val ready = c.enabled && ComfortStore.place(app, "home") != null && ComfortStore.place(app, "work") != null
            // Remind 15 minutes before leaving, so there is still time to grab an umbrella.
            once(app, "thinn_comfort_commute_out", "commute_out", if (ready) next(now.plusMinutes(15), c.outHour, c.outMinute, c.weekdays)?.minusMinutes(15) else null)
            once(app, "thinn_comfort_commute_back", "commute_back", if (ready) next(now.plusMinutes(15), c.backHour, c.backMinute, c.weekdays)?.minusMinutes(15) else null)
            val wm = WorkManager.getInstance(app)
            RainWatch.arm(app)
            if (ComfortStore.smart(app).isEmpty()) wm.cancelUniqueWork(SMART)
            // Should the clock of [RainWatch] be held back: every 15 minutes, the shortest a job may come.
            else wm.enqueueUniquePeriodicWork(SMART, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<ComfortWorker>(15, TimeUnit.MINUTES).setInputData(Data.Builder().putString("kind", "smart").build()).build())
        }
    }
}

class ComfortWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val kind = inputData.getString("kind") ?: return Result.success()
        val planned = inputData.getLong("planned", 0L)
        try {
            // A job Android held back for hours would describe the wrong part of the day.
            if (planned > 0 && System.currentTimeMillis() - planned > 90 * 60_000L) return Result.success()
            val zone = ZoneId.systemDefault(); val now = Instant.now()
            if (kind == "rain") { RainWatch.arm(ctx); try { if (PermissionGuide.canNotify(ctx)) look(ctx, zone, now) } finally { RainWatch.rest(ctx) }; return Result.success() }
            if (!PermissionGuide.canNotify(ctx)) return Result.success()
            when (kind) {
                "morning", "evening" -> {
                    val city = ComfortStore.current(ctx) ?: return Result.success()
                    val w = load(ctx, city) ?: return Result.success()
                    val plain = if (kind == "morning") ComfortMessages.morning(w, now, zone, city.name)
                        else ComfortMessages.evening(w, now, zone, city.name) ?: return Result.success()
                    // The two-sentence digest leads, so the lock screen tells the whole day at a glance.
                    val digest = runCatching { io.atmos.weather.life.LifeDigest.forNotification(ctx, w, city.name) }.getOrNull()
                    val text = if (digest == null) plain else plain.copy(body = digest + "\n\n" + plain.body)
                    post(ctx, if (kind == "morning") 39001 else 39002, ThinnNotificationChannels.Type.BRIEFINGS, text, XiaomiFocusBridge.Kind.WEATHER_BRIEFING)
                }
                "smart" -> {
                    val enabled = ComfortStore.smart(ctx); if (enabled.isEmpty()) return Result.success()
                    if (ComfortStore.quietNow(ctx, now.atZone(zone).toLocalTime())) return Result.success()
                    val city = ComfortStore.current(ctx) ?: return Result.success()
                    val day = now.atZone(zone).toLocalDate()
                    // The rain first, and by itself: a weather service that does not answer must not keep it from being told.
                    var radarDry = false
                    if (ComfortMessages.Smart.RAIN_SOON in enabled) { RainWatch.arm(ctx); if (RainWatch.claim(ctx)) when (rain(ctx, city, now)) { Rain.TOLD -> return Result.success(); Rain.DRY -> radarDry = true; else -> {} } }
                    val w = load(ctx, city) ?: return Result.success()
                    ComfortMessages.smart(w, now, zone, if (radarDry) enabled - ComfortMessages.Smart.RAIN_SOON else enabled).firstOrNull { (type, _) ->
                        if (type == ComfortMessages.Smart.RAIN_SOON) ComfortStore.claimRain(ctx) else ComfortStore.claimSmart(ctx, type, day)
                    }?.let { (type, text) ->
                        post(ctx, 39100 + type.ordinal, if (type == ComfortMessages.Smart.RAIN_SOON) ThinnNotificationChannels.Type.RAIN else ThinnNotificationChannels.Type.SMART, text, XiaomiFocusBridge.Kind.WEATHER_BRIEFING)
                    }
                }
                "commute_out", "commute_back" -> {
                    val home = ComfortStore.place(ctx, "home") ?: return Result.success()
                    val work = ComfortStore.place(ctx, "work") ?: return Result.success()
                    val (a, b) = if (kind == "commute_out") home to work else work to home
                    val wa = load(ctx, a.city("commute_a")) ?: return Result.success()
                    val wb = load(ctx, b.city("commute_b"))
                    val text = ComfortMessages.commute(wa, wb, now.plusSeconds(15 * 60), zone, a.name, b.name, if (kind == "commute_out") "上班通勤" else "下班通勤")
                    post(ctx, if (kind == "commute_out") 39201 else 39202, ThinnNotificationChannels.Type.COMMUTE, text, XiaomiFocusBridge.Kind.WEATHER_BRIEFING)
                }
            }
            return Result.success()
        } finally {
            if (kind != "rain" && kind != "smart") ComfortScheduler.reschedule(ctx)
        }
    }
    private enum class Rain { TOLD, DRY, UNKNOWN }
    /** The rain's part of the look every ten minutes. */
    private suspend fun look(ctx: Context, zone: ZoneId, now: Instant) {
        if (ComfortMessages.Smart.RAIN_SOON !in ComfortStore.smart(ctx) || ComfortStore.quietNow(ctx, now.atZone(zone).toLocalTime()) || !RainWatch.claim(ctx)) return
        runCatching { io.atmos.weather.widgets.WidgetLocation.follow(ctx) }
        try { rain(ctx, ComfortStore.current(ctx) ?: return, now) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { }
    }
    /** 雨來了、正在下雨、雨快停了: from radar, gauges and the 15-minute forecast, without the rest of the weather. */
    private suspend fun rain(ctx: Context, city: WeatherCity, now: Instant): Rain {
        val slots = RainSoon.fetch(city.coordinate.latitude, city.coordinate.longitude)
        val prefs = ComfortStore.rainPrefs(ctx)
        // r121: read radar and gauges when rain is possible: the forecast shows any, or
        // the gauges saw rain within 80 km in the last hour (dry days skip the files).
        RainNow.attach(ctx)
        val lat = city.coordinate.latitude; val lon = city.coordinate.longitude
        val possible = slots == null || slots.any { it.mm > 0 || (it.chance ?: 0) >= 10 } || RainGauges.recentlyWetNear(lat, lon, now) || RainWatch.echoNear(ctx, lat, lon, now)
        // 26.1.006: the same answer as every page: radar and all gauges, the forecast only where there is no radar.
        val seen = if (possible) RainNow.outlook(lat, lon, now, gauges = true, thrifty = RainWatch.paid(ctx)) else null
        val measured = seen?.rainingNow == true
        // Where nobody measures, a forecast that is sure of it has to do; it is said to be one.
        val sure = seen?.guess == true && seen.radarAt == null && (seen.slots.firstOrNull()?.let { it.mm >= .2 && (it.chance ?: 0) >= 60 } == true)
        val radar = seen?.radarAt != null
        val dry = radar && seen!!.dry
        val alert = if (measured || seen?.guess == true) null
            else if (radar) seen!!.startsInMin?.takeIf { it <= prefs.leadMinutes && (seen.chance ?: 0) >= (if (prefs.level == 0) 45 else 50) && seen.peakMmPerHour >= (if (prefs.level == 0) .25 else prefs.minMmPerHour) }?.let { RainSoon.Alert(it, seen.peakMmPerHour, seen.chance) }
            else slots?.let { RainSoon.decide(it, now, prefs.leadMinutes, prefs.minMmPerHour) }
        // What the app found last with nobody looking.
        RainWatch.near = measured || sure || alert != null || seen?.startsInMin != null || seen?.maybe == true || (seen?.radarAt != null && (seen.chance ?: 0) >= 10)
        // r121: a band of rain moving this way, where only the gauges can tell.
        val waves = seen?.waves.orEmpty()
        val numbered = waves.size >= 2 || measured
        val wave = waves.firstOrNull { it.minutes <= prefs.leadMinutes && it.mmPerHour >= prefs.minMmPerHour }
            ?.takeIf { alert == null || it.minutes <= alert.minutes }
        if (wave != null && ComfortStore.claimRainWave(ctx, now.plusSeconds(wave.minutes * 60L).toEpochMilli())) {
            val n = wave.wave + if (measured) 1 else 0
            val text = RainSoon.Alert(wave.minutes, wave.mmPerHour, null).bandText(if (numbered) RainSoon.waveName(n) else null)
            val start = now.plusSeconds(wave.minutes * 60L).toEpochMilli()
            val end = wave.untilMinutes?.let { now.plusSeconds(it * 60L).toEpochMilli() }
            val live = runCatching { io.atmos.weather.notifications.IslandEventPublisher.publishRainSoon(ctx, text.title, text.body,
                city.name, start, end) }.getOrDefault(false)
            if (!live) post(ctx, 39150 + n.coerceAtMost(9), ThinnNotificationChannels.Type.RAIN, text, XiaomiFocusBridge.Kind.WEATHER_BRIEFING, openLive = true, place = city.name)
            return Rain.TOLD
        }
        // It rains already and nobody was told (it began between two checks, or in the quiet hours): say so, once.
        if ((measured || sure) && seen!!.peakMmPerHour >= (if (prefs.level == 0) 0.0 else prefs.minMmPerHour) && ComfortStore.claimRainNow(ctx)) {
            val text = if (measured) RainSoon.nowText(seen.stopsInMin) else RainSoon.likelyText()
            post(ctx, 39100 + ComfortMessages.Smart.RAIN_SOON.ordinal, ThinnNotificationChannels.Type.RAIN, text, XiaomiFocusBridge.Kind.WEATHER_BRIEFING, openLive = true, place = city.name)
            return Rain.TOLD
        }
        // 雨快停了: raining now and dry within twenty minutes.
        val stop = if (!prefs.stopAlert) null else if (radar) seen!!.stopsInMin?.takeIf { measured && it <= prefs.stopMinutes }
            else if (measured) slots?.let { RainSoon.stopping(it, now, prefs.stopMinutes) } else null
        if (alert == null && stop != null && ComfortStore.claimRainStop(ctx)) {
            val text = ComfortText("雨快停了", if (stop <= 5) "幾分鐘內雨就會停" else "大約 $stop 分鐘後雨停",
                if (stop <= 5) "雨幾分鐘內就會停，可以準備出門了。" else "大約 $stop 分鐘後雨停，之後半小時以上不會再下。")
            post(ctx, 39190, ThinnNotificationChannels.Type.RAIN, text, XiaomiFocusBridge.Kind.WEATHER_BRIEFING, openLive = true, place = city.name)
            return Rain.TOLD
        }
        if (alert != null && ComfortStore.claimRain(ctx)) {
            // On the lock screen and status bar as a countdown to the rain (Live Update);
            // an ordinary notification when that cannot be shown.
            val outlook = if (radar) seen else slots?.let { RainSoon.outlook(it, now) }
            val start = now.plusSeconds(alert.minutes * 60L).toEpochMilli()
            val end = outlook?.stopsInMin?.let { now.plusSeconds(it * 60L).toEpochMilli() }
            val text = alert.text()
            val live = runCatching { io.atmos.weather.notifications.IslandEventPublisher.publishRainSoon(ctx, text.title, text.body,
                city.name, start, end) }.getOrDefault(false)
            if (!live) post(ctx, 39100 + ComfortMessages.Smart.RAIN_SOON.ordinal, ThinnNotificationChannels.Type.RAIN, text, XiaomiFocusBridge.Kind.WEATHER_BRIEFING, openLive = true, place = city.name)
            return Rain.TOLD
        }
        return if (dry) Rain.DRY else Rain.UNKNOWN
    }
    private suspend fun load(ctx: Context, city: WeatherCity): WeatherSnapshot? = when (val r = AppContainer.repository(ctx).load(city, false)) {
        is WeatherLoadResult.Success -> r.value.takeUnless { r.stale }
        is WeatherLoadResult.Failure -> null
    }
    companion object {
        fun post(ctx: Context, id: Int, type: ThinnNotificationChannels.Type, text: ComfortText, kind: XiaomiFocusBridge.Kind, openLive: Boolean = false, place: String? = null): Boolean {
            ThinnNotificationChannels.ensure(ctx)
            val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply { if (openLive) putExtra("open_live", true) },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            // iOS-style grouping: one stack per kind, a short title and summary, the details expanded.
            val n = NotificationCompat.Builder(ctx, ThinnNotificationChannels.channelId(ctx, type))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(io.atmos.weather.ui.I18n.t(text.title)).setContentText(io.atmos.weather.ui.I18n.t(text.summary))
                .setStyle(NotificationCompat.BigTextStyle().bigText(io.atmos.weather.ui.I18n.t(text.body)).setSummaryText(io.atmos.weather.ui.I18n.t(text.summary)))
                .setGroup("thinn_${type.name.lowercase()}").apply { if (!place.isNullOrBlank()) setSubText(io.atmos.weather.ui.trd(place)) }
                .setAutoCancel(true).setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
            return WeatherNotificationDispatcher.post(ctx, id, n, text.title, text.summary, kind)
        }
    }
}
