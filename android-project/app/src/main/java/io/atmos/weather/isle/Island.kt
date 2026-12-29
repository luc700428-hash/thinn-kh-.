package io.atmos.weather.isle

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * 光點臺灣: the terrain, one point of light for every 920 metres (Copernicus DEM GLO-90, sampled again).
 * One unit is a kilometre: x to the east, z to the south, heights in kilometres.
 */
class Island(b: ByteBuffer) {
    val nx: Int; val nz: Int; val step: Float; val x0: Float; val z0: Float; val lon0: Float; val lat0: Float; val kx: Float; val ky: Float
    /** Height of every cell; 0 is sea. */ val high: FloatArray
    /** x, height, z of every point. */ val points: FloatArray
    /** How the light falls on it, 1, and a number by chance. */ val shade: FloatArray
    val count: Int
    init {
        b.order(ByteOrder.LITTLE_ENDIAN); nx = b.short.toInt(); nz = b.short.toInt(); step = b.float; x0 = b.float; z0 = b.float; lon0 = b.float; lat0 = b.float; kx = b.float; ky = b.float; val hs = b.float
        val runs = Array(nz) { val n = b.get().toInt() and 255; ShortArray(n * 2) { b.short } }; count = b.remaining(); high = FloatArray(nx * nz); points = FloatArray(count * 3); shade = FloatArray(count * 3); val own = IntArray(nx * nz) { -1 }; var k = 0
        for (j in 0 until nz) { val r = runs[j]; var a = 0; while (a < r.size) { for (i in r[a] until r[a] + r[a + 1]) { val c = j * nx + i; high[c] = (b.get().toInt() and 255) * hs / 1000f; own[c] = k; points[k * 3] = x0 + (i + .5f + (if (j % 2 == 1) .25f else -.25f)) * step; points[k * 3 + 1] = high[c]; points[k * 3 + 2] = z0 + (j + .5f) * step; k++ }; a += 2 } }
        val rnd = Chance(7); for (j in 0 until nz) for (i in 0 until nx) { val c = j * nx + i; val q = own[c]; if (q < 0) continue; shade[q * 3 + 1] = 1f; shade[q * 3 + 2] = rnd.next(); if (i == 0 || j == 0 || i == nx - 1 || j == nz - 1) continue
            val gx = (high[c + 1] - high[c - 1]) / (2 * step) * EX; val gz = (high[c + nx] - high[c - nx]) / (2 * step) * EX; val l = kotlin.math.sqrt(gx * gx + 1f + gz * gz); shade[q * 3] = ((gx * -.62f + .52f + gz * -.58f) / l * .78f + .34f).coerceIn(0f, 1f) } }
    fun x(lon: Double): Float = ((lon - lon0) * kx).toFloat(); fun z(lat: Double): Float = (-(lat - lat0) * ky).toFloat()
    fun lon(x: Float): Double = x / kx.toDouble() + lon0; fun lat(z: Float): Double = -z / ky.toDouble() + lat0
    fun height(x: Float, z: Float): Float { val i = floor((x - x0) / step).toInt(); val j = floor((z - z0) / step).toInt(); return if (i < 0 || j < 0 || i >= nx || j >= nz) 0f else high[j * nx + i] }
    companion object { /** Heights are shown this much steeper. */ const val EX = 3.4f; /** Depths under the ground likewise. */ const val DEEP = 1.15f }
}
internal class Chance(private var seed: Long) { fun next(): Float { seed = seed * 16807 % 2147483647; return seed / 2147483647f } }

/** What one place measured. [from]: where the wind comes from, in degrees. */
class Spot(val name: String, val lat: Double, val lon: Double, val high: Double, val temp: Double, val wind: Double, val from: Int?)
class Wet(val name: String, val lat: Double, val lon: Double, val hour: Double)
/** An earthquake. [at]: seconds since 1970. */
class Quake(val lat: Double, val lon: Double, val depth: Double, val size: Double, val at: Long, val place: String = "")
/** Everything measured on the island at one time. */
class Measured(val spots: List<Spot>, val spotsAt: Long, val rain: List<Wet>, val rainAt: Long)

