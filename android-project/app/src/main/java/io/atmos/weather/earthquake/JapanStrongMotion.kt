package io.atmos.weather.earthquake

import android.content.Context
import android.graphics.BitmapFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.pow

/**
 * 日本の強震モニタ: in Japan the live station map comes from NIED's strong-motion monitor
 * (強震モニタ, K-NET / KiK-net, about 1,500 stations). Every second NIED publishes two small
 * images, one coloured by the real-time JMA seismic intensity (jma_s) and one by peak ground
 * acceleration (acmap_s). Each station has a fixed pixel; its colour is turned back into a number
 * with the published colour-scale fit (position p on the scale: intensity = 10p − 3,
 * PGA = 10^(5p − 2) gal). Past seconds use the same address, so replays work the same way.
 *
 * Station positions and pixels: maps/kmoni_points.csv. Data: 防災科学技術研究所 (NIED).
 */
object JapanStrongMotion {
    data class Point(val code: String, val pref: String, val lat: Double, val lon: Double, val x: Int, val y: Int)
    data class Frame(val atMs: Long, val stations: List<SeismicStation>)

    // kmoni is served over plain HTTP only (allowed for this one host in network_security_config);
    // LMoni (smi.lmoniexp) is its HTTPS mirror.
    private val hosts = listOf("http://www.kmoni.bosai.go.jp", "https://smi.lmoniexp.bosai.go.jp")
    private val jst = ZoneId.of("Asia/Tokyo")
    private val dayFormat = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val stampFormat = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
    @Volatile private var points: List<Point>? = null
    @Volatile private var host = 0
    /** Server time minus phone time: the monitor runs a little behind real time. */
    @Volatile private var offsetMs: Long? = null
    @Volatile private var offsetCheckedAt = 0L

