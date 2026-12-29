package io.atmos.weather.isle

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** The two plates that meet under Taiwan. */
enum class Plate(val label: String) { SEA("菲律賓海板塊"), EURASIA("歐亞板塊") }

/** The upper face of a plate going down: its depth in kilometres on a net of degrees (Slab2, USGS). */
class Slab(val plate: Plate, private val x0: Double, private val y0: Double, private val step: Double, private val nx: Int, private val ny: Int, private val d: FloatArray) {
    /** Null where the plate has not gone down, or nobody knows. */
    fun depth(lat: Double, lon: Double): Float? { val fx = (lon - x0) / step; val fy = (lat - y0) / step; val i = kotlin.math.floor(fx).toInt(); val j = kotlin.math.floor(fy).toInt(); if (i < 0 || j < 0 || i >= nx - 1 || j >= ny - 1) return null; val p = (fx - i).toFloat(); val q = (fy - j).toFloat(); val k = j * nx + i
        val v = (d[k] * (1 - p) + d[k + 1] * p) * (1 - q) + (d[k + nx] * (1 - p) + d[k + nx + 1] * p) * q; return if (v.isFinite()) v else null }
}
/** One fault: how steep ([dip], degrees), down to where ([deep], km; 0: only its line on the ground is known) and to which side ([side], degrees from north). */
class Fault(val name: String, val dip: Double, val deep: Double, val side: Double, val trace: List<Pair<Double, Double>>)

/** Where the ground is cut open: along a line north–south ([ns]) or west–east, through [x], [z] (kilometres on the stage). */
data class Cut(val ns: Boolean, val x: Float, val z: Float, /** Down to so many kilometres. */ val deep: Float = 100f) {
    /** The way the front piece goes. */ val nx get() = if (ns) 1f else 0f; val nz get() = if (ns) 0f else 1f; val d get() = if (ns) x else z
    /** Along the cut, from left to right as one looks at it. */ fun x(u: Float) = if (ns) x else u; fun z(u: Float) = if (ns) -u else z; val middle get() = if (ns) -z else x
    fun off(px: Float, pz: Float) = px * nx + pz * nz - d
}

/** What lies under Taiwan: two plates, the known faults, and where an earthquake stands among them. */
class Underground(text: String) {
    val slabs = ArrayList<Slab>(); val faults = ArrayList<Fault>()
    init { val l = text.lines(); var i = 0; while (i < l.size) { val w = l[i++].split(' '); if (w[0] == "S") { val nx = w[5].toInt(); val ny = w[6].toInt(); val d = FloatArray(nx * ny); for (j in 0 until ny) l[i++].split(' ').forEachIndexed { k, v -> d[j * nx + k] = if (v == "-") Float.NaN else v.toInt() / 10f }; slabs += Slab(if (w[1] == "ryukyu") Plate.SEA else Plate.EURASIA, w[2].toDouble(), w[3].toDouble(), w[4].toDouble(), nx, ny, d) }
        else if (w[0] == "F") faults += Fault(w[1], w[2].toDouble(), w[3].toDouble(), w[4].toDouble(), w.drop(5).map { p -> p.split(',').let { it[1].toDouble() to it[0].toDouble() } }) } }
    fun slab(p: Plate) = slabs.first { it.plate == p }

