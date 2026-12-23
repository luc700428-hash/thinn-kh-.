package io.atmos.weather.comfort.rain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Rain at one place, now and over the next two hours, worked out from what is measured: the
 * CWA radar mosaic (every ten minutes) and Taiwan's rain gauges.
 *
 * 1. [motion]: how the echoes move. Three pairs of pictures are laid over each other at every
 *    shift up to about 100 km/h; each point of a net takes the shift that fits best round it.
 * 2. [upstream]: the air that will be over a place in L minutes is followed back to where it is now.
 * 3. [features]: what radar and gauges say there: how strong, how much of the surroundings, growing
 *    or fading, whether the gauges under this rain really got wet (an echo high up often never
 *    reaches the ground) and whether it rains without an echo (drizzle under the beam).
 * 4. A small net turns that into a chance. It was fitted on every gauge in Taiwan over fifteen days
 *    of December 2026 (3.0 million cases) and checked on days it had not seen: a chance of 70 %
 *    came true in about 70 % of the cases.
 *
 * Until 26.1.004 the app took "raining now" from a worldwide forecast model, and a dry gauge next
 * door did not change that. Compared at the same places and times, that was right in 51 % of the
 * cases it said so; this in 77 %.
 */
object RainNowcast {
    /** 118–124° E, 20.5–26.5° N, one cell per 0.0125°; row 0 is the south. */
    const val W = 480
    const val H = 480
    const val WEST = 118.0
    const val SOUTH = 20.5
    const val CELL = .0125
    private const val STEP = 12
    private const val NX = W / STEP
    private const val NY = H / STEP
    private const val KX = 1.27f
    private const val KY = 1.382f
    private const val S = 7
    private const val SN = 2 * S + 1
    private const val R = 8
    /** No echo. */
    const val NONE: Byte = -127
    const val FEATURES = 24

    /** A gauge in cells, and what it measured (mm). */
    class Gauge(val x: Float, val y: Float, val tenMinutes: Float, val hour: Float)
    /** The shift per ten minutes, in cells, on a net over the whole picture. */
    class Motion(val vx: FloatArray, val vy: FloatArray, val moving: Boolean)

    /** WGS84 to the radar's own grid (TWD67). */
    fun cellX(lon: Double) = ((lon - .0084 - WEST) / CELL).toFloat()
    fun cellY(lat: Double) = ((lat + .0017 - SOUTH) / CELL).toFloat()
    fun covers(lat: Double, lon: Double) = lat in 21.0..26.3 && lon in 118.2..123.6

    private fun strength(q: Byte): Float { val d = (q - 5) / 30f; return if (d <= 0f) 0f else min(d, 1.3f) }

