package io.atmos.weather.santa

import io.atmos.weather.ui.appleFace
import io.atmos.weather.ui.iosJellyPress
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.geometry.isSpecified
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.ui.AppSystemBars
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.IOS27RoundControl
import io.atmos.weather.ui.WorkspacePageDialog
import io.atmos.weather.ui.appleBouncingScroll
import io.atmos.weather.ui.locale
import io.atmos.weather.ui.rememberAppleReduceMotion
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToLong
import io.atmos.weather.ui.AppText as Text

private val Ink = Color(0xFFF5F7FF)
private val Soft = Color(0xFFB9C3DD)
private val Gold = Color(0xFFFFD36B)
private val Holly = Color(0xFFE5383B)
private val Pine = Color(0xFF2FB277)
private val CardFill = Color.White.copy(alpha = .07f)
private val CardEdge = Color.White.copy(alpha = .12f)

/** The clock the tracker runs on: the real time, ticking once a second. */
@Composable
internal fun rememberSantaClock(): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { delay(1000L - System.currentTimeMillis() % 1000L); now = Instant.now() } }
    return now
}

/** The Christmas Eve page, a night sky of its own whatever the app's appearance. */
@Composable
fun SantaTrackerPage(snapshot: WeatherSnapshot?, onClose: () -> Unit) {
    WorkspacePageDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false), edgeToEdge = true) {
        AppSystemBars(true)
        val now = rememberSantaClock()
        val zone = remember(snapshot?.timeZoneId) { runCatching { ZoneId.of(snapshot?.timeZoneId) }.getOrNull() ?: ZoneId.systemDefault() }
        SantaTrackerContent(now, snapshot?.city?.coordinate?.let { it.latitude to it.longitude }, snapshot?.city?.name, zone, onClose)
    }
}

