package io.atmos.weather.earthquake

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.atmos.weather.notifications.WeatherNotificationDispatcher
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.permission.PermissionGuide
import io.atmos.weather.ui.I18n
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.coroutines.resume

/**
 * 馬來西亞的地震資訊. Malaysia has no public earthquake early-warning system, so the app uses the
 * two fastest public sources and says plainly what they are:
 *  - EMSC's real-time feed (seismicportal.eu websocket): events worldwide a few minutes after the
 *    quake, updated as better solutions come in;
 *  - MetMalaysia's official earthquake bulletins (data.gov.my open data, about 6–8 minutes after).
 * A quake close enough to be felt becomes the same in-app card and notification as elsewhere, with the
 * intensity and arrival worked out on the phone. MetMalaysia tsunami warnings are passed on as well.
 */
object MalaysiaQuakes {
    private const val LIST = "https://api.data.gov.my/weather/warning/earthquake/?sort=-utcdatetime&limit=40"
    private const val WARNINGS = "https://api.data.gov.my/weather/warning/?limit=30"
    private const val EMSC = "wss://www.seismicportal.eu/standing_order/websocket"
    const val OFFICIAL = "https://www.met.gov.my/gempa-bumi/"

    private fun get(url: String): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("Accept", "application/json"); c.setRequestProperty("User-Agent", "thinn-khi Android")
        try { if (c.responseCode !in 200..299) null else c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }.getOrNull()

    private fun utc(text: String): Instant? = runCatching { LocalDateTime.parse(text.take(19)).toInstant(ZoneOffset.UTC) }.getOrNull()

    /** MetMalaysia's bulletins as reports (newest first). */
    suspend fun reports(limit: Int = 40): List<EarthquakeReport> = withContext(Dispatchers.IO) {
        try { get(LIST)?.let { parse(it, limit) }.orEmpty() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
    }

    internal fun parse(raw: String, limit: Int = 40): List<EarthquakeReport> {
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: runCatching { JSONObject(raw).optJSONArray("data") }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            if (o.has("visible") && !o.optBoolean("visible", true)) return@mapNotNull null
            val origin = utc(o.optString("utcdatetime")) ?: return@mapNotNull null
            val mag = o.optDouble("magdefault").takeIf { it.isFinite() } ?: return@mapNotNull null
            val place = o.optString("location_original").ifBlank { o.optString("location") }.ifBlank { return@mapNotNull null }
            val near = o.optString("n_distancemas").takeIf { it.isNotBlank() }
            EarthquakeReport(id = "metmy-" + o.optString("utcdatetime"), origin = origin,
                location = place + (near?.let { "（$it）" } ?: ""), magnitude = mag,
                depthKm = o.optDouble("depth").takeIf { it.isFinite() },
                latitude = o.optDouble("lat").takeIf { it.isFinite() }, longitude = o.optDouble("lon").takeIf { it.isFinite() },
                maxIntensity = null, reportText = listOfNotNull(near, o.optString("n_distancerest").takeIf { it.isNotBlank() }).joinToString(" · "),
                officialUrl = OFFICIAL, category = "MetMalaysia", magnitudeType = o.optString("magtypedefault").takeIf { it.isNotBlank() })
        }.sortedByDescending { it.origin }.take(limit)
    }

    private val emscSerial = HashMap<String, Int>()

