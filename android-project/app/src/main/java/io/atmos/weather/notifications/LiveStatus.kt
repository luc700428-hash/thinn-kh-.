package io.atmos.weather.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import io.atmos.weather.R
import io.atmos.weather.ui.I18n
import org.json.JSONArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 即時狀態 — weather as Live Updates, in the spirit of status apps like LiveStatus: one quiet,
 * ongoing notification that always says what is going on right now and ends by itself.
 *
 *  • A warning in effect for your county: its name in the status-bar chip, the time it ends, a bar
 *    that fills as the warning runs its course, and how many others are in effect.
 *  • Otherwise, rain likely in the next hours: the chance in the chip and a bar of the next hours,
 *    each segment coloured by its chance of rain, with a marker where it is most likely to start.
 *  • Nothing worth following: no notification at all.
 *
 * Built only from the standard Live Update pieces (title, text, ProgressStyle, short critical text)
 * so Android 16 promotes it to the status bar and the lock screen; older phones show the same
 * ongoing notification without the chip. "今天不再顯示" hides it until midnight.
 */
object LiveStatus {
    private const val CHANNEL = "thinn_live_status_v1"
    const val ID = 741000
    const val DRIVE_ID = 741010
    private const val ACTION_SNOOZE = "io.atmos.weather.LIVE_STATUS_SNOOZE"

    private fun nm(ctx: Context) = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannel(ctx: Context) {
        val name = I18n.t("即時狀態")
        val existing = nm(ctx).getNotificationChannel(CHANNEL)
        if (existing == null || existing.name?.toString() != name) runCatching {
            nm(ctx).createNotificationChannel(NotificationChannel(CHANNEL, name, existing?.importance ?: NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = I18n.t("警特報、即將下雨與駕車模式的即時動態，不發出聲音")
                setSound(null, null); enableVibration(false); setShowBadge(false)
            })
        }
    }

    /** 鎖定畫面與狀態通知: what the weather status shows, and when. */
    object Prefs {
        enum class Mode(val label: String) { OFF("關閉"), EVENTS("有事才顯示"), ALWAYS("一直顯示天氣") }
        enum class Chip(val label: String) { TEMP("氣溫"), FEELS("體感"), RAIN("降雨機率"), AQI("空氣品質") }
        data class Settings(val mode: Mode = Mode.EVENTS, val rainAt: Int = 60, val lookahead: Int = 2, val showPlace: Boolean = true,
                            val chip: Chip = Chip.TEMP, val snoozeButton: Boolean = true)
        fun read(ctx: Context): Settings = ctx.getSharedPreferences("thinn_settings", 0).let { p ->
            Settings(Mode.entries.getOrElse(p.getInt("ls_mode", 1)) { Mode.EVENTS }, p.getInt("ls_rain_at", 60).coerceIn(30, 90),
                p.getInt("ls_lookahead", 2).coerceIn(0, 5), p.getBoolean("ls_place", true),
                Chip.entries.getOrElse(p.getInt("ls_chip", 0)) { Chip.TEMP }, p.getBoolean("ls_snooze", true))
        }
        fun save(ctx: Context, s: Settings) {
            ctx.getSharedPreferences("thinn_settings", 0).edit().putInt("ls_mode", s.mode.ordinal).putInt("ls_rain_at", s.rainAt)
                .putInt("ls_lookahead", s.lookahead).putBoolean("ls_place", s.showPlace).putInt("ls_chip", s.chip.ordinal)
                .putBoolean("ls_snooze", s.snoozeButton).apply()
            sync(ctx)
        }
    }

    private fun snoozed(ctx: Context, now: Long): Boolean =
        ctx.getSharedPreferences("thinn_settings", 0).getLong("live_status_snooze_until", 0L) > now

    /** What the status should say now; null when nothing is worth an ongoing notification. */
    internal data class Status(val chip: String, val title: String, val text: String, val color: Int,
                               val segments: List<Pair<Int, Int>>, val progress: Int, val points: List<Int>,
                               val group: SurfacePreferences.Group, val endsAt: Long)

