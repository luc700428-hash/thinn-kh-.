package io.atmos.weather.earthquake

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import io.atmos.weather.isle.Island
import io.atmos.weather.isle.IsleStage
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.hanScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The colours of the warning page: quiet blue, then gold, orange and red. The same for the land, the grades and the big tile. */
internal object ShakingInk {
    private val night = longArrayOf(0xFF35557F, 0xFF3F78B4, 0xFF5BA6CC, 0xFFF0D06E, 0xFFFFAE38, 0xFFFF6C2E, 0xFFFF3348, 0xFFD01E8C)
    private val day = longArrayOf(0xFFA9BFD2, 0xFF7FB2DA, 0xFF5FA6CF, 0xFFE9BC45, 0xFFF79A1E, 0xFFEE5F1C, 0xFFE5263C, 0xFFA8146E)
    fun of(value: Double, dark: Boolean): Int { val c = if (dark) night else day; val v = value.coerceIn(0.0, 6.99); val i = v.toInt(); val k = (v - i).toFloat(); val a = c[i].toInt(); val b = c[i + 1].toInt()
        fun ch(s: Int): Int { val u = a shr s and 255; val o = b shr s and 255; return (u + (o - u) * k).toInt() }
        return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0) }
    /** The middle of a grade on the scale of [ShakingModel]. The grades 5 and 6 of before 2020 stand between their halves. */
    fun middle(grade: String?): Double? = when (grade) { "0" -> 0.0; "1" -> 1.0; "2" -> 2.0; "3" -> 3.0; "4" -> 4.0; "5弱" -> 4.75; "5" -> 5.0; "5強" -> 5.25; "6弱" -> 5.75; "6" -> 6.0; "6強" -> 6.25; "7" -> 7.0; else -> null }
    fun grade(grade: String?, dark: Boolean): Color = middle(grade)?.let { Color(of(it, dark)) } ?: if (dark) Color(0xFF59616C) else Color(0xFFB6BFC8)
    fun on(fill: Color): Color = if (fill.luminance() > .32f) Color(0xFF241300) else Color.White
}

/** Taiwan seen from the south at a slant, laid out so that the names of the counties find room beside it. */
internal class IslandView(val land: Island, val w: Float, val h: Float, names: Float) {
    private val c = cos(TILT); private val s = sin(TILT)
    private fun fx(x: Float, up: Float, z: Float): Float = x / (1f - (up * c + z * s) / FAR)
    private fun fy(x: Float, up: Float, z: Float): Float = (z * c - up * s) / (1f - (up * c + z * s) / FAR)
    private val scale: Float; private val ox: Float; private val oy: Float
    init {
        // The main island from its northern cape to 鵝鑾鼻, with a margin; the names of the west coast lie over the strait.
        val top = fy(0f, 0f, land.z(25.32)); val low = fy(0f, 0f, land.z(21.86)); val west = fx(land.x(120.0), 0f, land.z(23.1)); val east = fx(land.x(122.02), 0f, land.z(25.0))
        scale = min(h * .93f / (low - top), (w - names * 2).coerceAtLeast(w * .3f) / (east - west)); ox = (w - (east - west) * scale) / 2 - west * scale - names * .06f; oy = (h - (low - top) * scale) / 2 - top * scale
    }
    /** Pixels for a kilometre. */ val km get() = scale
    fun at(x: Float, up: Float, z: Float) = Offset(ox + fx(x, up, z) * scale, oy + fy(x, up, z) * scale)
    fun place(lat: Double, lon: Double): Offset { val x = land.x(lon); val z = land.z(lat); return at(x, land.height(x, z) * Island.EX, z) }
    companion object { private const val TILT = .60f; private const val FAR = 1500f }
}

internal class IslandArt(val view: IslandView, val quiet: ImageBitmap, val shaken: ImageBitmap, val glow: ImageBitmap?)

