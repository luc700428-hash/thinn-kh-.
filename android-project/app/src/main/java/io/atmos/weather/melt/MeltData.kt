package io.atmos.weather.melt

import android.content.Context
import android.graphics.Bitmap
import io.atmos.weather.comfort.rain.RainNowcast
import io.atmos.weather.comfort.rain.RainRadar
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.isle.Island
import io.atmos.weather.isle.Measured
import io.atmos.weather.isle.Spot
import io.atmos.weather.radar.RadarFrame
import io.atmos.weather.radar.RadarRepository
import io.atmos.weather.radar.RadarTile
import io.atmos.weather.satellite.ForecastStep
import io.atmos.weather.satellite.WeatherField
import io.atmos.weather.sky.SkyEphemeris
import io.atmos.weather.sky.StarSky
import io.atmos.weather.typhoon.StormTimeline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The radar pictures of the last two hours in one texture, and which way the rain went between each two of them. */
internal class RadarFilm(val times: LongArray, val cells: List<ByteArray>, val pixels: ByteArray, val flow: ByteArray, val cols: Int, val rows: Int) {
    val count get() = times.size; val width get() = cols * RainNowcast.W; val height get() = rows * RainNowcast.H
    /** Between which two pictures second [at] lies: the first, the second, how far, and how many ten minutes past the newest. */
    fun at(at: Double, out: FloatArray) { val n = count; if (n == 0) { out.fill(0f); return }; if (at >= times[n - 1]) { out[0] = n - 1f; out[1] = n - 1f; out[2] = 0f; out[3] = (((at - times[n - 1]) / 600.0).coerceAtMost(9.0) + 1e-4).toFloat(); return }
        var k = 0; while (k < n - 2 && times[k + 1] <= at) k++; if (n == 1) { out[0] = 0f; out[1] = 0f; out[2] = 0f; out[3] = 1e-4f; return }; out[0] = k.toFloat(); out[1] = k + 1f; out[2] = ((at - times[k]) / (times[k + 1] - times[k])).toFloat().coerceIn(0f, 1f); out[3] = 0f }
    /** Where the first cell lies on the island and how large a cell is. */
    fun geo(l: Island) = floatArrayOf(l.x(lon(0f)), l.z(lat(0f)), l.x(lon(1f)) - l.x(lon(0f)), l.z(lat(1f)) - l.z(lat(0f)))
    /** The echo over a place at second [at], in dBZ; 0 where there is none. The same way through the pictures as the painter's. */
    fun echo(lat: Double, lon: Double, at: Double): Float { if (count == 0) return 0f; val t = FloatArray(4); at(at, t); var x = RainNowcast.cellX(lon); var y = RainNowcast.cellY(lat); val k = t[1].toInt(); val v = FloatArray(2)
        if (t[3] > 0f) { repeat(3) { way(k, x, y, v); x -= v[0] * t[3] / 3; y -= v[1] * t[3] / 3 }; return cell(k, x, y) }
        way(k, x, y, v); return cell(t[0].toInt(), x - v[0] * t[2], y - v[1] * t[2]) * (1 - t[2]) + cell(k, x + v[0] * (1 - t[2]), y + v[1] * (1 - t[2])) * t[2] }
    private fun cell(k: Int, x: Float, y: Float): Float { val i = floor(x).toInt(); val j = floor(y).toInt(); if (i < 0 || j < 0 || i >= RainNowcast.W - 1 || j >= RainNowcast.H - 1) return 0f; val c = cells[k]; val p = x - i; val q = y - j; fun e(a: Int, b: Int): Float { val d = c[b * RainNowcast.W + a]; return if (d <= 0) 0f else d.toFloat() }; return (e(i, j) * (1 - p) + e(i + 1, j) * p) * (1 - q) + (e(i, j + 1) * (1 - p) + e(i + 1, j + 1) * p) * q }
    private fun way(k: Int, x: Float, y: Float, out: FloatArray) { val i = (x / 12f - .5f).coerceIn(0f, 38.99f); val j = (y / 12f - .5f).coerceIn(0f, 38.99f); val a = i.toInt(); val b = j.toInt(); val p = i - a; val q = j - b; fun f(c: Int, d: Int, n: Int) = ((flow[((d + k * 40) * 40 + c) * 4 + n].toInt() and 255) - 128) / 8f
        for (n in 0..1) out[n] = (f(a, b, n) * (1 - p) + f(a + 1, b, n) * p) * (1 - q) + (f(a, b + 1, n) * (1 - p) + f(a + 1, b + 1, n) * p) * q }