    /** [frames]: newest first, ten minutes apart, at least two. */
    fun motion(frames: List<ByteArray>, check: () -> Unit = {}): Motion {
        val w = W / 2; val h = H / 2; val pairs = min(frames.size - 1, 3); val weight = floatArrayOf(1f, .8f, .7f)
        val half = frames.take(4).map { f ->
            FloatArray(w * h) { i -> val x = i % w * 2; val y = i / w * 2; val o = y * W + x
                .25f * (strength(f[o]) + strength(f[o + 1]) + strength(f[o + W]) + strength(f[o + W + 1])) }
        }
        val diff = FloatArray(NX * NY * SN * SN); val mass = FloatArray(NX * NY * SN * SN)
        val allDiff = DoubleArray(SN * SN); val allMass = DoubleArray(SN * SN)
        val si = FloatArray((w + 1) * (h + 1)); val sj = FloatArray((w + 1) * (h + 1))
        for (p in 0 until pairs) for (dy in -S..S) for (dx in -S..S) {
            if (dx == -S) check()
            val a = half[p + 1]; val b = half[p]; val s = (dy + S) * SN + dx + S
            for (y in 0 until h) {
                val qy = y + dy; var ri = 0f; var rj = 0f; val up = y * (w + 1); val row = up + w + 1; si[row] = 0f; sj[row] = 0f
                for (x in 0 until w) {
                    val qx = x + dx
                    if (qy in 0 until h && qx in 0 until w) { val f = a[y * w + x]; val g = b[qy * w + qx]; ri += abs(f - g); rj += if (f > g) f else g }
                    si[row + x + 1] = si[up + x + 1] + ri; sj[row + x + 1] = sj[up + x + 1] + rj
                }
            }
            val k = weight[p]; val last = h * (w + 1) + w
            allDiff[s] += (k * si[last]).toDouble(); allMass[s] += (k * sj[last]).toDouble()
            for (j in 0 until NY) for (i in 0 until NX) {
                val cx = (i * STEP + STEP / 2) / 2; val cy = (j * STEP + STEP / 2) / 2
                val x0 = max(0, cx - R); val x1 = min(w, cx + R + 1); val y0 = max(0, cy - R) * (w + 1); val y1 = min(h, cy + R + 1) * (w + 1)
                val o = (j * NX + i) * SN * SN + s
                diff[o] += k * (si[y1 + x1] - si[y0 + x1] - si[y1 + x0] + si[y0 + x0])
                mass[o] += k * (sj[y1 + x1] - sj[y0 + x1] - sj[y1 + x0] + sj[y0 + x0])
            }
        }
        val vx = FloatArray(NX * NY); val vy = FloatArray(NX * NY)
        if (allMass[S * SN + S] < 20.0) return Motion(vx, vy, false)
        // The motion of the whole picture first.
        fun whole(x: Int, y: Int): Double { val s = (y + S) * SN + x + S; return if (allMass[s] > 1) allDiff[s] / allMass[s] else 1.0 }
        var best = 1e9; var gx = 0; var gy = 0
        for (dy in -S..S) for (dx in -S..S) { val s = (dy + S) * SN + dx + S; val c = (if (allMass[s] > 1) allDiff[s] / allMass[s] else 1e8) + .0015 * (dx * dx + dy * dy); if (c < best) { best = c; gx = dx; gy = dy } }
        fun part(a: Double, b: Double, c: Double): Double { val k = a - 2 * b + c; return if (k > 1e-6) ((a - c) / (2 * k)).coerceIn(-.5, .5) else 0.0 }
        val sx = if (abs(gx) < S) part(whole(gx - 1, gy), whole(gx, gy), whole(gx + 1, gy)) else 0.0
        val sy = if (abs(gy) < S) part(whole(gx, gy - 1), whole(gx, gy), whole(gx, gy + 1)) else 0.0
        val gwx = (2 * (gx + sx)).toFloat(); val gwy = (2 * (gy + sy)).toFloat()
        // Then each point by itself, not far from the whole.
        val tx = FloatArray(NX * NY); val ty = FloatArray(NX * NY); val sure = FloatArray(NX * NY)
        for (k in 0 until NX * NY) {
            val at = k * SN * SN
            fun cost(x: Int, y: Int): Float { val s = at + (y + S) * SN + x + S; return if (mass[s] > .5f) diff[s] / mass[s] else 1f }
            var bc = 1e9f; var bx = 0; var by = 0; var sum = 0.0
            for (dy in -S..S) for (dx in -S..S) { val c0 = cost(dx, dy); sum += c0; val ex = (dx - (gx + sx)).toFloat(); val ey = (dy - (gy + sy)).toFloat(); val c = c0 + .0015f * (ex * ex + ey * ey); if (c < bc) { bc = c; bx = dx; by = dy } }
            fun sub(a: Float, b: Float, c: Float): Float { val q = a - 2 * b + c; return if (q > 1e-5f) ((a - c) / (2 * q)).coerceIn(-.5f, .5f) else 0f }
            val fx = if (abs(bx) < S) sub(cost(bx - 1, by), cost(bx, by), cost(bx + 1, by)) else 0f
            val fy = if (abs(by) < S) sub(cost(bx, by - 1), cost(bx, by), cost(bx, by + 1)) else 0f
            val active = mass[at + S * SN + S]
            sure[k] = active / (active + 25f) * max(0f, (sum / (SN * SN) - cost(bx, by)).toFloat())
            tx[k] = 2 * (bx + fx); ty[k] = 2 * (by + fy)
        }
        // One field out of all: each point listens to its neighbours as far as they are sure.
        for (j in 0 until NY) for (i in 0 until NX) {
            var sw = .012; var ax = .012 * gwx; var ay = .012 * gwy
            for (q in -4..4) for (p in -4..4) { val x = i + p; val y = j + q; if (x < 0 || y < 0 || x >= NX || y >= NY) continue
                val e = exp(-(p * p + q * q) * (STEP * STEP).toDouble() / 242.0) * sure[y * NX + x]; sw += e; ax += e * tx[y * NX + x]; ay += e * ty[y * NX + x] }
            vx[j * NX + i] = (ax / sw).toFloat(); vy[j * NX + i] = (ay / sw).toFloat()
        }
        return Motion(vx, vy, true)
    }

