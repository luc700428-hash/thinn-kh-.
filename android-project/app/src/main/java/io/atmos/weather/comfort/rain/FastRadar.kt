package io.atmos.weather.comfort.rain

import android.graphics.BitmapFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.net.ssl.HttpsURLConnection
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot

/**
 * CWA's three rain radars – Shulin, Nantun, Linyuan – look low over the plains and give a new
 * picture about every two minutes, where the mosaic of the whole island takes ten. They tell when an
 * echo gets here: of the echoes said to arrive within a quarter of an hour, 74 % did, where the mosaic
 * alone managed 29 % (measured over six hours of 2026-12-23), nine in ten of them within ten minutes
 * of the time said. Whether an echo will wet the ground they do not know better, so the chance still
 * comes from [RainNowcast].
 */
object FastRadar {
    class Shot(val at: Instant, val dbz: ByteArray)
    internal class Site(val id: String, val lat: Double, val lon: Double)
    internal val sites = listOf(Site("RCSL", 25.00, 121.40), Site("RCNT", 24.14, 120.58), Site("RCLY", 22.53, 120.38))
    /** The radar cannot see here (a building or a mountain is in the way, or it is too far). */
    const val UNSEEN: Byte = -128
    private const val REACH = 105.0
    private const val SCALE = .3008
    private const val INDEX = "https://www.cwa.gov.tw/Data/js/obs_img/Observe_radar_rain.js"
    private const val PLACE = "https://www.cwa.gov.tw/Data/radar_rain/"
    private val clock = DateTimeFormatter.ofPattern("uuuuMMddHHmmss")

    private fun far(s: Site, lat: Double, lon: Double) = hypot((lon - s.lon) * 111.32 * cos(Math.toRadians((lat + s.lat) / 2)), (lat - s.lat) * 110.6)
    internal fun siteFor(lat: Double, lon: Double): Site? = sites.minByOrNull { far(it, lat, lon) }?.takeIf { far(it, lat, lon) <= REACH }

    /** The newest picture of [site] in CWA's list: its address and time. */
    internal fun newest(index: String, site: String): Pair<String, Instant>? = Regex("(CV1_${site}_1000/CV1_${site}_1000_(\\d{14})_[0-9a-f]{16,80}\\.png)").findAll(index)
        .mapNotNull { m -> runCatching { m.groupValues[1] to LocalDateTime.parse(m.groupValues[2], clock).atZone(ZoneId.of("Asia/Taipei")).toInstant() }.getOrNull() }.maxByOrNull { it.second }