    /** One EMSC websocket message as an incident (create and update messages; others ignored). */
    internal fun emsc(raw: String, now: Long = System.currentTimeMillis()): EewIncident? = runCatching {
        val root = JSONObject(raw)
        val p = root.optJSONObject("data")?.optJSONObject("properties") ?: return null
        val id = p.optString("unid").ifBlank { return null }
        val origin = runCatching { Instant.parse(p.optString("time")).toEpochMilli() }.getOrNull() ?: return null
        val serial = synchronized(emscSerial) { (emscSerial[id] ?: 0).plus(1).also { emscSerial[id] = it; if (emscSerial.size > 300) emscSerial.clear() } }
        EewIncident("emsc-$id", serial, "EMSC 即時地震", now, p.optString("flynn_region").ifBlank { "震央待確認" },
            p.optDouble("mag").takeIf { it.isFinite() }, p.optDouble("depth").takeIf { it.isFinite() }?.let { kotlin.math.abs(it) },
            p.optDouble("lat").takeIf { it.isFinite() }, p.optDouble("lon").takeIf { it.isFinite() },
            cancelled = root.optString("action") == "delete", test = false, originAtMs = origin)
    }.getOrNull()

    private val seenBulletins = HashSet<String>()
    private val seenWarnings = HashSet<String>()

    /**
     * Listens while [scope] is active: EMSC on a websocket, MetMalaysia bulletins every minute and
     * its warnings every five minutes. Returns when the websocket closes (the caller reconnects).
     */
    suspend fun listen(ctx: Context, scope: CoroutineScope, client: OkHttpClient, status: (String) -> Unit, onIncident: (EewIncident) -> Unit) {
        val region = AbroadEew.Region.MALAYSIA
        val poll = scope.launch(Dispatchers.IO) {
            var tick = 0
            while (isActive) {
                val now = System.currentTimeMillis()
                get(LIST)?.let { parse(it, 10) }?.forEach { r ->
                    if (!seenBulletins.add(r.id)) return@forEach
                    if (now - r.origin.toEpochMilli() !in 0..20 * 60_000L) return@forEach
                    onIncident(EewIncident(r.id, 1, "MetMalaysia 地震資訊", now, r.location, r.magnitude, r.depthKm, r.latitude, r.longitude,
                        cancelled = false, test = false, originAtMs = r.origin.toEpochMilli()))
                }
                if (tick % 5 == 0) get(WARNINGS)?.let { tsunami(ctx, it) }
                tick++
                delay(60_000L)
            }
        }
        status("${region.label} · 連線中")
        try {
            suspendCancellableCoroutine<Unit> { c ->
                val ws = client.newWebSocket(Request.Builder().url(EMSC).build(), object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) { status("${region.label} · 即時連線中") }
                    override fun onMessage(webSocket: WebSocket, text: String) { emsc(text)?.let(onIncident) }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { if (c.isActive) c.resume(Unit) }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { if (c.isActive) c.resume(Unit) }
                })
                c.invokeOnCancellation { ws.cancel() }
            }
        } finally { poll.cancel(); status("${region.label} · 連線中斷，稍後重連") }
    }

    /** MetMalaysia tsunami warnings (Amaran Tsunami) become an urgent notification, once each. */
    internal fun tsunamiWarnings(raw: String, now: Instant = Instant.now()): List<Pair<String, String>> {
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val issue = o.optJSONObject("warning_issue")
            val title = issue?.optString("title_en").orEmpty().ifBlank { o.optString("heading_en") }
            if (!title.contains("tsunami", ignoreCase = true) && !o.optString("heading_bm").contains("tsunami", ignoreCase = true)) return@mapNotNull null
            val until = runCatching { LocalDateTime.parse(o.optString("valid_to").take(19)).toInstant(ZoneOffset.ofHours(8)) }.getOrNull()
            if (until != null && until.isBefore(now)) return@mapNotNull null
            (issue?.optString("issued").orEmpty() + title) to listOf(o.optString("heading_en"), o.optString("text_en"), o.optString("instruction_en"))
                .filter { it.isNotBlank() }.joinToString("\n")
        }
    }

    private fun tsunami(ctx: Context, raw: String) {
        if (!PermissionGuide.canNotify(ctx)) return
        tsunamiWarnings(raw).forEach { (key, body) ->
            if (!seenWarnings.add(key)) return@forEach
            SeismicAlertPolicy.ensureChannels(ctx)
            val channel = SeismicAlertPolicy.channelId(ctx, SeismicAlertPolicy.Scenario.EEW_URGENT)
            val open = PendingIntent.getActivity(ctx, 29230, Intent(ctx, io.atmos.weather.MainActivity::class.java).putExtra("open_earthquake_center", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val title = "海嘯警報 · MetMalaysia"
            val b = NotificationCompat.Builder(ctx, channel).setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(I18n.t(title)).setContentText(body.lineSequence().firstOrNull().orEmpty())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body + "\n" + I18n.t("立即遠離海岸，往高處移動，依當地政府指示行動")))
                .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setContentIntent(open).setFullScreenIntent(open, true)
            runCatching { WeatherNotificationDispatcher.post(ctx, 29230, b.build(), title, body, XiaomiFocusBridge.Kind.SEISMIC_EEW) }
        }
    }
}

