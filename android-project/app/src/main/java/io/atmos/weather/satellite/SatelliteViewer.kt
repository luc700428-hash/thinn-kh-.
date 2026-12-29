package io.atmos.weather.satellite

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.border
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.atmos.weather.maps.rememberRegionalVectorAtlas
import io.atmos.weather.radar.RadarProjection
import io.atmos.weather.typhoon.TyphoonViewport
import io.atmos.weather.ui.AppSystemBars
import io.atmos.weather.ui.MapChrome
import io.atmos.weather.ui.MapChip
import io.atmos.weather.ui.MapHaze
import io.atmos.weather.ui.MapLayerTile
import io.atmos.weather.ui.MapNote
import io.atmos.weather.ui.MapPills
import io.atmos.weather.ui.MapRoundButton
import io.atmos.weather.ui.MapSheet
import io.atmos.weather.ui.MapTileGrid
import io.atmos.weather.ui.MapTimeline
import io.atmos.weather.ui.MapTimelineCard
import io.atmos.weather.ui.MapTopArea
import io.atmos.weather.ui.MapTopBar
import androidx.compose.ui.graphics.graphicsLayer
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.GlassChoiceGroup
import io.atmos.weather.ui.GlassIconButton
import io.atmos.weather.ui.GlassSlider
import io.atmos.weather.ui.GlassToggleChoice
import io.atmos.weather.ui.IOSSettingsHeader
import io.atmos.weather.ui.brandColor
import io.atmos.weather.ui.rememberAppleReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.withLock
import androidx.compose.runtime.snapshotFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.*

/** Professional overlays, each switchable; stored as a bit set so the choice is remembered. */
internal enum class SatelliteLayer(val label: String, val bit: Int) {
    ISOBARS("等壓線", 1), CENTERS("高低壓", 2), WIND("風標", 4), ISOTHERMS("等溫線", 8),
    FLOW("風場動畫", 256), CLOUD("雲量預報", 64), RAIN("降水預報", 128),
    GRID("經緯網", 16), COAST("海岸線", 32);
    companion object { const val DEFAULT = 1 or 2 or 16 or 32 or 64 or 128 }
}

/** Everything drawn from one model field, prepared off the main thread. */
internal class FieldOverlay(
    val grid: WeatherGrid,
    val isobars: List<ContourSet>,
    val isotherms: List<ContourSet>,
    val centers: List<PressureCenter>,
) {
    /** Each contour as one path in degrees (lon − 100, lat), drawn with a single transform per frame. */
    class Line(val set: ContourSet, val path: android.graphics.Path, val labels: FloatArray)
    val isobarLines: List<Line> = isobars.map(::line)
    val isothermLines: List<Line> = isotherms.map(::line)
    private fun line(set: ContourSet): Line {
        val path = android.graphics.Path(); val s = set.segments
        var i = 0; var lastX = Float.NaN; var lastY = Float.NaN
        val labels = ArrayList<Float>()
        while (i + 3 < s.size) {
            val x0 = s[i] - 100f; val y0 = s[i + 1]; val x1 = s[i + 2] - 100f; val y1 = s[i + 3]
            if (x0 != lastX || y0 != lastY) path.moveTo(x0, y0)
            path.lineTo(x1, y1); lastX = x1; lastY = y1
            if ((i / 4) % 6 == 0) { labels += (s[i] + s[i + 2]) / 2; labels += (s[i + 1] + s[i + 3]) / 2 }
            i += 4
        }
        return Line(set, path, labels.toFloatArray())
    }

    companion object {
        fun build(grid: WeatherGrid): FieldOverlay {
            val factor = 4
            fun axis(a: DoubleArray) = DoubleArray((a.size - 1) * factor + 1) { a[0] + (a[1] - a[0]) * it / factor }
            val lats = axis(grid.lats); val lons = axis(grid.lons)
            val p = WeatherField.refine(grid.pressure, factor)
            val t = WeatherField.refine(grid.temperature, factor)
            return FieldOverlay(grid,
                WeatherField.contours(p, lats, lons, WeatherField.levels(grid.pressure, 4f, 1000f)),
                WeatherField.contours(t, lats, lons, WeatherField.levels(grid.temperature, 3f)),
                WeatherField.centers(grid))
        }
    }
}

