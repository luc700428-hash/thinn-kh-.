package io.atmos.weather.transit

import io.atmos.weather.ui.locale

import android.content.Context
import android.location.Geocoder
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.life.NlscTiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/** The little heading-up street map beside the speed, as in a navigation app. */
object DriveMap {
    /** The marker for your car on the map. */
    enum class Arrow(val label: String) { NAV("藍色導航"), CHEVRON("黃色尖角"), PUCK("圓點光束"), CAR("小車") }

    /** Web-Mercator pixels at zoom [z] for 256-pixel tiles. */
    fun world(lat: Double, lon: Double, z: Int): Pair<Double, Double> {
        val n = 256.0 * (1 shl z)
        val s = sin(Math.toRadians(lat.coerceIn(-85.0, 85.0)))
        return (lon + 180) / 360 * n to (.5 - ln((1 + s) / (1 - s)) / (4 * PI)) * n
    }

    /** Closer in town, wider on the freeway, so about the next 10–20 seconds are on screen. */
    /** Street level (zoom 19, every building and house number) when slow, wider as you speed up. */
    fun zoomFor(kmh: Int) = when { kmh < 25 -> 19; kmh < 50 -> 18; kmh < 90 -> 17; else -> 16 }

    /** The map's look: night colours, the daytime map, or the latest aerial photo with road names. */
    enum class Look(val label: String, internal val layers: List<NlscTiles.Layer>, val night: Boolean) {
        AUTO("自動", listOf(NlscTiles.Layer.MAP), false),
        NIGHT("夜間", listOf(NlscTiles.Layer.MAP), true), DAY("白天", listOf(NlscTiles.Layer.MAP), false),
        PHOTO("衛星", listOf(NlscTiles.Layer.PHOTO, NlscTiles.Layer.LABELS), false);
        /** 自動: the night map from sunset to sunrise where you are, the day map otherwise. */
        fun resolve(lat: Double, lon: Double, nowMs: Long): Look = if (this != AUTO) this else if (sunAltitude(lat, lon, nowMs) < -2) NIGHT else DAY
    }

