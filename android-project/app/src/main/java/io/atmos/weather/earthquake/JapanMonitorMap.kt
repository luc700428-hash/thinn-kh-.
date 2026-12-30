package io.atmos.weather.earthquake

import android.content.Context
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.util.zip.GZIPInputStream
import kotlin.math.cos
import io.atmos.weather.ui.rasterCached

/** Japan's 47 prefectures (地球地図日本, 国土地理院), simplified, in longitude / latitude. */
internal class JapanPrefectureAtlas private constructor(val prefectures: List<Prefecture>) {
    class Prefecture(val name: String, val path: Path, val bounds: RectF) {
        val centerLon get() = bounds.centerX().toDouble()
        val centerLat get() = bounds.centerY().toDouble()
    }
    companion object {
        const val JAPAN = "maps/japan_prefectures.tkjp"
        const val MALAYSIA = "maps/malaysia_states.tkjp"
        /** Coastlines of Malaysia's neighbours (Sumatra, Java, Borneo, the Philippines …), unnamed. */
        const val SEA_COAST = "maps/sea_coast.tkjp"
        private val cache = java.util.concurrent.ConcurrentHashMap<String, JapanPrefectureAtlas>()
        fun cachedOrNull(asset: String = JAPAN) = cache[asset]
        suspend fun load(ctx: Context, asset: String = JAPAN): JapanPrefectureAtlas? = cache[asset] ?: withContext(Dispatchers.IO) {
            runCatching {
                DataInputStream(GZIPInputStream(ctx.assets.open(asset)).buffered()).use { input ->
                    val magic = ByteArray(8); input.readFully(magic); require(String(magic, Charsets.US_ASCII) == "TKJPN001")
                    val n = input.readInt(); require(n in 1..2000)
                    JapanPrefectureAtlas(List(n) {
                        val name = ByteArray(input.readUnsignedShort()).also { input.readFully(it) }.toString(Charsets.UTF_8)
                        val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
                        val bounds = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
                        repeat(input.readInt().also { require(it in 1..5000) }) {
                            val count = input.readInt(); require(count in 1..200_000)
                            for (i in 0 until count) {
                                val x = input.readFloat(); val y = input.readFloat()
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                bounds.union(x, y)
                            }
                            path.close()
                        }
                        Prefecture(name, path, bounds)
                    })
                }
            }.getOrNull()?.also { cache[asset] = it }
        }
    }
}

/** The area a map opens on: its centre and its size in kilometres. */
internal data class RegionBox(val lat: Double, val lon: Double, val widthKm: Double, val heightKm: Double) {
    companion object {
        private fun of(south: Double, north: Double, west: Double, east: Double): RegionBox {
            val lat = (south + north) / 2
            return RegionBox(lat, (west + east) / 2, (east - west) * 111.2 * cos(Math.toRadians(lat)), (north - south) * 111.2)
        }
        /** Yonaguni (122.9° E, 24° N) to Shiretoko and Wakkanai (146° E, 45.6° N). */
        val JAPAN = of(24.0, 45.6, 122.9, 146.0)
        /** Peninsular Malaysia, Sarawak and Sabah, with northern Sumatra beside them. */
        val MALAYSIA = of(.6, 7.6, 98.0, 119.4)
    }
}

/** A flat map of Japan, fitted between the header and the sheet, that the user can pinch and pan. */
internal class JapanProjection(w: Float, h: Float, left: Float, top: Float, bottom: Float, val zoom: Float, val pan: Offset,
                               focusLon: Double = RegionBox.JAPAN.lon, focusLat: Double = RegionBox.JAPAN.lat,
                               widthKm: Double = RegionBox.JAPAN.widthKm, heightKm: Double = RegionBox.JAPAN.heightKm) {
    private val cosLat = cos(Math.toRadians(focusLat))
    private val aw = (w - left).coerceAtLeast(1f); private val ah = (h - top - bottom).coerceAtLeast(120f)
    val center = Offset(left + aw / 2, top + ah / 2)
    /** Pixels per kilometre at this zoom: the whole box fits, with a small margin. */
    val pxPerKm = (minOf(aw / widthKm, ah / heightKm) * .94 * zoom).toFloat()
    private val lon0 = focusLon; private val lat0 = focusLat
    fun x(lon: Double) = center.x + pan.x + ((lon - lon0) * 111.2 * cosLat * pxPerKm).toFloat()
    fun y(lat: Double) = center.y + pan.y - ((lat - lat0) * 111.2 * pxPerKm).toFloat()
    fun point(lat: Double, lon: Double) = Offset(x(lon), y(lat))
    /** The matrix that turns longitude / latitude paths into pixels. */
    fun matrix() = android.graphics.Matrix().apply {
        setTranslate((-lon0).toFloat(), (-lat0).toFloat())
        postScale((111.2 * cosLat * pxPerKm).toFloat(), (-111.2 * pxPerKm).toFloat())
        postTranslate(center.x + pan.x, center.y + pan.y)
    }
}