/** Forecast clouds and rain as smooth images over the grid (built once per forecast step). */
internal class ForecastPictures(val cloud: ImageBitmap, val rain: ImageBitmap) {
    companion object {
        private const val F = 8
        fun build(step: ForecastStep): ForecastPictures {
            val rows = WeatherField.lats.size; val cols = WeatherField.lons.size
            val w = (cols - 1) * F + 1; val h = (rows - 1) * F + 1
            val c = WeatherField.refine(step.cloud, F); val r = WeatherField.refine(step.rain, F)
            val cp = IntArray(w * h); val rp = IntArray(w * h)
            // r130: the model area ends inside the map. Its last few percent fade out, so the clouds
            // and rain no longer stop at a hard straight edge.
            val feather = (maxOf(w, h) * .05f).coerceAtLeast(1f)
            for (y in 0 until h) for (x in 0 until w) {
                val gy = ((rows - 1) * F - y)
                val cc = c[gy][x]; val rr = r[gy][x]
                val edge = edgeFade(minOf(minOf(x, w - 1 - x), minOf(y, h - 1 - y)) / feather)
                if (cc.isFinite() && cc > 5f) {
                    val a = ((cc - 5f) / 95f).coerceIn(0f, 1f)
                    cp[y * w + x] = (((a * a * .62f + a * .2f) * 255 * edge).toInt().coerceIn(0, 230) shl 24) or 0xF2F5FA
                }
                // r130: light rain fades in (0.1 to 0.5 mm) instead of switching on at 0.3 mm, so
                // the rain area has soft edges, not the model grid's square blocks.
                if (rr.isFinite() && rr >= .1f) {
                    val colour = rainColour(rr.coerceAtLeast(.3f))
                    val ramp = edgeFade((rr - .1f) / .4f)
                    rp[y * w + x] = (((colour ushr 24) * ramp * edge).toInt().coerceIn(0, 255) shl 24) or (colour and 0xFFFFFF)
                }
            }
            fun image(px: IntArray) = android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
            return ForecastPictures(image(cp), image(rp))
        }
        /** 0 to 1, eased at both ends. */
        internal fun edgeFade(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
        /** Radar-like scale for rain per 6 hours. */
        fun rainColour(mm: Float): Int {
            val stops = listOf(.3f to 0x6A9AD8FF.toInt(), 2f to 0x9A3DA2FF.toInt(), 8f to 0xB43DC36A.toInt(),
                20f to 0xC8F2D23B.toInt(), 50f to 0xD8F08A2B.toInt(), 100f to 0xE6E23B3B.toInt(), 200f to 0xEEB03BD8.toInt())
            val i = stops.indexOfLast { mm >= it.first }.coerceAtLeast(0)
            return stops[i].second
        }
    }
}

private const val COS = 0.9135 // cos 24°, one fixed scale for the whole East Asia view

private fun viewport(lon: Double, lat: Double, pxPerKm: Double, size: IntSize) =
    TyphoonViewport(lon * 111.2 * COS, lat * 111.2, pxPerKm, size.width.toDouble(), size.height.toDouble(), COS)

/** A wind particle field: streaks that drift with the model wind, fading and reborn. */
private class WindFlow(n: Int) {
    val lon = FloatArray(n); val lat = FloatArray(n); val pLon = FloatArray(n); val pLat = FloatArray(n); val age = IntArray(n)
    private val r = java.util.Random(7)
    fun seed(i: Int, w: Double, s: Double, e: Double, nn: Double) {
        lon[i] = (w + r.nextDouble() * (e - w)).toFloat(); lat[i] = (s + r.nextDouble() * (nn - s)).toFloat()
        pLon[i] = lon[i]; pLat[i] = lat[i]; age[i] = r.nextInt(80)
    }
    fun step(grid: WeatherGrid, w: Double, s: Double, e: Double, n: Double, dt: Float) {
        for (i in lon.indices) {
            val kt = WeatherField.sample(grid.windKnots, lat[i].toDouble(), lon[i].toDouble())
            val from = WeatherField.sample(grid.windFrom, lat[i].toDouble(), lon[i].toDouble())
            age[i]++
            if (!kt.isFinite() || !from.isFinite() || age[i] > 110 || lon[i] < w || lon[i] > e || lat[i] < s || lat[i] > n) { seed(i, w, s, e, n); continue }
            pLon[i] = lon[i]; pLat[i] = lat[i]
            val a = Math.toRadians(from.toDouble())
            val k = .0011f * dt * 60f
            lon[i] -= (sin(a) * kt * k).toFloat(); lat[i] -= (cos(a) * kt * k).toFloat()
        }
    }
}

@Composable
fun SatelliteViewer(latitude: Double, longitude: Double, onClose: () -> Unit, modeSwitch: @Composable () -> Unit = {}) {
    val context = LocalContext.current.applicationContext
    val uri = LocalUriHandler.current
    val palette = MaterialTheme.colorScheme
    AppSystemBars(true)
    // r132: the satellite page always runs at the display's highest refresh rate (120/144/165 Hz…).
    io.atmos.weather.ui.HighRateMotion(always = true)
    val prefs = remember(context) { context.getSharedPreferences("thinn_settings", android.content.Context.MODE_PRIVATE) }
    var layers by remember { mutableIntStateOf(prefs.getInt("satellite_layers_v2", SatelliteLayer.DEFAULT)) }
    var channel by remember { mutableStateOf(SatelliteSource.Channel.entries.getOrElse(prefs.getInt("satellite_channel", 0)) { SatelliteSource.Channel.INFRARED }) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var centerLon by remember { mutableDoubleStateOf(121.0) }
    var centerLat by remember { mutableDoubleStateOf(24.0) }
    var pxPerKm by remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(size) {
        if (pxPerKm == 0.0 && size.width > 0) pxPerKm = size.width / (28.0 * 111.2 * COS)
    }
    var frames by remember { mutableStateOf<List<Instant>>(emptyList()) }
    var forecast by remember { mutableStateOf<List<Pair<Instant, ForecastStep>>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("正在取得衛星時間軸…") }
    var revision by remember { mutableIntStateOf(0) }
    val reduce = rememberAppleReduceMotion()
    val lifecycle = LocalLifecycleOwner.current
    // r142: the zoom buttons and 回到所在地 glide to the new view (a smooth zoom, the scale changing
    // evenly in steps of size) instead of jumping; a finger on the map stops the glide at once.
    val zoomScope = rememberCoroutineScope()
    var zoomJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun glide(toScale: Double, toLon: Double = centerLon, toLat: Double = centerLat) {
        val fromScale = pxPerKm; val fromLon = centerLon; val fromLat = centerLat
        zoomJob?.cancel()
        if (fromScale <= 0 || toScale <= 0 || reduce) { pxPerKm = toScale; centerLon = toLon; centerLat = toLat; return }
        zoomJob = zoomScope.launch {
            androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(380,
                easing = androidx.compose.animation.core.FastOutSlowInEasing)) { t, _ ->
                pxPerKm = fromScale * Math.pow(toScale / fromScale, t.toDouble())
                centerLon = fromLon + (toLon - fromLon) * t; centerLat = fromLat + (toLat - fromLat) * t
            }
        }
    }
    LaunchedEffect(channel, refresh) {
        playing = false
        val list = SatelliteSource.frames(channel, refresh > 0)
        frames = list; index = list.lastIndex.coerceAtLeast(0)
        status = if (list.isEmpty()) "衛星服務暫時無法連線" else channel.note
    }
    LaunchedEffect(lifecycle) {
        lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (isActive) { delay(600_000); refresh++ } }
    }
    // The analysis now, and the 11-day forecast after the last picture.
    var overlay by remember { mutableStateOf(SatelliteSource.warmOverlay as? FieldOverlay) }
    var fieldStatus by remember { mutableStateOf("") }
    LaunchedEffect(refresh) {
        fieldStatus = "正在取得數值模式氣壓場與 11 天預報…"
        val grid = SatelliteSource.field(refresh > 0)
        overlay = grid?.let { withContext(Dispatchers.Default) { runCatching { FieldOverlay.build(it) }.getOrNull() } } ?: overlay
        forecast = SatelliteSource.forecast(refresh > 0)
        fieldStatus = when {
            overlay == null && forecast.isEmpty() -> "數值模式資料暫時無法取得，衛星影像仍可查看"
            forecast.isEmpty() -> "11 天預報暫時無法取得"
            else -> ""
        }
    }
    val lastObserved = frames.lastOrNull()
    val ahead = remember(forecast, lastObserved) { forecast.filter { lastObserved == null || it.first.isAfter(lastObserved) } }
    val total = frames.size + ahead.size
    val forecastIndex = index - frames.size
    val step = ahead.getOrNull(forecastIndex)
    // Forecast pictures and overlays are built once per step, off the main thread, and kept.
    val pictures = remember(ahead) { mutableStateMapOf<Int, ForecastPictures>() }
    val stepOverlays = remember(ahead) { mutableStateMapOf<Int, FieldOverlay>() }
    // The shown step and the next three are prepared ahead, so playback never waits for a build.
    LaunchedEffect(forecastIndex.coerceAtLeast(0), ahead) {
        val from = forecastIndex.coerceAtLeast(0)
        for (k in from..minOf(from + 3, ahead.lastIndex)) {
            val s = ahead[k].second
            if (k !in pictures) withContext(Dispatchers.Default) { runCatching { ForecastPictures.build(s) }.getOrNull() }?.let { pictures[k] = it }
            if (k !in stepOverlays) withContext(Dispatchers.Default) { runCatching { FieldOverlay.build(s.grid) }.getOrNull() }?.let { stepOverlays[k] = it }
        }
    }
    fun ready(i: Int) = i < frames.size || (i - frames.size).let { it in pictures && it in stepOverlays }
    fun gridAt(i: Int) = if (i < frames.size) overlay?.grid else (stepOverlays[i - frames.size]?.grid ?: ahead.getOrNull(i - frames.size)?.second?.grid)
    // Between two times the whole field is blended in MORPH sub-steps: isobars, isotherms, wind and
    // highs/lows move continuously, and the forecast clouds and rain morph instead of dissolving.
    // Each pair is built off the main thread just before it is needed, and kept while playing.
    val morphs = remember(ahead, overlay) { mutableStateMapOf<Long, Morph>() }
    suspend fun buildMorph(a: Int, b: Int) {
        val key = a.toLong() shl 32 or b.toLong()
        if (key in morphs || a == b || a !in 0 until total || b !in 0 until total) return
        val ga = gridAt(a) ?: return; val gb = gridAt(b) ?: return
        val sa = ahead.getOrNull(a - frames.size)?.second; val sb = ahead.getOrNull(b - frames.size)?.second
        val built = withContext(Dispatchers.Default) {
            runCatching {
                val lines = (0..MORPH).map { k -> ga.blend(gb, k / MORPH.toFloat())?.let { FieldOverlay.build(it) } ?: return@runCatching null }
                val pics = if (a >= frames.size && sa != null && sb != null)
                    (0..MORPH).map { k -> sa.blend(sb, k / MORPH.toFloat())?.let { ForecastPictures.build(it) } ?: return@runCatching null } else null
                Morph(lines, pics)
            }.getOrNull()
        }
        if (built != null) { morphs[key] = built; if (morphs.size > 16) morphs.keys.firstOrNull { it != key }?.let { morphs.remove(it) } }
    }
    LaunchedEffect(index, total, overlay, stepOverlays.size) { buildMorph(index, index + 1); if (index + 1 >= total) buildMorph(index, 0); if (!playing && index > 0) buildMorph(index, index - 1) }
    // r132: between two satellite observations the clouds are moved by measured optical flow
    // (SatelliteMotion), not faded. Each pair is drawn for the view on screen and its motion worked
    // out off the main thread, ahead of playback; a scrub asks for its own pair through satRequest.
    val satFlows = remember(channel, frames) { mutableStateMapOf<Long, SatelliteFlow>() }
    val satPainter = remember { SatelliteFlowPainter() }
    var satRequest by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    fun observed(a: Int, b: Int) = a != b && a in frames.indices && b in frames.indices
    // The camera is read only while drawing and in effects, so a drag redraws the map and nothing else.
    fun currentView() = if (size.width > 0 && pxPerKm > 0) viewport(centerLon, centerLat, pxPerKm, size) else null
    // Tiles for a wide margin around the view (about three screens across): dragging within it needs
    // nothing new. The set changes only when the view moves far or the zoom level changes.
    var tiles by remember { mutableStateOf<List<SatelliteSource.Tile>>(emptyList()) }
    LaunchedEffect(channel) {
        snapshotFlow {
            if (size.width <= 0 || pxPerKm <= 0) null
            else Triple((centerLon * 2).roundToInt(), (centerLat * 2).roundToInt(), kotlin.math.round(ln(pxPerKm) / ln(1.5)).toInt())
        }.distinctUntilChanged().collect { key ->
            if (key == null) return@collect
            val span = size.width / (pxPerKm * 111.2 * COS)
            tiles = SatelliteSource.around(channel, centerLon, centerLat, span, size.width, margin = .8, budget = 72)
        }
    }
    val overview = remember(channel) { SatelliteSource.overview(channel) }
    // r142: the tiles on screen change only as a whole. After a zoom or a move, the complete picture
    // already on screen stays (placed for the new view) until the new tiles have arrived for every
    // time, then the sharper picture fades in over it. Before, new tiles popped in one by one, with
    // blurry or older patches between them while the clouds played.
    var shownTiles by remember { mutableStateOf<List<SatelliteSource.Tile>>(emptyList()) }
    var oldTiles by remember { mutableStateOf<List<SatelliteSource.Tile>>(emptyList()) }
    val tileFade = remember { androidx.compose.animation.core.Animatable(1f) }
    val tileScope = rememberCoroutineScope()
    fun showTiles(next: List<SatelliteSource.Tile>) {
        if (next == shownTiles) return
        val had = shownTiles
        tileScope.launch {
            oldTiles = had; shownTiles = next; revision++
            if (had.isEmpty() || reduce) { tileFade.snapTo(1f); oldTiles = emptyList(); return@launch }
            tileFade.snapTo(0f)
            tileFade.animateTo(1f, androidx.compose.animation.core.tween(450, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            oldTiles = emptyList()
        }
    }
    /** Whether every tile of [list] has arrived for the observation [i]. */
    fun complete(i: Int, list: List<SatelliteSource.Tile>): Boolean {
        val t = frames.getOrNull(i) ?: return true
        return list.all { SatelliteSource.cached(channel, t, it) != null }
    }
    // Preload: the newest picture everywhere first (nearest tiles first), then the coarse East Asia
    // picture for every time, then every older picture. Progress is counted without recomposing.
    val loaded = remember { java.util.concurrent.atomic.AtomicInteger() }
    var progress by remember { mutableIntStateOf(100) }
    val needed = frames.size * tiles.size
    LaunchedEffect(frames, tiles, channel) {
        if (frames.isEmpty() || tiles.isEmpty()) return@LaunchedEffect
        loaded.set(frames.sumOf { t -> tiles.count { SatelliteSource.cached(channel, t, it) != null } })
        progress = loaded.get() * 100 / needed.coerceAtLeast(1)
        val ticker = launch {
            var seen = -1
            while (isActive) {
                delay(700)
                val n = loaded.get()
                if (n != seen) { seen = n; revision++; progress = (n * 100 / needed.coerceAtLeast(1)).coerceIn(0, 100) }
            }
        }
        suspend fun fetch(time: Instant, list: List<SatelliteSource.Tile>, count: Boolean) = supervisorScope {
            list.map { tile -> launch {
                if (SatelliteSource.cached(channel, time, tile) == null) {
                    SatelliteSource.tile(context, channel, time, tile)
                    if (count) loaded.incrementAndGet()
                }
            } }.joinAll()
        }
        if (loaded.get() >= needed) { showTiles(tiles); ticker.cancel(); progress = 100; return@LaunchedEffect }
        // The time on screen first, then the newest, then the rest (all of them before the switch).
        val now = frames.getOrNull(index) ?: frames.last()
        fetch(now, tiles, true)
        // The very first picture is shown as soon as the time on screen is complete.
        if (shownTiles.isEmpty()) showTiles(tiles)
        if (now != frames.last()) fetch(frames.last(), tiles, true)
        for (t in frames.asReversed()) fetch(t, overview, false)
        for (t in frames.asReversed().drop(1)) if (t != now) fetch(t, tiles, true)
        ticker.cancel(); revision++; progress = 100
        showTiles(tiles)
    }
    val allLoaded = progress >= 100
    LaunchedEffect(playing, total, reduce, allLoaded) {
        if (!playing || reduce || total < 2) return@LaunchedEffect
        while (isActive) {
            delay(if (index >= total - 1) 2000L else stepMs(index >= frames.size).toLong())
            val next = if (index >= total - 1) 0 else index + 1
            // Looked at again with every picture of the display, so the clouds go on the moment they can (three seconds at most).
            val since = withFrameNanos { it }; var waited = 0L
            val pair = index.toLong() shl 32 or next.toLong()
            while ((!ready(next) || pair !in morphs || (observed(index, next) && pair !in satFlows) ||
                    (next < frames.size && !complete(next, shownTiles))) && waited < 3_000_000_000L) waited = withFrameNanos { it } - since
            index = next
        }
    }
    // Wind particles run only while the layer is on and the page is visible.
    val flow = remember { WindFlow(650) }
    var flowTick by remember { mutableIntStateOf(0) }
    val flowOn = layers and SatelliteLayer.FLOW.bit != 0 && !reduce
    LaunchedEffect(flowOn, lifecycle) {
        if (!flowOn) return@LaunchedEffect
        lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = 0L
            while (isActive) withFrameNanos { now ->
                if (io.atmos.weather.ui.DecorFrames.atRest) { last = 0L; return@withFrameNanos }
                val dt = if (last == 0L) 1f / 60 else ((now - last) / 1e9f).coerceIn(0f, .05f); last = now
                val v = currentView(); val g = (if (forecastIndex >= 0) stepOverlays[forecastIndex] else overlay)?.grid
                if (v != null && g != null) { val b = v.rasterBounds(); flow.step(g, b.west, b.south, b.east, b.north, dt) }
                flowTick++
            }
        }
    }
    val atlas = rememberRegionalVectorAtlas()
    val atlasHolder = rememberUpdatedState(atlas)
    val textPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) } }
    val taipei = remember { ZoneId.of("Asia/Taipei") }
    val timeLabel = when {
        index < frames.size -> frames.getOrNull(index)?.let { "觀測 " + DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(taipei).format(it) }
        step != null -> {
            val days = java.time.Duration.between(lastObserved ?: Instant.now(), step.first).toHours() / 24.0
            "預報 " + io.atmos.weather.ui.localDates("MM/dd(E) HH:00","EEE MM/dd HH:00").withZone(taipei).format(step.first) +
                " · " + if (days < 1) "${java.time.Duration.between(Instant.now(), step.first).toHours().coerceAtLeast(0)} 小時後" else "%.1f 天後".format(days)
        }
        else -> null
    }
    // Frames cross-fade (the previous picture under the new one) so playing and scrubbing glide.
    val fade = remember { androidx.compose.animation.core.Animatable(1f) }
    var fromIndex by remember { mutableIntStateOf(index) }
    var shownIndex by remember { mutableIntStateOf(index) }
    // Builds a morph for a scrub in the background, one at a time; a finished one is kept for later.
    val morphScope = rememberCoroutineScope()
    var scrubBuild by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // Whether the change under way is drawn as a morph. Decided once when it starts, so the drawing
    // never switches from a dissolve to a morph halfway through (that was a visible jump).
    var useMorph by remember { mutableStateOf(true) }
    var useFlow by remember { mutableStateOf(true) }
    LaunchedEffect(index) {
        if (index == shownIndex) return@LaunchedEffect
        if (reduce) { fromIndex = shownIndex; shownIndex = index; fade.snapTo(1f); return@LaunchedEffect }
        // r115: every change of time is ONE linked animation from the picture on screen to the new
        // one: the clouds and rain change shape, isobars and wind move, highs and lows glide along
        // their tracks. Never the new picture first and then a jump back (the old flash).
        // A change cut short before halfway starts again from where it came from (closer to what
        // is on screen than its target).
        val start = if (fade.value < .5f && fromIndex != shownIndex) fromIndex else shownIndex
        useMorph = false; useFlow = false
        fade.snapTo(0f)
        fromIndex = start; shownIndex = index
        val a = start; val b = index
        val key = a.toLong() shl 32 or b.toLong()
        if (!playing && a != b && key !in morphs) {
            // Scrubbing: the knob moves at once while the old picture stays; the morph for this
            // jump is built off the main thread. If it is not ready in 0.6 s the change is a soft
            // dissolve instead (playback always has its morph ready before it moves on).
            kotlinx.coroutines.withTimeoutOrNull(600) {
                scrubBuild?.join()
                if (key !in morphs) morphScope.launch { buildMorph(a, b) }.also { scrubBuild = it }.join()
            }
        }
        useMorph = key in morphs
        // r132: two observations: wait (up to 0.6 s when scrubbing) for their computed motion.
        if (observed(a, b) && key !in satFlows) {
            if (!playing) satRequest = a to b
            kotlinx.coroutines.withTimeoutOrNull(if (playing) 300 else 600) { while (key !in satFlows) withFrameNanos {} }
        }
        useFlow = key in satFlows
        // Playing: the change lasts the whole step, at an even pace, so the clouds flow like video.
        // Scrubbing: the same linked change, eased, over 0.7 s.
        fade.animateTo(1f, if (playing) androidx.compose.animation.core.tween(stepMs(index >= frames.size), easing = androidx.compose.animation.core.LinearEasing)
            else androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    // The frame where the time has changed but the fade above has not started yet: show the old
    // picture (as the start of the new change), not the new one at full strength for a frame.
    val pending = index != shownIndex
    val fromNow = if (!pending) fromIndex
        else if (androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { fade.value } < .5f && fromIndex != shownIndex) fromIndex else shownIndex
    // Reads the states themselves (not `pending`), so a draw block or derived state kept across
    // recompositions always sees the current values.
    fun blend() = if (index != shownIndex) 0f else fade.value
    var sheet by remember { mutableStateOf(false) }
    val forecastNow = index >= frames.size && step != null
    // The map is drawn for the view the camera had when it last came to rest. While a finger moves
    // it, the drawn layers are only shifted and scaled on the GPU (no redraw at all), and the picture
    // is redrawn sharp 120 ms after the gesture pauses. This is what keeps panning smooth.
    var drawnLon by remember { mutableDoubleStateOf(centerLon) }
    var drawnLat by remember { mutableDoubleStateOf(centerLat) }
    var drawnScale by remember { mutableDoubleStateOf(0.0) }
    // Read inside a snapshot flow (not in composition), so a drag never recomposes the page.
    LaunchedEffect(Unit) {
        snapshotFlow { listOf(centerLon, centerLat, pxPerKm, size.width.toDouble(), size.height.toDouble()) }.collectLatest { c ->
            if (c[2] <= 0) return@collectLatest
            if (drawnScale > 0) delay(120)
            drawnLon = c[0]; drawnLat = c[1]; drawnScale = c[2]
        }
    }
    // Land, coastlines and the lat/lon grid are baked into pictures off the main thread whenever
    // the view comes to rest; frames, fades and playback then only place those pictures.
    val density = LocalDensity.current
    var landBake by remember { mutableStateOf<Baked?>(null) }
    var lineBake by remember { mutableStateOf<Baked?>(null) }
    val bakeMask = SatelliteLayer.GRID.bit or SatelliteLayer.COAST.bit
    LaunchedEffect(atlasHolder.value, density.density) {
        val atlas = atlasHolder.value
        snapshotFlow { listOf(drawnLon, drawnLat, drawnScale, size.width.toDouble(), size.height.toDouble(), (layers and bakeMask).toDouble()) }
            .distinctUntilChanged().collectLatest { k ->
                if (k[2] <= 0 || k[3] <= 0 || k[4] <= 0) return@collectLatest
                val w = k[3].toInt(); val h = k[4].toInt(); val mask = k[5].toInt()
                val v = viewport(k[0], k[1], k[2], IntSize(w, h))
                val (land, lines) = withContext(Dispatchers.Default) {
                    bakeMutex.withLock { bake(v, w, h, atlas, mask, density.density, density.fontScale) }
                }
                landBake = Baked(land, k[0], k[1], k[2]); lineBake = Baked(lines, k[0], k[1], k[2])
            }
    }
    fun drawnView() = if (size.width > 0 && drawnScale > 0) viewport(drawnLon, drawnLat, drawnScale, size) else null
    // r132: builds the optical flow for the pair on screen, the next pair(s) and a scrub's pair.
    // Rebuilt when the view comes to rest somewhere else or the last tiles arrive; until then the
    // older one is placed (shifted and scaled) for the new view, so a step under way never stops.
    LaunchedEffect(channel, frames, reduce) {
        if (reduce || frames.size < 2) return@LaunchedEffect
        snapshotFlow { Triple(Triple(index, playing, satRequest), listOf<Any>(drawnLon, drawnLat, drawnScale, size, shownTiles), progress >= 100) }
            .distinctUntilChanged().collectLatest { (state, view, done) ->
                val (at, play, request) = state
                val v = drawnView() ?: return@collectLatest
                val w = size.width; val h = size.height
                if (w <= 0 || h <= 0) return@collectLatest
                val viewKey = listOf(view, done, channel)
                val pairs = buildList<Pair<Int, Int>> {
                    request?.let { add(it) }
                    add(at to at + 1)
                    if (play) add(at + 1 to at + 2) else add(at to at - 1)
                }.filter { (a, b) -> observed(a, b) }.distinct()
                // The step on screen now (from the picture before, while playing) stays too.
                val keep = (pairs + listOf(at - 1 to at)).map { (a, b) -> a.toLong() shl 32 or b.toLong() }.toSet()
                val tilesNow = shownTiles; val shownOverview = overview; val lon = drawnLon; val lat = drawnLat; val scale = drawnScale
                for ((a, b) in pairs) {
                    val key = a.toLong() shl 32 or b.toLong()
                    if (satFlows[key]?.key == viewKey) continue
                    // A picture already drawn for this view (by the pair before) is used again.
                    fun reuse(i: Int) = satFlows.entries.firstNotNullOfOrNull { (k, f) ->
                        if (f.key != viewKey) null else if ((k ushr 32).toInt() == i) f.a else if ((k and 0xffffffffL).toInt() == i) f.b else null }
                    val oldA = reuse(a); val oldB = reuse(b)
                    val built = withContext(Dispatchers.Default) {
                        val job = currentCoroutineContext()[kotlinx.coroutines.Job]
                        runCatching {
                            satMutex.withLock {
                                val ia = oldA ?: bakeSatellite(v, w, h, channel, frames, a, tilesNow, shownOverview, density.density)
                                job?.ensureActive()
                                val ib = oldB ?: bakeSatellite(v, w, h, channel, frames, b, tilesNow, shownOverview, density.density)
                                val (forward, backward) = SatelliteMotion.estimate(ia.asAndroidBitmap(), ib.asAndroidBitmap()) { job?.ensureActive() }
                                SatelliteFlow(ia, ib, forward, backward, lon, lat, scale, viewKey)
                            }
                        }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else null }
                    } ?: continue
                    satFlows[key] = built
                    // Each pair holds two screen-sized pictures: keep only the few in use.
                    satFlows.keys.filter { it !in keep }.take((satFlows.size - 4).coerceAtLeast(0)).forEach { satFlows.remove(it) }
                }
                if (request != null && satRequest == request) satRequest = null
            }
    }
    fun DrawScope.placeFor(v: TyphoonViewport, lon: Double, lat: Double, scale: Double): Triple<Float, Float, Float> {
        val k = v.pxPerKm / scale
        val (cx, cy) = v.project(lon, lat)
        return Triple((cx - size.width / 2.0 * k).toFloat(), (cy - size.height / 2.0 * k).toFloat(), k.toFloat())
    }
    val follow = Modifier.graphicsLayer {
        if (drawnScale > 0 && pxPerKm > 0) {
            val sc = (pxPerKm / drawnScale).toFloat()
            scaleX = sc; scaleY = sc
            translationX = ((drawnLon - centerLon) * 111.2 * COS * pxPerKm).toFloat()
            translationY = ((centerLat - drawnLat) * 111.2 * pxPerKm).toFloat()
        }
    }
    fun DrawScope.drawForecastImage(v: TyphoonViewport, image: ImageBitmap, alpha: Float, mode: androidx.compose.ui.graphics.BlendMode) {
        val (x0, y0) = v.project(WeatherField.WEST, WeatherField.NORTH); val (x1, y1) = v.project(WeatherField.EAST, WeatherField.SOUTH)
        drawImage(image, dstOffset = IntOffset(x0.roundToInt(), y0.roundToInt()), dstSize = IntSize((x1 - x0).roundToInt(), (y1 - y0).roundToInt()),
            alpha = alpha, blendMode = mode, filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
    }
    fun DrawScope.picture(i: Int) {
        val v = drawnView() ?: return
        if (i < frames.size) {
            val f = tileFade.value
            val fading = oldTiles.isNotEmpty() && f < 1f
            drawSatellite(v, channel, frames, i, if (fading) oldTiles else shownTiles, overview)
            if (fading) drawSatellite(v, channel, frames, i, shownTiles, emptyList(), f)
            return
        }
        val k = i - frames.size
        pictures[k]?.let { pic ->
            val (x0, y0) = v.project(WeatherField.WEST, WeatherField.NORTH); val (x1, y1) = v.project(WeatherField.EAST, WeatherField.SOUTH)
            val dst = IntOffset(x0.roundToInt(), y0.roundToInt()); val dsz = IntSize((x1 - x0).roundToInt(), (y1 - y0).roundToInt())
            if (layers and SatelliteLayer.CLOUD.bit != 0) drawImage(pic.cloud, dstOffset = dst, dstSize = dsz, filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
            if (layers and SatelliteLayer.RAIN.bit != 0) drawImage(pic.rain, dstOffset = dst, dstSize = dsz, filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
        }
    }
    fun overlayAt(i: Int) = if (i < frames.size) overlay else stepOverlays[i - frames.size]
    val shownOverlay = overlayAt(index)
    val fromOverlay = if (fromNow != index && fromNow in 0 until total) overlayAt(fromNow) else null
    fun DrawScope.fieldLines(o: FieldOverlay) {
        val v = drawnView() ?: return
        if (layers and SatelliteLayer.ISOTHERMS.bit != 0) drawContours(v, o.isothermLines, textPaint, isotherm = true)
        if (layers and SatelliteLayer.ISOBARS.bit != 0) drawContours(v, o.isobarLines, textPaint, isotherm = false)
        if (layers and SatelliteLayer.WIND.bit != 0) drawBarbs(v, o.grid)
    }
    Box(Modifier.fillMaxSize().background(MapChrome.Back)) {
        // The first size also sets the starting zoom right here, so the map can never be left without a
        // scale (which made it impossible to drag).
        Box(Modifier.fillMaxSize().onSizeChanged { size = it; if (pxPerKm <= 0.0 && it.width > 0) pxPerKm = it.width / (28.0 * 111.2 * COS) }.pointerInput(Unit) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                if (size.width <= 0 || pxPerKm <= 0) return@detectTransformGestures
                zoomJob?.cancel()
                val min = size.width / (70.0 * 111.2 * COS); val max = 5.0
                val next = (pxPerKm * zoom).coerceIn(min, max)
                val dx = centroid.x - size.width / 2.0; val dy = centroid.y - size.height / 2.0
                val lonAt = centerLon + dx / (pxPerKm * 111.2 * COS); val latAt = centerLat - dy / (pxPerKm * 111.2)
                centerLon = (lonAt - dx / (next * 111.2 * COS) - pan.x / (next * 111.2 * COS)).coerceIn(80.0, 170.0)
                centerLat = (latAt + dy / (next * 111.2) + pan.y / (next * 111.2)).coerceIn(-10.0, 55.0)
                pxPerKm = next
            }
        }) {
            Box(Modifier.fillMaxSize().then(follow)) {
                // Each layer is its own drawing, so a cross-fade only changes a layer's alpha and the
                // contours are not redrawn when the time changes, nor the pictures when a layer does.
                if (forecastNow || (fromNow >= frames.size && fromNow != index)) Canvas(Modifier.fillMaxSize()) {
                    val v = drawnView() ?: return@Canvas
                    landBake?.let { placeBaked(it, v) }
                }
                val morph = if (fromNow != index && (pending || useMorph)) morphs[fromNow.toLong() shl 32 or index.toLong()] else null
                val morphPics = morph?.pictures
                if (morphPics != null) {
                    // The forecast clouds and rain themselves change shape between the two times.
                    // r130: each in-between picture is mixed with the next as (1 - f)·A + f·B in a
                    // layer of its own. r128 drew A fully and B on top at f: the clouds grew more
                    // solid through each sub-step and dropped back at the next, 16 times per change
                    // of time, which was the flicker over the same forecast hour.
                    for (bit in listOf(SatelliteLayer.CLOUD.bit, SatelliteLayer.RAIN.bit)) if (layers and bit != 0)
                        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
                            val v = drawnView() ?: return@Canvas
                            val pos = blend() * MORPH; val k = pos.toInt().coerceIn(0, MORPH); val f = (pos - k).coerceIn(0f, 1f)
                            fun pick(p: ForecastPictures) = if (bit == SatelliteLayer.CLOUD.bit) p.cloud else p.rain
                            val mixing = f > .001f && k < MORPH
                            drawForecastImage(v, pick(morphPics[k]), if (mixing) 1f - f else 1f, androidx.compose.ui.graphics.BlendMode.SrcOver)
                            if (mixing) drawForecastImage(v, pick(morphPics[k + 1]), f, androidx.compose.ui.graphics.BlendMode.Plus)
                        }
                } else if (observed(fromNow, index) && (pending || useFlow) && (fromNow.toLong() shl 32 or index.toLong()) in satFlows) {
                    // r132: two observations: the clouds move along the measured optical flow at
                    // every display frame (the earlier picture forward, the later one back), and the
                    // finished step shows the sharp tiles themselves again.
                    val satFlow = satFlows[fromNow.toLong() shl 32 or index.toLong()]
                    Canvas(Modifier.fillMaxSize()) {
                        @Suppress("UNUSED_EXPRESSION") revision
                        val v = drawnView() ?: return@Canvas
                        val f = blend()
                        if (satFlow == null || f >= 1f) { picture(index); return@Canvas }
                        satPainter.draw(this, { lon, lat, scale -> placeFor(v, lon, lat, scale) }, satFlow, f)
                    }
                } else {
                    // r130: when a forecast is involved (its clouds are see-through), the old picture
                    // fades out while the new one fades in. Keeping the old one solid underneath made
                    // the first forecast hours show the satellite photo through the forecast clouds,
                    // and the photo then vanished at once at the next step.
                    val crossing = fromNow != index && fromNow in 0 until total && (fromNow >= frames.size || index >= frames.size)
                    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = if (crossing) 1f - blend() else 1f }) {
                        if (fromNow != index && fromNow in 0 until total) picture(fromNow)
                    }
                    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = if (fromNow != index && fromNow in 0 until total) blend() else 1f }) {
                        @Suppress("UNUSED_EXPRESSION") revision
                        picture(index)
                    }
                }
                Canvas(Modifier.fillMaxSize()) {
                    val v = drawnView() ?: return@Canvas
                    lineBake?.let { placeBaked(it, v) }
                }
                val morphLines = morph?.lines
                if (morphLines != null) {
                    // Redrawn only when the blend reaches the next sub-step (MORPH per change of time).
                    val sub by remember(morphLines) { derivedStateOf { (blend() * MORPH).roundToInt().coerceIn(0, MORPH) } }
                    Canvas(Modifier.fillMaxSize()) {
                        val o = morphLines[sub]
                        fieldLines(o)
                        if (layers and SatelliteLayer.CENTERS.bit != 0) drawnView()?.let { drawCenters(it, o.centers, textPaint) }
                    }
                } else {
                // Contours and wind barbs of the two times dissolve into each other with the clouds.
                if (fromOverlay != null && fromOverlay !== shownOverlay) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - blend() }) { fieldLines(fromOverlay) }
                Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = if (fromOverlay != null && fromOverlay !== shownOverlay) blend() else 1f }) { shownOverlay?.let { fieldLines(it) } }
                // Highs and lows glide along their tracks from one time to the next.
                if (layers and SatelliteLayer.CENTERS.bit != 0) Canvas(Modifier.fillMaxSize()) {
                    val v = drawnView() ?: return@Canvas
                    val to = shownOverlay?.centers ?: return@Canvas
                    val from = if (fromOverlay != null && fromOverlay !== shownOverlay) fromOverlay.centers else null
                    drawCenters(v, glideCenters(from, to, blend()), textPaint)
                }
                }
            }
            if (flowOn) Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION") flowTick
                currentView()?.let { drawFlow(it, flow) }
            }
            Canvas(Modifier.fillMaxSize()) {
                val v = currentView() ?: return@Canvas
                val (px, py) = v.project(longitude, latitude)
                drawCircle(Color.White, 7.dp.toPx(), Offset(px, py))
                drawCircle(MapChrome.Blue, 5.dp.toPx(), Offset(px, py))
            }
            MapHaze()
        }

        MapTopArea {
            MapTopBar("衛星雲圖", timeLabel ?: status, forecastNow, onClose) {
                MapRoundButton(Icons.Rounded.Layers, "圖層", { sheet = !sheet }, active = sheet)
            }
            modeSwitch()
            MapPills(SatelliteSource.Channel.entries.map { it.label }, channel.ordinal, { i ->
                channel = SatelliteSource.Channel.entries[i]; prefs.edit().putInt("satellite_channel", i).apply()
            })
            if (needed > 0 && !allLoaded) Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = .15f))) {
                val p by androidx.compose.animation.core.animateFloatAsState(progress / 100f, label = "load")
                Box(Modifier.fillMaxWidth(p).fillMaxHeight().background(MapChrome.Sky))
            }
        }

        Column(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            io.atmos.weather.ui.AppleZoom({ glide((pxPerKm * 1.5).coerceAtMost(5.0)) }, { if (size.width > 0) glide((pxPerKm / 1.5).coerceAtLeast(size.width / (70.0 * 111.2 * COS))) },
                wide = MapChrome.ButtonSize, fill = MapChrome.Glass, ink = Color.White)
            MapRoundButton(Icons.Rounded.MyLocation, "回到所在地", { if (size.width > 0) glide(size.width / (28.0 * 111.2 * COS), longitude.coerceIn(80.0, 170.0), latitude.coerceIn(-10.0, 55.0)) })
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = io.atmos.weather.ui.workspaceBottomPadding(0.dp)).padding(horizontal = 12.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.animation.AnimatedVisibility(layers and SatelliteLayer.RAIN.bit != 0 && forecastNow,
                enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) { RainLegend(Modifier.padding(bottom = 8.dp)) }
            if (fieldStatus.isNotEmpty()) MapNote(fieldStatus, Modifier.padding(bottom = 6.dp))
            MapTimelineCard(playing, total > 1 && !reduce, { playing = !playing },
                timeline = { m ->
                    // While playing, the thumb glides at the same pace as the pictures dissolve.
                    val thumb = remember { androidx.compose.animation.core.Animatable(index.toFloat()) }
                    LaunchedEffect(index) {
                        if (playing && index > thumb.value) thumb.animateTo(index.toFloat(), androidx.compose.animation.core.tween(stepMs(index >= frames.size), easing = androidx.compose.animation.core.LinearEasing))
                        else thumb.snapTo(index.toFloat())
                    }
                    MapTimeline(thumb.value, total, frames.size, { playing = false; index = it.roundToInt() }, m)
                }) {
                MapChip("現在", index == frames.lastIndex, Modifier.weight(1f)) { playing = false; index = frames.lastIndex.coerceAtLeast(0) }
                MapChip("明天", false, Modifier.weight(1f), enabled = ahead.isNotEmpty()) { playing = false; jumpTo(ahead, 1)?.let { index = frames.size + it } }
                MapChip("3 天後", false, Modifier.weight(1f), enabled = ahead.isNotEmpty()) { playing = false; jumpTo(ahead, 3)?.let { index = frames.size + it } }
                MapChip("7 天後", false, Modifier.weight(1f), enabled = ahead.isNotEmpty()) { playing = false; jumpTo(ahead, 7)?.let { index = frames.size + it } }
            }
        }

        MapSheet(sheet, "圖層", { sheet = false }) {
            Text(if (forecastNow) "數值模式預報（未來 11 天，每 6 小時）" else status, color = Color.White.copy(alpha = .65f), fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            MapTileGrid(SatelliteLayer.entries.toList()) { layer, m ->
                val on = layers and layer.bit != 0
                // Some layers exist only in the forecast or need the model field: say so instead of looking broken.
                val needsModel = layer in setOf(SatelliteLayer.ISOBARS, SatelliteLayer.CENTERS, SatelliteLayer.WIND, SatelliteLayer.ISOTHERMS, SatelliteLayer.FLOW)
                val forecastOnly = layer == SatelliteLayer.CLOUD || layer == SatelliteLayer.RAIN
                val note = when { forecastOnly && !forecastNow -> "預報時顯示"; needsModel && overlay == null -> "載入中"; else -> null }
                MapLayerTile(layerIcon(layer), layer.label, on, if (on) note else null, m) {
                    layers = layers xor layer.bit; prefs.edit().putInt("satellite_layers_v2", layers).apply()
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("© JMA · NASA GIBS · Open-Meteo", color = Color.White.copy(alpha = .5f), fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 4.dp))
        }
    }
}