    private fun shift(v: FloatArray, x: Float, y: Float): Float {
        val gx = ((x - STEP / 2f) / STEP).coerceIn(0f, NX - 1.001f); val gy = ((y - STEP / 2f) / STEP).coerceIn(0f, NY - 1.001f)
        val a = gx.toInt(); val b = gy.toInt(); val p = gx - a; val q = gy - b; val o = b * NX + a
        return (v[o] * (1 - p) + v[o + 1] * p) * (1 - q) + (v[o + NX] * (1 - p) + v[o + NX + 1] * p) * q
    }

    /** Where the air that will be over (x, y) in [minutes] is now. */
    fun upstream(m: Motion, x0: Float, y0: Float, minutes: Float, out: FloatArray) {
        var x = x0; var y = y0; var left = minutes
        while (left > 0f) { val d = min(left, 5f); val u = shift(m.vx, x, y); val v = shift(m.vy, x, y); val mx = x - u * d / 20; val my = y - v * d / 20
            x -= shift(m.vx, mx, my) * d / 10; y -= shift(m.vy, mx, my) * d / 10; left -= d }
        out[0] = x; out[1] = y
    }

    /** Round (x, y) within [r] km: mean strength, and the share of cells from 12, 18, 24 and 32 dBZ. */
    private fun disc(f: ByteArray, x: Float, y: Float, r: Float, out: FloatArray) {
        val rx = (r / KX).toInt() + 1; val ry = (r / KY).toInt() + 1; val cx = floor(x + .5f).toInt(); val cy = floor(y + .5f).toInt()
        var n = 0f; var m = 0f; var a = 0f; var b = 0f; var c = 0f; var d = 0f
        for (j in cy - ry..cy + ry) for (i in cx - rx..cx + rx) { val ex = (i - x) * KX; val ey = (j - y) * KY; if (ex * ex + ey * ey > r * r || i < 0 || j < 0 || i >= W || j >= H) continue
            val q = f[j * W + i]; n++; m += strength(q); if (q >= 12) a++; if (q >= 18) b++; if (q >= 24) c++; if (q >= 32) d++ }
        if (n < 1f) { out.fill(0f); return }
        out[0] = m / n; out[1] = a / n; out[2] = b / n; out[3] = c / n; out[4] = d / n
    }

    /** Whether each gauge stands under an echo; the same for every place, so worked out once. */
    fun underEcho(frame: ByteArray, gauges: List<Gauge>): BooleanArray { val d = FloatArray(5); return BooleanArray(gauges.size) { g -> disc(frame, gauges[g].x, gauges[g].y, 2.6f, d); d[2] >= .34f } }

