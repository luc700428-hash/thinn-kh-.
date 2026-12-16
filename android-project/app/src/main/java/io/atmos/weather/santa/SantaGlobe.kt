package io.atmos.weather.santa

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.drawText
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** The world's coastline (Natural Earth 1:50m land, simplified), loaded once. */
internal object WorldLand {
    class Ring(val lat: FloatArray, val lon: FloatArray, val snowy: Boolean)
    @Volatile private var rings: List<Ring>? = null
    fun get(ctx: Context): List<Ring> = rings ?: synchronized(this) {
        rings ?: runCatching {
            ctx.assets.open("maps/world_land_50m.txt").bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() }.map { line ->
                    val parts = line.trim().split(' ')
                    val la = FloatArray(parts.size); val lo = FloatArray(parts.size)
                    parts.forEachIndexed { i, p -> val c = p.indexOf(','); lo[i] = p.substring(0, c).toFloat(); la[i] = p.substring(c + 1).toFloat() }
                    Ring(la, lo, la.average() < -62 || (la.average() > 66 && lo.average() in -75f..-10f))
                }.toList()
            }
        }.getOrDefault(emptyList()).also { rings = it }
    }
}

/** An orthographic globe: what a sphere looks like from far away, centred on [cLat], [cLon]. */
internal class Ortho(val cLat: Double, val cLon: Double, val cx: Float, val cy: Float, val r: Float) {
    private val sinC = sin(cLat * PI / 180); private val cosC = cos(cLat * PI / 180)
    /** Screen point, and whether it faces us; points behind the globe are pushed to its rim. */
    fun project(lat: Double, lon: Double, out: FloatArray): Boolean {
        val la = lat * PI / 180; val dl = (lon - cLon) * PI / 180
        val cosLa = cos(la)
        var x = cosLa * sin(dl)
        var y = cosC * sin(la) - sinC * cosLa * cos(dl)
        val front = sinC * sin(la) + cosC * cosLa * cos(dl) >= 0
        if (!front) { val h = hypot(x, y).coerceAtLeast(1e-9); x /= h; y /= h }
        out[0] = cx + (x * r).toFloat(); out[1] = cy - (y * r).toFloat()
        return front
    }

    /** The point in view space: x right, y up, z towards us (all on the unit sphere). */
    fun view(lat: Double, lon: Double, out: DoubleArray) {
        val la = lat * PI / 180; val dl = (lon - cLon) * PI / 180; val cosLa = cos(la)
        out[0] = cosLa * sin(dl); out[1] = cosC * sin(la) - sinC * cosLa * cos(dl); out[2] = sinC * sin(la) + cosC * cosLa * cos(dl)
    }

    /**
     * A closed ring cut to the half of the globe facing us. Where it slips behind and comes back,
     * the outline runs along the rim, on the side towards the ring's own centre, so land and the
     * night side fill exactly the part you can see. Null when none of it faces us.
     */
    fun clippedRing(n: Int, lat: (Int) -> Double, lon: (Int) -> Double): Path? {
        val v = DoubleArray(3)
        val xs = DoubleArray(n); val ys = DoubleArray(n); val zs = DoubleArray(n)
        var mx = 0.0; var my = 0.0; var mz = 0.0; var anyFront = false; var anyBack = false
        for (i in 0 until n) { view(lat(i), lon(i), v); xs[i] = v[0]; ys[i] = v[1]; zs[i] = v[2]; mx += v[0]; my += v[1]; mz += v[2]
            if (v[2] >= 0) anyFront = true else anyBack = true }
        if (!anyFront) return null
        val path = Path()
        if (!anyBack) {
            for (i in 0 until n) { val px = cx + (xs[i] * r).toFloat(); val py = cy - (ys[i] * r).toFloat(); if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
            path.close()
            // A ring wholly in view around a centre behind the globe (the night side seen from
            // the sunny side): what it encloses is the band between it and the rim.
            if (mz < 0) { path.addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r)); path.fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd }
            return path
        }
        // Sutherland–Hodgman against z ≥ 0, remembering which points sit on the rim.
        val ox = ArrayList<Double>(n + 8); val oy = ArrayList<Double>(n + 8); val rim = ArrayList<Boolean>(n + 8)
        for (i in 0 until n) {
            val j = (i + 1) % n
            val pIn = zs[i] >= 0; val qIn = zs[j] >= 0
            if (pIn != qIn) {
                val t = zs[i] / (zs[i] - zs[j])
                var ix = xs[i] + t * (xs[j] - xs[i]); var iy = ys[i] + t * (ys[j] - ys[i])
                val h = hypot(ix, iy).coerceAtLeast(1e-9); ix /= h; iy /= h
                ox += ix; oy += iy; rim += true
            }
            if (qIn) { ox += xs[j]; oy += ys[j]; rim += false }
        }
        if (ox.size < 3) return null
        val hint = atan2(my, mx)
        var started = false
        fun to(x: Double, y: Double) { val px = cx + (x * r).toFloat(); val py = cy - (y * r).toFloat(); if (!started) { path.moveTo(px, py); started = true } else path.lineTo(px, py) }
        val m = ox.size
        for (k in 0 until m) {
            to(ox[k], oy[k])
            val k2 = (k + 1) % m
            if (rim[k] && rim[k2]) {
                // Along the rim from this exit to the next entry, the way that passes the ring's centre side.
                val a0 = atan2(oy[k], ox[k]); var a1 = atan2(oy[k2], ox[k2])
                var span = a1 - a0
                while (span <= -PI) span += 2 * PI; while (span > PI) span -= 2 * PI
                val mid = a0 + span / 2
                val other = if (span > 0) span - 2 * PI else span + 2 * PI
                val midOther = a0 + other / 2
                val useSpan = if (cos(mid - hint) >= cos(midOther - hint)) span else other
                val steps = (abs(useSpan) / (PI / 60)).toInt().coerceAtLeast(1)
                for (s in 1 until steps) { val a = a0 + useSpan * s / steps; to(cos(a), sin(a)) }
            }
        }
        path.close()
        return path
    }
}