/** The whole page at one moment (also rendered by the tests at chosen times). */
@Composable
internal fun SantaTrackerContent(now: Instant, home: Pair<Double, Double>?, homeName: String?, zone: ZoneId, onClose: () -> Unit) {
    val fix = SantaRoute.fix(now, zone)
    val reduce = rememberAppleReduceMotion()
    // The night behind everything is what the glass on this page bends.
    val backdrop = io.atmos.weather.ui.rememberThinnBackdrop()
    CompositionLocalProvider(io.atmos.weather.ui.LocalThinnBackdrop provides backdrop) { Box(Modifier.fillMaxSize()) {
        io.atmos.weather.ui.ThinnBackdropCapture(backdrop, Modifier.matchParentSize()) { Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xFF070C1F), Color(0xFF0E1734), Color(0xFF1A1636))))) }
        Snowfall(Modifier.matchParentSize(), reduce)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                IOS27RoundControl("‹", onClose, Modifier.align(Alignment.CenterStart), fill = Color.White.copy(alpha = .12f), foreground = Ink)
                Text("聖誕老人追蹤器", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 54.dp))
            }
            Box(Modifier.fillMaxSize().appleBouncingScroll().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (io.atmos.weather.widgets.game.three.Engine3.broken || io.atmos.weather.ui.LiquidGlassKit.softwareRenderedDevice) GlobeCard(now, fix, home, reduce)
                    else SkyCard(fix, home, homeName, zone)
                    Headline(now, fix, zone)
                    when (fix.phase) {
                        SantaRoute.Phase.PREPARING -> PrepCard(now, fix)
                        else -> { FlightStrip(now, fix, zone); Stats(fix, reduce) }
                    }
                    if (home != null) YourHome(now, fix, home, homeName, zone)
                    if (fix.phase != SantaRoute.Phase.PREPARING) RecentStops(now, fix, zone)
                }
            }
        }
    } }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardFill).border(1.dp, CardEdge, RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/**
 * The world by night with Santa flying over it, painted by the graphics chip on a thread of its own: the
 * page below may do what it likes, the flight goes on evenly. One finger looks round him (or turns the whole
 * world, when it is seen whole), two fingers go nearer or farther, all the way from the sleigh to the ball.
 */
@Composable
private fun SkyCard(fix: SantaRoute.Fix, home: Pair<Double, Double>?, homeName: String?, zone: ZoneId) {
    val homeLabel = homeLabel(home, homeName)
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val world = remember(home) { santaWorld(ctx, home, zone) }
    var far by remember { mutableFloatStateOf(0f) }
    var moved by remember { mutableStateOf(false) }
    fun back() { world.round = 0f; world.rise = 0f; world.overLat = 0f; world.overLon = 0f; world.turn = 0f; world.free(); moved = false }
    fun go(f: Float) { far = f; world.far = f }
    val flying = fix.phase == SantaRoute.Phase.FLYING
    // Counts the pictures, so that the names keep to their places; read only where they are drawn.
    val beat = remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { withFrameNanos { if (!io.atmos.weather.ui.DecorFrames.atRest) beat.intValue++ } } }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(80)
    val style = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = .85f), Offset(0f, 1f), 7f))
    val names = remember(I18n.revision, homeLabel) { HashMap<Int, androidx.compose.ui.text.TextLayoutResult>() }
    val high = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .60f).coerceIn(300f, 640f).dp
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(high).clip(RoundedCornerShape(30.dp)).background(Color(0xFF050A1A)).border(1.dp, CardEdge, RoundedCornerShape(30.dp)).pointerInput(world) {
            // One finger looks round or turns the ball. Two go nearer or farther and do nothing else: the
            // place between them stays between them, north stays up, and lifting one of them moves nothing.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false); var two = false; var going = false; var slid = Offset.Zero
                while (true) {
                    val e = awaitPointerEvent(); if (e.changes.any { it.isConsumed }) break; val down = e.changes.filter { it.pressed && it.previousPressed }; if (e.changes.none { it.pressed }) break
                    val globe = far >= .5f; val high = size.height.toFloat().coerceAtLeast(1f)
                    if (down.size >= 2) {
                        two = true; val by = e.calculateZoom(); val mid = e.calculateCentroid(useCurrent = false)
                        if (by > 0f && by != 1f && mid.isSpecified) { if (!globe) go((far - kotlin.math.ln(by) * .30f).coerceIn(0f, .42f)) else {
                            world.hold(); val was = world.zoom; val now = (was * by).coerceIn(1f, io.atmos.weather.widgets.game.three.SantaWorld.NEAREST); val k = (world.span(was) - world.span(now)) / high
                            world.pinLat = (world.pinLat - (mid.y - size.height / 2f) * k).coerceIn(-85f, 85f); world.pinLon += (mid.x - size.width / 2f) * k / cos(Math.toRadians(world.pinLat.toDouble())).toFloat().coerceAtLeast(.35f); world.zoom = now; moved = true } }
                        e.changes.forEach { it.consume() }
                    } else if (!two && down.size == 1) {
                        val pan = e.calculatePan(); slid += pan; if (!going && slid.getDistance() > viewConfiguration.touchSlop) going = true
                        if (going && pan != Offset.Zero) { moved = true
                            if (globe) { world.hold(); val k = world.span(world.zoom) / high; world.pinLat = (world.pinLat + pan.y * k).coerceIn(-85f, 85f); world.pinLon -= pan.x * k / cos(Math.toRadians(world.pinLat.toDouble())).toFloat().coerceAtLeast(.35f) }
                            else { val dp = density; world.round -= pan.x / dp * .42f; world.rise = (world.rise + pan.y / dp * .20f).coerceIn(-15f, 58f) }
                            e.changes.forEach { it.consume() } }
                    } else e.changes.forEach { it.consume() }
                }
            }
        }) {
            io.atmos.weather.widgets.game.three.WorldView(world, Modifier.matchParentSize()) {
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xFF050A1A), Color(0xFF10225C))))) }
            // The names of places, home first; one that would lie on another is left out.
            Canvas(Modifier.matchParentSize()) {
                beat.intValue; val placed = ArrayList<androidx.compose.ui.geometry.Rect>(); val sx = world.santaX * size.width; val sy = world.santaY * size.height
                if (far > .5f) placed += androidx.compose.ui.geometry.Rect(sx - 60f * density, sy - 16f * density, sx + 60f * density, sy + 16f * density)
                var shown = 0; val most = if (far > .8f) 9 else 14
                for (l in world.labels) { if (shown >= most) break; val text = names.getOrPut(l.id) { measurer.measure(I18n.t(if (l.id < 0) homeLabel else SantaRoute.stops[l.id].name), style) }
                    val x = l.x * size.width; val y = l.y * size.height; val box = androidx.compose.ui.geometry.Rect(x - 5f * density, y - text.size.height - 6f * density, x + text.size.width + 12f * density, y + 6f * density)
                    if (box.right > size.width || placed.any { it.overlaps(box) }) continue; placed += box; shown++
                    drawText(text, alpha = l.seen, topLeft = Offset(x + 8f * density, y - text.size.height - 3f * density)) }
            }
            Row(Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(99.dp)).background(Color.Black.copy(alpha = .38f)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (flying) Holly else Soft)); Spacer(Modifier.width(6.dp))
                Text(when (fix.phase) { SantaRoute.Phase.FLYING -> "即時位置"; SantaRoute.Phase.PREPARING -> "北極"; else -> "已回到北極" }, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(38.dp).iosJellyPress().appleFace(Color.Black.copy(alpha = .38f), dark = true).clickable(onClickLabel = "朝北") { world.turn = 0f; world.overLat = 0f; world.overLon = 0f; go(1f) }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(21.dp)) { beat.intValue; val c = center; val l = size.height / 2
                    rotate(world.north, c) { val up = androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y - l); lineTo(c.x + l * .34f, c.y); lineTo(c.x - l * .34f, c.y); close() }; val down = androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y + l); lineTo(c.x + l * .34f, c.y); lineTo(c.x - l * .34f, c.y); close() }; drawPath(up, Holly); drawPath(down, Color.White.copy(alpha = .85f)) } }
            }
            Instruments(Modifier.align(Alignment.BottomCenter).padding(10.dp), zone)
            androidx.compose.animation.AnimatedVisibility(moved, Modifier.align(Alignment.BottomCenter).padding(bottom = 92.dp), enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
                Row(Modifier.iosJellyPress().appleFace(Color(0xCC16224A), dark = true).clickable { back() }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MyLocation, null, tint = Gold, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("回到聖誕老人身邊", color = Ink, fontSize = 14.sp) }
            }
        }
        CameraSwitch(if (far < .5f) Camera.FOLLOW else Camera.GLOBE) { c -> back(); go(if (c == Camera.FOLLOW) 0f else 1f) }
    }
}

