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

    /**
     * The face of a cut: x, height on the stage, z, and of what: 0 rock, 1 and 2 inside a plate, 3 the ground, 4 and 5 the upper
     * face of a plate, 6 a fault; how deep 0…1; one by chance. A plate is drawn [THICK] km thick, for the picture only.
     */
    fun face(l: Island, c: Cut, all: Cloud): Pair<FloatArray, FloatArray> { val at = ArrayList<Float>(40_000); val of = ArrayList<Float>(40_000); val r = Chance(17); fun add(u: Float, y: Float, d: Float, kind: Float) { at += c.x(u); at += y; at += c.z(u); of += kind; of += (d / DEEPEST).coerceIn(0f, 1f); of += r.next() }
        fun top(s: Slab, u: Float) = s.depth(l.lat(c.z(u)), l.lon(c.x(u)))
        var u = c.middle - HALF; while (u <= c.middle + HALF) { val tops = slabs.map { top(it, u) }; var d = 1.5f; while (d <= c.deep) { val k = tops.indexOfFirst { it != null && d > it && d < it + THICK }; add(u + (r.next() - .5f) * .8f, -d * Island.DEEP, d, if (k >= 0) k + 1f else 0f); d += 2.5f }; u += 2.5f }
        u = c.middle - HALF; while (u <= c.middle + HALF) { add(u, l.height(c.x(u), c.z(u)) * Island.EX, 0f, 3f); slabs.forEachIndexed { k, s -> top(s, u)?.let { if (it <= c.deep) { add(u, -it * Island.DEEP, it, 4f + k); add(u + .3f, -(it + .9f) * Island.DEEP, it, 4f + k) } } }; u += .6f }
        for (i in 0 until all.count) if (all.who[i] >= 0) { val x = all.at[i * 3]; val z = all.at[i * 3 + 2]; if (abs(c.off(x, z)) < 1.2f) { val v = if (c.ns) -z else x; if (abs(v - c.middle) <= HALF) add(v, -all.at[i * 3 + 1] * Island.DEEP, all.at[i * 3 + 1], 6f) } }
        return at.toFloatArray() to of.toFloatArray() }
    /** Faults that come up on the cut within [within] km of its middle: which, and where along it. */
    fun crossed(l: Island, c: Cut, within: Float): List<Pair<Fault, Float>> = faults.mapNotNull { f -> f.trace.zipWithNext().firstNotNullOfOrNull { (a, b) -> val ax = l.x(a.second); val az = l.z(a.first); val bx = l.x(b.second); val bz = l.z(b.first); val p = c.off(ax, az); val q = c.off(bx, bz); if (p * q > 0f || p == q) null else { val t = p / (p - q); val x = ax + (bx - ax) * t; val z = az + (bz - az) * t; if (c.ns) -z else x } }?.takeIf { abs(it - c.middle) <= within }?.let { f to it } }.sortedBy { abs(it.second - c.middle) }

    enum class Kind { FACE, INSIDE, ABOVE, SHALLOW, DEEP }
    /** Where an earthquake stands. [fault]: a known one within [NEAR] km of it, and how far. */
    class Standing(val kind: Kind, val plate: Plate?, val fault: Fault?, val away: Float)
    fun standing(l: Island, all: Cloud, q: Quake): Standing { val x = l.x(q.lon); val z = l.z(q.lat); val d = q.depth.toFloat(); var best = 1e9f; var who = -1; if (d <= 30f) for (i in 0 until all.count) if (all.who[i] >= 0) { val e = sqrt((all.at[i * 3] - x) * (all.at[i * 3] - x) + (all.at[i * 3 + 1] - d) * (all.at[i * 3 + 1] - d) + (all.at[i * 3 + 2] - z) * (all.at[i * 3 + 2] - z)); if (e < best) { best = e; who = all.who[i] } }
        val s = slabs.mapNotNull { a -> a.depth(q.lat, q.lon)?.let { a.plate to d - it } }.minByOrNull { abs(it.second) }; val f = if (best <= NEAR) faults[who] else null
        val kind = when { s != null && abs(s.second) <= 12f && d > 12f -> Kind.FACE; s != null && s.second > 12f -> Kind.INSIDE; s != null && d <= 45f -> Kind.ABOVE; d <= 40f -> Kind.SHALLOW; else -> Kind.DEEP }
        return Standing(kind, s?.first, f, best) }
    companion object { /** What is shown goes this deep. */ const val DEEPEST = 170f; const val THICK = 42f; /** Half as wide as a cut is. */ const val HALF = 105f; const val NEAR = 7f
        /** The way that shows the plate under a place best: the one in the north-east goes down northward, the one in the south eastward. */
        fun best(l: Island, q: Quake) = Cut(q.lat >= 23.5 && q.lon >= 121.2 || q.lat >= 24.4, l.x(q.lon), l.z(q.lat), reach(q.depth))
        /** How deep to cut so that an earthquake is well inside. */ fun reach(depth: Double) = if (depth > 105) DEEPEST else if (depth > 60) 140f else 100f
        /** Around a point: lines to the ground above it and a ball of points for the wave that goes out. of: 0 ball, 1 line, 2 ring on the ground; then along 0…1, then chance. */
        fun mark(): Pair<FloatArray, FloatArray> { val a = ArrayList<Float>(); val b = ArrayList<Float>(); val r = Chance(3); for (i in 0 until 1400) { val y = 1 - 2 * (i + .5f) / 1400; val q = sqrt(1 - y * y); val t = i * 2.3999632f; a += cos(t) * q; a += y; a += sin(t) * q; b += 0f; b += 0f; b += r.next() }; for (i in 0 until 90) { a += 0f; a += 0f; a += 0f; b += 1f; b += i / 89f; b += r.next() }; for (i in 0 until 150) { val t = i / 150f * TURN; a += cos(t); a += 0f; a += sin(t); b += 2f; b += i / 150f; b += r.next() }; for (i in 0 until 3) { a += 0f; a += 0f; a += 0f; b += 3f; b += i / 2f; b += 0f }; return a.toFloatArray() to b.toFloatArray() } }
}