    /** Points on the stage: x, depth (km, down), z, and of what: 0, 1 the plates, 2 a fault; a number along it 0…1; one by chance. */
    class Cloud(val at: FloatArray, val of: FloatArray, /** Which fault, −1 for a plate. */ val who: IntArray) { val count get() = who.size }
    fun cloud(l: Island): Cloud { val at = ArrayList<Float>(90_000); val of = ArrayList<Float>(90_000); val who = ArrayList<Int>(30_000); val r = Chance(41)
        fun add(x: Float, d: Float, z: Float, kind: Float, along: Float, n: Int) { at += x; at += d; at += z; of += kind; of += along; of += r.next(); who += n }
        for ((k, s) in slabs.withIndex()) { var z = -290f; var row = 0; while (z < 330f) { var x = -180f + (row % 2) * 1.6f; while (x < 260f) { s.depth(l.lat(z), l.lon(x))?.let { if (it in 1f..DEEPEST) add(x, it, z, k.toFloat(), it / DEEPEST, -1) }; x += 3.2f }; z += 2.8f; row++ } }
        faults.forEachIndexed { n, f -> val a = Math.toRadians(f.side); val run = if (f.dip >= 88) 0.0 else 1 / tan(Math.toRadians(f.dip)); val down = f.deep / sin(Math.toRadians(f.dip)); val rows = ceil(down / 1.3).toInt()
            for (q in 0 until f.trace.size - 1) { val x0 = l.x(f.trace[q].second); val z0 = l.z(f.trace[q].first); val x1 = l.x(f.trace[q + 1].second); val z1 = l.z(f.trace[q + 1].first); val m = max(1, ceil(hypot(x1 - x0, z1 - z0) / 1.1f).toInt()); for (i in 0 until m) for (j in 0..rows) { val t = i / m.toFloat(); val d = if (rows == 0) 0f else (f.deep * j / rows).toFloat(); add(x0 + (x1 - x0) * t + (sin(a) * run * d).toFloat(), d, z0 + (z1 - z0) * t - (cos(a) * run * d).toFloat(), 2f, if (rows == 0) 0f else j / rows.toFloat(), n) } } }
        return Cloud(at.toFloatArray(), of.toFloatArray(), who.toIntArray()) }

    /** Which plate lies on top beside the place where one goes down under the other: along the 縱谷 the two meet on land. */
    private fun above(lat: Double, lon: Double): Plate { val seam = when { lat < 22.7 -> 121.07; lat < 23.5 -> 121.07 + (lat - 22.7) / .8 * .30; lat < 24.0 -> 121.37 + (lat - 23.5) / .5 * .24; else -> 121.61 + (lat - 24.0) * .45 }; return if (lon > seam) Plate.SEA else Plate.EURASIA }