internal object IslandPaint {
    /** The number of a county is that of its strongest station; the land is shown a little stronger than its middle, so that the two agree. */
    private const val LEAN = .4

    /** The county (its number in the list, or -1) of every other kilometre, painted once from the official outlines. */
    @Volatile private var owners: Pair<List<String>, IntArray>? = null
    private const val N = 460; private const val WEST = 118.0; private const val NORTH = 26.5; private const val STEP = .0102
    suspend fun owners(c: android.content.Context): Pair<List<String>, IntArray> = owners ?: run {
        val atlas = io.atmos.weather.alerts.WarningCountyAtlas.load(c); val names = SeismicWarningCounties.counties; val b = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888); val k = android.graphics.Canvas(b)
        k.scale((1 / STEP).toFloat(), (-1 / STEP).toFloat()); k.translate(-WEST.toFloat(), -NORTH.toFloat()); val p = Paint().apply { isAntiAlias = false; style = Paint.Style.FILL_AND_STROKE; strokeWidth = .012f }
        atlas.counties.forEach { s -> val i = names.indexOf(s.name.replace('台', '臺')); if (i >= 0) { p.color = (255 shl 24) or (i + 1); k.drawPath(s.path, p) } }
        val out = IntArray(N * N); b.getPixels(out, 0, N, 0, 0, N, N); b.recycle(); for (i in out.indices) out[i] = (out[i] and 255) - 1; (names to out).also { owners = it } }

    /** The ground every eleven kilometres; between them it is mixed. */
    private fun ground(q: ShakingModel.Quake) = FloatArray(40 * 30) { ShakingModel.soft(q, 21.7 + it / 30 * .1, 119.2 + it % 30 * .1).toFloat() }
    private fun soft(g: FloatArray, lat: Double, lon: Double): Float {
        val x = ((lon - 119.2) / .1).coerceIn(0.0, 28.99); val y = ((lat - 21.7) / .1).coerceIn(0.0, 38.99); val i = x.toInt(); val j = y.toInt(); val p = (x - i).toFloat(); val q = (y - j).toFloat()
        return (g[j * 30 + i] * (1 - p) + g[j * 30 + i + 1] * p) * (1 - q) + (g[j * 30 + 30 + i] * (1 - p) + g[j * 30 + 31 + i] * p) * q }

    /** Every point of the land in the colour of what is expected there; where only the grade of the county is known, in that. */
    fun art(l: Island, w: Int, h: Int, names: Float, dark: Boolean, e: EewIncident, grades: Map<String, String>, own: Pair<List<String>, IntArray>): IslandArt {
        val view = IslandView(l, w.toFloat(), h.toFloat(), names); val quake = ShakingModel.Quake.of(e.magnitude, e.depthKm ?: 10.0, e.latitude, e.longitude)
        val soil = quake?.let(::ground) ?: FloatArray(0); val model = quake?.let { ShakingModel.counties(it) }.orEmpty(); val shown = own.first.map { ShakingInk.middle(grades[it]) }
        // The calculation is laid under the grade the county is shown with, so that land and number never contradict each other.
        val lift = own.first.mapIndexed { i, n -> val a = shown[i]; val b = model[n]; if (a == null || b == null || ShakingModel.grade(b) == grades[n]) 0.0 else a - b }
        val q = IntArray(w * h); val s = IntArray(w * h); val far = FloatArray(w * h) { -1e9f }; val r = max(.8f, view.km * l.step * .62f); val span = r.toInt() + 1; val alpha = if (dark) 1f else .95f
        for (i in 0 until l.count) { val x = l.points[i * 3]; val y = l.points[i * 3 + 1]; val z = l.points[i * 3 + 2]; val lat = l.lat(z); val lon = l.lon(x)
            val cell = ((NORTH - lat) / STEP).toInt().coerceIn(0, N - 1) * N + ((lon - WEST) / STEP).toInt().coerceIn(0, N - 1); val n = own.second[cell]
            val value = when { quake != null && (n < 0 && grades.isNotEmpty() || n >= 0 && shown[n] != null) -> ShakingModel.ground(quake, SeismicWavePhysics.epicentralKm(quake.lat, quake.lon, lat, lon)) + soft(soil, lat, lon) + LEAN + (if (n >= 0) lift[n] else 0.0); n >= 0 -> shown[n]; else -> null }
            val c = if (value == null) (if (dark) 0xFF4A5058.toInt() else 0xFFC3CCD4.toInt()) else ShakingInk.of(value, dark); val light = l.shade[i * 3]
            val a = if (dark) .20f + .62f * light else .74f + .34f * light; val b = if (dark) .42f + .95f * light else .86f + .26f * light
            fun lit(k: Float): Int { fun ch(v: Int): Int { return (v * k).toInt().coerceAtMost(255) }
                return (((255 * alpha).toInt()) shl 24) or (ch(c shr 16 and 255) shl 16) or (ch(c shr 8 and 255) shl 8) or ch(c and 255) }
            val p = view.at(x, y * Island.EX, z); val near = z * .56f + y * Island.EX; val ca = lit(a); val cb = lit(b)
            for (dy in -span..span) for (dx in -span..span) { val px = (p.x + dx).toInt(); val py = (p.y + dy).toInt(); if (px < 0 || py < 0 || px >= w || py >= h) continue; if (hypot(px + .5f - p.x, py + .5f - p.y) > r) continue; val k = py * w + px; if (near < far[k]) continue; far[k] = near; q[k] = ca; s[k] = cb } }
        fun picture(px: IntArray) = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        val bright = picture(s)
        // Light round the land at night: the same picture, very small, drawn large again.
        val glow = if (!dark) null else Bitmap.createBitmap(max(6, w / 40), max(6, h / 40), Bitmap.Config.ARGB_8888).also { b -> val small = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(bright, max(2, w / 14), max(2, h / 14), true), b.width, b.height, true)
            // It fades out before the edge of the picture, so that no edge is seen.
            for (y in 0 until b.height) for (x in 0 until b.width) { val rim = min(min(x, b.width - 1 - x), min(y, b.height - 1 - y)); val c = small.getPixel(x, y); b.setPixel(x, y, (c and 0xFFFFFF) or (((c ushr 24) * min(1f, rim / 3f)).toInt() shl 24)) } }
        return IslandArt(view, picture(q).asImageBitmap().also { it.prepareToDraw() }, bright.asImageBitmap().also { it.prepareToDraw() }, glow?.asImageBitmap())
    }
}