    companion object {
        /** The other way round from [RainNowcast.cellX] and cellY. */ private fun lon(i: Float) = RainNowcast.WEST + i * RainNowcast.CELL + .0084; private fun lat(j: Float) = RainNowcast.SOUTH + j * RainNowcast.CELL - .0017
        private val ways = object : LinkedHashMap<Long, ByteArray>(20, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<Long, ByteArray>) = size > 26 }
        /** [frames] oldest first. Takes a while the first time: not on the main thread. */
        fun of(frames: List<RainRadar.Frame>): RadarFilm? { if (frames.isEmpty()) return null; val f = frames.takeLast(16); val n = f.size; val cols = minOf(4, n); val rows = ceil(n / cols.toFloat()).toInt(); val w = RainNowcast.W; val px = ByteArray(cols * w * rows * RainNowcast.H); val flow = ByteArray(40 * 40 * 4 * n)
            for (k in 0 until n) { val d = f[k].dbz; val ox = k % cols * w; val oy = k / cols * RainNowcast.H; for (y in 0 until RainNowcast.H) { val o = (oy + y) * cols * w + ox; for (x in 0 until w) { val q = d[y * w + x]; if (q > 0) px[o + x] = minOf(255, q * 4).toByte() } }
                val way = if (k == 0) null else synchronized(ways) { ways[f[k].at.epochSecond * 20 + (f[k].at.epochSecond - f[k - 1].at.epochSecond) / 600] } ?: turn(f, k); if (way != null) { synchronized(ways) { ways[f[k].at.epochSecond * 20 + (f[k].at.epochSecond - f[k - 1].at.epochSecond) / 600] = way }; way.copyInto(flow, k * 6400) } else for (i in 0 until 1600) { val o = k * 6400 + i * 4; flow[o] = -128; flow[o + 1] = -128; flow[o + 3] = -1 } }
            return RadarFilm(LongArray(n) { f[it].at.epochSecond }, f.map { it.dbz }, px, flow, cols, rows) }
        /** The shift between picture k-1 and picture k, in eighths of a cell round 128. */
        private fun turn(f: List<RainRadar.Frame>, k: Int): ByteArray { val steps = (f[k].at.epochSecond - f[k - 1].at.epochSecond) / 600f; val near = ArrayList<ByteArray>(); near += f[k].dbz; var i = k - 1; while (i >= 0 && near.size < 3 && f[i + 1].at.epochSecond - f[i].at.epochSecond == 600L) near += f[i--].dbz; if (near.size < 2) near += f[k - 1].dbz; val m = RainNowcast.motion(near); val s = if (near.size == 2 && steps > 1.5f) 1f else steps.coerceAtMost(3f)
            return ByteArray(6400) { q -> val c = q / 4; when (q % 4) { 0 -> eighth(m.vx[c] * s); 1 -> eighth(m.vy[c] * s); 3 -> -1; else -> 0 } } }
        private fun eighth(v: Float) = (v * 8 + 128).toInt().coerceIn(0, 255).toByte()
    }
}

/**
 * Temperature, wind, cloud and rain over the island for the next day, hour after hour: the forecast on a net of forty
 * kilometres, brought to what the stations measure now. What a station has to say against the forecast fades within hours.
 */