/** What a pilot reads: how fast, how high, which way and exactly where, ten times a second, on glass over the picture. */
@Composable
internal fun Instruments(modifier: Modifier, zone: ZoneId, clock: () -> Instant = { Instant.now() }) {
    var now by remember { mutableStateOf(clock()) }
    LaunchedEffect(Unit) { while (true) { delay(100); now = clock() } }
    val f = SantaRoute.fix(now, zone); val nf = remember(I18n.current) { NumberFormat.getIntegerInstance(I18n.current.locale) }
    // Off the roof he gathers way, and comes down again before the next one.
    val spot = santaSpot(now, zone); val speed = if (f.delivering || f.phase != SantaRoute.Phase.FLYING) 0.0 else f.speedKmh * (.35 + .65 * spot.air)
    val high = if (f.phase != SantaRoute.Phase.FLYING) 0 else if (f.delivering) 12 else f.altitudeM
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xB30A1330)).border(1.dp, CardEdge, RoundedCornerShape(22.dp)).padding(horizontal = 13.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Gauge("時速", nf.format(speed.roundToLong()), "km/h", Modifier.weight(1f))
        Gauge("高度", nf.format(high.toLong()), "m", Modifier.weight(.85f))
        Gauge("經緯度", santaPlace(f.lat, true), santaPlace(f.lon, false), Modifier.weight(1.35f), true)
    }
}
@Composable
private fun Gauge(label: String, value: String, unit: String, modifier: Modifier, two: Boolean = false) {
    val figures = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, color = Soft, fontSize = 14.sp, maxLines = 1)
        if (two) { Text(value, color = Ink, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = figures); Text(unit, color = Ink, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = figures) }
        else { Text(value, color = Ink, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = figures); Text(unit, color = Gold, fontSize = 14.sp, lineHeight = 16.sp, maxLines = 1) }
    }
}
/** 24.1532° N, 120.6601° E: read the same everywhere. */
internal fun santaPlace(d: Double, latitude: Boolean): String = "%.4f° %s".format(java.util.Locale.US, abs(d), if (latitude) (if (d < 0) "S" else "N") else if (d < 0) "W" else "E")