    private val hm = DateTimeFormatter.ofPattern("HH:mm")

    internal fun warningStatus(spans: List<Triple<String, Long, Long>>, place: String, now: Long, zone: ZoneId): Status? {
        val active = spans.filter { it.second <= now && now < it.third }
        val shown = active.firstOrNull() ?: return null
        val (title, start, end) = shown
        val total = ((end - start) / 60_000L).toInt().coerceAtLeast(1)
        val done = ((now - start) / 60_000L).toInt().coerceIn(0, total)
        val more = active.size - 1
        val color = when {
            title.contains("颱風") -> 0xFFE5484D.toInt()
            title.contains("低溫") -> 0xFF3D8BEA.toInt()
            title.contains("強風") -> 0xFFF2B33D.toInt()
            else -> 0xFFF2994A.toInt()
        }
        val chip = title.replace("特報", "").replace("警報", "").replace("海上陸上", "").replace("陸上", "").take(4)
        val text = listOfNotNull(place.takeIf { it.isNotBlank() }, "有效至 ${hm.format(Instant.ofEpochMilli(end).atZone(zone))}",
            if (more > 0) "另有 $more 則" else null).joinToString(" · ")
        return Status(chip, title, text, color, listOf(total to color), done, emptyList(), SurfacePreferences.Group.WARNINGS, end)
    }

    /** [hours]: (time, chance %) for the coming hours, in order. */
    internal fun rainStatus(hours: List<Pair<Long, Int>>, place: String, now: Long, zone: ZoneId, rainAt: Int = 60, lookahead: Int = 2): Status? {
        val next = hours.filter { it.first >= now - 30 * 60_000L }.take(6)
        if (next.size < 2) return null
        val firstWet = next.indexOfFirst { it.second >= rainAt }
        if (firstWet < 0 || firstWet > lookahead) return null
        val peak = next.maxOf { it.second }
        fun tone(p: Int) = when { p >= 80 -> 0xFF1F6FE5.toInt(); p >= 60 -> 0xFF3D8BEA.toInt(); p >= 30 -> 0xFF8DB9F0.toInt(); else -> 0xFFC9D6E3.toInt() }
        val at = hm.format(Instant.ofEpochMilli(next[firstWet].first).atZone(zone))
        val title = if (firstWet == 0) "接下來 1 小時可能下雨" else "$at 起可能下雨"
        val text = listOfNotNull(place.takeIf { it.isNotBlank() }, "降雨機率最高 $peak%", "記得帶傘").joinToString(" · ")
        return Status("雨 $peak%", title, text, 0xFF3D8BEA.toInt(), next.map { 60 to tone(it.second) }, 0,
            listOf(firstWet * 60).filter { it > 0 }, SurfacePreferences.Group.RAIN, next.last().first + 60 * 60_000L)
    }