internal class IsleField(/** The first hour, in seconds. */ val from: Long, val hours: Int, private val t: Array<FloatArray>, private val u: Array<FloatArray>, private val v: Array<FloatArray>, private val c: Array<FloatArray>, private val r: Array<FloatArray>) {
    val cols = 7; val rows = ceil(hours / 7f).toInt(); val width = cols * W; val height = rows * H; val air = ByteArray(width * height * 4); val more = ByteArray(width * height * 4)
    init { for (k in 0 until hours) for (j in 0 until H) for (i in 0 until W) { val o = ((k / cols * H + j) * width + k % cols * W + i) * 4; val q = j * W + i; air[o] = b((t[k][q] + 12f) / 60f * 255f); air[o + 1] = b(u[k][q] / .4f + 128f); air[o + 2] = b(v[k][q] / .4f + 128f); air[o + 3] = b(c[k][q] * 255f); more[o] = b(sqrt(r[k][q] / 60f) * 255f); more[o + 3] = -1 } }
    private fun b(x: Float) = (x + .5f).toInt().coerceIn(0, 255).toByte()
    fun at(second: Double, out: FloatArray) { val x = ((second - from) / 3600.0).toFloat().coerceIn(0f, hours - 1.001f); out[0] = floor(x); out[1] = out[0] + 1; out[2] = x - out[0] }
    private fun read(a: Array<FloatArray>, x: Float, z: Float, second: Double): Float { val f = FloatArray(3); at(second, f); val fx = ((x - OX) / CELL).coerceIn(0f, W - 1.001f); val fz = ((z - OZ) / CELL).coerceIn(0f, H - 1.001f); val i = fx.toInt(); val j = fz.toInt(); val p = fx - i; val q = fz - j; fun one(m: FloatArray) = (m[j * W + i] * (1 - p) + m[j * W + i + 1] * p) * (1 - q) + (m[(j + 1) * W + i] * (1 - p) + m[(j + 1) * W + i + 1] * p) * q
        val k = f[0].toInt(); return one(a[k]) * (1 - f[2]) + one(a[k + 1]) * f[2] }
    /** Degrees at a place [high] kilometres up. */ fun degrees(x: Float, z: Float, high: Float, second: Double) = read(t, x, z, second) - high * LAPSE
    /** Metres a second. */ fun wind(x: Float, z: Float, second: Double): Float { val a = read(u, x, z, second); val b = read(v, x, z, second); return sqrt(a * a + b * b) }
    /** East and south, metres a second. */ fun way(x: Float, z: Float, second: Double, out: FloatArray) { out[0] = read(u, x, z, second); out[1] = read(v, x, z, second) }
    /** Millimetres an hour. */ fun rain(x: Float, z: Float, second: Double) = read(r, x, z, second); fun cloud(x: Float, z: Float, second: Double) = read(c, x, z, second)