/** Where the name of a county is written: beside its coast. [west]: to the left of the point. */
private class CountyName(val names: List<String>, val lat: Double, val lon: Double, val west: Boolean)
private val COUNTY_NAMES = listOf(
    CountyName(listOf("連江縣"), 26.2, 119.0, true), CountyName(listOf("金門縣"), 25.9, 119.0, true),
    CountyName(listOf("桃園市"), 25.12, 121.06, true), CountyName(listOf("新竹市", "新竹縣"), 24.86, 120.88, true), CountyName(listOf("苗栗縣"), 24.6, 120.68, true), CountyName(listOf("臺中市"), 24.33, 120.52, true),
    CountyName(listOf("彰化縣"), 24.06, 120.36, true), CountyName(listOf("雲林縣"), 23.79, 120.16, true), CountyName(listOf("嘉義市", "嘉義縣"), 23.52, 120.1, true), CountyName(listOf("臺南市"), 23.15, 120.02, true),
    CountyName(listOf("高雄市"), 22.65, 120.24, true), CountyName(listOf("屏東縣"), 22.32, 120.56, true), CountyName(listOf("澎湖縣"), 23.95, 119.55, true),
    CountyName(listOf("基隆市"), 25.32, 122.02, false), CountyName(listOf("臺北市"), 25.05, 122.02, false), CountyName(listOf("新北市"), 24.78, 122.02, false), CountyName(listOf("宜蘭縣"), 24.51, 121.98, false),
    CountyName(listOf("南投縣"), 23.87, 120.68, false), CountyName(listOf("花蓮縣"), 23.42, 121.62, false), CountyName(listOf("臺東縣"), 22.86, 121.3, false))