/** The world for the flight: where he is at every moment, his way over the places in order, and the person's home. */
internal fun santaWorld(ctx: android.content.Context, home: Pair<Double, Double>?, zone: ZoneId): io.atmos.weather.widgets.game.three.SantaWorld {
    val stops = SantaRoute.stops; val p = FloatArray(3); fun ball(la: Double, lo: Double): FloatArray { io.atmos.weather.widgets.game.three.WorldMap.ball(la.toFloat(), lo.toFloat(), p); return p }
    val marks = FloatArray(stops.size * 3); stops.forEachIndexed { i, s -> ball(s.lat, s.lon).copyInto(marks, i * 3) }
    // Pole, every stop, pole again; twenty steps or more on each leg.
    val places = listOf(SantaRoute.POLE_LAT to 0.0) + stops.map { it.lat to it.lon } + (SantaRoute.POLE_LAT to 0.0); val way = ArrayList<Float>(places.size * 90); val along = ArrayList<Float>(places.size * 30)
    for (i in 1 until places.size) { val (a, b) = places[i - 1]; val (c, d) = places[i]; val n = (SantaRoute.km(a, b, c, d) / 160.0).toInt().coerceIn(4, 60); for (k in 0..n) { val f = k / n.toDouble(); val (la, lo) = SantaRoute.slerp(a, b, c, d, f); ball(la, lo).forEach { way += it }; along += (i - 1 + f).toFloat() } }
    return io.atmos.weather.widgets.game.three.SantaWorld({ ctx.assets.open("maps/santa_world.bin") }, { ctx.assets.open("buddy3d/santa.t3d") }, { ms -> santaSpot(Instant.ofEpochMilli(ms), zone) },
        { ms -> val (la, lo) = subsolar(Instant.ofEpochMilli(ms)); FloatArray(3).also { io.atmos.weather.widgets.game.three.WorldMap.ball(la.toFloat(), lo.toFloat(), it) } }, way.toFloatArray(), along.toFloatArray(), marks, home?.let { ball(it.first, it.second).copyOf() })
}
/** Up at his height some 25 seconds after he leaves (on the shortest hops: an eighth of the way), and down again as late. */
private fun climb(f: SantaRoute.Fix, part: Double, now: Instant): Float { if (f.delivering) return 0f; val left = f.nextAt?.let { (it.toEpochMilli() - now.toEpochMilli()) / 1000.0 } ?: return 1f; val whole = left / (1 - part).coerceAtLeast(1e-6); val edge = (25.0 / whole).coerceIn(1e-6, .12); return (kotlin.math.min(part, 1 - part) / edge).coerceIn(0.0, 1.0).toFloat() }
internal fun santaSpot(now: Instant, zone: ZoneId): io.atmos.weather.widgets.game.three.SantaSpot {
    val f = SantaRoute.fix(now, zone); val stops = SantaRoute.stops; val at = f.lastStop + 1
    if (f.phase != SantaRoute.Phase.FLYING) return io.atmos.weather.widgets.game.three.SantaSpot(90f, 0f, 180f, 0f, false, false, if (f.phase == SantaRoute.Phase.HOME) stops.size + 1f else 0f, if (f.phase == SantaRoute.Phase.HOME) stops.size else 0)
    val (a, b) = if (f.lastStop < 0) SantaRoute.POLE_LAT to 0.0 else stops[f.lastStop].let { it.lat to it.lon }; val (c, d) = stops.getOrNull(at)?.let { it.lat to it.lon } ?: (SantaRoute.POLE_LAT to 0.0)
    val part = if (f.delivering) 0.0 else (SantaRoute.km(a, b, f.lat, f.lon) / SantaRoute.km(a, b, c, d).coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
    return io.atmos.weather.widgets.game.three.SantaSpot(f.lat.toFloat(), f.lon.toFloat(), f.heading.toFloat(), climb(f, part, now), true, f.delivering, (at + part).toFloat(), at)
}

/** What the globe calls the place the weather is shown for: a globe has countries on it, so 台灣, and abroad the city by its name. */
internal fun homeLabel(home: Pair<Double, Double>?, name: String?): String = if (home != null && onTaiwan(home.first, home.second)) "台灣" else name?.takeIf { it.isNotBlank() } ?: SantaRoute.stops.minByOrNull { s -> home?.let { h -> Math.hypot(s.lat - h.first, (s.lon - h.second) * cos(Math.toRadians(h.first))) } ?: 0.0 }?.name ?: "台灣"
/** The island, 澎湖, 金門 and 馬祖; not the coast across from them. */
private fun onTaiwan(la: Double, lo: Double): Boolean = la in 21.8..25.4 && lo in 119.95..122.1 || la in 23.1..23.9 && lo in 119.25..119.8 || la in 24.36..24.54 && lo in 118.18..118.52 || la in 25.9..26.45 && lo in 119.85..120.55
private enum class Camera { FOLLOW, GLOBE }

/**
 * The map. 「跟著飛」 works like a car navigator: close in, tilted into 3D, turned so the sleigh
 * flies to the right, with the detailed sleigh riding in the middle. 「看全球」 shows the whole
 * globe north up. Two fingers zoom and turn the view, one finger looks around; the button brings
 * the camera back to Santa.
 */
@Composable
private fun GlobeCard(now: Instant, fix: SantaRoute.Fix, home: Pair<Double, Double>?, reduce: Boolean) {
    val flying = fix.phase == SantaRoute.Phase.FLYING
    var camera by remember { mutableStateOf(if (flying) Camera.FOLLOW else Camera.GLOBE) }
    var panLat by remember { mutableFloatStateOf(0f) }
    var panLon by remember { mutableFloatStateOf(0f) }
    var userZoom by remember { mutableFloatStateOf(1f) }
    var userTurn by remember { mutableFloatStateOf(0f) }
    val panned = abs(panLat) > .05f || abs(panLon) > .05f
    val followZoom = 16f
    // Which way the sleigh is heading on screen with the globe north up: the follow camera
    // turns the map by the opposite so he always flies to the right.
    val headingOnScreen = remember(fix.lat, fix.lon, fix.heading) {
        val o = Ortho(fix.lat, fix.lon, 0f, 0f, 1f); val a = FloatArray(2); val b = FloatArray(2)
        o.project(fix.lat, fix.lon, a)
        val (la, lo) = destination(fix.lat, fix.lon, fix.heading, .5)
        o.project(la, lo, b)
        Math.toDegrees(kotlin.math.atan2((b[1] - a[1]).toDouble(), (b[0] - a[0]).toDouble())).toFloat()
    }
    val follow = camera == Camera.FOLLOW && flying
    val spec: AnimationSpec<Float> = if (reduce) snap() else spring(.9f, 60f)
    val zoom by animateFloatAsState((if (follow) followZoom else 1f) * userZoom, spec, label = "santa-zoom")
    val tilt by animateFloatAsState(if (follow && !panned) 52f else 0f, spec, label = "santa-tilt")
    // Turn the short way round.
    val turnTarget = (if (follow) -headingOnScreen else 0f) + userTurn
    val turnAnim = remember { Animatable(turnTarget) }
    LaunchedEffect(turnTarget) {
        var target = turnTarget
        while (target - turnAnim.value > 180f) target -= 360f
        while (target - turnAnim.value < -180f) target += 360f
        if (reduce) turnAnim.snapTo(target) else turnAnim.animateTo(target, spring(.9f, 40f))
    }
    val turn = turnAnim.value
    // Read only where the sleigh is drawn: as a plain value it recomposed the map and every card on it each frame.
    val flight: State<Float> = if (reduce) remember { mutableFloatStateOf(0f) } else
        rememberInfiniteTransition(label = "santa-art").animateFloat(0f, 600f, infiniteRepeatable(tween(600_000, easing = LinearEasing)), label = "santa-art-t")
    val viewLat = (if (follow) fix.lat else fix.lat.coerceIn(-55.0, 72.0)) + panLat
    val viewLon = fix.lon + panLon
    // The gesture handler lives across recompositions: let it read the current view.
    val latestTurn by rememberUpdatedState(turn)
    val latestLat by rememberUpdatedState(viewLat)
    val latestZoom by rememberUpdatedState(zoom)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, CardEdge, RoundedCornerShape(26.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, rotation ->
                    userZoom = (userZoom * gestureZoom).coerceIn(.35f, 3f)
                    userTurn += rotation
                    if (pan != Offset.Zero) {
                        // Degrees per pixel at this zoom, turned back by the map's rotation.
                        val r = (minOf(size.width, size.height) * .43f) * latestZoom
                        val k = (180.0 / (PI * r)).toFloat()
                        val rad = Math.toRadians(-latestTurn.toDouble())
                        val dx = (pan.x * cos(rad) - pan.y * sin(rad)).toFloat(); val dy = (pan.x * sin(rad) + pan.y * cos(rad)).toFloat()
                        panLon -= dx * k / cos(Math.toRadians(latestLat.coerceIn(-80.0, 80.0))).toFloat()
                        panLat = (panLat + dy * k).coerceIn(-150f, 150f)
                    }
                }
            }) {
            val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
            val base = minOf(wPx, hPx) * .43f
            // Space with its stars, then a haze where the tilted map meets the sky.
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF050A1A), Color(0xFF0B1530), Color(0xFF111B3A))))
                for (i in 0 until 90) {
                    val x = (i * 7919 + 13) % 1000 / 1000f; val y = (i * 104729 + 7) % 1000 / 1000f; val a = ((i * 31) % 7 + 3) / 10f
                    drawCircle(Color.White.copy(alpha = a * .7f), 1.1f * density * a + .4f, Offset(x * size.width, y * size.height))
                }
            }
            // The map is drawn larger than the card so its far edge still fills it when tilted.
            SantaGlobe(Modifier.requiredSize(maxWidth * 2.2f, maxHeight * 2.4f).align(Alignment.Center)
                .graphicsLayer { rotationX = tilt; cameraDistance = 9f * density * 100f },
                now, fix, viewLat, viewLon, home, zoom, turn, base)
            if (tilt > 1f) Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color(0xFF0B1530).copy(alpha = (tilt / 52f) * .95f), .32f to Color(0xFF0B1530).copy(alpha = (tilt / 52f) * .25f), .5f to Color.Transparent)))
            // Santa and his team, over the map and never tilted.
            Canvas(Modifier.matchParentSize()) {
                val o = Ortho(viewLat, viewLon, size.width / 2, size.height / 2, base * zoom)
                val pt = FloatArray(2)
                if (!o.project(fix.lat, fix.lon, pt)) return@Canvas
                // Into the turned (and, when following, tilted about the centre) map.
                val rad = Math.toRadians(turn.toDouble())
                val dx = pt[0] - size.width / 2; val dy = pt[1] - size.height / 2
                val rx = (dx * cos(rad) - dy * sin(rad)).toFloat(); val ry = (dx * sin(rad) + dy * cos(rad)).toFloat()
                val at = Offset(size.width / 2 + rx, size.height / 2 + ry * cos(Math.toRadians(tilt.toDouble())).toFloat())
                val clock = flight.value; val pulse = (clock % 1.8f) / 1.8f
                drawCircle(Gold.copy(alpha = (1 - pulse) * .5f), (10f + 22f * pulse) * density, at, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f * density))
                val screenAngle = if (fix.phase == SantaRoute.Phase.FLYING && !fix.delivering) headingOnScreen + turn else 0f
                // The team grows as the camera closes in.
                val grow = ((zoom - 1f) / (followZoom - 1f)).coerceIn(0f, 1.25f)
                drawSleighArt(at, .2f + .75f * grow, clock, screenAngle, fix.delivering)
            }
            // Status chip and camera controls.
            Row(Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(99.dp)).background(Color.Black.copy(alpha = .35f))
                .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (flying) Holly else Soft))
                Spacer(Modifier.width(6.dp))
                Text(when (fix.phase) { SantaRoute.Phase.FLYING -> "即時位置"; SantaRoute.Phase.PREPARING -> "北極"; else -> "已回到北極" },
                    color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            // Compass: shows where north is, and puts it back up when tapped.
            Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(36.dp).iosJellyPress().appleFace(Color.Black.copy(alpha = .35f), dark = true)
                .clickable(onClickLabel = "朝北") { userTurn = if (follow) headingOnScreen else 0f; if (follow) camera = Camera.GLOBE },
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(20.dp).graphicsLayer { rotationZ = turn }) {
                    val c = center; val l = size.height / 2
                    val north = androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y - l); lineTo(c.x + l * .32f, c.y); lineTo(c.x - l * .32f, c.y); close() }
                    val south = androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y + l); lineTo(c.x + l * .32f, c.y); lineTo(c.x - l * .32f, c.y); close() }
                    drawPath(north, Holly); drawPath(south, Color.White.copy(alpha = .8f))
                }
            }
            if (panned || abs(userZoom - 1f) > .05f || (abs(userTurn) > 2f && !follow)) {
                Row(Modifier.align(Alignment.BottomCenter).padding(12.dp).iosJellyPress().appleFace(Color.White.copy(alpha = .16f), dark = true)
                    .clickable { panLat = 0f; panLon = 0f; userZoom = 1f; userTurn = 0f }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MyLocation, null, tint = Gold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("回到聖誕老人身邊", color = Ink, fontSize = 14.sp)
                }
            }
        }
        if (flying) CameraSwitch(camera) { c -> camera = c; panLat = 0f; panLon = 0f; userZoom = 1f; userTurn = 0f }
    }
}