    /** What the net of the forecast says, one row of numbers for each hour. */
    class Net(val from: Long, val hours: Int, val temp: Array<FloatArray>, val east: Array<FloatArray>, val south: Array<FloatArray>, val cloud: Array<FloatArray>, val rain: Array<FloatArray>)
    companion object {
        const val W = 62; const val H = 84; const val CELL = 5f; const val OX = -170f; const val OZ = -190f; const val LAPSE = 5.6f; const val HOURS = 28
        private const val NLON = 8; private const val NLAT = 11; private const val LON0 = 119.3; private const val LAT0 = 21.8; private const val DLON = .42; private const val DLAT = .37
        fun url(): String { val la = StringBuilder(); val lo = StringBuilder(); for (j in 0 until NLAT) for (i in 0 until NLON) { if (la.isNotEmpty()) { la.append(','); lo.append(',') }; la.append("%.2f".format(java.util.Locale.ROOT, LAT0 + j * DLAT)); lo.append("%.2f".format(java.util.Locale.ROOT, LON0 + i * DLON)) }
            return "https://api.open-meteo.com/v1/forecast?latitude=$la&longitude=$lo&hourly=temperature_2m,wind_speed_10m,wind_direction_10m,cloud_cover,precipitation&forecast_hours=$HOURS&wind_speed_unit=ms&timezone=GMT" }
        fun parse(json: String): Net { val a = JSONArray(json); require(a.length() == NLON * NLAT); val time = a.getJSONObject(0).getJSONObject("hourly").getJSONArray("time"); val n = minOf(HOURS, time.length()); require(n >= 6); fun g() = Array(n) { FloatArray(NLON * NLAT) }
            val t = g(); val e = g(); val s = g(); val c = g(); val r = g()
            for (p in 0 until a.length()) { val o = a.getJSONObject(p); val h = o.getJSONObject("hourly"); val up = o.optDouble("elevation", 0.0).takeIf { it.isFinite() } ?: 0.0; fun q(k: String, i: Int) = h.getJSONArray(k).optDouble(i, Double.NaN)
                var last = 20.0; for (i in 0 until n) { val d = q("temperature_2m", i).takeIf { it.isFinite() } ?: last; last = d; t[i][p] = (d + up * LAPSE / 1000).toFloat(); val w = q("wind_speed_10m", i).takeIf { it.isFinite() } ?: 0.0; val f = Math.toRadians((q("wind_direction_10m", i).takeIf { it.isFinite() } ?: 0.0) + 180); e[i][p] = (sin(f) * w).toFloat(); s[i][p] = (-cos(f) * w).toFloat(); c[i][p] = ((q("cloud_cover", i).takeIf { it.isFinite() } ?: 0.0) / 100).toFloat(); r[i][p] = (q("precipitation", i).takeIf { it.isFinite() } ?: 0.0).toFloat() } }
            return Net(java.time.LocalDateTime.parse(time.getString(0)).toEpochSecond(ZoneOffset.UTC), n, t, e, s, c, r) }
        /** [m]: what the stations measured, null when they could not be reached. */
        fun of(l: Island, net: Net, m: Measured?): IsleField { val n = net.hours; val ix = IntArray(W * H); val jx = IntArray(W * H); val wx = Array(W * H) { FloatArray(8) }; for (q in ix.indices) { val i = ((l.lon(OX + q % W * CELL) - LON0) / DLON).toFloat().coerceIn(0f, NLON - 1.001f); val j = ((l.lat(OZ + q / W * CELL) - LAT0) / DLAT).toFloat().coerceIn(0f, NLAT - 1.001f); ix[q] = i.toInt(); jx[q] = j.toInt(); soft(i - ix[q], wx[q], 0); soft(j - jx[q], wx[q], 4) }
            // Forty kilometres are coarse: a curve through sixteen points of the net instead of straight lines, so nothing shows its squares.
            fun wide(a: FloatArray) = FloatArray(W * H) { q -> var s = 0f; for (y in 0..3) { var r = 0f; val row = (jx[q] + y - 1).coerceIn(0, NLAT - 1) * NLON; for (x in 0..3) r += a[row + (ix[q] + x - 1).coerceIn(0, NLON - 1)] * wx[q][x]; s += r * wx[q][4 + y] }; s }
            val t = Array(n) { wide(net.temp[it]) }; val u = Array(n) { wide(net.east[it]) }; val v = Array(n) { wide(net.south[it]) }; val c = Array(n) { wide(net.cloud[it]) }; val r = Array(n) { wide(net.rain[it]) }
            val s = m?.spots.orEmpty(); if (s.isNotEmpty()) { val k0 = ((m!!.spotsAt - net.from) / 3600.0).toFloat().coerceIn(0f, n - 1f); val dt = FloatArray(W * H); val du = FloatArray(W * H); val dv = FloatArray(W * H); spread(l, s, t[k0.toInt()], u[k0.toInt()], v[k0.toInt()], dt, du, dv)
                for (k in 0 until n) { val old = exp(-abs(k - k0) / 7f); for (q in dt.indices) { t[k][q] += dt[q] * old; u[k][q] += du[q] * old; v[k][q] += dv[q] * old } } }
            return IsleField(net.from, n, t, u, v, c, r) }
        /** Only the stations, for when no forecast can be reached: the hour that is now, twice. */
        fun of(l: Island, m: Measured): IsleField? { if (m.spots.isEmpty()) return null; val z = FloatArray(W * H); val t = FloatArray(W * H); val u = FloatArray(W * H); val v = FloatArray(W * H); spread(l, m.spots, FloatArray(W * H), z, z, t, u, v); return IsleField(m.spotsAt, 2, arrayOf(t, t), arrayOf(u, u), arrayOf(v, v), arrayOf(z, z), arrayOf(z, z)) }
        private fun soft(t: Float, o: FloatArray, at: Int) { val u = 1 - t; o[at] = u * u * u / 6; o[at + 1] = (3 * t * t * t - 6 * t * t + 4) / 6; o[at + 2] = (3 * u * u * u - 6 * u * u + 4) / 6; o[at + 3] = t * t * t / 6 }
        private fun spread(l: Island, s: List<Spot>, t: FloatArray, u: FloatArray, v: FloatArray, dt: FloatArray, du: FloatArray, dv: FloatArray) {
            fun here(a: FloatArray, x: Float, z: Float): Float { val i = ((x - OX) / CELL + .5f).toInt().coerceIn(0, W - 1); val j = ((z - OZ) / CELL + .5f).toInt().coerceIn(0, H - 1); return a[j * W + i] }
            val d = s.map { p -> val x = l.x(p.lon); val z = l.z(p.lat); val a = Math.toRadians((p.from ?: 0) + 180.0); floatArrayOf(x, z, (p.temp + p.high * LAPSE / 1000).toFloat() - here(t, x, z), if (p.from == null) 0f else (sin(a) * p.wind).toFloat() - here(u, x, z), if (p.from == null) 0f else (-cos(a) * p.wind).toFloat() - here(v, x, z), if (p.from == null) 0f else 1f) }
            for (q in dt.indices) { val x = OX + q % W * CELL; val z = OZ + q / W * CELL; var a = 0f; var b = 0f; var st = 0f; var su = 0f; var sv = 0f; for (e in d) { val g = (x - e[0]) * (x - e[0]) + (z - e[1]) * (z - e[1]); val k = 1f / (g + 30f); val kt = k * k; a += kt; st += e[2] * kt; val kw = k * sqrt(k) * e[5]; b += kw; su += e[3] * kw; sv += e[4] * kw }; dt[q] = st / a; if (b > 0f) { du[q] = su / b; dv[q] = sv / b } } }
    }
}