/** Where the Sun is overhead at [t] (latitude, longitude), close enough for a day/night line. */
internal fun subsolar(t: Instant): Pair<Double, Double> {
    val z = t.atZone(ZoneOffset.UTC)
    val day = z.dayOfYear.toDouble()
    val decl = -23.44 * cos(2 * PI / 365 * (day + 10))
    val hours = z.hour + z.minute / 60.0 + z.second / 3600.0
    var lon = (12 - hours) * 15
    if (lon < -180) lon += 360; if (lon > 180) lon -= 360
    return decl to lon
}

/** A point [dist] degrees from (lat, lon) in direction [brg]. */
internal fun destination(lat: Double, lon: Double, brg: Double, dist: Double): Pair<Double, Double> {
    val la = lat * PI / 180; val lo = lon * PI / 180; val b = brg * PI / 180; val d = dist * PI / 180
    val la2 = asin(sin(la) * cos(d) + cos(la) * sin(d) * cos(b))
    val lo2 = lo + atan2(sin(b) * sin(d) * cos(la), cos(d) - sin(la) * sin(la2))
    return la2 * 180 / PI to ((lo2 * 180 / PI + 540) % 360 - 180)
}

/**
 * The globe with Santa on it: space, the lit and night sides, the coastlines, the trail he has
 * flown in gold, the next few stops, the person's home and the sleigh itself.
 */