    /** The sun's height above the horizon in degrees (NOAA's short formula, good to a fraction of a degree). */
    fun sunAltitude(lat: Double, lon: Double, nowMs: Long): Double {
        val d = nowMs / 86_400_000.0 - 10_957.5          // days since J2000.0
        val g = Math.toRadians((357.529 + 0.98560028 * d) % 360)
        val q = (280.459 + 0.98564736 * d) % 360
        val l = Math.toRadians(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val dec = Math.asin(sin(e) * sin(l))
        val ra = Math.toDegrees(kotlin.math.atan2(kotlin.math.cos(e) * sin(l), kotlin.math.cos(l)))
        val gmst = (18.697374558 + 24.06570982441908 * d) % 24 * 15
        val ha = Math.toRadians(((gmst + lon - ra) % 360 + 540) % 360 - 180)
        val phi = Math.toRadians(lat)
        return Math.toDegrees(Math.asin(sin(phi) * sin(dec) + kotlin.math.cos(phi) * kotlin.math.cos(dec) * kotlin.math.cos(ha)))
    }

    /** The road you are on: the freeway itself, else the street the phone's geocoder names. */
    @Suppress("DEPRECATION")
    suspend fun streetName(ctx: Context, lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        if (android.os.Build.FINGERPRINT.orEmpty().contains("robolectric") || !Geocoder.isPresent()) return@withContext null
        runCatching {
            Geocoder(ctx, io.atmos.weather.ui.I18n.locale).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { a ->
                a.thoroughfare?.takeIf { it.isNotBlank() } ?: a.featureName?.takeIf { f -> f.isNotBlank() && f.none { it.isDigit() } }
            }
        }.getOrNull()
    }

    /** The marker, pointing up, centred on (0, 0); [s] is one dp. */
    fun DrawScope.arrow(style: Arrow, s: Float) {
        when (style) {
            Arrow.NAV -> {
                val p = Path().apply { moveTo(0f, -15 * s); lineTo(11 * s, 12 * s); lineTo(0f, 6 * s); lineTo(-11 * s, 12 * s); close() }
                drawCircle(Color.Black.copy(alpha = .28f), 19 * s, Offset(0f, 2 * s))
                drawPath(p, Color.White, style = Stroke(5 * s, join = StrokeJoin.Round))
                drawPath(p, Color(0xFF1A73E8))
            }
            Arrow.CHEVRON -> {
                val p = Path().apply { moveTo(0f, -16 * s); lineTo(12 * s, 13 * s); lineTo(0f, 7 * s); lineTo(-12 * s, 13 * s); close() }
                drawPath(p, Color.Black.copy(alpha = .55f), style = Stroke(4 * s, join = StrokeJoin.Round))
                drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE066), Color(0xFFFFB800)), -16 * s, 13 * s))
            }
            Arrow.PUCK -> {
                val beam = Path().apply { moveTo(0f, 0f); lineTo(-16 * s, -34 * s); lineTo(16 * s, -34 * s); close() }
                drawPath(beam, Brush.verticalGradient(listOf(Color(0x001A73E8), Color(0x881A73E8)), -34 * s, 0f))
                drawCircle(Color(0xFF1A73E8).copy(alpha = .22f), 20 * s)
                drawCircle(Color.White, 10 * s)
                drawCircle(Color(0xFF1A73E8), 7.5f * s)
            }
            Arrow.CAR -> {
                drawRoundRect(Color.Black.copy(alpha = .35f), Offset(-9 * s, -14 * s), androidx.compose.ui.geometry.Size(18 * s, 30 * s),
                    androidx.compose.ui.geometry.CornerRadius(7 * s))
                drawRoundRect(Color(0xFFFF3B30), Offset(-8 * s, -15 * s), androidx.compose.ui.geometry.Size(16 * s, 29 * s),
                    androidx.compose.ui.geometry.CornerRadius(6 * s))
                drawRoundRect(Color(0xFF1C2833), Offset(-6 * s, -8 * s), androidx.compose.ui.geometry.Size(12 * s, 6 * s),
                    androidx.compose.ui.geometry.CornerRadius(2 * s))
                drawRoundRect(Color(0xFF1C2833), Offset(-6 * s, 6 * s), androidx.compose.ui.geometry.Size(12 * s, 4 * s),
                    androidx.compose.ui.geometry.CornerRadius(2 * s))
                drawCircle(Color(0xFFFFF4C2), 1.6f * s, Offset(-5 * s, -13.5f * s)); drawCircle(Color(0xFFFFF4C2), 1.6f * s, Offset(5 * s, -13.5f * s))
            }
        }
    }
}

/**
 * Heading-up street map (臺灣通用電子地圖, night colours) with your marker two thirds down, the
 * freeway ahead traced in blue, the next camera as a dot, the speed-limit sign in the corner and
 * the road's name along the bottom, as Google Maps shows it while navigating.
 */