/** The rain of the world: two hours of radar pictures, then the forecast for East Asia. One texture for each time. */
internal class WorldRain(val times: LongArray, val maps: List<ByteArray>, /** How many of them were measured. */ val seen: Int) {
    /** The two pictures round second [at] and how far between them. */
    fun at(at: Double, out: FloatArray) { val n = times.size; if (n < 2 || at <= times[0]) { out[0] = 0f; out[1] = 0f; out[2] = 0f; return }; var k = 0; while (k < n - 2 && times[k + 1] <= at) k++; out[0] = k.toFloat(); out[1] = k + 1f; out[2] = ((at - times[k]) / (times[k + 1] - times[k])).toFloat().coerceIn(0f, 1f) }
    companion object { const val W = 512; const val H = 256
        /** Echo strength of a colour of the provider's blue scale; 0 for none. */
        fun dbz(p: Int): Int { if (p ushr 24 < 40) return 0; val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; var best = Int.MAX_VALUE; var at = 0; for (s in SCALE) { val dr = r - (s[0] shr 16); val dg = g - (s[0] shr 8 and 255); val db = b - (s[0] and 255); val d = dr * dr * 2 + dg * dg * 3 + db * db; if (d < best) { best = d; at = s[1] } }; return at }
        private val SCALE = arrayOf(intArrayOf(0xCEC087, 10), intArrayOf(0x88DDEE, 15), intArrayOf(0x009CCC, 20), intArrayOf(0x0077AA, 25), intArrayOf(0x005588, 30), intArrayOf(0xFFEE00, 35), intArrayOf(0xFFAA00, 40), intArrayOf(0xFF7700, 45), intArrayOf(0xFF4400, 50), intArrayOf(0xEE0000, 55), intArrayOf(0x990000, 60), intArrayOf(0xFFAAFF, 65), intArrayOf(0x9FDFFF, 15), intArrayOf(0x5FCFFF, 22), intArrayOf(0x7FBFFF, 20))
        /** [px]: the whole world in one Mercator picture of n × n. */
        fun of(px: IntArray, n: Int) = ByteArray(W * H).also { o -> for (j in 0 until H) { val lat = 90.0 - (j + .5) * 180 / H; if (abs(lat) > 84) continue; val m = (1 - ln(kotlin.math.tan(Math.toRadians(lat)) + 1 / cos(Math.toRadians(lat))) / PI) / 2; val y0 = (m * n - .5 * n / H).toInt().coerceIn(0, n - 1); for (i in 0 until W) { var s = 0; val step = maxOf(1, n / W); for (b in 0 until step) for (a in 0 until step) s = maxOf(s, dbz(px[(y0 + b).coerceAtMost(n - 1) * n + (i * n / W + a).coerceAtMost(n - 1)])); o[j * W + i] = minOf(255, s * 4).toByte() } } }
        /** The forecast's rain of six hours on its own net. */
        fun of(f: ForecastStep) = ByteArray(W * H).also { o -> val la = WeatherField.lats; val lo = WeatherField.lons; for (j in 0 until H) { val lat = 90.0 - (j + .5) * 180 / H; if (lat < la[0] || lat > la.last()) continue; for (i in 0 until W) { val lon = (i + .5) * 360 / W - 180; if (lon < lo[0] || lon > lo.last()) continue; val x = ((lon - lo[0]) / WeatherField.STEP).coerceAtMost(lo.size - 1.001); val y = ((lat - la[0]) / WeatherField.STEP).coerceAtMost(la.size - 1.001); val a = x.toInt(); val b = y.toInt(); val p = (x - a).toFloat(); val q = (y - b).toFloat(); fun g(r: Int, c: Int) = f.rain[r][c].takeIf { it.isFinite() } ?: 0f
            val mm = ((g(b, a) * (1 - p) + g(b, a + 1) * p) * (1 - q) + (g(b + 1, a) * (1 - p) + g(b + 1, a + 1) * p) * q) / 6; if (mm > .05f) o[j * W + i] = ((23 + 16 * log10(mm)).coerceIn(9f, 60f) * 4).toInt().toByte() } } }
        fun pixels(b: Bitmap): IntArray { val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); return p }
    }
}