/** 「跟著飛」 / 「看全球」: the same liquid glass as the dock, a drop that lifts, stretches and bends what is under it, on the page's own night. */
@Composable
private fun CameraSwitch(camera: Camera, onChoose: (Camera) -> Unit) {
    val now = MaterialTheme.colorScheme
    MaterialTheme(colorScheme = remember(now) { now.copy(background = Color(0xFF070C1F), surface = Color(0xFF16224A), surfaceVariant = Color(0xFF24315C), onSurface = Ink, onSurfaceVariant = Soft, primary = Gold) }) {
        io.atmos.weather.ui.LiquidSegmented(listOf("跟著飛", "看全球"), if (camera == Camera.FOLLOW) 0 else 1, { onChoose(if (it == 0) Camera.FOLLOW else Camera.GLOBE) }, dock = true)
    }
}

private fun at(t: Instant, zone: ZoneId) = t.atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
private fun clock(d: Duration): String {
    val s = d.seconds.coerceAtLeast(0)
    return "%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}

@Composable
private fun Headline(now: Instant, fix: SantaRoute.Fix, zone: ZoneId) {
    val stops = SantaRoute.stops
    val (title, line) = when (fix.phase) {
        SantaRoute.Phase.PREPARING -> "聖誕老人正在北極做最後準備" to "今晚 ${at(SantaRoute.takeoff(SantaRoute.year(now)), zone)} 從北極出發"
        SantaRoute.Phase.FLYING -> when {
            fix.delivering -> "正在${stops[fix.lastStop].name}送禮物" to "接著飛往${stops.getOrNull(fix.lastStop + 1)?.name ?: "北極"}"
            fix.lastStop < 0 -> "剛從北極出發" to "正飛往${stops[0].name}"
            fix.lastStop == stops.lastIndex -> "禮物都送完了" to "正飛回北極"
            else -> "正飛往${stops[fix.lastStop + 1].name}" to "剛離開${stops[fix.lastStop].name}"
        }
        else -> "禮物都送完了，聖誕快樂！" to "聖誕老人已經平安回到北極。"
    }
    Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AnimatedContent(title, transitionSpec = {
            (fadeIn(tween(260, 80)) + slideInVertically(spring(1f, 400f)) { it / 3 }) togetherWith fadeOut(tween(120))
        }, label = "santa-title") { t -> Text(t, color = Ink, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold) }
        Text(line, color = Soft, fontSize = 15.sp, lineHeight = 21.sp)
    }
}