@Composable
internal fun SantaGlobe(
    modifier: Modifier, now: Instant, fix: SantaRoute.Fix, viewLat: Double, viewLon: Double,
    home: Pair<Double, Double>?, zoom: Float, rotation: Float, baseRadius: Float,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val land = remember { WorldLand.get(ctx) }
    val arrivals = remember(SantaRoute.year(now)) { SantaRoute.arrivals(SantaRoute.year(now)) }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(64)
    val labelStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp),
        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = .8f), Offset(0f, 1f), 6f))
    val lang = io.atmos.weather.ui.I18n.revision
    val byWeight = remember { SantaRoute.stops.sortedByDescending { it.weight } }
    val labels = remember(lang) { HashMap<String, androidx.compose.ui.text.TextLayoutResult>() }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val r = baseRadius * zoom
        val o = Ortho(viewLat, viewLon, w / 2, h / 2, r)
        val c = Offset(o.cx, o.cy)
        rotate(rotation, c) {
        // Atmosphere, then the ocean lit from the upper left.
        drawCircle(Brush.radialGradient(listOf(Color(0x5560A8FF), Color(0x1A60A8FF), Color.Transparent), c, r * 1.18f), r * 1.18f, c)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1F4F86), Color(0xFF123461), Color(0xFF0A1F40)), Offset(c.x - r * .35f, c.y - r * .4f), r * 1.6f), r, c)
        val p = FloatArray(2)
        // Graticule every 30°.
        for (lat in -60..60 step 30) {
            val path = Path(); var started = false
            for (lon in -180..180 step 5) { val f = o.project(lat.toDouble(), lon.toDouble(), p); if (f) { if (!started) path.moveTo(p[0], p[1]) else path.lineTo(p[0], p[1]); started = true } else started = false }
            drawPath(path, Color.White.copy(alpha = .06f), style = Stroke(.8f * density))
        }
        for (lon in -180 until 180 step 30) {
            val path = Path(); var started = false
            for (lat in -85..85 step 5) { val f = o.project(lat.toDouble(), lon.toDouble(), p); if (f) { if (!started) path.moveTo(p[0], p[1]) else path.lineTo(p[0], p[1]); started = true } else started = false }
            drawPath(path, Color.White.copy(alpha = .06f), style = Stroke(.8f * density))
        }
        // Land.
        land.forEach { ring ->
            val path = o.clippedRing(ring.lat.size, { ring.lat[it].toDouble() }, { ring.lon[it].toDouble() }) ?: return@forEach
            drawPath(path, if (ring.snowy) Color(0xFFDCE6F2) else Color(0xFF3C6B6A))
            drawPath(path, Color.White.copy(alpha = .16f), style = Stroke(.7f * density, join = StrokeJoin.Round))
        }
        // Night: the half of the world facing away from the Sun, with a soft edge.
        val (sLat, sLon) = subsolar(now)
        val aLat = -sLat; val aLon = if (sLon > 0) sLon - 180 else sLon + 180
        for ((reach, alpha) in listOf(96.0 to .16f, 92.0 to .18f, 88.0 to .22f)) {
            val ring = (0 until 180).map { k -> destination(aLat, aLon, k * 2.0, reach) }
            val night = o.clippedRing(ring.size, { ring[it].first }, { ring[it].second }) ?: continue
            drawPath(night, Color(0xFF020814).copy(alpha = alpha))
        }
        // Rim light.
        drawCircle(Color(0x6690C8FF), r, c, style = Stroke(1.4f * density))

        // The trail in gold, the next few stops ahead dashed.
        val trail = Path(); var penDown = false
        fun leg(aLa: Double, aLo: Double, bLa: Double, bLo: Double, upTo: Double) {
            val n = 16
            for (k in 0..n) {
                val f = k / n.toDouble(); if (f > upTo) break
                val (la, lo) = SantaRoute.slerp(aLa, aLo, bLa, bLo, f)
                val front = o.project(la, lo, p)
                if (front) { if (!penDown) trail.moveTo(p[0], p[1]) else trail.lineTo(p[0], p[1]); penDown = true } else penDown = false
            }
        }
        val stops = SantaRoute.stops
        if (fix.phase == SantaRoute.Phase.FLYING || fix.phase == SantaRoute.Phase.HOME) {
            val last = fix.lastStop
            if (last < 0) leg(SantaRoute.POLE_LAT, 0.0, fix.lat, fix.lon, 1.0)
            else {
                leg(SantaRoute.POLE_LAT, 0.0, stops[0].lat, stops[0].lon, 1.0)
                for (i in 0 until last) leg(stops[i].lat, stops[i].lon, stops[i + 1].lat, stops[i + 1].lon, 1.0)
                leg(stops[last].lat, stops[last].lon, fix.lat, fix.lon, 1.0)
            }
            drawPath(trail, Color(0x55FFD36B), style = Stroke(5f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(trail, Color(0xFFFFD36B), style = Stroke(1.8f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val ahead = Path(); penDown = false
        val from = fix.lastStop
        if (fix.phase != SantaRoute.Phase.HOME) {
            var aLa = fix.lat; var aLo = fix.lon
            for (i in (from + 1)..minOf(stops.lastIndex, from + 3)) {
                val n = 12
                for (k in 0..n) {
                    val (la, lo) = SantaRoute.slerp(aLa, aLo, stops[i].lat, stops[i].lon, k / n.toDouble())
                    val front = o.project(la, lo, p)
                    if (front) { if (!penDown) ahead.moveTo(p[0], p[1]) else ahead.lineTo(p[0], p[1]); penDown = true } else penDown = false
                }
                aLa = stops[i].lat; aLo = stops[i].lon
            }
            drawPath(ahead, Color.White.copy(alpha = .45f), style = Stroke(1.3f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * density, 5 * density))))
        }
        // Stops: visited ones glow like little parcels, the rest are pale points.
        val nowMs = now.toEpochMilli()
        stops.forEachIndexed { i, s ->
            if (!o.project(s.lat, s.lon, p)) return@forEachIndexed
            val done = i <= fix.lastStop && arrivals[i].toEpochMilli() <= nowMs
            if (done) {
                drawCircle(Color(0x55FFC94D), 4.5f * density, Offset(p[0], p[1]))
                drawCircle(Color(0xFFFFD36B), 2.2f * density, Offset(p[0], p[1]))
            } else drawCircle(Color.White.copy(alpha = .5f), 1.6f * density, Offset(p[0], p[1]))
        }
        // The person's home.
        home?.let { (la, lo) ->
            if (o.project(la, lo, p)) {
                drawCircle(Color(0x553D9BFF), 10f * density, Offset(p[0], p[1]))
                drawCircle(Color.White, 4.2f * density, Offset(p[0], p[1]))
                drawCircle(Color(0xFF0A84FF), 3f * density, Offset(p[0], p[1]))
            }
        }
        // Close in, the places get their names (kept level however the globe is turned).
        if (zoom >= 3.5f) {
            // Bigger places first; a name that would land on one already shown is left out.
            val placed = ArrayList<androidx.compose.ui.geometry.Rect>()
            byWeight.forEach { s ->
                if (!o.project(s.lat, s.lon, p)) return@forEach
                if (p[0] < -w || p[0] > 2 * w || p[1] < -h || p[1] > 2 * h) return@forEach
                val layout = labels.getOrPut(s.name) { measurer.measure(io.atmos.weather.ui.I18n.t(s.name), labelStyle) }
                val box = androidx.compose.ui.geometry.Rect(p[0] - 4f * density, p[1] - layout.size.height - 4f * density,
                    p[0] + layout.size.width + 10f * density, p[1] + 4f * density)
                if (placed.any { it.overlaps(box) }) return@forEach
                placed += box
                rotate(-rotation, Offset(p[0], p[1])) {
                    drawText(layout, topLeft = Offset(p[0] + 6f * density, p[1] - layout.size.height - 2f * density))
                }
            }
        }
        }
    }
}