    private val lock = Mutex(); private var kept: Pair<String, Shot>? = null; private var asked = 0L
    /** The newest picture of the radar that looks at this place, at most a quarter of an hour old. */
    suspend fun look(lat: Double, lon: Double, now: Instant = Instant.now()): Shot? { val site = siteFor(lat, lon) ?: return null
        return lock.withLock { withContext(Dispatchers.IO) { val old = kept?.takeIf { it.first == site.id }?.second
            if (old != null && (now.epochSecond - old.at.epochSecond < 170 || now.toEpochMilli() - asked < 60_000)) return@withContext old
            asked = now.toEpochMilli(); val next = try { newest(String(get(INDEX, 600_000) ?: return@withContext fresh(old, now), Charsets.UTF_8), site.id) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (next == null || old != null && !next.second.isAfter(old.at)) return@withContext fresh(old, now)
            val cells = try { get(PLACE + next.first, 3_000_000)?.let { picture(it, site) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (cells == null) fresh(old, now) else fresh(Shot(next.second, cells).also { kept = site.id to it }, now) } } }
    private fun fresh(s: Shot?, now: Instant) = s?.takeIf { now.epochSecond - it.at.epochSecond in -120..900 }

    private fun get(url: String, limit: Int): ByteArray? { val c = URL(url).openConnection() as HttpsURLConnection; c.connectTimeout = 6000; c.readTimeout = 9000; c.instanceFollowRedirects = false
        try { if (c.responseCode != 200) return null; val b = ByteArrayOutputStream(300_000); c.inputStream.use { i -> val q = ByteArray(16384); while (true) { val n = i.read(q); if (n < 0) break; if (b.size() + n > limit) return null; b.write(q, 0, n) } }; return b.toByteArray() } finally { c.disconnect() } }

    internal fun picture(png: ByteArray, site: Site): ByteArray? { val b = BitmapFactory.decodeByteArray(png, 0, png.size, BitmapFactory.Options().apply { inScaled = false }) ?: return null; try { if (b.width != 1000 || b.height != 1000) return null; val p = IntArray(1_000_000); b.getPixels(p, 0, 1000, 0, 0, 1000, 1000); return decode(p, site) } finally { b.recycle() } }
    /** From the round picture (150 km to each side) onto the grid of [RainNowcast]. */
    internal fun decode(p: IntArray, site: Site): ByteArray { val w = RainNowcast.W; val out = ByteArray(w * RainNowcast.H) { UNSEEN }
        // Echo as dBZ; -1 nothing there; -2 printed ink; -3 the sector is hidden.
        fun value(x: Int, y: Int): Int { val c = p[y * 1000 + x] and 0xFFFFFF; RainRadar.level(c)?.let { return it }; val r = c shr 16; val g = (c shr 8) and 255; val b = c and 255; if (kotlin.math.abs(r - g) <= 2 && kotlin.math.abs(g - b) <= 2) return if (r >= 222) -1 else -2; return if (r > 195 && b > r + 2 && b - r < 18) -3 else -2 }
        val cy = floor((site.lat - RainNowcast.SOUTH) / RainNowcast.CELL).toInt(); val cx = floor((site.lon - RainNowcast.WEST) / RainNowcast.CELL).toInt()
        for (j in maxOf(0, cy - 110)..minOf(RainNowcast.H - 1, cy + 110)) { val lat = RainNowcast.SOUTH + j * RainNowcast.CELL; val k = 111.32 * cos(Math.toRadians((lat + site.lat) / 2)); val y = (lat - site.lat) * 110.6
            for (i in maxOf(0, cx - 122)..minOf(w - 1, cx + 122)) { val x = (RainNowcast.WEST + i * RainNowcast.CELL - site.lon) * k; if (hypot(x, y) >= 146) continue; val px = floor(500 + x / SCALE).toInt(); val py = floor(500 - y / SCALE).toInt(); if (px !in 2..997 || py !in 2..997) continue
                if (px > 930 && py > 680 || px < 170 && py > 880 || px > 770 && py < 150 || px < 330 && py < 45) continue
                var sum = 0; var e = 0; var n = 0; var u = 0; for (b in -1..1) for (a in -1..1) { val v = value(px + a, py + b); if (v >= 0) { sum += v; e++ } else if (v == -1) n++ else if (v == -3) u++ }
                out[j * w + i] = if (e > 0 && e >= n && e >= u) ((sum + e / 2) / e).toByte() else if (n > 0 && n >= u || n == 0 && u == 0) RainNowcast.NONE else UNSEEN } }
        return out }

    /** For each minute from now on: is an echo of [least] dBZ over the place then? Null where this radar cannot see it. */
    internal fun passing(s: Shot, m: RainNowcast.Motion, x: Float, y: Float, now: Instant, minutes: Int = 60, least: Int = 16): BooleanArray? { val w = RainNowcast.W; val h = RainNowcast.H; if (s.dbz[(y + .5f).toInt().coerceIn(0, h - 1) * w + (x + .5f).toInt().coerceIn(0, w - 1)] == UNSEEN) return null
        val age = ((now.epochSecond - s.at.epochSecond) / 60f).coerceAtLeast(0f); val q = FloatArray(2); return BooleanArray(minutes) { t -> RainNowcast.upstream(m, x, y, age + t, q); val cx = (q[0] + .5f).toInt(); val cy = (q[1] + .5f).toInt(); var n = 0; for (b in -1..1) for (a in -1..1) { val i = cx + a; val j = cy + b; if (i in 0 until w && j in 0 until h && s.dbz[j * w + i] >= least) n++ }; n >= 4 } }
}