    private fun currentStatus(ctx: Context, now: Long): Status? {
        val zone = ZoneId.systemDefault()
        val prefs = Prefs.read(ctx)
        if (prefs.mode == Prefs.Mode.OFF) return null
        val cache = ctx.getSharedPreferences("weather_cache", Context.MODE_PRIVATE)
        val place = if (!prefs.showPlace) "" else cache.getString("widget_locality", null)?.takeIf { it.isNotBlank() }
            ?: cache.getString("widget_city", "")?.let { io.atmos.weather.location.LocationLabels.microcity(it) } ?: ""
        if (SurfacePreferences.live(ctx, SurfacePreferences.Group.WARNINGS))
            warningStatus(io.atmos.weather.widgets.WidgetEvent.warningSpans(ctx, now).filter { io.atmos.weather.alerts.WarningChoice.tells(ctx, it.first) }, place, now, zone)?.let { return it }
        if (SurfacePreferences.live(ctx, SurfacePreferences.Group.RAIN)) {
            val fresh = now - cache.getLong("widget_time", 0L) < 3 * 3600_000L
            if (fresh) {
                val hours = runCatching {
                    val a = JSONArray(cache.getString("widget_hours", "[]"))
                    (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull { h ->
                        val r = h.optInt("rain", -1); if (r !in 0..100) null else h.optLong("at") to r }
                }.getOrDefault(emptyList())
                rainStatus(hours, place, now, zone, prefs.rainAt, prefs.lookahead)?.let { return it }
                if (prefs.mode == Prefs.Mode.ALWAYS) return weatherStatus(cache, hours, place, prefs.chip, now, zone)
            }
        }
        return null
    }

    /** 一直顯示天氣: the temperature (or what was chosen) in the chip and the next hours' rain as the bar. */
    private fun weatherStatus(cache: android.content.SharedPreferences, hours: List<Pair<Long, Int>>, place: String, chipKind: Prefs.Chip, now: Long, zone: ZoneId): Status? {
        val temp = cache.getInt("widget_temp", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE } ?: return null
        val feels = cache.getInt("widget_feels", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
        val aqi = cache.getInt("widget_air", -1).takeIf { it >= 0 }
        val condition = runCatching { io.atmos.weather.domain.model.WeatherCondition.valueOf(cache.getString("widget_condition", "UNKNOWN") ?: "UNKNOWN") }
            .getOrDefault(io.atmos.weather.domain.model.WeatherCondition.UNKNOWN)
        val next = hours.filter { it.first >= now - 30 * 60_000L }.take(6)
        val rain = next.maxOfOrNull { it.second }
        val chip = when (chipKind) {
            Prefs.Chip.TEMP -> "${io.atmos.weather.ui.Temp.of(temp)}°"; Prefs.Chip.FEELS -> "${io.atmos.weather.ui.Temp.of(feels ?: temp)}°"
            Prefs.Chip.RAIN -> rain?.let { "$it%" } ?: "${io.atmos.weather.ui.Temp.of(temp)}°"; Prefs.Chip.AQI -> aqi?.let { "AQI $it" } ?: "${io.atmos.weather.ui.Temp.of(temp)}°"
        }
        val text = listOfNotNull(place.takeIf { it.isNotBlank() }, feels?.let { "體感 ${io.atmos.weather.ui.Temp.of(it)}°" }, rain?.let { "接下來降雨 $it%" }, aqi?.let { "AQI $it" }).joinToString(" · ")
        fun tone(p: Int) = when { p >= 80 -> 0xFF1F6FE5.toInt(); p >= 60 -> 0xFF3D8BEA.toInt(); p >= 30 -> 0xFF8DB9F0.toInt(); else -> 0xFFC9D6E3.toInt() }
        return Status(chip, "${io.atmos.weather.ui.Temp.of(temp)}° · " + io.atmos.weather.domain.model.WeatherDescriptions.label(condition, cache.getInt("widget_weather_code", -1).takeIf { it >= 0 }, null, cache.getBoolean("widget_day", true)), text, 0xFF3D8BEA.toInt(),
            if (next.size >= 2) next.map { 60 to tone(it.second) } else listOf(60 to 0xFFC9D6E3.toInt()), 0, emptyList(), SurfacePreferences.Group.RAIN, now + 75 * 60_000L)
    }

    /** Whether the notice shows the weather all the time, not only when something is coming. */
    fun on(ctx: Context): Boolean = Prefs.read(ctx).mode == Prefs.Mode.ALWAYS && io.atmos.weather.permission.PermissionGuide.canNotify(ctx)

    /** Re-evaluates the weather status: posts, updates or removes it. Safe to call often. */
    fun sync(ctx: Context, now: Long = System.currentTimeMillis()) {
        val status = if (snoozed(ctx, now) || !io.atmos.weather.permission.PermissionGuide.canNotify(ctx)) null else currentStatus(ctx, now)
        if (status == null) { runCatching { nm(ctx).cancel(ID) }; return }
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(ctx, ID, Intent(ctx, io.atmos.weather.MainActivity::class.java)
            .putExtra(if (status.group == SurfacePreferences.Group.RAIN) "open_radar" else "open_alerts", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val snooze = PendingIntent.getBroadcast(ctx, ID + 1, Intent(ctx, LiveStatusReceiver::class.java).setAction(ACTION_SNOOZE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(I18n.t(status.title)).setContentText(I18n.t(status.text))
            .setCategory(NotificationCompat.CATEGORY_STATUS).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open).setSilent(true)
            .apply { if (Prefs.read(ctx).snoozeButton) addAction(0, I18n.t("今天不再顯示"), snooze) }
            .apply { if (status.group == SurfacePreferences.Group.WARNINGS) io.atmos.weather.alerts.WarningChoice.quietIntent(ctx, status.title)?.let { addAction(0, I18n.t(io.atmos.weather.alerts.WarningChoice.QUIET_LABEL), it) } }
            .setTimeoutAfter((status.endsAt - now).coerceIn(60_000L, 12 * 3600_000L))
        if (Build.VERSION.SDK_INT >= 36) {
            val style = NotificationCompat.ProgressStyle().setStyledByProgress(false)
                .setProgressSegments(status.segments.map { NotificationCompat.ProgressStyle.Segment(it.first).setColor(it.second) })
            status.points.forEach { style.addProgressPoint(NotificationCompat.ProgressStyle.Point(it).setColor(status.color)) }
            style.setProgress(status.progress)
            b.setStyle(style)
        } else b.setProgress(status.segments.sumOf { it.first }, status.progress, false)
        LiveUpdates.promote(b, status.chip, null, status.group, ctx)
        runCatching { nm(ctx).notify(ID, NotificationText.localized(b.build())) }
    }

    fun snoozeToday(ctx: Context) {
        val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        ctx.getSharedPreferences("thinn_settings", 0).edit().putLong("live_status_snooze_until", midnight).apply()
        runCatching { nm(ctx).cancel(ID) }
    }

    // ── 駕車模式 ───────────────────────────────────────────────────────────

    private var lastDrive = 0L

    /** While driving: speed in the chip, the limit and the next camera underneath (at most every 2 s). */
    fun drive(ctx: Context, speed: Int, limit: Int?, next: String?) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastDrive < 2000L) return
        lastDrive = now
        if (!SurfacePreferences.live(ctx, SurfacePreferences.Group.DRIVING) || !io.atmos.weather.permission.PermissionGuide.canNotify(ctx)) return
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(ctx, DRIVE_ID, Intent(ctx, io.atmos.weather.transit.DrivingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val over = limit != null && speed > limit
        val color = when { over -> 0xFFFF453A.toInt(); limit != null && speed >= limit - 5 -> 0xFFFFB340.toInt(); else -> 0xFF32D74B.toInt() }
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_drive)
            .setContentTitle(I18n.t("駕車模式 · $speed km/h"))
            .setContentText(I18n.t(listOfNotNull(limit?.let { "速限 $it" }, next ?: "前方沒有測速").joinToString(" · ")))
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open).setSilent(true).setOnlyAlertOnce(true)
        // No progress bar here: HyperOS shows any ongoing notification with progress as a download
        // (download icon in the island). The speed rides in the chip; the colour says how close to the limit.
        b.setColor(color)
        LiveUpdates.promote(b, "$speed", null, SurfacePreferences.Group.DRIVING, ctx)
        runCatching { nm(ctx).notify(DRIVE_ID, NotificationText.localized(b.build())) }
    }

    fun endDrive(ctx: Context) { runCatching { nm(ctx).cancel(DRIVE_ID) } }
}

/** "今天不再顯示" on the weather status, "不再通知這類特報" on a warning. Not exported: only our own PendingIntent reaches it. */
class LiveStatusReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == io.atmos.weather.alerts.WarningChoice.ACTION_QUIET) io.atmos.weather.alerts.WarningChoice.quiet(ctx, intent.getStringExtra("title").orEmpty())
        else LiveStatus.snoozeToday(ctx)
    }
}