private fun layerIcon(layer: SatelliteLayer) = when (layer) {
    SatelliteLayer.ISOBARS -> Icons.Rounded.Waves; SatelliteLayer.CENTERS -> Icons.Rounded.Adjust; SatelliteLayer.WIND -> Icons.Rounded.Flag
    SatelliteLayer.ISOTHERMS -> Icons.Rounded.Thermostat; SatelliteLayer.FLOW -> Icons.Rounded.Air; SatelliteLayer.CLOUD -> Icons.Rounded.Cloud
    SatelliteLayer.RAIN -> Icons.Rounded.WaterDrop; SatelliteLayer.GRID -> Icons.Rounded.GridOn; SatelliteLayer.COAST -> Icons.Rounded.Map
}

/** How long one picture lasts while playing: observations every 10 minutes, forecast steps every 6 hours.
 * r114: slower (was 1100 and 1300 ms), asked for on 2026-12-18. */
// r105: about one observation a second (it raced through at two a second), like the rain radar.
private fun stepMs(forecast: Boolean) = if (forecast) 2000 else 1600

/** Sub-steps between two times. */
private const val MORPH = 16

/** One change of time, blended: the field (lines, wind, highs/lows) and, for forecasts, the pictures. */
private class Morph(val lines: List<FieldOverlay>, val pictures: List<ForecastPictures>?)