/**
 * The sleigh, drawn facing its direction of travel and kept upright: the lead reindeer with its
 * bright nose, a second reindeer, the golden harness, the red sleigh with Santa and his sack.
 */
internal fun DrawScope.drawSleigh(at: Offset, angle: Float, s: Float) {
    val d = density * s
    // Kept upright: it faces left or right with the travel, and tilts at most 35° up or down.
    val a = ((angle % 360f) + 540f) % 360f - 180f
    val flip = a > 90f || a < -90f
    val shown = (if (flip) (if (a > 0) a - 180f else a + 180f) * -1f else a).coerceIn(-35f, 35f) * (if (flip) -1f else 1f)
    translate(at.x, at.y) {
        rotate(shown, Offset.Zero) {
            scale(if (flip) -1f else 1f, 1f, Offset.Zero) {
                val gold = Color(0xFFFFC94D); val red = Color(0xFFE5383B); val deer = Color(0xFF9A6A43)
                // Harness.
                drawLine(gold, Offset(2 * d, -3 * d), Offset(20 * d, -5 * d), 1.2f * d)
                // Reindeer (a body, a head and antlers each).
                for ((x, lead) in listOf(13f to false, 22f to true)) {
                    drawOval(deer, Offset(x * d - 4 * d, -7 * d), Size(8 * d, 4.4f * d))
                    drawCircle(deer, 2.1f * d, Offset(x * d + 4.6f * d, -8.4f * d))
                    drawLine(deer, Offset(x * d + 4f * d, -10f * d), Offset(x * d + 2.6f * d, -13f * d), .9f * d, StrokeCap.Round)
                    drawLine(deer, Offset(x * d + 5f * d, -10f * d), Offset(x * d + 6.4f * d, -13f * d), .9f * d, StrokeCap.Round)
                    drawLine(deer, Offset(x * d - 2.5f * d, -3f * d), Offset(x * d - 3.4f * d, 0f), .9f * d, StrokeCap.Round)
                    drawLine(deer, Offset(x * d + 2.5f * d, -3f * d), Offset(x * d + 3.4f * d, 0f), .9f * d, StrokeCap.Round)
                    if (lead) { drawCircle(Color(0x88FF3B30), 2.6f * d, Offset(x * d + 6.8f * d, -8f * d)); drawCircle(Color(0xFFFF3B30), 1.1f * d, Offset(x * d + 6.8f * d, -8f * d)) }
                }
                // Runner.
                val runner = Path().apply {
                    moveTo(-13 * d, 5 * d); lineTo(4 * d, 5 * d); quadraticTo(8 * d, 5 * d, 7 * d, 1 * d)
                }
                drawPath(runner, gold, style = Stroke(1.6f * d, cap = StrokeCap.Round))
                // Sack, Santa, then the sleigh body in front.
                drawCircle(Color(0xFF8A5A2B), 4.2f * d, Offset(-8 * d, -4.5f * d))
                drawCircle(red, 3.1f * d, Offset(-1.5f * d, -5 * d))
                drawCircle(Color(0xFFFFE0C7), 1.7f * d, Offset(-1.2f * d, -8.2f * d))
                drawCircle(Color.White, 1.3f * d, Offset(-1.2f * d, -6.8f * d))
                val body = Path().apply {
                    moveTo(-12 * d, -3 * d); lineTo(3 * d, -3 * d); quadraticTo(6 * d, -3 * d, 6 * d, 0f)
                    quadraticTo(6 * d, 3 * d, 2 * d, 3 * d); lineTo(-10 * d, 3 * d); quadraticTo(-13 * d, 3 * d, -12 * d, -3 * d); close()
                }
                drawPath(body, red)
                drawLine(gold, Offset(-11 * d, -2.2f * d), Offset(4 * d, -2.2f * d), .9f * d)
            }
        }
    }
}