/**
 * The monitor's map in Japan: prefectures (tinted by the expected intensity while a JMA warning is
 * on), NIED's stations coloured by live intensity, the P and S waves, the epicentre and you.
 */
@Composable internal fun JapanMonitorMap(dark: Boolean, stations: List<SeismicStation>, incident: EewIncident?, epicenter: Pair<Double, Double>?,
                                         depthKm: Double, waveOrigin: Long?, clock: State<Long>, here: AbroadEew.Place?, pulse: State<Float>,
                                         zoom: Float, pan: Offset, onView: (Float, Offset) -> Unit, insetLeft: Float, insetTop: Float, insetBottom: Float,
                                         region: AbroadEew.Region = AbroadEew.Region.JAPAN) {
    val ctx = LocalContext.current
    val malaysia = region == AbroadEew.Region.MALAYSIA
    val asset = if (malaysia) JapanPrefectureAtlas.MALAYSIA else JapanPrefectureAtlas.JAPAN
    val atlas by produceState(JapanPrefectureAtlas.cachedOrNull(asset), asset) { if (value == null) value = JapanPrefectureAtlas.load(ctx, asset) }
    val coast by produceState(JapanPrefectureAtlas.cachedOrNull(JapanPrefectureAtlas.SEA_COAST), malaysia) {
        if (malaysia && value == null) value = JapanPrefectureAtlas.load(ctx, JapanPrefectureAtlas.SEA_COAST) }
    val latestZoom by rememberUpdatedState(zoom); val latestPan by rememberUpdatedState(pan)
    val focus = epicenter ?: here?.let { it.lat to it.lon }
    // The whole country by default; around the quake (about 900 km across) while one is shown.
    // Japan: the whole country; Malaysia: the peninsula and Borneo with Sumatra beside them.
    // The country's bounds (Japan: Yonaguni to Hokkaido; Malaysia: the peninsula to Sabah) fitted
    // inside the free area, both ways, so nothing is cut off on a narrow phone.
    val box = if (epicenter != null) (if (malaysia) RegionBox(epicenter.first, epicenter.second, 1600.0, 1600.0) else RegionBox(epicenter.first, epicenter.second, 900.0, 900.0))
        else if (malaysia) RegionBox.MALAYSIA else RegionBox.JAPAN
    val focusLat = box.lat
    val focusLon = box.lon
    val estimate = remember(incident?.id, incident?.serial, atlas) {
        val a = atlas; val i = incident
        if (a == null || i?.latitude == null || i.longitude == null) emptyMap()
        else a.prefectures.associate { p ->
            val km = SeismicWavePhysics.epicentralKm(i.latitude, i.longitude, p.centerLat, p.centerLon)
            p.name to (AbroadEew.estimate(i.magnitude, i.depthKm, km)?.let { AbroadEew.cwaGrade(it) } ?: "0")
        }
    }
    val fill = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        if (dark) listOf(Color.Black, Color.Black) else listOf(io.atmos.weather.ui.brandColor(0xFFD8F1EA), io.atmos.weather.ui.brandColor(0xFFC5EADF))))
        .pointerInput(Unit) {
            detectTransformGestures { centroid, move, factor, _ ->
                if (!factor.isFinite() || factor <= 0f) return@detectTransformGestures
                val next = (latestZoom * factor).coerceIn(1f, 12f)
                val c = Offset(size.width / 2f, size.height / 2f)
                val anchor = centroid - c
                onView(next, anchor + (latestPan - anchor) * (next / latestZoom) + move)
            }
        }) {
        // Prefectures: drawn once into a bitmap, again only when the view or the estimate changes.
        val land = if (dark) Color(0xFF151515) else Color.White.copy(alpha = .85f)
        val edge = if (dark) Color.White.copy(alpha = .75f) else Color(0xFF3C5A52)
        Spacer(Modifier.fillMaxSize().rasterCached {
            val a = atlas ?: return@rasterCached
            val pr = JapanProjection(size.width, size.height, insetLeft, insetTop, insetBottom, zoom, pan, focusLon, focusLat, box.widthKm, box.heightKm)
            val canvas = drawContext.canvas.nativeCanvas
            canvas.save(); canvas.concat(pr.matrix())
            val px = pr.pxPerKm * 111.2f
            // Neighbouring coasts, quieter than the country itself.
            coast?.let { c ->
                fill.style = android.graphics.Paint.Style.FILL; fill.color = (if (dark) Color(0xFF0E0E0E) else Color.White.copy(alpha = .45f)).toArgb()
                c.prefectures.forEach { canvas.drawPath(it.path, fill) }
                fill.style = android.graphics.Paint.Style.STROKE; fill.color = edge.copy(alpha = .35f).toArgb(); fill.strokeWidth = (.6f * density) / px
                c.prefectures.forEach { canvas.drawPath(it.path, fill) }
            }
            a.prefectures.forEach { pref ->
                val g = estimate[pref.name]
                val c = if (g != null && g != "0") SeismicIntensityColors.color(g).copy(alpha = .55f).compositeOver(land) else land
                fill.style = android.graphics.Paint.Style.FILL; fill.color = c.toArgb()
                canvas.drawPath(pref.path, fill)
            }
            fill.style = android.graphics.Paint.Style.STROKE; fill.color = edge.toArgb(); fill.strokeWidth = (.8f * density) / px
            fill.strokeJoin = android.graphics.Paint.Join.ROUND
            a.prefectures.forEach { canvas.drawPath(it.path, fill) }
            canvas.restore()
        })
        Canvas(Modifier.fillMaxSize()) {
            val pr = JapanProjection(size.width, size.height, insetLeft, insetTop, insetBottom, zoom, pan, focusLon, focusLat, box.widthKm, box.heightKm)
            // Stations: quiet ones small, shaking ones larger and in the intensity colour.
            stations.forEach { s ->
                val lat = s.latitude ?: return@forEach; val lon = s.longitude ?: return@forEach
                val at = pr.point(lat, lon)
                if (at.x < -10 || at.y < -10 || at.x > size.width + 10 || at.y > size.height + 10) return@forEach
                val i = s.intensity
                when {
                    i == null -> drawCircle(Color(0xFF8E8E93).copy(alpha = .35f), 1.6.dp.toPx(), at)
                    i < .5 -> drawCircle(quietColor(i).copy(alpha = .85f), 2.dp.toPx(), at)
                    else -> {
                        val c = SeismicIntensityColors.color(SeismicLiveIntensity.grade(i))
                        if (i >= 3) drawCircle(c.copy(alpha = .22f * pulse.value), (4 + i * .7).toFloat().dp.toPx(), at)
                        drawCircle(c, (2.6 + i * .18).toFloat().dp.toPx(), at)
                    }
                }
            }
            val t = clock.value
            epicenter?.let { (la, lo) ->
                val c = pr.point(la, lo)
                if (waveOrigin != null) SeismicWavePhysics.wavefront(waveOrigin, t, depthKm, taiwan = false)?.let { w ->
                    drawCircle(Color(0xFF64D2FF), (w.pSurfaceRadiusKm * pr.pxPerKm).toFloat(), c, style = Stroke(2.dp.toPx()))
                    val sR = (w.sSurfaceRadiusKm * pr.pxPerKm).toFloat()
                    drawCircle(Color(0xFFFF453A).copy(alpha = .16f), sR, c)
                    drawCircle(Color(0xFFFF453A), sR, c, style = Stroke(2.5.dp.toPx()))
                }
                val r = 9.dp.toPx()
                drawLine(Color(0xFFBF5AF2), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), 3.5.dp.toPx())
                drawLine(Color(0xFFBF5AF2), Offset(c.x - r, c.y + r), Offset(c.x + r, c.y - r), 3.5.dp.toPx())
            }
            here?.let { p ->
                val c = pr.point(p.lat, p.lon)
                drawCircle(Color.White, 7.dp.toPx(), c); drawCircle(Color(0xFF0A84FF), 5.dp.toPx(), c)
            }
        }
    }
}