/** Where sun and moon stand over a place from three hours ago to a day ahead; read between half hours. */
internal class DayLight(val from: Long, private val v: Array<FloatArray>) {
    /** East, up, south of the sun, how low it is (0 high, 1 at the edge), then the same of the moon with the lit phase at the end. */
    fun at(second: Double, sun: FloatArray, moon: FloatArray) { val x = ((second - from) / 1800.0).toFloat().coerceIn(0f, v.size - 1.001f); val k = x.toInt(); val f = x - k; for (i in 0..3) { sun[i] = v[k][i] * (1 - f) + v[k + 1][i] * f; moon[i] = v[k][4 + i] * (1 - f) + v[k + 1][4 + i] * f } }
    companion object { const val BACK = 3 * 3600L
        fun of(city: WeatherCity, now: Long): DayLight { val from = (now - BACK) / 1800 * 1800; return DayLight(from, Array(60) { k -> val p = SkyEphemeris.position(city, Instant.ofEpochSecond(from + k * 1800L).atZone(ZoneOffset.UTC)); fun dir(az: Double, al: Double): FloatArray { val a = Math.toRadians(az); val h = Math.toRadians(al); return floatArrayOf((sin(a) * cos(h)).toFloat(), sin(h).toFloat(), (-cos(a) * cos(h)).toFloat()) }; val s = dir(p.sunAzimuth, p.sunAltitude); val m = dir(p.moonAzimuth, p.moonAltitude); floatArrayOf(s[0], s[1], s[2], (1 - ((p.sunAltitude - 2) / 26).coerceIn(0.0, 1.0)).toFloat(), m[0], m[1], m[2], ((p.phase + 180) / 360).toFloat()) }) } }
}