/** The first forecast step at least [days] days from now (Taipei noon when possible). */
private fun jumpTo(ahead: List<Pair<Instant, ForecastStep>>, days: Int): Int? {
    val target = Instant.now().plusSeconds(days * 86_400L)
    return ahead.indices.minByOrNull { kotlin.math.abs(ahead[it].first.epochSecond - target.epochSecond) }
}

@Composable
private fun RainLegend(modifier: Modifier) {
    Row(modifier.background(Color(0xB3000000), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("降水", color = Color.White, fontSize = 14.sp); Spacer(Modifier.width(6.dp))
        listOf(.3f, 2f, 8f, 20f, 50f, 100f).forEach { mm ->
            Box(Modifier.size(14.dp).background(Color(ForecastPictures.rainColour(mm)).copy(alpha = 1f), RoundedCornerShape(3.dp)))
            Spacer(Modifier.width(3.dp))
        }
        Text("多", color = Color.White, fontSize = 14.sp)
    }
}

private fun DrawScope.drawFlow(v: TyphoonViewport, f: WindFlow) {
    val c = Color(0xFFCFF7FF)
    for (i in f.lon.indices) {
        if (f.age[i] < 2) continue
        val (x0, y0) = v.project(f.pLon[i].toDouble(), f.pLat[i].toDouble()); val (x1, y1) = v.project(f.lon[i].toDouble(), f.lat[i].toDouble())
        if (x1 !in 0f..size.width || y1 !in 0f..size.height) continue
        val life = (1f - kotlin.math.abs(f.age[i] - 55f) / 55f).coerceIn(0f, 1f)
        // Stretch each step into a streak so slow winds still read as motion.
        val ex = x1 + (x1 - x0) * 3f; val ey = y1 + (y1 - y0) * 3f
        drawLine(c.copy(alpha = .55f * life), Offset(x0, y0), Offset(ex, ey), 1.3f * density, StrokeCap.Round)
    }
}

/**
 * The satellite picture for [index]: each tile from the cache for that time; if one is still on its
 * way, the nearest time already loaded, and failing that the coarser tile around it. Never blank.
 */
private fun DrawScope.drawSatellite(v: TyphoonViewport, channel: SatelliteSource.Channel, frames: List<Instant>, index: Int,
                                    tiles: List<SatelliteSource.Tile>, overview: List<SatelliteSource.Tile>, alpha: Float = 1f) {
    val time = frames.getOrNull(index) ?: return
    val order = frames.indices.sortedBy { kotlin.math.abs(it - index) }
    val b = v.rasterBounds()
    fun visible(t: SatelliteSource.Tile): Boolean {
        val n = (1 shl t.z).toDouble()
        val west = t.x / n * 360 - 180; val east = (t.x + 1) / n * 360 - 180
        val north = RadarProjection.latitude(t.y / n); val south = RadarProjection.latitude((t.y + 1) / n)
        return east >= b.west && west <= b.east && north >= b.south && south <= b.north
    }
    // The coarse picture first, so nothing is ever black while finer tiles arrive.
    overview.forEach { t ->
        if (!visible(t)) return@forEach
        order.firstNotNullOfOrNull { SatelliteSource.cached(channel, frames[it], t) }?.let { drawTile(v, t, it.asImageBitmap(), 0, 0, it.width, it.height, alpha) }
    }
    tiles.forEach { tile ->
        if (!visible(tile)) return@forEach
        SatelliteSource.cached(channel, time, tile)?.let { drawTile(v, tile, it.asImageBitmap(), 0, 0, it.width, it.height, alpha); return@forEach }
        // Not here yet: the nearest coarser tile of the same time, then this tile at the nearest time.
        for (dz in 1..minOf(3, tile.z)) {
            val parent = SatelliteSource.Tile(tile.z - dz, tile.x shr dz, tile.y shr dz)
            val p = SatelliteSource.cached(channel, time, parent) ?: continue
            val part = p.width shr dz
            drawTile(v, tile, p.asImageBitmap(), (tile.x - (parent.x shl dz)) * part, (tile.y - (parent.y shl dz)) * part, part, part, alpha)
            return@forEach
        }
        order.firstNotNullOfOrNull { SatelliteSource.cached(channel, frames[it], tile) }?.let { drawTile(v, tile, it.asImageBitmap(), 0, 0, it.width, it.height, alpha) }
    }
}

/** One Mercator tile (or a part of it) drawn into the lon/lat view in strips, so latitudes line up. */
private fun DrawScope.drawTile(v: TyphoonViewport, tile: SatelliteSource.Tile, img: ImageBitmap, sx: Int, sy: Int, sw: Int, sh: Int, alpha: Float = 1f) {
    // Fine tiles span few degrees, where Mercator is nearly linear: fewer strips, fewer draws.
    val strips = when { tile.z <= 3 -> 8; tile.z == 4 -> 4; else -> 2 }
    val n = (1 shl tile.z).toDouble()
    val west = tile.x / n * 360 - 180; val east = (tile.x + 1) / n * 360 - 180
    for (k in 0 until strips) {
        val north = RadarProjection.latitude((tile.y + k.toDouble() / strips) / n)
        val south = RadarProjection.latitude((tile.y + (k + 1).toDouble() / strips) / n)
        val (x0, y0) = v.project(west, north); val (x1, y1) = v.project(east, south)
        if (x1 < 0 || y1 < 0 || x0 > size.width || y0 > size.height) continue
        val top = sy + sh * k / strips; val bottom = sy + sh * (k + 1) / strips
        drawImage(img, IntOffset(sx, top), IntSize(sw, (bottom - top).coerceAtLeast(1)),
            IntOffset(floor(x0).toInt(), floor(y0).toInt()),
            IntSize((ceil(x1) - floor(x0)).toInt().coerceAtLeast(1), (ceil(y1) - floor(y0)).toInt().coerceAtLeast(1) + 1),
            alpha = alpha, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
    }
}

private fun DrawScope.drawGraticule(v: TyphoonViewport, paint: Paint) {
    val b = v.rasterBounds()
    val span = b.east - b.west
    val step = when { span > 40 -> 10.0; span > 12 -> 5.0; span > 5 -> 2.0; else -> 1.0 }
    val line = Color.White.copy(alpha = .22f)
    paint.color = 0xB3FFFFFF.toInt(); paint.textSize = 11.sp.toPx(); paint.textAlign = Paint.Align.LEFT
    var lon = ceil(b.west / step) * step
    while (lon <= b.east) {
        val (x, _) = v.project(lon, 0.0)
        drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f)
        drawContext.canvas.nativeCanvas.drawText(io.atmos.weather.ui.tr("${lon.roundToInt()}°E"), x + 3, size.height - 6.dp.toPx(), paint)
        lon += step
    }
    var lat = ceil(b.south / step) * step
    while (lat <= b.north) {
        val (_, y) = v.project(0.0, lat)
        drawLine(line, Offset(0f, y), Offset(size.width, y), 1f)
        drawContext.canvas.nativeCanvas.drawText(io.atmos.weather.ui.tr("${lat.roundToInt()}°N"), 4.dp.toPx(), y - 3, paint)
        lat += step
    }
}

private val contourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

/** Contours: one prepared path per level under a single transform, and one label per line. */
private fun DrawScope.drawContours(v: TyphoonViewport, lines: List<FieldOverlay.Line>, paint: Paint, isotherm: Boolean) {
    val ppd = (111.2 * v.pxPerKm).toFloat()
    if (!ppd.isFinite() || ppd <= 0f) return
    val origin = v.project(100.0, 0.0)
    val canvas = drawContext.canvas.nativeCanvas
    val dash = if (isotherm) android.graphics.DashPathEffect(floatArrayOf(7.dp.toPx() / ppd, 5.dp.toPx() / ppd), 0f) else null
    canvas.save(); canvas.clipRect(0f, 0f, size.width, size.height)
    canvas.translate(origin.first, origin.second); canvas.scale((ppd * COS).toFloat(), -ppd)
    lines.forEach { line ->
        val set = line.set
        val bold = !isotherm && abs(set.level - 1000f) < .01f || isotherm && abs(set.level) < .01f
        contourPaint.color = contourColour(set.level, isotherm, bold)
        contourPaint.strokeWidth = (if (bold) 2.2f else 1.3f) * density / ppd
        contourPaint.pathEffect = dash
        canvas.drawPath(line.path, contourPaint)
    }
    canvas.restore()
    paint.textSize = 11.sp.toPx(); paint.textAlign = Paint.Align.CENTER
    lines.forEach { line ->
        val l = line.labels; var bx = 0f; var by = 0f; var best = Float.MAX_VALUE
        var i = 0
        while (i + 1 < l.size) {
            val (x, y) = v.project(l[i].toDouble(), l[i + 1].toDouble())
            if (x in 30f..size.width - 30f && y in 20f..size.height - 20f) {
                val score = abs(x - size.width * (if (isotherm) .3f else .72f)) + abs(y - size.height / 2) * .2f
                if (score < best) { best = score; bx = x; by = y }
            }
            i += 2
        }
        if (best < Float.MAX_VALUE) {
            val bold = !isotherm && abs(line.set.level - 1000f) < .01f || isotherm && abs(line.set.level) < .01f
            haloText(if (isotherm) "${line.set.level.roundToInt()}°" else "${line.set.level.roundToInt()}", bx, by + 4.dp.toPx(), paint,
                Color(contourColour(line.set.level, isotherm, bold)))
        }
    }
}

private fun contourColour(level: Float, isotherm: Boolean, bold: Boolean): Int = when {
    !isotherm -> if (bold) 0xF2FFFFFF.toInt() else 0xC7FFFFFF.toInt()
    level <= 0f -> 0xFF7EC8FF.toInt()
    level >= 27f -> 0xFFFF7A5C.toInt()
    else -> 0xFFFFB55C.toInt()
}

private fun DrawScope.haloText(text: String, x: Float, y: Float, paint: Paint, color: Color) {
    val canvas = drawContext.canvas.nativeCanvas
    paint.style = Paint.Style.STROKE; paint.strokeWidth = 3.dp.toPx(); paint.color = 0xCC000000.toInt()
    canvas.drawText(io.atmos.weather.ui.tr(text), x, y, paint)
    paint.style = Paint.Style.FILL; paint.color = android.graphics.Color.argb((color.alpha * 255).toInt(),
        (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
    canvas.drawText(io.atmos.weather.ui.tr(text), x, y, paint)
}

private fun DrawScope.drawCenters(v: TyphoonViewport, centers: List<PressureCenter>, paint: Paint) {
    paint.textAlign = Paint.Align.CENTER
    centers.forEach { c ->
        val (x, y) = v.project(c.lon, c.lat)
        if (x !in -20f..size.width + 20f || y !in -20f..size.height + 20f) return@forEach
        val color = if (c.high) Color(0xFF5AA9FF) else Color(0xFFFF5A5A)
        paint.textSize = 26.sp.toPx()
        haloText(if (c.high) "H" else "L", x, y + 9.dp.toPx(), paint, color)
        paint.textSize = 12.sp.toPx()
        haloText("${c.hPa.roundToInt()}", x, y + 24.dp.toPx(), paint, Color.White)
    }
}

/** Standard station-model wind barbs, staff toward where the wind comes from, barbs on its right. */
private fun DrawScope.drawBarbs(v: TyphoonViewport, grid: WeatherGrid) {
    val spacing = 42.dp.toPx()
    val staff = 22.dp.toPx(); val feather = 9.dp.toPx(); val gap = 3.5.dp.toPx()
    val color = Color(0xFFB8F5C8); val w = 1.4f * density
    for (r in 0 until grid.rows) for (c in 0 until grid.cols) {
        val kt = grid.windKnots[r][c]; val from = grid.windFrom[r][c]
        if (!kt.isFinite() || !from.isFinite()) continue
        val (x, y) = v.project(grid.lons[c], grid.lats[r])
        if (x !in 0f..size.width || y !in 0f..size.height) continue
        // Thin out when zoomed far out: keep a point only if its neighbours are far enough apart.
        val (nx, _) = v.project(grid.lons[c] + WeatherField.STEP, grid.lats[r])
        val every = ceil(spacing / max(1f, nx - x)).toInt().coerceAtLeast(1)
        if (r % every != 0 || c % every != 0) continue
        val b = WeatherField.barb(kt)
        if (b.calm) { drawCircle(color, 3.dp.toPx(), Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(w)); continue }
        val a = Math.toRadians(from.toDouble())
        val sx = sin(a).toFloat(); val sy = -cos(a).toFloat()          // staff direction on screen
        val px = -sy; val py = sx                                       // to the right of the staff
        val tip = Offset(x + sx * staff, y + sy * staff)
        drawLine(color, Offset(x, y), tip, w, StrokeCap.Round)
        var along = 0f
        fun base() = Offset(tip.x - sx * along, tip.y - sy * along)
        repeat(b.flags) {
            val p0 = base(); along += gap * 1.6f; val p1 = base()
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(p0.x, p0.y); lineTo(p0.x + px * feather + sx * 2f, p0.y + py * feather + sy * 2f); lineTo(p1.x, p1.y); close()
            }
            drawPath(path, color); along += gap * .4f
        }
        repeat(b.full) {
            val p = base()
            drawLine(color, p, Offset(p.x + px * feather + sx * feather * .35f, p.y + py * feather + sy * feather * .35f), w, StrokeCap.Round)
            along += gap
        }
        if (b.half == 1) {
            if (b.flags == 0 && b.full == 0) along += gap
            val p = base()
            drawLine(color, p, Offset(p.x + px * feather * .55f + sx * feather * .2f, p.y + py * feather * .55f + sy * feather * .2f), w, StrokeCap.Round)
        }
    }
}


/** A picture baked for one view, placed again (shifted and scaled) for any nearby view. */
private class Baked(val image: ImageBitmap, val lon: Double, val lat: Double, val scale: Double)

private val bakeMutex = kotlinx.coroutines.sync.Mutex()
/** r132: one optical-flow build at a time (each holds two screen-sized pictures while it works). */
private val satMutex = kotlinx.coroutines.sync.Mutex()

/** r132: the satellite picture for [index] drawn once for view [v], for the optical flow. */
private fun bakeSatellite(v: TyphoonViewport, w: Int, h: Int, channel: SatelliteSource.Channel, frames: List<Instant>, index: Int,
                          tiles: List<SatelliteSource.Tile>, overview: List<SatelliteSource.Tile>, density: Float): ImageBitmap {
    val image = ImageBitmap(w, h, androidx.compose.ui.graphics.ImageBitmapConfig.Rgb565)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(density), androidx.compose.ui.unit.LayoutDirection.Ltr,
        androidx.compose.ui.graphics.Canvas(image), androidx.compose.ui.geometry.Size(w.toFloat(), h.toFloat())) {
        drawRect(MapChrome.Back)
        drawSatellite(v, channel, frames, index, tiles, overview)
    }
    return image
}
private val bakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

/** Land (opaque, under the forecast clouds) and coast + grid (transparent, over them) for [v]. */
private fun bake(v: TyphoonViewport, w: Int, h: Int, atlas: io.atmos.weather.maps.RegionalVectorAtlas?, mask: Int, density: Float, fontScale: Float): Pair<ImageBitmap, ImageBitmap> {
    val d = androidx.compose.ui.unit.Density(density, fontScale)
    val size = androidx.compose.ui.geometry.Size(w.toFloat(), h.toFloat())
    val land = ImageBitmap(w, h, androidx.compose.ui.graphics.ImageBitmapConfig.Rgb565)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(d, androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(land), size) {
        drawRect(MapChrome.Back); atlas?.draw(this, v, true)
    }
    val lines = ImageBitmap(w, h, androidx.compose.ui.graphics.ImageBitmapConfig.Argb8888)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(d, androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(lines), size) {
        if (mask and SatelliteLayer.GRID.bit != 0) drawGraticule(v, bakePaint)
        if (mask and SatelliteLayer.COAST.bit != 0) atlas?.draw(this, v, true, outline = 0xE6F2D27A.toInt(), outlineDp = 1.1f)
    }
    return land to lines
}

private fun DrawScope.placeBaked(b: Baked, v: TyphoonViewport) {
    val k = v.pxPerKm / b.scale
    val cx = size.width / 2.0; val cy = size.height / 2.0
    val centre = v.project(b.lon, b.lat)
    val x = centre.first - cx * k; val y = centre.second - cy * k
    drawImage(b.image, dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
        dstSize = IntSize((b.image.width * k).roundToInt(), (b.image.height * k).roundToInt()),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
}

/**
 * Highs and lows between two times: each is matched to the nearest centre of the same kind at the
 * other time (within 12°) and slides there; unmatched ones simply appear at the end.
 */
internal fun glideCenters(from: List<PressureCenter>?, to: List<PressureCenter>, t: Float): List<PressureCenter> {
    if (from.isNullOrEmpty() || t >= 1f) return to
    val e = t * t * (3 - 2 * t)
    return to.mapNotNull { c ->
        val m = from.filter { it.high == c.high }.minByOrNull { (it.lat - c.lat).pow(2) + (it.lon - c.lon).pow(2) }
        if (m == null || (m.lat - c.lat).pow(2) + (m.lon - c.lon).pow(2) > 144.0) { if (t > .5f) c else null }
        else PressureCenter(c.high, m.lat + (c.lat - m.lat) * e, m.lon + (c.lon - m.lon) * e, m.hPa + (c.hPa - m.hPa) * e)
    }
}