    /** Every kilometre and a half along a cut. */ private fun steps(c: Cut) = (2 * HALF / STEP).toInt()
    private fun tops(l: Island, c: Cut) = slabs.map { s -> FloatArray(steps(c) + 1) { i -> val u = c.middle - HALF + i * STEP; s.depth(l.lat(c.z(u)), l.lon(c.x(u))) ?: Float.NaN } }
    /** Which plate is on top at each place: above one that goes down lies the other; before the trench it is still the one that will. */
    private fun owners(l: Island, c: Cut, tops: List<FloatArray>): IntArray { val n = steps(c); fun u(i: Int) = c.middle - HALF + i * STEP
        return IntArray(n + 1) { i -> var found = -1; for ((k, t) in tops.withIndex()) if (!t[i].isNaN()) found = 1 - k; if (found < 0) { val here = above(l.lat(c.z(u(i))), l.lon(c.x(u(i)))).ordinal; found = here; for ((k, t) in tops.withIndex()) { val a = t.indices.filter { !t[it].isNaN() }; if (a.isEmpty()) continue; val e = if (abs(a.first() - i) < abs(a.last() - i)) a.first() else a.last(); found = if (t[e] < 26f) (if (here == k || l.lat(c.z(u(i))) < 22.7) k else here) else 1 - k } }; found } }
    /**
     * The face of a cut as areas, not points, so that one sees at once which plate goes under which. Triangles, seven numbers
     * a corner: x, height on the stage, z; what it is ([ROCK] the depths, [PLATE] and [PLATE] + 1 a plate, [LINE] the edges);
     * how far across it 0…1; kilometres along it the way it moves ([REST]: it does not); how clearly it is drawn.
     * How thick a plate is, and how it goes on where nobody measured, is drawn for the eye.
     */
    fun section(l: Island, c: Cut, all: Cloud): FloatArray { val o = ArrayList<Float>(60_000)
        fun corner(u: Float, d: Float, y: Float, kind: Float, v: Float, s: Float, a: Float) { o += c.x(u); o += y; o += c.z(u); o += kind; o += v; o += s; o += a }
        fun deep(u: Float, d: Float, kind: Float, v: Float, s: Float, a: Float) = corner(u, d, -d * Island.DEEP, kind, v, s, a)
        fun quad(f: (Int) -> Unit) { f(0); f(1); f(2); f(2); f(1); f(3) }
        val from = c.middle - HALF; val step = STEP; val n = steps(c); fun u(i: Int) = from + i * step
        for (i in 0 until 14) quad { q -> val x = from + (i + q % 2) * (2 * HALF / 14); val d = if (q < 2) 0f else c.deep; deep(x, d, ROCK, d / DEEPEST, REST, 1f) }
        val tops = tops(l, c)
        val which = owners(l, c, tops)
        fun edge(i: Int): Float { var d = LITH; for (t in tops) if (!t[i].isNaN()) d = min(d, t[i]); return min(d, c.deep) }
        fun way(kind: Int, x: Float) = if (kind == Plate.SEA.ordinal) (if (c.ns) x else -x) else REST
        for (i in 0 until n) { val k = which[i]; val goes = tops[k].any { !it.isNaN() }; quad { q -> val m = i + q % 2; val d = if (q < 2) 0f else edge(m); val y = if (q < 2) l.height(c.x(u(m)), c.z(u(m))) * Island.EX else -d * Island.DEEP; val sinks = goes && k == Plate.EURASIA.ordinal && which.indices.any { which[it] != k }; corner(u(m), d, y, PLATE + k, d / LITH, if (sinks) u(m) else way(k, u(m)), 1f) } }
        for ((k, t) in tops.withIndex()) { val a = t.indices.filter { !t[it].isNaN() }; if (a.size < 2) continue; val down = if (t[a.last()] > t[a.first()]) 1f else -1f; val run = FloatArray(n + 1); var sum = 0f; for (m in 1..n) { if (!t[m].isNaN() && !t[m - 1].isNaN()) sum += hypot(step, t[m] - t[m - 1]); run[m] = sum }; val first = u(a.first())
            fun clear(m: Int): Float { val e = if (down > 0) a.last() else a.first(); return if (t[e] > c.deep || e == 0 || e == n) 1f else (abs(e - m) * step / 14f).coerceIn(0f, 1f) }
            for (i in 0 until n) if (!t[i].isNaN() && !t[i + 1].isNaN() && min(t[i], t[i + 1]) < c.deep) { quad { q -> val m = i + q % 2; val d = min(c.deep, t[m] + if (q < 2) 0f else THICK); deep(u(m), d, PLATE + k, ((d - t[m]) / THICK).coerceIn(0f, 1f), first + down * run[m], clear(m)) }
                quad { q -> val m = i + q % 2; val d = min(c.deep, t[m] + if (q < 2) -1.1f else 1.1f); deep(u(m), d, LINE + 1 + k, 0f, REST, clear(m)) } } }
        // Rules of depth, the ground itself, and the faults with their lean.
        var r = 25f; while (r <= c.deep + .1f) { val d = r; val a = if (r % 50f == 0f) .5f else .22f; quad { q -> deep(from + (q % 2) * 2 * HALF, d + if (q < 2) -.35f else .35f, LINE, 0f, REST, a) }; r += 25f }
        for (i in 0 until n) quad { q -> val m = i + q % 2; val y = l.height(c.x(u(m)), c.z(u(m))) * Island.EX; corner(u(m), 0f, if (q < 2) y + .7f else y - .7f, LINE + 3, 0f, REST, 1f) }
        val seen = HashMap<Int, FloatArray>(); for (i in 0 until all.count) if (all.who[i] >= 0) { val x = all.at[i * 3]; val z = all.at[i * 3 + 2]; if (abs(c.off(x, z)) < 1.2f) { val v = if (c.ns) -z else x; if (abs(v - c.middle) <= HALF) { val b = seen.getOrPut(all.who[i]) { floatArrayOf(1e9f, 0f, -1f, 0f) }; val d = all.at[i * 3 + 1]; if (d < b[0]) { b[0] = d; b[1] = v }; if (d > b[2]) { b[2] = d; b[3] = v } } } }
        for (b in seen.values) { val dx = b[3] - b[1]; val dy = b[2] - b[0]; val q0 = hypot(dx, dy); if (q0 < 2f) continue; val nx = dy / q0 * 1.1f; val ny = dx / q0 * 1.1f; val top = l.height(c.x(b[1]), c.z(b[1])) * Island.EX; quad { q -> val e = if (q % 2 == 0) 0 else 2; val s = if (q < 2) 1f else -1f; val x = b[1 + e] + nx * s; val d = b[e] - ny * s; corner(x, d, if (e == 0) top - d * Island.DEEP else -d * Island.DEEP, LINE + 4, 0f, REST, 1f) } }
        return o.toFloatArray() }
    /** The two plates seen whole, as one cloth each: the same seven numbers a corner; across it is how deep it lies. */
    fun sheets(l: Island): FloatArray { val o = ArrayList<Float>(120_000); for ((k, s) in slabs.withIndex()) { val e = 6f; var z = -290f; while (z < 330f) { var x = -180f; while (x < 260f) { val d = FloatArray(4) { q -> s.depth(l.lat(z + q / 2 * e), l.lon(x + q % 2 * e)) ?: Float.NaN }; if (d.none { it.isNaN() || it > DEEPEST }) for (q in intArrayOf(0, 1, 2, 2, 1, 3)) { o += x + q % 2 * e; o += -d[q] * Island.DEEP; o += z + q / 2 * e; o += PLATE + k; o += d[q] / DEEPEST; o += d[q]; o += 1f }; x += e }; z += e } }; return o.toFloatArray() }
    /** Where the name of a plate stands on the cut, inside it and clear of what is written there already; null where it cannot be seen. Where along the cut, how deep, and how well it stands there. */
    fun placed(l: Island, c: Cut, p: Plate, /** What is written already: from, to and how deep. */ taken: List<FloatArray>): FloatArray? { val k = slabs.indexOfFirst { it.plate == p }; val owner = owners(l, c, tops(l, c)); var best: FloatArray? = null; var worth = -200f; var u = c.middle - HALF + 24
        while (u <= c.middle + HALF - 24) { val lat = l.lat(c.z(u)); val lon = l.lon(c.x(u)); val own = slabs[k].depth(lat, lon); val other = slabs[1 - k].depth(lat, lon); val top = own ?: 0f; val room = if (own != null) min(THICK, c.deep - own) else if (other != null) min(LITH, other) else if (owner[((u - c.middle + HALF) / STEP).toInt().coerceIn(owner.indices)] == k) LITH else 0f
            if (room > 14f) for (f in floatArrayOf(.5f, .34f, .68f)) { val d = top + room * f; if (d >= c.deep - 9f || d < 9f) continue; val w = room * (1f - abs(f - .5f)) - (if (own != null) 0f else 8f) - abs(u - c.middle) * .08f - 90f * taken.count { t -> u + 36f > t[0] && u - 36f < t[1] && abs(d - t[2]) < 13f }; if (w > worth) { worth = w; best = floatArrayOf(u, d, w) } }; u += 4f }
        return best }
    /** Faults that come up on the cut within [within] km of its middle: which, and where along it. */
    fun crossed(l: Island, c: Cut, within: Float): List<Pair<Fault, Float>> = faults.mapNotNull { f -> f.trace.zipWithNext().firstNotNullOfOrNull { (a, b) -> val ax = l.x(a.second); val az = l.z(a.first); val bx = l.x(b.second); val bz = l.z(b.first); val p = c.off(ax, az); val q = c.off(bx, bz); if (p * q > 0f || p == q) null else { val t = p / (p - q); val x = ax + (bx - ax) * t; val z = az + (bz - az) * t; if (c.ns) -z else x } }?.takeIf { abs(it - c.middle) <= within }?.let { f to it } }.sortedBy { abs(it.second - c.middle) }