private fun quietColor(i: Double): Color = when {
    i < -2 -> Color(0xFF3A6EA5)
    i < -1 -> Color(0xFF3E9BC4)
    i < 0 -> Color(0xFF45B9A8)
    else -> Color(0xFF7CCB7A)
}

private fun Color.compositeOver(under: Color): Color {
    val a = alpha + under.alpha * (1 - alpha)
    if (a <= 0f) return Color.Transparent
    return Color((red * alpha + under.red * under.alpha * (1 - alpha)) / a, (green * alpha + under.green * under.alpha * (1 - alpha)) / a,
        (blue * alpha + under.blue * under.alpha * (1 - alpha)) / a, a)
}

/** The warning page's map abroad: the region around the epicentre, with the waves and where you are. */
@Composable internal fun AbroadWarningMap(incident: EewIncident, region: AbroadEew.Region, clock: State<Long>, modifier: Modifier) {
    val ctx = LocalContext.current
    val dark = androidx.compose.material3.MaterialTheme.colorScheme.background.red < .5f
    var zoom by remember(incident.id) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var pan by remember(incident.id) { mutableStateOf(Offset.Zero) }
    val here = remember(incident.id) { AbroadEew.place(ctx) }
    val pulse = remember { mutableStateOf(0f) }
    val epicenter = incident.latitude?.let { la -> incident.longitude?.let { lo -> la to lo } }
    Box(modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))) {
        JapanMonitorMap(dark, emptyList(), incident, epicenter, incident.depthKm ?: 10.0, incident.originAtMs ?: incident.issuedAtMs, clock, here, pulse,
            zoom, pan, { z, p -> zoom = z; pan = p }, 0f, 0f, 0f, region)
    }
}