/** The measurements laid out over the whole island, in a net of [cell] kilometres. */
class Weather(l: Island, m: Measured) {
    private val cell = 5f; private val w = 62; private val h = 84; private val ox = -170f; private val oz = -190f
    private val temp = FloatArray(w * h); private val u = FloatArray(w * h); private val v = FloatArray(w * h); private val fine = 2.5f; private val fw = 124; private val fh = 168; private val wet = FloatArray(fw * fh)
    val hasWind = m.spots.any { it.from != null }; val hasTemp = m.spots.isNotEmpty(); val hasRain = m.rain.isNotEmpty()
    init {
        // Temperatures as they would be at the sea; the shader takes 5.6 degrees off for each kilometre up.
        val s = m.spots.map { p -> val a = Math.toRadians((p.from ?: 0) + 180.0); floatArrayOf(l.x(p.lon), l.z(p.lat), (p.temp + p.high * LAPSE / 1000).toFloat(), if (p.from == null) 0f else (sin(a) * p.wind).toFloat(), if (p.from == null) 0f else (-cos(a) * p.wind).toFloat(), if (p.from == null) 0f else 1f) }
        if (s.isNotEmpty()) for (j in 0 until h) for (i in 0 until w) { val x = ox + i * cell; val z = oz + j * cell; var a = 0f; var t = 0f; var b = 0f; var uu = 0f; var vv = 0f; for (q in s) { val d = (x - q[0]) * (x - q[0]) + (z - q[1]) * (z - q[1]); val k = 1f / (d + 30f); val kt = k * k; a += kt; t += q[2] * kt; val kw = k * kotlin.math.sqrt(k) * q[5]; b += kw; uu += q[3] * kw; vv += q[4] * kw }; val c = j * w + i; temp[c] = t / a; if (b > 0f) { u[c] = uu / b; v[c] = vv / b } }
        // Showers are small: a gauge speaks for a few kilometres only.
        if (m.rain.any { it.hour > 0 }) { val g = m.rain.map { floatArrayOf(l.x(it.lon), l.z(it.lat), it.hour.toFloat()) }; val up = FloatArray(fw * fh); val lo = FloatArray(fw * fh); for (q in g) { val ci = ((q[0] - ox) / fine).toInt(); val cj = ((q[1] - oz) / fine).toInt(); for (j in max(0, cj - 7)..min(fh - 1, cj + 7)) for (i in max(0, ci - 7)..min(fw - 1, ci + 7)) { val dx = ox + i * fine - q[0]; val dz = oz + j * fine - q[1]; val k = exp(-(dx * dx + dz * dz) / 34f); up[j * fw + i] += q[2] * k; lo[j * fw + i] += k } }; for (c in wet.indices) if (lo[c] > .002f) wet[c] = up[c] / lo[c] * min(1f, lo[c] * 6f) }
    }
    private fun read(a: FloatArray, w: Int, h: Int, cell: Float, x: Float, z: Float): Float { val fx = ((x - ox) / cell).coerceIn(0f, w - 1.001f); val fz = ((z - oz) / cell).coerceIn(0f, h - 1.001f); val i = fx.toInt(); val j = fz.toInt(); val p = fx - i; val q = fz - j; return (a[j * w + i] * (1 - p) + a[j * w + i + 1] * p) * (1 - q) + (a[(j + 1) * w + i] * (1 - p) + a[(j + 1) * w + i + 1] * p) * q }
    fun sea(x: Float, z: Float) = read(temp, w, h, cell, x, z); fun rain(x: Float, z: Float) = read(wet, fw, fh, fine, x, z); fun east(x: Float, z: Float) = read(u, w, h, cell, x, z); fun south(x: Float, z: Float) = read(v, w, h, cell, x, z)
    companion object { const val LAPSE = 5.6 }
}

/** What the island can show. */
enum class Layer(val label: String, /** What the page is called while it shows this. */ val title: String) { TEMP("溫度", "全臺溫度"), RAIN("雨", "降雨雷達"), WIND("風", "全臺風向"), DEEP("地底", "板塊和斷層"), WAVE("震波", "震波"), SNOW("雪", "哪裡會下雪"); companion object { /** What the air does, on the radar; what the ground does, on the page of earthquakes. */ val sky = listOf(RAIN, TEMP, SNOW, WIND); val ground = listOf(DEEP, WAVE) } }

/** A wave set free at [t] (the stage's own clock); it runs [FAST] times as quick as a real one. */
class Wave(val x: Float, val z: Float, val t: Float, val strong: Float = 1.25f) { companion object { const val FAST = 9f; const val S = 3.55f; const val P = 6.1f } }