    /** The known fault whose line at the surface is nearest, and how many kilometres away. */
    fun nearest(l: Island, x: Float, z: Float): Pair<Fault, Float>? = faults.map { f -> f to f.trace.zipWithNext().minOf { (a, b) -> val ax = l.x(a.second); val az = l.z(a.first); val bx = l.x(b.second) - ax; val bz = l.z(b.first) - az; val t = (((x - ax) * bx + (z - az) * bz) / max(1e-6f, bx * bx + bz * bz)).coerceIn(0f, 1f); hypot(x - ax - bx * t, z - az - bz * t) } }.minByOrNull { it.second }

    enum class Kind { FACE, INSIDE, ABOVE, SHALLOW, DEEP }
    /** Where an earthquake stands. [fault]: a known one within [NEAR] km of it, and how far. */
    class Standing(val kind: Kind, val plate: Plate?, val fault: Fault?, val away: Float)
    fun standing(l: Island, all: Cloud, q: Quake): Standing { val x = l.x(q.lon); val z = l.z(q.lat); val d = q.depth.toFloat(); var best = 1e9f; var who = -1; if (d <= 30f) for (i in 0 until all.count) if (all.who[i] >= 0) { val e = sqrt((all.at[i * 3] - x) * (all.at[i * 3] - x) + (all.at[i * 3 + 1] - d) * (all.at[i * 3 + 1] - d) + (all.at[i * 3 + 2] - z) * (all.at[i * 3 + 2] - z)); if (e < best) { best = e; who = all.who[i] } }
        val s = slabs.mapNotNull { a -> a.depth(q.lat, q.lon)?.let { a.plate to d - it } }.minByOrNull { abs(it.second) }; val f = if (best <= NEAR) faults[who] else null
        val kind = when { s != null && abs(s.second) <= 12f && d > 12f -> Kind.FACE; s != null && s.second > 12f -> Kind.INSIDE; s != null && d <= 45f -> Kind.ABOVE; d <= 40f -> Kind.SHALLOW; else -> Kind.DEEP }
        return Standing(kind, s?.first, f, best) }
    companion object { const val ROCK = 0f; const val PLATE = 1f; const val LINE = 3f; const val REST = -9999f; /** How deep a plate that lies flat is drawn. */ const val LITH = 45f; /** Numbers of one corner of [section]. */ const val WIDE = 7
        /** What is shown goes this deep. */ const val DEEPEST = 170f; const val THICK = 42f; /** Half as wide as a cut is. */ const val HALF = 105f; private const val STEP = 1.5f; const val NEAR = 7f
        /** The way that shows the plate under a place best: the one in the north-east goes down northward, the one in the south eastward. */
        fun best(l: Island, q: Quake) = Cut(q.lat >= 23.5 && q.lon >= 121.2 || q.lat >= 24.4, l.x(q.lon), l.z(q.lat), reach(q.depth))
        /** How deep to cut so that an earthquake is well inside. */ fun reach(depth: Double) = if (depth > 105) DEEPEST else if (depth > 60) 140f else 100f
        /** Around a point: lines to the ground above it and a ball of points for the wave that goes out. of: 0 ball, 1 line, 2 ring on the ground; then along 0…1, then chance. */
        fun mark(): Pair<FloatArray, FloatArray> { val a = ArrayList<Float>(); val b = ArrayList<Float>(); val r = Chance(3); for (i in 0 until 1400) { val y = 1 - 2 * (i + .5f) / 1400; val q = sqrt(1 - y * y); val t = i * 2.3999632f; a += cos(t) * q; a += y; a += sin(t) * q; b += 0f; b += 0f; b += r.next() }; for (i in 0 until 90) { a += 0f; a += 0f; a += 0f; b += 1f; b += i / 89f; b += r.next() }; for (i in 0 until 150) { val t = i / 150f * TURN; a += cos(t); a += 0f; a += sin(t); b += 2f; b += i / 150f; b += r.next() }; for (i in 0 until 3) { a += 0f; a += 0f; a += 0f; b += 3f; b += i / 2f; b += 0f }; return a.toFloatArray() to b.toFloatArray() } }
}