/** Before take-off: the countdown and the workshop's last checks filling up as the hour nears. */
@Composable
private fun PrepCard(now: Instant, fix: SantaRoute.Fix) {
    val off = fix.nextAt ?: return
    val left = Duration.between(now, off)
    Panel {
        Text("距離出發", color = Soft, fontSize = 14.sp)
        Text(clock(left), color = Gold, fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
        // The day runs from midnight to take-off; each check finishes at its own point of it.
        val day = (1 - left.seconds / (17 * 3600.0)).coerceIn(0.0, 1.0)
        listOf("禮物打包" to .92, "路線規劃" to .70, "雪橇檢查" to .97, "馴鹿暖身" to 1.0).forEach { (name, end) ->
            val p = (day / end).coerceIn(0.0, 1.0).toFloat()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(if (p >= 1f) Pine else Color.White.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
                    if (p >= 1f) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(name, color = Ink, fontSize = 15.sp, modifier = Modifier.width(88.dp))
                Bar(p, Modifier.weight(1f), if (p >= 1f) Pine else Gold)
                Spacer(Modifier.width(10.dp))
                Text("${(p * 100).toInt()}%", color = Soft, fontSize = 14.sp, modifier = Modifier.width(46.dp), textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun Bar(p: Float, modifier: Modifier, color: Color) {
    val shown by animateFloatAsState(p, spring(1f, 120f), label = "santa-bar")
    Canvas(modifier.height(6.dp)) {
        drawLine(Color.White.copy(alpha = .12f), Offset(size.height / 2, size.height / 2), Offset(size.width - size.height / 2, size.height / 2), size.height, StrokeCap.Round)
        if (shown > 0f) drawLine(color, Offset(size.height / 2, size.height / 2),
            Offset(size.height / 2 + (size.width - size.height) * shown, size.height / 2), size.height, StrokeCap.Round)
    }
}

/** Like a flight tracker's strip: the sleigh's name, where it came from and where it is going. */
@Composable
private fun FlightStrip(now: Instant, fix: SantaRoute.Fix, zone: ZoneId) {
    val stops = SantaRoute.stops
    val from = if (fix.lastStop < 0) "北極" else stops[fix.lastStop].name
    val to = if (fix.phase == SantaRoute.Phase.HOME) "北極" else stops.getOrNull(fix.lastStop + 1)?.name ?: "北極"
    val arrivals = remember(SantaRoute.year(now)) { SantaRoute.arrivals(SantaRoute.year(now)) }
    val left = if (fix.lastStop < 0) SantaRoute.takeoff(SantaRoute.year(now)) else arrivals[fix.lastStop]
    val next = fix.nextAt
    val p = if (next == null) 1f else ((now.epochSecond - left.epochSecond).toFloat() / (next.epochSecond - left.epochSecond).coerceAtLeast(1)).coerceIn(0f, 1f)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("雪橇 1 號", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text("九隻馴鹿", color = Soft, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Holly.copy(alpha = .2f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(if (fix.delivering) "送禮物中" else if (fix.phase == SantaRoute.Phase.HOME) "已降落" else "飛行中", color = Color(0xFFFF8A8C), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("上一站", color = Soft, fontSize = 14.sp)
                Text(from, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(at(left, zone), color = Soft, fontSize = 14.sp)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("下一站", color = Soft, fontSize = 14.sp)
                Text(to, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.End)
                Text(next?.let { at(it, zone) } ?: "—", color = Soft, fontSize = 14.sp)
            }
        }
        // The leg as a line with the sleigh riding on it.
        val shown by animateFloatAsState(p, spring(1f, 90f), label = "santa-leg")
        Canvas(Modifier.fillMaxWidth().height(26.dp)) {
            val y = size.height / 2
            drawLine(Color.White.copy(alpha = .14f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
            drawLine(Gold, Offset(0f, y), Offset(size.width * shown, y), 2.dp.toPx(), StrokeCap.Round)
            drawCircle(Gold, 4.dp.toPx(), Offset(0f, y)); drawCircle(Color.White.copy(alpha = .5f), 4.dp.toPx(), Offset(size.width, y))
            drawSleigh(Offset((size.width * shown).coerceIn(14.dp.toPx(), size.width - 26.dp.toPx()), y + 2.dp.toPx()), 0f, .8f)
        }
    }
}

@Composable
private fun Stats(fix: SantaRoute.Fix, reduce: Boolean) {
    val nf = remember(I18n.current) { NumberFormat.getIntegerInstance(I18n.current.locale) }
    // Numbers roll up on their own spring so the counter keeps moving between ticks.
    val gifts by animateFloatAsState((fix.gifts / 1000.0).toFloat(), if (reduce) snap() else tween(900, easing = LinearEasing), label = "gifts")
    val km by animateFloatAsState(fix.distanceKm.toFloat(), if (reduce) snap() else tween(900, easing = LinearEasing), label = "km")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat(Icons.Rounded.CardGiftcard, Holly, "已送出禮物", nf.format((gifts * 1000.0).roundToLong()), Modifier.weight(1f))
            Stat(Icons.Rounded.Straighten, Gold, "飛行距離", nf.format(km.roundToLong()) + " km", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat(Icons.Rounded.Speed, Color(0xFF64B5FF), "速度", if (fix.delivering || fix.speedKmh <= 0) "0 km/h" else nf.format(fix.speedKmh.roundToLong()) + " km/h", Modifier.weight(1f))
            Stat(Icons.Rounded.Terrain, Pine, "高度", if (fix.delivering) "在屋頂上" else nf.format(fix.altitudeM.toLong()) + " m", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(icon: ImageVector, tint: Color, label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(CardFill).border(1.dp, CardEdge, RoundedCornerShape(20.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = Soft, fontSize = 14.sp, maxLines = 2)
        }
        Text(value, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun YourHome(now: Instant, fix: SantaRoute.Fix, home: Pair<Double, Double>, homeName: String?, zone: ZoneId) {
    val year = SantaRoute.year(now)
    val (eta, stop) = remember(home, zone, year) { SantaRoute.arrivalFor(home.first, home.second, zone, year) }
    val place = homeName?.takeIf { it.isNotBlank() } ?: stop ?: homeLabel(home, null)
    val came = !now.isBefore(eta)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF0A84FF).copy(alpha = .22f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Home, null, tint = Color(0xFF64B5FF), modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(if (came) "他已經來過${place}了！" else "預計 ${at(eta, zone)} 抵達${place}", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(if (came) "看看床邊有沒有驚喜吧！" else "記得早點睡，他只會在大家睡著時來喔。", color = Soft, fontSize = 14.sp, lineHeight = 19.sp)
            }
        }
        if (!came) {
            Text(clock(Duration.between(now, eta)), color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun RecentStops(now: Instant, fix: SantaRoute.Fix, zone: ZoneId) {
    if (fix.lastStop < 0) return
    val arrivals = remember(SantaRoute.year(now)) { SantaRoute.arrivals(SantaRoute.year(now)) }
    val shown = (fix.lastStop downTo maxOf(0, fix.lastStop - 5)).toList()
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Route, null, tint = Gold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("剛剛去過的地方", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        shown.forEach { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Gold))
                Spacer(Modifier.width(10.dp))
                Text(SantaRoute.stops[i].name, color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(at(arrivals[i], zone), color = Soft, fontSize = 14.sp)
            }
        }
    }
}

/** Slow snow over the whole page; with reduced motion it rests where it is. */
@Composable
private fun Snowfall(modifier: Modifier, reduce: Boolean) {
    val flakes = remember { List(46) { i -> floatArrayOf((i * 37 % 100) / 100f, (i * 61 % 100) / 100f, 1f + (i * 13 % 5) * .55f, .25f + (i * 17 % 7) * .08f) } }
    val fall: State<Float> = if (reduce) remember { mutableFloatStateOf(.3f) } else
        rememberInfiniteTransition(label = "snow").animateFloat(0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "snow-t")
    Canvas(modifier) {
        val t = fall.value
        flakes.forEach { f ->
            val y = ((f[1] + t * (0.6f + f[3])) % 1f) * size.height
            val x = (f[0] * size.width + kotlin.math.sin((t * 6.283f * 3 + f[0] * 10).toDouble()).toFloat() * 10.dp.toPx())
            drawCircle(Color.White.copy(alpha = f[3]), f[2].dp.toPx(), Offset(x, y))
        }
    }
}

/**
 * The home page's Christmas Eve card: shown from midnight on the 24th until Santa is home, with
 * the sleigh, where he is, and how long until he reaches you. Tapping opens the tracker.
 */
@Composable
fun HomeSantaBanner(snapshot: WeatherSnapshot?, fixedNow: Instant? = null, zone: ZoneId = ZoneId.systemDefault(), onOpen: () -> Unit) {
    var now by remember { mutableStateOf(fixedNow ?: Instant.now()) }
    LaunchedEffect(fixedNow) { if (fixedNow == null) while (true) { delay(30_000); now = Instant.now() } }
    if (!SantaRoute.visible(now, zone)) return
    val fix = SantaRoute.fix(now, zone)
    val stops = SantaRoute.stops
    val line = when (fix.phase) {
        SantaRoute.Phase.PREPARING -> "今晚 ${at(SantaRoute.takeoff(SantaRoute.year(now)), zone)} 從北極出發"
        SantaRoute.Phase.FLYING -> if (fix.delivering) "正在${stops[fix.lastStop].name}送禮物" else "正飛往${stops.getOrNull(fix.lastStop + 1)?.name ?: "北極"}"
        else -> "聖誕老人已經平安回到北極。"
    }
    // The sleigh glides in once when the card appears.
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(.7f, 120f)) }
    Column {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF0E1734), Color(0xFF3A1430))))
        .border(1.dp, Gold.copy(alpha = .35f), RoundedCornerShape(22.dp))
        .clickable(onClickLabel = "聖誕老人追蹤器", onClick = onOpen).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(56.dp, 40.dp).graphicsLayer { translationX = (1f - enter.value) * -40.dp.toPx(); alpha = enter.value.coerceIn(0f, 1f) }) {
            drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = .45f), Color.Transparent), center, size.minDimension * .8f), size.minDimension * .8f)
            drawSleigh(Offset(size.width * .42f, size.height * .58f), -8f, 1.05f)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("聖誕老人追蹤器", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(line, color = Soft, fontSize = 14.sp, lineHeight = 19.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Gold)
    }
    Spacer(Modifier.height(12.dp))
    }
}
