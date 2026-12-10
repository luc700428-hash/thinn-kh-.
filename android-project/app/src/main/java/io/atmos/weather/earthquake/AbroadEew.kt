package io.atmos.weather.earthquake

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import androidx.core.app.NotificationCompat
import io.atmos.weather.notifications.LiveUpdates
import io.atmos.weather.notifications.SurfacePreferences
import io.atmos.weather.notifications.WeatherNotificationDispatcher
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.permission.PermissionGuide
import io.atmos.weather.ui.I18n
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.log10
import kotlin.math.pow

/**
 * 海外地震速報: outside Taiwan the warning comes from the country's own service, relayed by the
 * public Wolfx feed — Japan's 緊急地震速報 (JMA) and China's 中國地震預警網 (CENC). The phone's own
 * position decides which one is listened to; the local intensity and the arrival time are
 * estimated from the magnitude, depth and distance (an estimate, not the agency's own figure).
 *
 * Malaysia, Singapore, Thailand and most other places have no public earthquake early warning;
 * there the earthquake centre's reports (USGS / EMSC) are what exists, and this says so.
 */
object AbroadEew {
    enum class Region(val label: String, val feed: String, val zone: String) {
        JAPAN("日本 · 氣象廳緊急地震速報", "jma_eew", "Asia/Tokyo"),
        CHINA("中國 · 中國地震預警網", "cenc_eew", "Asia/Shanghai"),
        /** No public early warning exists; the fastest public sources are EMSC and MetMalaysia. */
        MALAYSIA("馬來西亞 · MetMalaysia 與 EMSC 即時地震", "", "Asia/Kuala_Lumpur")
    }

    data class Place(val lat: Double, val lon: Double)

    /** Which warning service covers ([lat], [lon]); null in Taiwan (ExpTech/CWA) and where none exists. */
    fun region(lat: Double, lon: Double): Region? {
        if (!lat.isFinite() || !lon.isFinite()) return null
        // Taiwan and its islands stay with the CWA / ExpTech path.
        if (lat in 21.7..26.5 && lon in 118.0..122.4) return null
        val japan = (lat in 30.0..45.8 && lon in 129.4..146.0) || (lat in 24.0..30.0 && lon in 122.9..131.5) || (lat in 33.0..34.8 && lon in 128.9..129.6)
        if (japan) return Region.JAPAN
        // Peninsular Malaysia (Singapore left out), Sarawak, Sabah and Labuan.
        val singapore = lat in 1.15..1.48 && lon in 103.6..104.1
        val peninsula = lat in 1.2..6.8 && lon in 99.5..104.6
        val borneo = lat in .8..7.5 && lon in 109.5..119.4 && !(lat in 4.0..5.1 && lon in 114.0..115.4) // not Brunei
        if (!singapore && (peninsula || borneo)) return Region.MALAYSIA
        val korea = lat in 33.0..38.7 && lon in 124.5..129.6
        val mongolia = lat >= 43.5 && lon in 88.0..116.0
        val southeast = (lat < 21.5 && lon < 108.0) || (lat < 20.0 && lon > 112.0)
        val china = !korea && !mongolia && !southeast && lat in 18.0..53.6 && lon in 73.5..134.8
        return if (china) Region.CHINA else null
    }

    /** Where the phone is (any country), from the last fix of the last 30 minutes, else the weather location. */
    fun place(ctx: Context): Place? {
        val granted = listOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)
            .any { androidx.core.content.ContextCompat.checkSelfPermission(ctx, it) == android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (granted) try {
            val m = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val now = System.currentTimeMillis()
            m.getProviders(true).mapNotNull { runCatching { m.getLastKnownLocation(it) }.getOrNull() }
                .filter { now - it.time in 0..1_800_000L }.maxByOrNull { it.time }?.let { return Place(it.latitude, it.longitude) }
        } catch (_: SecurityException) {}
        return runCatching { io.atmos.weather.comfort.ComfortStore.current(ctx) }.getOrNull()?.let { Place(it.coordinate.latitude, it.coordinate.longitude) }
    }