/** 「花蓮」, "Hualien": the name without the word for county or city, where that word can be left out. */
internal fun shortCounty(name: String): String { if (I18n.current.hanScript()) return I18n.t(name).dropLast(1); return I18n.t(name).replace(Regex("\\s*(City|County|Şehri|Ciudad de |Condado de |Stadt|Landkreis)\\s*"), "").trim() }

/**
 * Taiwan in points of light, coloured by how hard it will shake, with the two waves on their way. The land is painted once for
 * a report; in every frame only the rings are drawn, and the shaken part of the land is the bright picture shown inside the
 * inner ring. [origin] is when the ground broke, on the clock of [frame].
 */
@Composable internal fun SeismicWarningIsland(incident: EewIncident, grades: Map<String, String>, place: SeismicPlace?, mine: String, origin: Long?, dark: Boolean, still: Boolean, frame: State<Long>, words: String, modifier: Modifier = Modifier) {
    val c = LocalContext.current.applicationContext; val density = LocalDensity.current; var box by remember { mutableStateOf(IntSize.Zero) }; val font = density.fontScale.coerceIn(1f, 1.3f); val names = with(density) { (if (I18n.current.hanScript()) 62f else 88f) * font * this.density }
    val art by produceState<IslandArt?>(null, incident.id, incident.serial, grades, dark, box, names) { if (box.width < 40 || box.height < 40) return@produceState; value = withContext(Dispatchers.Default) { runCatching { IslandPaint.art(IsleStage.land(c), box.width, box.height, names, dark, incident, grades, IslandPaint.owners(c)) }.getOrNull() } ?: value }
    val seen by androidx.compose.animation.core.animateFloatAsState(if (art == null) 0f else 1f, androidx.compose.animation.core.tween(if (still) 0 else 420), label = "island")
    Box(modifier.testTag("seismic-warning-map").onSizeChanged { box = it }.semantics { contentDescription = words }) {
        val a = art ?: return@Box
        val s = remember { Path() }; val front = remember { Path() }
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = seen }) {
            val v = a.view; val eq = if (SeismicGeo.visible(incident.latitude, incident.longitude)) Offset(v.land.x(incident.longitude!!), v.land.z(incident.latitude!!)) else null
            a.glow?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = .34f, filterQuality = FilterQuality.High) }
            drawImage(a.quiet)
            val wave = if (origin == null || eq == null) null else SeismicWavePhysics.wavefront(origin, frame.value, incident.depthKm ?: 10.0)
            fun ring(p: Path, km: Double, ground: Boolean) { p.rewind(); for (i in 0..120) { val t = i / 120f * 2 * PI.toFloat(); val x = eq!!.x + km.toFloat() * cos(t); val z = eq.y + km.toFloat() * sin(t); val o = v.at(x, if (ground) v.land.height(x, z) * Island.EX else 0f, z); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }; p.close() }
            if (wave != null && eq != null) { val red = if (dark) Color(0xFFFF4B3E) else Color(0xFFE5263C); val gold = if (dark) Color(0xFFFFB75A) else Color(0xFFD9820F)
                val sKm = wave.sSurfaceRadiusKm; val pKm = wave.pSurfaceRadiusKm
                if (pKm > 1 && pKm < 700) { ring(front, pKm, true); if (dark) drawPath(front, gold.copy(alpha = .16f), style = Stroke(6 * this.density)); drawPath(front, gold.copy(alpha = .85f), style = Stroke(1.5f * this.density)) }
                if (sKm > 1 && sKm < 700) {
                    ring(s, sKm, true); clipPath(s) { drawImage(a.shaken); if (dark) a.glow?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = .30f, filterQuality = FilterQuality.High) } }
                    val middle = v.at(eq.x, 0f, eq.y); val wide = (sKm * v.km).toFloat().coerceAtLeast(1f)
                    drawPath(s, Brush.radialGradient(0f to red.copy(alpha = .05f), .62f to red.copy(alpha = if (dark) .12f else .07f), 1f to red.copy(alpha = if (dark) .40f else .24f), center = middle, radius = wide))
                    // What follows the front: ever weaker rounds of little dots, running outwards with it.
                    for (n in 1..7) { val k = sKm - n * 9.0; if (k < 4) break; ring(front, k, false); drawPath(front, red.copy(alpha = (if (dark) .62f else .46f) * (1f - n / 8f)), style = Stroke(1.5f * this.density, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.1f, 3.1f * this.density)))) }
                    drawPath(s, red.copy(alpha = .16f), style = Stroke(15 * this.density)); drawPath(s, red.copy(alpha = .30f), style = Stroke(7 * this.density)); drawPath(s, if (dark) Color(0xFFFFDCCB) else red, style = Stroke(2.3f * this.density)) } }
            if (eq != null) { val o = v.at(eq.x, 0f, eq.y); val white = if (dark) Color(0xFFFFF1E6) else Color(0xFFE5263C); drawCircle(Brush.radialGradient(listOf(white.copy(alpha = .75f), Color.Transparent), o, 15 * this.density), 15 * this.density, o); drawCircle(white, 3.6f * this.density, o) }
            if (place != null && SeismicGeo.visible(place.lat, place.lon)) { val o = v.place(place.lat, place.lon); val beat = if (still) .5f else .5f + .5f * sin(frame.value % 1800 / 1800f * 2 * PI.toFloat()); drawCircle(Color(0xFF3B93FF).copy(alpha = .30f - .12f * beat), (10 + 5 * beat) * this.density, o); drawCircle(Color.White, 7.4f * this.density, o); drawCircle(Color(0xFF2D86FF), 5f * this.density, o) }
        }
        val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = seen }) { names(a.view, grades, mine, dark, font, paint) }
    }
}