    fun points(ctx: Context): List<Point> = points ?: synchronized(this) {
        points ?: runCatching {
            ctx.assets.open("maps/kmoni_points.csv").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.drop(1).mapNotNull { line ->
                    val p = line.split(',')
                    if (p.size < 6) null else Point(p[0], p[1], p[2].toDouble(), p[3].toDouble(), p[4].toInt(), p[5].toInt())
                }.toList()
            }
        }.getOrDefault(emptyList()).also { points = it }
    }

    /** The 47 prefectures with stations, for the per-prefecture maximum panel. */
    fun prefectures(ctx: Context): List<String> = points(ctx).map { it.pref }.distinct()

    /** Position 0…1 on the monitor's colour scale, or null for a transparent (no data) pixel. */
    internal fun position(argb: Int): Double? {
        if ((argb ushr 24) < 128) return null
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV((argb shr 16) and 255, (argb shr 8) and 255, argb and 255, hsv)
        val h = hsv[0] / 360.0; val s = hsv[1].toDouble(); val v = hsv[2].toDouble()
        if (v <= .1 || s <= .75) return 0.0
        val p = when {
            h > .1476 -> 280.31 * h.pow(6) - 916.05 * h.pow(5) + 1142.6 * h.pow(4) - 709.95 * h.pow(3) + 234.65 * h.pow(2) - 40.27 * h + 3.2217
            h > .001 -> 151.4 * h.pow(4) - 49.32 * h.pow(3) + 6.753 * h.pow(2) - 2.481 * h + .9033
            else -> -.005171 * v.pow(2) - .3282 * v + 1.065
        }
        return p.coerceIn(0.0, 1.0)
    }
    internal fun intensity(p: Double) = 10 * p - 3
    internal fun pga(p: Double) = 10.0.pow(5 * p - 2)

    private fun get(url: String): ByteArray? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 4000; c.readTimeout = 4000
        c.setRequestProperty("User-Agent", "thinn-khi Android")
        try { if (c.responseCode !in 200..299) null else c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
    }.getOrNull()

    private fun refreshOffset() {
        for (attempt in hosts.indices) {
            val h = hosts[(host + attempt) % hosts.size]
            val body = get("$h/webservice/server/pros/latest.json")?.toString(Charsets.UTF_8) ?: continue
            val text = Regex("\"latest_time\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1) ?: continue
            val latest = runCatching { LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss")).atZone(jst).toInstant().toEpochMilli() }.getOrNull() ?: continue
            host = (host + attempt) % hosts.size
            offsetMs = latest - System.currentTimeMillis(); offsetCheckedAt = System.currentTimeMillis()
            return
        }
    }

    /** The stations at one whole second (live or past). */
    suspend fun frame(ctx: Context, atMs: Long): Frame? = withContext(Dispatchers.IO) {
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(atMs / 1000 * 1000), jst)
        val day = dayFormat.format(t); val stamp = stampFormat.format(t)
        for (attempt in hosts.indices) {
            val h = hosts[(host + attempt) % hosts.size]
            val bytes = get("$h/data/map_img/RealTimeImg/jma_s/$day/$stamp.jma_s.gif") ?: continue
            val shindo = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
            val acc = get("$h/data/map_img/RealTimeImg/acmap_s/$day/$stamp.acmap_s.gif")?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            host = (host + attempt) % hosts.size
            val stations = points(ctx).map { pt ->
                val inside = pt.x in 0 until shindo.width && pt.y in 0 until shindo.height
                val p = if (inside) position(shindo.getPixel(pt.x, pt.y)) else null
                val a = if (acc != null && pt.x in 0 until acc.width && pt.y in 0 until acc.height) position(acc.getPixel(pt.x, pt.y)) else null
                SeismicStation(pt.code, pt.pref, pt.lat, pt.lon, p?.let { intensity(it) }, a?.let { pga(it) },
                    if (p == null) StationAvailability.OFFLINE else StationAvailability.ONLINE, atMs)
            }
            shindo.recycle(); acc?.recycle()
            return@withContext Frame(atMs, stations)
        }
        null
    }

    /** Live frames, one a second, about two seconds behind the monitor's newest image. */
    fun live(ctx: Context): Flow<Frame> = flow {
        while (true) {
            val start = System.currentTimeMillis()
            if (offsetMs == null || start - offsetCheckedAt > 60_000L) runCatching { refreshOffset() }
            val at = start + (offsetMs ?: -3000L) - 1000L
            // The newest second is sometimes not published yet: fall back one second.
            try { (frame(ctx, at) ?: frame(ctx, at - 1000L))?.let { emit(it) } } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            delay((1000L - (System.currentTimeMillis() - start)).coerceAtLeast(200L))
        }
    }.flowOn(Dispatchers.IO)
}

/** Drills for people in Japan: a Tokyo-bay quake and a Nankai Trough megaquake, run on the phone only. */
object JapanDrills {
    fun scenario(ctx: Context, nowMs: Long, nankai: Boolean): EewIncident {
        val lat = if (nankai) 33.2 else 35.6; val lon = if (nankai) 135.6 else 139.9
        val m = if (nankai) 8.6 else 7.3; val depth = if (nankai) 20.0 else 40.0
        val origin = nowMs - 2000L
        val here = AbroadEew.place(ctx)
        val km = here?.let { SeismicWavePhysics.epicentralKm(it.lat, it.lon, lat, lon) }
        val grade = km?.let { AbroadEew.estimate(m, depth, it) }?.let { AbroadEew.cwaGrade(it) }
        val arrival = km?.let { SeismicLocalPrediction.travelSeconds(depth, it.coerceAtMost(1200.0)) }?.let { origin + (it * 1000).toLong() }
        return EewIncident("TRAINING_JAPAN", 1, "thinn-khì 本機防災演練", nowMs,
            if (nankai) "紀伊半島沖（模擬）" else "東京灣北部（模擬）", m, depth, lat, lon, cancelled = false, test = true, urgent = true,
            originAtMs = origin, maximumIntensity = AbroadEew.estimate(m, depth, 0.0)?.let { AbroadEew.cwaGrade(it) }, localGrade = grade, localArrivalAtMs = arrival)
    }
}