    /** JMA-scale class (0, 1 … 5-, 5+, 6-, 6+, 7) from peak ground acceleration (gal), via I = 2·log10(PGA) + 0.94. */
    fun estimate(magnitude: Double?, depthKm: Double?, distanceKm: Double): String? {
        val m = magnitude?.takeIf { it.isFinite() && it in 2.0..9.5 } ?: return null
        val d = (depthKm ?: 10.0).coerceIn(0.0, 700.0)
        val r = kotlin.math.hypot(distanceKm, d).coerceAtLeast(10.0)
        val pga = 1.657 * kotlin.math.exp(1.533 * m) * r.pow(-1.607)
        val i = 2 * log10(pga.coerceAtLeast(.01)) + .94
        return when { i < .5 -> "0"; i < 1.5 -> "1"; i < 2.5 -> "2"; i < 3.5 -> "3"; i < 4.5 -> "4"; i < 5.0 -> "5-"; i < 5.5 -> "5+"; i < 6.0 -> "6-"; i < 6.5 -> "6+"; else -> "7" }
    }

    /** JMA's 5-/5+/6-/6+ written the way the rest of the app writes them (5弱/5強/6弱/6強). */
    fun cwaGrade(jma: String): String = when (jma) { "5-" -> "5弱"; "5+" -> "5強"; "6-" -> "6弱"; "6+" -> "6強"; else -> jma }