private val STRAIT = setOf("連江縣", "金門縣", "澎湖縣")
/** The grade of every county beside its name. The person's own stands in a pill. */
private fun DrawScope.names(v: IslandView, grades: Map<String, String>, mine: String, dark: Boolean, font: Float, paint: Paint) {
    // Few rows fit on a low map: then the letters stay at their plain size, and the person's own county and the strongest are named.
    val font = if (size.height < 11 * 24.5f * font * density) 1f else font
    val c = drawContext.canvas.nativeCanvas; val d = density; val text = 14f * font * d; val chip = 20f * font * d; val line = 24.5f * font * d; val order = SeismicAlertThreshold.grades
    class Row(val name: CountyName, var x: Float, var y: Float, val grade: String?, val own: Boolean)
    val every = COUNTY_NAMES.map { n -> val o = v.at(v.land.x(n.lon), 0f, v.land.z(n.lat)); Row(n, o.x, o.y, n.names.mapNotNull { grades[it] }.maxByOrNull { order.indexOf(it) }, mine in n.names) }
    val fit = ((size.height - chip) / line).toInt() + 1
    val rows = every.groupBy { it.name.west && it.name.names[0] !in STRAIT }.flatMap { (_, side) -> if (side.count { it.name.names[0] !in STRAIT } <= fit) side else side.sortedByDescending { (if (it.own) 100 else 0) + order.indexOf(it.grade) }.take(fit) }.filter { fit >= 9 || it.name.names[0] !in STRAIT || it.own }
    // Names of one side stand clear of each other: each moves down as far as the one above it asks for.
    fun spread(all: List<Row>) { val s = all.sortedBy { it.y }; for (i in 1 until s.size) if (s[i].y - s[i - 1].y < line) s[i].y = s[i - 1].y + line; val over = (s.lastOrNull()?.y ?: 0f) + chip / 2 - size.height; if (over > 0) { s.last().y -= over; for (i in s.size - 2 downTo 0) if (s[i + 1].y - s[i].y < line) s[i].y = s[i + 1].y - line } }
    val sea = rows.filter { it.name.names[0] in STRAIT && it.name.names[0] != "澎湖縣" }; val hu = rows.firstOrNull { it.name.names[0] == "澎湖縣" }
    rows.forEach { it.y = it.y.coerceIn(chip / 2, size.height - chip / 2) }; sea.forEachIndexed { i, r -> r.y = chip / 2 + 2 * d + i * line }
    spread(rows.filter { it.name.west && it !in sea && it !== hu }); spread(rows.filter { !it.name.west && it.name.names[0] != "南投縣" })
    fun chipWidth(g: String?): Float { paint.typeface = BOLD; paint.textSize = text; return max(chip, paint.measureText(label(g)) + 9 * d) }
    fun nameWidth(r: Row): Float { paint.typeface = if (r.own) BOLD else MEDIUM; paint.textSize = text; return paint.measureText(shortCounty(r.name.names[0])) }
    // The islands in the strait keep to the left edge, and off the names of the coast.
    sea.forEach { it.x = 6 * d + nameWidth(it) + 6 * d + chipWidth(it.grade) }
    if (hu != null) { hu.x = 6 * d + nameWidth(hu) + 6 * d + chipWidth(hu.grade)
    val coast = rows.filter { it.name.west && it !in sea && it !== hu }.map { it.y to it.x - nameWidth(it) - chipWidth(it.grade) - 8 * d }
    val free = generateSequence(size.height * .30f) { it + 4 * d }.takeWhile { it < size.height - chip }.minByOrNull { y -> coast.filter { kotlin.math.abs(it.first - y) < line }.sumOf { max(0f, hu.x + 6 * d - it.second).toDouble() } * 10 + kotlin.math.abs(y - hu.y) }; if (free != null) hu.y = free }
    val shade = if (dark) 0xF0000000.toInt() else 0xF0FFFFFF.toInt(); val ink = if (dark) -1 else 0xFF16232E.toInt()
    for (r in rows) { val nw = nameWidth(r); val cw = chipWidth(r.grade); val whole = nw + 6 * d + cw; var left = if (r.name.west) r.x - whole else r.x; left = left.coerceIn(3 * d, max(3 * d, size.width - whole - (if (r.own) 7 else 3) * d))
        if (r.own) { val box = android.graphics.RectF(left - 11 * d, r.y - 15 * font * d, left + whole + 6 * d, r.y + 15 * font * d); paint.style = Paint.Style.FILL; paint.color = if (dark) 0xE634383F.toInt() else 0xF7FFFFFF.toInt(); if (!dark) paint.setShadowLayer(7 * d, 0f, 3 * d, 0x33335773); c.drawRoundRect(box, box.height() / 2, box.height() / 2, paint); paint.clearShadowLayer(); paint.style = Paint.Style.STROKE; paint.strokeWidth = .8f * d; paint.color = if (dark) 0x66FFFFFF else 0x1A16232E; c.drawRoundRect(box, box.height() / 2, box.height() / 2, paint); paint.style = Paint.Style.FILL }
        paint.typeface = if (r.own) BOLD else MEDIUM; paint.textSize = text; paint.color = ink; val base = r.y - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2; if (!r.own) paint.setShadowLayer(3.2f * d, 0f, 0f, shade); val name = shortCounty(r.name.names[0]); repeat(if (r.own) 1 else 2) { c.drawText(name, left, base, paint) }; paint.clearShadowLayer()
        val fill = ShakingInk.grade(r.grade, dark); val x = left + nw + 6 * d; val b = android.graphics.RectF(x, r.y - chip / 2, x + cw, r.y + chip / 2); val low = fill.copy(red = fill.red * .84f, green = fill.green * .84f, blue = fill.blue * .84f)
        paint.shader = android.graphics.LinearGradient(0f, b.top, 0f, b.bottom, fill.toArgb(), low.toArgb(), android.graphics.Shader.TileMode.CLAMP); c.drawRoundRect(b, 7 * font * d, 7 * font * d, paint); paint.shader = null
        paint.typeface = BOLD; paint.color = ShakingInk.on(low).toArgb(); val g = label(r.grade); c.drawText(g, x + (cw - paint.measureText(g)) / 2, r.y - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2, paint) }
}
private val BOLD: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); private val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
/** 「5強」 for those who read Han, "5+" for the others; a dash where nothing is known. */
internal fun label(grade: String?): String = when { grade == null -> "—"; I18n.current.hanScript() -> I18n.t(grade); else -> SeismicDisplayFormat.symbol(grade) }