@Composable
internal fun DriveMiniMap(lat: Double, lon: Double, heading: Double, speed: Int, arrow: DriveMap.Arrow, road: String?,
                          ahead: List<Pair<Double, Double>>, camera: Pair<Double, Double>?, cameraColor: Color,
                          modifier: Modifier = Modifier, chosen: DriveMap.Look = DriveMap.Look.AUTO, tilt: Boolean = true,
                          nearby: List<Triple<Double, Double, Color>> = emptyList(), corner: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current
    val look = chosen.resolve(lat, lon, System.currentTimeMillis())
    val z = DriveMap.zoomFor(speed)
    // Glide between fixes (about one a second) instead of jumping.
    val wx = remember { Animatable(0f) }; val wy = remember { Animatable(0f) }
    val turn = remember { Animatable(heading.toFloat()) }
    // Floats are exact to well under a pixel only near their origin: animate offsets from a tile
    // corner fixed at the first fix (and moved only on a zoom change or a long way off).
    var origin by remember { mutableStateOf(Triple(-1, 0.0, 0.0)) }
    LaunchedEffect(lat, lon, z) {
        val (x, y) = DriveMap.world(lat, lon, z)
        val o = origin
        if (o.first != z || hypot(x - o.second, y - o.third) > 30_000) {
            origin = Triple(z, floor(x / 256) * 256, floor(y / 256) * 256)
            wx.snapTo((x - origin.second).toFloat()); wy.snapTo((y - origin.third).toFloat())
        } else if (hypot(x - o.second - wx.value, y - o.third - wy.value) > 900) {
            wx.snapTo((x - o.second).toFloat()); wy.snapTo((y - o.third).toFloat())
        } else {
            launch { wx.animateTo((x - o.second).toFloat(), tween(950, easing = LinearEasing)) }
            wy.animateTo((y - o.third).toFloat(), tween(950, easing = LinearEasing))
        }
    }
    LaunchedEffect(heading) {
        // The short way round (350° → 10° turns 20°, not 340°).
        val from = turn.value
        val d = ((heading.toFloat() - from) % 360 + 540) % 360 - 180
        turn.animateTo(from + d, tween(700))
    }
    val version = NlscTiles.version.intValue
    val ready = origin.first == z
    val ox = origin.second; val oy = origin.third
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF15191F))
        .border(.75.dp, Color.White.copy(alpha = .14f), RoundedCornerShape(20.dp))
        .semantics { contentDescription = io.atmos.weather.ui.trd("小地圖" + (road?.let { "，$it" } ?: "")) }) {
        // 3D: the map plane leans back around your marker, like a navigation app's driving view.
        val anchorY = if (road.isNullOrBlank()) (if (tilt) .74f else .66f) else (if (tilt) .68f else .58f)
        val plane = if (tilt) Modifier.graphicsLayer {
            rotationX = 52f; cameraDistance = 12f
            transformOrigin = TransformOrigin(.5f, anchorY)
        } else Modifier
        Canvas(Modifier.fillMaxSize().then(plane)) {
            if (version < 0) return@Canvas   // read so a landed tile redraws
            // About 1.5 screen pixels per map pixel: building outlines and road names stay sharp.
            val tile = 128.dp.toPx(); val k = tile / 256f
            val anchor = Offset(size.width / 2, size.height * anchorY)
            if (!ready) return@Canvas
            val meX = ox + wx.value; val meY = oy + wy.value
            fun screen(px: Double, py: Double) = Offset(anchor.x + ((px - meX) * k).toFloat(), anchor.y + ((py - meY) * k).toFloat())
            rotate(-turn.value, anchor) {
                // Tiles: every one within the rotated view's reach.
                // Flat: a circle around you. 3D: far further ahead (the plane recedes to the horizon) but
                // only a wedge in front, so the tile count stays about the same.
                val ahead3d = if (tilt) 3.2 else .8
                val reach = hypot(size.width.toDouble(), size.height.toDouble()) * ahead3d / k
                val x0 = floor((meX - reach) / 256).toInt(); val x1 = floor((meX + reach) / 256).toInt()
                val y0 = floor((meY - reach) / 256).toInt(); val y1 = floor((meY + reach) / 256).toInt()
                val hr = Math.toRadians(turn.value.toDouble()); val sh = sin(hr); val ch = kotlin.math.cos(hr)
                val back = size.height * (1 - anchorY) / k + 200; val side = size.width / 2 / k + 200
                fun inView(tx: Int, ty: Int): Boolean {
                    if (!tilt) return true
                    val dx = tx * 256.0 + 128 - meX; val dy = ty * 256.0 + 128 - meY
                    val fwd = dx * sh - dy * ch; val lat = abs(dx * ch + dy * sh)
                    return fwd > -back && fwd < reach && lat < side + fwd.coerceAtLeast(0.0) * .85
                }
                val keys = HashSet<String>(); var any = false
                for (layer in look.layers) for (tx in x0..x1) for (ty in y0..y1) {
                    if (!inView(tx, ty)) continue
                    val zz = minOf(z, layer.maxZ)
                    keys += NlscTiles.key(layer, zz, tx, ty)
                    val img = NlscTiles.get(layer, zz, tx, ty)
                    val at = screen(tx * 256.0, ty * 256.0)
                    if (img != null) { if (layer == look.layers[0]) any = true
                        drawImage(img, dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()),
                            dstSize = IntSize(tile.roundToInt() + 1, tile.roundToInt() + 1), colorFilter = if (look.night) NlscTiles.night else null,
                            filterQuality = FilterQuality.Medium) }
                    else NlscTiles.request(ctx, layer, zz, tx, ty)
                }
                NlscTiles.wanted = keys
                // No tiles yet (or offline): a faint grid so the map still reads as a map.
                if (!any) {
                    val step = 48.dp.toPx()
                    val big = size.maxDimension * (if (tilt) 4 else 1)
                    val shift = Offset((((-meX * k) % step + step) % step).toFloat(), (((-meY * k) % step + step) % step).toFloat())
                    var gx = -big + shift.x
                    while (gx < big * 2) { drawLine(Color.White.copy(alpha = .06f), Offset(gx, -big), Offset(gx, big * 2), 1f); gx += step }
                    var gy = -big + shift.y
                    while (gy < big * 2) { drawLine(Color.White.copy(alpha = .06f), Offset(-big, gy), Offset(big * 2, gy), 1f); gy += step }
                }
                // The freeway ahead, as a route line.
                if (ahead.size >= 2) {
                    val p = Path()
                    ahead.forEachIndexed { i, (la, lo) -> val (px, py) = DriveMap.world(la, lo, z); val o = screen(px, py); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
                    drawPath(p, Color(0xFF0B57D0), style = Stroke(9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(p, Color(0xFF4C8DF6), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                // Every camera around, small; the one you are heading for, large.
                nearby.forEach { (la, lo, c) ->
                    val (px, py) = DriveMap.world(la, lo, z); val o = screen(px, py)
                    drawCircle(Color.White, 5.dp.toPx(), o); drawCircle(c, 3.6f.dp.toPx(), o)
                }
                camera?.let { (la, lo) ->
                    val (px, py) = DriveMap.world(la, lo, z); val o = screen(px, py)
                    drawCircle(Color.White, 8.dp.toPx(), o); drawCircle(cameraColor, 6.dp.toPx(), o)
                }
            }
        }
        // The marker and the horizon haze stay upright, outside the leaning plane.
        Canvas(Modifier.fillMaxSize()) {
            if (!ready) return@Canvas
            val anchor = Offset(size.width / 2, size.height * anchorY)
            translate(anchor.x, anchor.y) { scale(1f, if (tilt) .8f else 1f, Offset.Zero) { with(DriveMap) { arrow(arrow, 1.dp.toPx()) } } }
            // Fade the far edge, where the road runs off, as navigation apps do.
            val haze = if (look.night || look == DriveMap.Look.PHOTO) 0xEE15191F else 0x99E9EEF3
            drawRect(Brush.verticalGradient(listOf(Color(haze), Color.Transparent), 0f, size.height * (if (tilt) .34f else .22f)))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(7.dp)) { corner() }
        if (!road.isNullOrBlank()) {
            // Real street names: not run through the translation table.
            androidx.compose.material3.Text(io.atmos.weather.ui.tr(road), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(99.dp)).background(Color(0xE61C1F24)).border(.5.dp, Color.White.copy(alpha = .18f), RoundedCornerShape(99.dp))
                    .padding(horizontal = 11.dp, vertical = 4.dp))
        }
    }
}