    /** Everything known about (x, y) in [minutes] after the newest picture. */
    fun features(frames: List<ByteArray>, m: Motion, gauges: List<Gauge>, echo: BooleanArray, x: Float, y: Float, minutes: FloatArray): Array<FloatArray> {
        fun w(d2: Float, s: Float) = exp(-d2 / (2 * s * s))
        var e1 = 0.0; var e0 = 0.0; var w1 = 0.0; var w0 = 0.0; var q1 = 0.0; var qe = 0.0; var q0 = 0.0; var qd = 0.0
        var aw = .2; var am = 0.0; var am6 = 0.0; var a1 = .2; var a1n = 0.0; var a16 = 0.0; var ew = .25; var en = 0.0; var hn = 0.0
        for (g in gauges.indices) { val q = gauges[g]; val dx = (q.x - x) * KX; val dy = (q.y - y) * KY; val d2 = dx * dx + dy * dy; if (d2 < .36f || d2 > 8100f) continue
            val wetHour = q.hour >= .5f; val wetNow = q.tenMinutes >= .5f; val k = w(d2, 28f)
            if (echo[g]) { w1 += k; if (wetHour) e1 += k } else { w0 += k; if (wetHour) e0 += k }
            if (d2 <= 1600f) { val c = w(d2, 10f); if (echo[g]) { q1 += c; if (wetHour) qe += c } else { q0 += c; if (wetHour) qd += c } }
            if (d2 < 900f) { val c = w(d2, 5f); ew += c; if (wetNow) en += c; if (wetHour) hn += c }
            if (d2 <= 400f) { val c = w(d2, 5f); aw += c; am += c * min(q.tenMinutes, 6f); am6 += c * min(q.hour, 20f); val v = w(d2, 2.2f); a1 += v; if (wetNow) a1n += v; if (wetHour) a16 += v } }
        // How often an echo here really wets the ground, and how often it rains without one.
        val eff = (e1 + 1.2) / (w1 + 3.0); val dry = (e0 + .06) / (w0 + 2.0); val eff2 = (qe + 1.5 * eff) / (q1 + 1.5); val dry2 = (qd + 1.5 * dry) / (q0 + 1.5)
        val here = FloatArray(5); disc(frames[0], x, y, 3f, here); val u = FloatArray(2); val p = FloatArray(2); val a = FloatArray(5); val c = FloatArray(5); val b = FloatArray(5); val t = FloatArray(5)
        return Array(minutes.size) { l -> val lead = minutes[l]; upstream(m, x, y, lead, u); val ux = u[0]; val uy = u[1]; disc(frames[0], ux, uy, 2.2f + .085f * lead, a); disc(frames[0], ux, uy, 2f, c); val r = 2.2f + .085f * lead
            if (frames.size > 2) { upstream(m, ux, uy, 20f, p); disc(frames[2], p[0], p[1], r, b) } else a.copyInto(b)
            val sg = 3.5f + .05f * lead; var lw = .25; var ln = 0.0
            for (g in gauges) { val ex = (g.x - x) * KX; val ey = (g.y - y) * KY; if (ex * ex + ey * ey < .36f) continue; val dx = (g.x - ux) * KX; val dy = (g.y - uy) * KY; val d2 = dx * dx + dy * dy; if (d2 < 16 * sg * sg) { val k = w(d2, sg); lw += k; if (g.tenMinutes >= .5f) ln += k } }
            var z = a[0]; var f = a[2]; var qx = ux; var qy = uy; var n = 1
            for (k in 1 until min(frames.size, 4)) { upstream(m, qx, qy, 10f, p); qx = p[0]; qy = p[1]; disc(frames[k], qx, qy, r, t); z += t[0]; f += t[2]; n++ }
            floatArrayOf(a[0], a[1], a[2], a[3], a[4], c[0], a[0] - b[0], (ln / lw).toFloat(), (en / ew).toFloat(), (hn / ew).toFloat(), eff.toFloat(), dry.toFloat(), c[2], lead,
                eff2.toFloat(), dry2.toFloat(), (am / aw).toFloat(), (am6 / aw).toFloat(), (a1n / a1).toFloat(), (a16 / a1).toFloat(), z / n, f / n, here[0], here[2]) }
    }

    /** The features as the net wants them: roots and odds, so small differences near nothing count. */
    internal fun shape(v: FloatArray): DoubleArray {
        fun root(x: Float): Double { return sqrt(max(0f, x)).toDouble() }; fun odds(x: Float, lo: Double, hi: Double): Double { val p = x.toDouble().coerceIn(lo, hi); return ln(p / (1 - p)) }
        return doubleArrayOf(root(v[0]), v[1].toDouble(), v[2].toDouble(), v[3].toDouble(), v[4].toDouble(), root(v[5]), v[6].toDouble(), root(v[7]), root(v[8]), root(v[9]), odds(v[10], .02, .98), odds(v[11], .005, .9), v[12].toDouble(),
            odds(v[14], .02, .98), odds(v[15], .005, .9), ln1p(3.0 * v[16]), ln1p(v[17].toDouble()), root(v[18]), root(v[19]), root(v[20]), v[21].toDouble(), root(v[22]), v[23].toDouble(), min(v[13], 120f) / 60.0)
    }