    private fun epochMs(text: String?, zone: String): Long? = runCatching {
        LocalDateTime.parse(text!!.replace('-', '/'), DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss")).atZone(ZoneId.of(zone)).toInstant().toEpochMilli()
    }.getOrNull()

    /** One Wolfx message as an incident, or null for heartbeats and anything unreadable. */
    fun parse(raw: String, region: Region): EewIncident? = runCatching {
        val o = JSONObject(raw)
        val type = o.optString("type")
        if (type == "heartbeat" || type == "pong") return null
        when (region) {
            Region.JAPAN -> {
                val issued = epochMs(o.optString("AnnouncedTime"), region.zone) ?: return null
                EewIncident("jma-" + o.getString("EventID"), o.optInt("Serial", 1), "日本氣象廳 JMA", issued,
                    o.optString("Hypocenter").ifBlank { "震央待確認" }, o.optDouble("Magnitude").takeIf { it.isFinite() } ?: o.optDouble("Magunitude").takeIf { it.isFinite() },
                    o.optDouble("Depth").takeIf { it.isFinite() }, o.optDouble("Latitude").takeIf { it.isFinite() }, o.optDouble("Longitude").takeIf { it.isFinite() },
                    o.optBoolean("isCancel"), o.optBoolean("isTraining") || o.optBoolean("isAssumption"), urgent = o.optBoolean("isWarn"),
                    originAtMs = epochMs(o.optString("OriginTime"), region.zone), maximumIntensity = o.optString("MaxIntensity").takeIf { it.isNotBlank() })
            }
            Region.CHINA -> {
                val issued = epochMs(o.optString("ReportTime"), region.zone) ?: epochMs(o.optString("OriginTime"), region.zone) ?: return null
                EewIncident("cenc-" + o.optString("EventID", o.optString("ID")), o.optInt("ReportNum", 1), "中國地震預警網 CENC", issued,
                    o.optString("HypoCenter").ifBlank { "震央待確認" }, o.optDouble("Magnitude").takeIf { it.isFinite() }, o.optDouble("Depth").takeIf { it.isFinite() },
                    o.optDouble("Latitude").takeIf { it.isFinite() }, o.optDouble("Longitude").takeIf { it.isFinite() }, false, false,
                    originAtMs = epochMs(o.optString("OriginTime"), region.zone), maximumIntensity = o.optString("MaxIntensity").takeIf { it.isNotBlank() })
            }
            Region.MALAYSIA -> null
        }
    }.getOrNull()

    private val seen = HashMap<String, Int>()

    /**
     * The region's warnings for display only, for someone watching that region's monitor from
     * elsewhere: no notification, no distance limit, reconnecting while collected.
     */
    fun watch(region: Region): kotlinx.coroutines.flow.Flow<EewIncident> = kotlinx.coroutines.flow.callbackFlow {
        if (region.feed.isEmpty()) { close(); return@callbackFlow }
        val client = OkHttpClient.Builder().pingInterval(25, TimeUnit.SECONDS).readTimeout(0, TimeUnit.MILLISECONDS).build()
        var socket: WebSocket? = null
        val job = launch {
            var attempt = 0
            while (isActive) {
                suspendCancellableCoroutine<Unit> { c ->
                    socket = client.newWebSocket(Request.Builder().url("wss://ws-api.wolfx.jp/${region.feed}").build(), object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) { attempt = 0 }
                        override fun onMessage(webSocket: WebSocket, text: String) {
                            parse(text, region)?.takeIf { !it.cancelled && !it.test && System.currentTimeMillis() - it.issuedAtMs in -15_000L..120_000L }?.let { trySend(it) }
                        }
                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { if (c.isActive) c.resume(Unit) }
                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { if (c.isActive) c.resume(Unit) }
                    })
                    c.invokeOnCancellation { socket?.cancel() }
                }
                attempt++
                delay(minOf(60_000L, 2_000L * (1L shl minOf(attempt, 5))))
            }
        }
        awaitClose { job.cancel(); socket?.cancel(); client.dispatcher.executorService.shutdown() }
    }

    /**
     * Listens while [scope] is active: re-checks where the phone is every few minutes, connects to
     * the matching feed (reconnecting with back-off) and warns for events close enough to be felt.
     */
    suspend fun run(ctx: Context, scope: CoroutineScope, status: (String) -> Unit) {
        val client = OkHttpClient.Builder().pingInterval(25, TimeUnit.SECONDS).readTimeout(0, TimeUnit.MILLISECONDS).build()
        var attempt = 0
        while (scope.isActive) {
            val at = place(ctx)
            val region = at?.let { region(it.lat, it.lon) }
            if (at == null || region == null) { delay(10 * 60_000L); continue }
            if (region == Region.MALAYSIA) { MalaysiaQuakes.listen(ctx, scope, client, status) { handle(ctx, it, region) }; delay(5_000L); continue }
            status("${region.label} · 連線中")
            val closed = suspendCancellableCoroutine<Unit> { c ->
                val ws = client.newWebSocket(Request.Builder().url("wss://ws-api.wolfx.jp/${region.feed}").build(), object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) { attempt = 0; status("${region.label} · 即時連線中") }
                    override fun onMessage(webSocket: WebSocket, text: String) { parse(text, region)?.let { handle(ctx, it, region) } }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { if (c.isActive) c.resume(Unit) }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { if (c.isActive) c.resume(Unit) }
                })
                c.invokeOnCancellation { ws.cancel() }
            }
            closed.let { status("${region.label} · 連線中斷，稍後重連") }
            attempt++
            delay(minOf(60_000L, 2_000L * (1L shl minOf(attempt, 5))))
        }
        client.dispatcher.executorService.shutdown()
    }

    @Synchronized
    internal fun handle(ctx: Context, e: EewIncident, region: Region, now: Long = System.currentTimeMillis()) {
        if (e.cancelled || e.test) return
        if (now - e.issuedAtMs !in -15_000L..120_000L) return
        val last = seen[e.id] ?: -1
        if (e.serial <= last) return
        seen[e.id] = e.serial
        val at = place(ctx) ?: return
        val lat = e.latitude ?: return; val lon = e.longitude ?: return
        val km = SeismicWavePhysics.epicentralKm(at.lat, at.lon, lat, lon)
        if (km > (if (region == Region.MALAYSIA) 1600 else 800)) return
        val grade = estimate(e.magnitude, e.depthKm, km) ?: return
        if (grade == "0") return
        // The app's own monitor shows the same warning (card, countdown and intensity), not only the notification.
        val travelShown = SeismicLocalPrediction.travelSeconds((e.depthKm ?: 10.0).coerceIn(0.0, 700.0), km.coerceAtMost(1200.0))
        val shown = e.copy(localGrade = cwaGrade(grade), localArrivalAtMs = travelShown?.let { (e.originAtMs ?: e.issuedAtMs) + (it * 1000).toLong() })
        ExpTechSeismicService.live.update { st -> st.copy(incident = shown, recentIncidents = (listOf(shown) + st.recentIncidents.filterNot { it.id == shown.id }).take(20)) }
        val minimum = ctx.getSharedPreferences("thinn_seismic_v15", Context.MODE_PRIVATE).getString("abroad_eew_minimum", "2") ?: "2"
        val order = listOf("0", "1", "2", "3", "4", "5-", "5+", "6-", "6+", "7")
        if (order.indexOf(grade) < order.indexOf(minimum)) return
        // The same warning as in Taiwan: full-screen page, alert tone, torch, vibration and the spoken
        // warning in the phone's language. Falls back to a plain notification if that path declines.
        val scenario = if (shown.urgent) SeismicAlertPolicy.Scenario.EEW_URGENT
            else if (SeismicAlertDelivery.hasDelivered(ctx, shown)) SeismicAlertPolicy.Scenario.EEW_UPDATE else SeismicAlertPolicy.Scenario.EEW_FIRST
        val delivered = runCatching { SeismicAlertNotifier.deliver(ctx, shown, scenario) }.getOrDefault(false)
        if (!delivered) notify(ctx, e, region, grade, km, shown.localArrivalAtMs)
    }

    private fun notify(ctx: Context, e: EewIncident, region: Region, grade: String, km: Double, arrival: Long?) {
        if (!PermissionGuide.canNotify(ctx)) return
        SeismicAlertPolicy.ensureChannels(ctx)
        val scenario = if (e.serial <= 1) SeismicAlertPolicy.Scenario.EEW_FIRST else SeismicAlertPolicy.Scenario.EEW_UPDATE
        if (!SeismicAlertPolicy.alertEnabled(ctx, scenario)) return
        val channel = SeismicAlertPolicy.channelId(ctx, scenario)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm?.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val seconds = arrival?.let { ((it - System.currentTimeMillis()) / 1000).coerceAtLeast(0) }
        val title = if (e.urgent) "緊急地震速報（警報）· 強い揺れに警戒" else if (region == Region.MALAYSIA) "有感地震 · ${e.source}" else "地震速報 · ${region.label}"
        val detail = "${e.epicenter} · ${SeismicDisplayFormat.magnitude(e.magnitude)} · 距離 ${km.toInt()} 公里 · 所在地推算震度 $grade" +
            (seconds?.let { if (it > 0) " · 約 $it 秒後到達" else " · 搖晃可能已到達" } ?: "")
        val open = PendingIntent.getActivity(ctx, 29210, Intent(ctx, io.atmos.weather.MainActivity::class.java).putExtra("open_earthquake_center", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, channel).setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(I18n.t(title)).setContentText(I18n.t(detail))
            .setStyle(NotificationCompat.BigTextStyle().bigText(I18n.t("$detail\n趴下、掩護、穩住 · ${e.source} 第 ${e.serial} 報\n所在地震度與到達時間為本機推算，請以當地政府警報為準")))
            .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setContentIntent(open).setTimeoutAfter(120_000L)
        // 緊急地震速報（警報）: like a CWA warning, it opens over the lock screen.
        if (e.urgent) b.setFullScreenIntent(open, true)
        if (arrival != null && arrival > System.currentTimeMillis()) LiveUpdates.promote(b, null, arrival, SurfacePreferences.Group.EEW, ctx)
        else LiveUpdates.promote(b, "地震速報", null, SurfacePreferences.Group.EEW, ctx)
        runCatching { WeatherNotificationDispatcher.post(ctx, 29210, b.build(), title, detail, XiaomiFocusBridge.Kind.SEISMIC_EEW) }
        SeismicCare.vibrate(ctx, grade.take(1))
    }
}