/** A storm on its way, only what the weather administration gave out. */
internal class StormWay(val name: String, val times: LongArray, private val v: Array<FloatArray>) {
    /** Latitude, longitude, gust, wind, radius of the wind of force seven; NaN where nothing was given out. */
    fun at(second: Double, out: FloatArray) { val n = times.size; val s = second.coerceIn(times[0].toDouble(), times[n - 1].toDouble()); var k = 0; while (k < n - 2 && times[k + 1] <= s) k++; val f = if (n == 1) 0f else ((s - times[k]) / (times[k + 1] - times[k])).toFloat(); val b = minOf(k + 1, n - 1); for (i in 0 until 5) { val p = v[k][i]; val q = v[b][i]; out[i] = if (p.isNaN()) q else if (q.isNaN()) p else p * (1 - f) + q * f } }
    companion object { fun of(t: StormTimeline) = StormWay(t.name, LongArray(t.fixes.size) { t.fixes[it].time.epochSecond }, Array(t.fixes.size) { val f = t.fixes[it]; floatArrayOf(f.latitude.toFloat(), f.longitude.toFloat(), f.gustMs?.toFloat() ?: Float.NaN, f.windMs?.toFloat() ?: Float.NaN, f.radius7Km?.toFloat() ?: Float.NaN) }) }
}

/** The stars down to the sixth magnitude and the planets of the night, as points. */
internal object MeltStars {
    fun of(c: Context, at: Instant) = of(StarSky.catalog(c), at)
    fun of(k: StarSky.Catalog, at: Instant): Dots { val s = k.stars; val way = k.milkyWay; val far = s.size + StarSky.Planet.entries.size; val d = FloatArray((far + way.level.size) * Dots.WIDE); for (i in way.level.indices) put(d, far + i, way.xyz[i * 3], way.xyz[i * 3 + 1], way.xyz[i * 3 + 2], .05f + .035f * way.level[i], (i * 7919 % 1000) / 1000f, 2f, floatArrayOf(.74f, .80f, .98f)); s.forEachIndexed { i, q -> put(d, i, q.x, q.y, q.z, q.mag, (i * 7919 % 1000) / 1000f, 0f, tint(q.bv)) }
        StarSky.Planet.entries.forEachIndexed { i, p -> val v = StarSky.planet(p, at).first; put(d, s.size + i, v[0].toFloat(), v[1].toFloat(), v[2].toFloat(), when (p) { StarSky.Planet.VENUS -> -4f; StarSky.Planet.JUPITER -> -2.2f; StarSky.Planet.MARS -> .4f; StarSky.Planet.SATURN -> .7f; StarSky.Planet.MERCURY -> .3f; StarSky.Planet.URANUS -> 5.7f; else -> 7.8f }, .5f, 1f, floatArrayOf((p.color shr 16 and 255) / 255f, (p.color shr 8 and 255) / 255f, (p.color and 255) / 255f)) }; return Dots(d) }
    private fun put(d: FloatArray, i: Int, x: Float, y: Float, z: Float, mag: Float, r: Float, named: Float, c: FloatArray) { val o = i * Dots.WIDE; d[o] = x; d[o + 1] = y; d[o + 2] = z; d[o + 3] = mag; d[o + 4] = r; d[o + 5] = named; d[o + 7] = c[0]; d[o + 8] = c[1]; d[o + 9] = c[2] }
    private fun tint(bv: Float): FloatArray { val t = ((bv + .3f) / 1.9f).coerceIn(0f, 1f); return floatArrayOf(.72f + .28f * minOf(1f, t * 2.2f), .82f + .12f * (1 - abs(t - .4f)), 1f - .42f * t) }
}