    /** A net of two small layers. */
    internal class Net(private val take: IntArray, private val mean: DoubleArray, private val scale: DoubleArray, private val a: Array<DoubleArray>, private val b: Array<DoubleArray>, private val c: DoubleArray, private val ab: DoubleArray, private val bb: DoubleArray, private val cb: Double) {
        fun chance(f: DoubleArray): Double { val x = DoubleArray(take.size) { (f[take[it]] - mean[it]) / scale[it] }
            val h = DoubleArray(ab.size) { j -> var s = ab[j]; for (i in x.indices) s += x[i] * a[i][j]; tanh(s) }
            val g = DoubleArray(bb.size) { j -> var s = bb[j]; for (i in h.indices) s += h[i] * b[i][j]; tanh(s) }
            var s = cb; for (i in g.indices) s += g[i] * c[i]; return 1 / (1 + exp(-s)) }
        companion object { /** Numbers in one line: sizes, means, scales, weights row by row, biases. */
            fun read(text: String): Net { val n = text.split(' ').map { it.toDouble() }; var i = 0; fun next(): Double { return n[i++] }; val inputs = next().toInt(); val one = next().toInt(); val two = next().toInt(); val take = IntArray(inputs) { next().toInt() }; val mean = DoubleArray(inputs) { next() }; val scale = DoubleArray(inputs) { next() }
                val a = Array(inputs) { DoubleArray(one) { next() } }; val b = Array(one) { DoubleArray(two) { next() } }; val c = DoubleArray(two) { next() }; val ab = DoubleArray(one) { next() }; val bb = DoubleArray(two) { next() }; val cb = next(); require(i == n.size); return Net(take, mean, scale, a, b, c, ab, bb, cb) } } }
    private val full by lazy { Net.read(RainNets.FULL) }
    private val radarOnly by lazy { Net.read(RainNets.RADAR) }

    /**
     * The chance of rain at (x, y) for each of [minutes] after the newest picture. A strong echo
     * overhead counts even where the gauges have not tipped yet: that is how a thunderstorm begins.
     */
    fun chances(frames: List<ByteArray>, m: Motion, gauges: List<Gauge>, x: Float, y: Float, minutes: FloatArray, seen: Array<FloatArray>? = null): DoubleArray {
        val use = gauges.size >= 40; val f = seen ?: features(frames, m, gauges, underEcho(frames[0], gauges), x, y, minutes); val net = if (use) full else radarOnly
        return DoubleArray(minutes.size) { l -> max(net.chance(shape(f[l])), storm(f[l][5] * 30.0 + 5.0, minutes[l].toDouble())) }
    }
    internal fun storm(dbz: Double, lead: Double): Double { val k = doubleArrayOf(29.0, 34.0, 38.0, 45.0); val v = doubleArrayOf(0.0, .6, .7, .88); val p = if (dbz <= k[0]) 0.0 else if (dbz >= k[3]) v[3] else { val i = (0..2).first { dbz < k[it + 1] }; v[i] + (v[i + 1] - v[i]) * (dbz - k[i]) / (k[i + 1] - k[i]) }; return p * exp(-(lead - 10).coerceAtLeast(0.0) / 70) }

    /**
     * Further ahead the radar knows less and the forecast helps: how much each counts, from the same
     * fifteen days. [mm]: what the 15-minute forecast expects then. Up to twenty minutes only what is measured.
     */
    fun withForecast(chance: Double, minutes: Double, mm: Double?): Double { if (mm == null || minutes <= 20) return chance; val k = ((minutes - 20) / 100).coerceIn(0.0, 1.0); val p = chance.coerceIn(.002, .998); val z = (1 - .26 * k) * ln(p / (1 - p)) + (.6 + 1.9 * k) * sqrt(mm.coerceIn(0.0, 6.0)) * (if (k < .2) k / .2 else 1.0) - .94 * k; return 1 / (1 + exp(-z)) }

    /** mm an hour, for rain that does fall under this echo; the usual amount the gauges measured for it. */
    fun intensity(f: FloatArray): Double { val dbz = max(f[0], f[5] * .8f) * 30.0 + 5.0; val k = doubleArrayOf(5.0, 12.0, 16.0, 20.0, 26.0, 33.0, 40.0, 47.0); val v = doubleArrayOf(.5, .8, 1.3, 1.8, 2.8, 5.5, 16.0, 45.0); val radar = if (dbz <= k[0]) v[0] else if (dbz >= k[7]) v[7] else { val i = (0..6).first { dbz < k[it + 1] }; v[i] + (v[i + 1] - v[i]) * (dbz - k[i]) / (k[i + 1] - k[i]) }; return max(radar, f[16] * 6.0 * (if (f[13] <= 20f) 1.0 else 0.0)) }
}