/** Drills for people in Malaysia: the 2015 Ranau quake and a great Sumatra quake felt across the peninsula. */
object MalaysiaDrills {
    fun scenario(ctx: Context, nowMs: Long, sumatra: Boolean): EewIncident =
        build(ctx, nowMs, if (sumatra) "蘇門答臘西岸外海（模擬）" else "沙巴州 Ranau（2015 年情境）", if (sumatra) 8.6 else 6.0,
            if (sumatra) 20.0 else 10.0, if (sumatra) 2.3 else 6.03, if (sumatra) 93.1 else 116.6)

    /** A MetMalaysia report replayed: the waves and the estimated shaking, worked out on the phone. */
    fun fromReport(ctx: Context, r: EarthquakeReport, nowMs: Long): EewIncident? {
        val lat = r.latitude ?: return null; val lon = r.longitude ?: return null
        return build(ctx, nowMs, r.shortLocation + "（回放推算）", r.magnitude, r.depthKm ?: 10.0, lat, lon)
    }

    private fun build(ctx: Context, nowMs: Long, name: String, m: Double, depth: Double, lat: Double, lon: Double): EewIncident {
        val origin = nowMs - 2000L
        val here = AbroadEew.place(ctx)
        val km = here?.let { SeismicWavePhysics.epicentralKm(it.lat, it.lon, lat, lon) }
        val grade = km?.let { AbroadEew.estimate(m, depth, it) }?.let { AbroadEew.cwaGrade(it) }
        val arrival = km?.let { SeismicLocalPrediction.travelSeconds(depth, it.coerceAtMost(1200.0)) }?.let { origin + (it * 1000).toLong() }
        return EewIncident("TRAINING_MALAYSIA", 1, "thinn-khì 本機防災演練", nowMs, name, m, depth, lat, lon, cancelled = false, test = true,
            originAtMs = origin, maximumIntensity = AbroadEew.estimate(m, depth, 0.0)?.let { AbroadEew.cwaGrade(it) }, localGrade = grade, localArrivalAtMs = arrival)
    }

    /** Estimated shaking per state, as station-like points at each state's middle (for the map and the state list). */
    suspend fun statePoints(ctx: Context, incident: EewIncident?): List<SeismicStation> {
        val atlas = JapanPrefectureAtlas.load(ctx, JapanPrefectureAtlas.MALAYSIA) ?: return emptyList()
        return atlas.prefectures.map { p ->
            val est = incident?.let { i -> if (i.latitude == null || i.longitude == null) null else
                AbroadEew.estimate(i.magnitude, i.depthKm, SeismicWavePhysics.epicentralKm(i.latitude, i.longitude, p.centerLat, p.centerLon)) }
            val value = when (est) { null -> null; "5-" -> 4.7; "5+" -> 5.2; "6-" -> 5.7; "6+" -> 6.2; else -> est.toDoubleOrNull() }
            SeismicStation("MY-" + p.name, p.name, p.centerLat, p.centerLon, value, null, StationAvailability.ONLINE)
        }
    }
}