/** What the pictures are made from, loaded once for the whole app and refreshed by the page that needs it. */
internal object MeltStore {
    private val lock = Mutex(); @Volatile private var points: MeltPoints? = null; @Volatile private var net: Pair<Long, IsleField.Net>? = null; @Volatile private var world: Pair<Long, WorldRain>? = null
    /** Not on the main thread. */ fun points(c: Context): MeltPoints = points ?: synchronized(this) { points ?: MeltPoints(io.atmos.weather.isle.IsleStage.land(c), c.assets.open("melt/globe.bin").use { it.readBytes() }).also { points = it } }
    private suspend fun <T> calmly(f: suspend () -> T): T? = try { f() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    /** The forecast over the island, asked for once an hour at most; kept on the phone for the next start. */
    suspend fun net(c: Context, now: Long = System.currentTimeMillis()): IsleField.Net? = lock.withLock { net?.takeIf { now - it.first < 3_600_000L }?.let { return@withLock it.second }; withContext(Dispatchers.IO) { val f = File(c.cacheDir, "melt_isle.json"); val old = net ?: f.takeIf { it.isFile && now - it.lastModified() in 0..6 * 3_600_000L }?.let { q -> calmly { q.lastModified() to IsleField.parse(q.readText()) } }?.also { net = it }
        if (old != null && now - old.first < 3_600_000L) return@withContext old.second; val s = calmly { io.atmos.weather.satellite.SatelliteSource.request(IsleField.url(), 3_000_000).toString(Charsets.UTF_8) }; val fresh = s?.let { calmly { IsleField.parse(it) } }
        if (fresh != null) { calmly { f.writeText(s) }; net = now to fresh; fresh } else old?.second?.takeIf { now / 1000 - it.from < 20 * 3600L } } }
    /** [step] is called as the pictures come in, so the globe is not empty for long. */
    suspend fun world(c: Context, step: suspend (WorldRain) -> Unit): WorldRain? { val now = System.currentTimeMillis(); world?.takeIf { now - it.first < 600_000L }?.let { step(it.second); return it.second }
        val line = calmly { RadarRepository.timeline() } ?: return world?.second; val pics = ArrayList<Pair<Long, ByteArray>>(); suspend fun get(f: RadarFrame) { val b = calmly { RadarRepository.image(c, f, RadarTile(0, 0, 0, 0)) } ?: return; withContext(Dispatchers.Default) { if (b.width == b.height) pics += f.time to WorldRain.of(WorldRain.pixels(b), b.width) } }
        val ahead = ArrayList<Pair<Long, ByteArray>>(); suspend fun give(): WorldRain? { val all = pics.sortedBy { it.first }; val last = all.lastOrNull()?.first ?: 0L; val fut = ahead.filter { it.first > last + 3600 }; if (all.size + fut.size < 1) return null; return WorldRain((all + fut).map { it.first }.toLongArray(), (all + fut).map { it.second }, all.size).also { step(it) } }
        val f = line.frames.takeLast(13); f.lastOrNull()?.let { get(it) }; give(); calmly { io.atmos.weather.satellite.SatelliteSource.forecast() }?.let { l -> withContext(Dispatchers.Default) { l.forEach { (t, s) -> ahead += t.epochSecond to WorldRain.of(s) } } }; give(); for (x in f.dropLast(1).asReversed()) get(x); return give()?.also { world = now to it } }
}