/** The shaking on its way: strong behind the front, a tremor before it, and the person at the end of the line. [strong], [first]: how far each wave has come, 0…1. */
@Composable internal fun WaveOnItsWay(strong: () -> Float, first: () -> Float, dark: Boolean, still: Boolean, frame: State<Long>, modifier: Modifier = Modifier) {
    val line = remember { Path() }
    Canvas(modifier.testTag("seismic-warning-wave")) { val d = density; val y = size.height / 2; val end = size.width - 27 * d; val s = strong().coerceIn(0f, 1f) * end; val p = max(s, first().coerceIn(0f, 1f) * end); val t = if (still) 0f else frame.value % 100_000L / 1000f
        val red = if (dark) Color(0xFFFF3E55) else Color(0xFFE5263C); val orange = if (dark) Color(0xFFFF6A3C) else Color(0xFFEE4424); val gold = if (dark) Color(0xFFFFB648) else Color(0xFFF09A1E)
        if (p < end) drawLine((if (dark) Color.White else Color(0xFF16232E)).copy(alpha = .2f), Offset(p, y), Offset(end, y), 1.8f * d, StrokeCap.Round)
        if (p > 2 * d) { line.rewind(); var x = 0f; val high = size.height * .43f; var begun = false
            while (x <= p) { val phase = x / d * .54f - t * 9f; val a = if (x < s) { val k = x / s; (.30f + .70f * k * kotlin.math.sqrt(k)) * (.72f + .28f * sin(x / d * .113f + 1.3f - t * 2.1f)) * min(1f, (s - x) / (9 * d) + .30f) } else (.05f + .15f * (p - x) / max(1f, p - s)) * min(1f, (p - x) / (12 * d)); val o = y + sin(phase) * high * a; if (begun) line.lineTo(x, o) else { line.moveTo(x, o); begun = true }; x += 1.1f * d }
            val b = Brush.horizontalGradient(0f to red.copy(alpha = 0f), (.24f * s / p).coerceIn(.01f, .4f) to red.copy(alpha = .75f), (s / p * .92f).coerceIn(.41f, .95f) to orange, (s / p).coerceIn(.42f, .97f) + .01f to gold, 1f to gold.copy(alpha = .55f), startX = 0f, endX = p)
            if (dark) { drawPath(line, b, alpha = .13f, style = Stroke(11 * d, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(line, b, alpha = .22f, style = Stroke(6 * d, cap = StrokeCap.Round, join = StrokeJoin.Round)) }; drawPath(line, b, style = Stroke(2 * d, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        val me = Offset(end, y); drawCircle(Color(0xFF2D86FF).copy(alpha = .22f), 11 * d, me); drawCircle(Color.White, 7.6f * d, me); drawCircle(Color(0xFF2D86FF), 5.2f * d, me) }
}