/** The eye that goes round the island, and the finger that turns it. */
class Orbit {
    private val views = arrayOf(floatArrayOf(.36f, .70f, .97f, 0f), floatArrayOf(-.22f, .80f, 1f, 6f), floatArrayOf(.10f, .98f, 1f, 0f), floatArrayOf(.46f, .42f, 1.22f, -56f), floatArrayOf(0f, 1.12f, 1.02f, 0f), floatArrayOf(-.10f, .78f, .97f, 0f))
    private val now = floatArrayOf(-.55f, .72f, 1f, 0f); var spin = 0f; var tilt = 0f; var zoom = 1f; private var vx = 0f; private val aim = floatArrayOf(6f, 8f); @Volatile var held = false; var seen = 0f; val mix = FloatArray(6); val shift = FloatArray(2)
    /** The ground cut open: how far, 0…1, and the eye that goes with it. */ var cut: Cut? = null; var open = 0f; /** The eye goes straight over the island, as a map is seen. */ var above = false; private var over = 0f; private var goal: Cut? = null; private fun facing(c: Cut) = if (c.ns) PI.toFloat() / 2 - .16f else -.16f
    val matrix = FloatArray(16); var pixel = 1f; private val a = FloatArray(16); private val b = FloatArray(16)
    /** The island is held by the finger: what lies in front goes the way the finger goes. */
    fun drag(dx: Float, dy: Float) { spin -= dx * TURNS; tilt = (tilt + dy * .0035f).coerceIn(-.75f, .65f); vx = vx * .5f + dx * .5f }
    fun fling(speed: Float) { vx = speed }
    /** [left], [down]: how far the middle of the picture moves aside for the words, −1…1. */
    fun update(dt: Float, t: Float, layer: Layer, w: Int, h: Int, left: Float, down: Float, still: Boolean) {
        val g = views[layer.ordinal]; val k = if (still || seen == 0f) 1f else 1f - exp(-dt * 3.2f); if ((seen > 0f || still) && (cut == null || layer != Layer.DEEP)) for (i in 0..3) now[i] += (g[i] - now[i]) * k; for (i in 0..5) mix[i] += ((if (i == layer.ordinal) 1f else 0f) - mix[i]) * (if (still) 1f else 1f - exp(-dt * 4.5f)); seen += dt
        // The eye goes round to the face of the cut in one sweep, the shorter way.
        if (cut?.ns != goal?.ns) { val turn = now[0] + spin; val c = cut; val near = if (c == null) g[0] else facing(c); now[0] = near + Math.IEEEremainder((turn - near).toDouble(), 2 * PI).toFloat(); spin = 0f; tilt = 0f; vx = 0f; zoom = 1f; if (c != null) open = 0f }; goal = cut
        val c = cut.takeIf { layer == Layer.DEEP }; if (c != null && seen > 0f) { val e = if (still) 1f else 1f - exp(-dt * 1.9f); now[0] += (facing(c) - now[0]) * e; now[1] += (.13f - now[1]) * e; now[2] += ((if (c.deep > 120f) .64f else .56f) * (if (w > h * 1.05f) 1.22f else 1f) - now[2]) * e; now[3] += (-.62f * c.deep - now[3]) * e; aim[0] += (c.x - aim[0]) * e; aim[1] += (c.z - aim[1]) * e } else { aim[0] += (6f + 20f * mix[3] - aim[0]) * k; aim[1] += (8f + 10f * mix[3] - aim[1]) * k }
        open = if (still) (if (c != null) 1f else 0f) else (open + dt * (if (c != null) .55f else -1.4f)).coerceIn(0f, 1f)
        if (!held) { spin -= vx * TURNS * dt * 60f; vx *= exp(-dt * 3.4f) }; shift[0] += (left - shift[0]) * k; shift[1] += (down - shift[1]) * k
        val enter = if (still) 1f else ramp(0f, 1f, seen / 2.6f); val yaw = (1f - over) * (now[0] * (if (w < h * 1.05f) 1f - .7f * mix[0] else 1f) + spin + (if (still) 0f else .05f * sin(t * .23f))); over += ((if (above) 1f else 0f) - over) * (if (still) 1f else 1f - exp(-dt * 6f)); val pitch = (now[1] + tilt).coerceIn(.06f, 1.45f).let { it + (1.42f - it) * over }; val fov = .52f; val asp = w / h.toFloat(); val tan = kotlin.math.tan(fov / 2f)
        val wide = asp > 1.05f; val fit = if (wide) max(207f, 190f / .62f / asp) / tan else max(232f / tan / .74f, 150f / tan / asp / (if (layer == Layer.DEEP) .74f else .92f)); val dist = fit * now[2] * (1f - .38f * (1f - enter)) / zoom
        val tx = aim[0]; val ty = now[3]; val tz = aim[1]; look(b, tx + sin(yaw) * cos(pitch) * dist, ty + sin(pitch) * dist, tz + cos(yaw) * cos(pitch) * dist, tx, ty, tz); lens(a, fov, asp, 30f, 4000f); mul(matrix, a, b); pixel = h / 2f / tan * .92f * .92f }
    /** Where a point of the world is on the picture, 0…1 from the top left; the third is how far away. */
    fun at(x: Float, y: Float, z: Float, out: FloatArray, m: FloatArray = matrix, s: FloatArray = shift) { val w = m[3] * x + m[7] * y + m[11] * z + m[15]; out[0] = ((m[0] * x + m[4] * y + m[8] * z + m[12]) / w + s[0]) * .5f + .5f; out[1] = .5f - ((m[1] * x + m[5] * y + m[9] * z + m[13]) / w + s[1]) * .5f; out[2] = w }
    companion object { /** Radians for one dp, so that the near shore keeps under the finger. */ private const val TURNS = .0075f
        fun ramp(a: Float, b: Float, x: Float): Float { val q = ((x - a) / (b - a)).coerceIn(0f, 1f); return q * q * (3 - 2 * q) }
        fun mul(o: FloatArray, a: FloatArray, b: FloatArray) { for (c in 0..3) for (r in 0..3) o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3] }
        fun lens(o: FloatArray, fov: Float, asp: Float, n: Float, f: Float) { val t = 1f / kotlin.math.tan(fov / 2f); o.fill(0f); o[0] = t / asp; o[5] = t; o[10] = (f + n) / (n - f); o[11] = -1f; o[14] = 2 * f * n / (n - f) }
        fun look(o: FloatArray, ex: Float, ey: Float, ez: Float, cx: Float, cy: Float, cz: Float) { var zx = ex - cx; var zy = ey - cy; var zz = ez - cz; var l = kotlin.math.sqrt(zx * zx + zy * zy + zz * zz); zx /= l; zy /= l; zz /= l; var rx = zz; var rz = -zx; l = hypot(rx, rz); rx /= l; rz /= l; val ux = zy * rz; val uy = zz * rx - zx * rz; val uz = -zy * rx
            o[0] = rx; o[1] = ux; o[2] = zx; o[3] = 0f; o[4] = 0f; o[5] = uy; o[6] = zy; o[7] = 0f; o[8] = rz; o[9] = uz; o[10] = zz; o[11] = 0f; o[12] = -(rx * ex + rz * ez); o[13] = -(ux * ex + uy * ey + uz * ez); o[14] = -(zx * ex + zy * ey + zz * ez); o[15] = 1f }
        /** The ground under a finger: [px], [py] 0…1 on the picture. Null: beside the island. */
        fun ground(l: Island, m: FloatArray, s: FloatArray, px: Float, py: Float, w: Float, h: Float): FloatArray? { val o = FloatArray(3); val c = Orbit(); var best = 1e9f; var hx = 0f; var hz = 0f; fun near(x: Float, z: Float): Float { c.at(x, l.height(x, z) * Island.EX, z, o, m, s); return ((o[0] - px) * w).pow(2) + ((o[1] - py) * h).pow(2) }
            for (j in 0 until 46) for (i in 0 until 40) { val x = -190f + i * 10; val z = -230f + j * 10; val d = near(x, z); if (d < best) { best = d; hx = x; hz = z } }; if (best > (w * .16f).pow(2)) return null; var q = 5f; while (q > .3f) { for (e in 0..3) { val x = hx + (if (e == 0) q else if (e == 1) -q else 0f); val z = hz + (if (e == 2) q else if (e == 3) -q else 0f); val d = near(x, z); if (d < best) { best = d; hx = x; hz = z } }; q /= 2f }; return floatArrayOf(hx, hz) } }
}
internal val TURN = (2 * PI).toFloat()
