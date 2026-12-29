package io.atmos.weather.melt

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.isle.Orbit
import io.atmos.weather.ui.DecorFrames
import io.atmos.weather.ui.LocalWorkspaceBottomClearance
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.three.Engine3
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import io.atmos.weather.ui.AppText as Text

/** A word that lies on the picture, at a place on the island. */
internal class Tag(val pic: Pic, val x: Float, val y: Float, val z: Float, /** 0 a name, 1 one's own place, 2 a step of strength, 3 a mark that only shows close by. */ val kind: Int, val tint: Color = Color.Unspecified, /** Shown from this second of the wave on. */ val after: Float = -1f, val text: () -> String)

/** What moves on the strip: the canvas, the five times, the growing picture. One clock steps all of it. */
@Stable internal class MeltUi(val points: MeltPoints, power: android.os.PerformanceHintManager?) {
    val stage = MeltStage(points, power); val full = Animatable(0f); var fullPage by mutableStateOf<Subject?>(null); val bars = androidx.compose.runtime.mutableStateMapOf<Subject, Bar>(); val curves = Subject.entries.associateWith { Curve() }; val scrolls = arrayOfNulls<androidx.compose.foundation.ScrollState>(5); val tags = androidx.compose.runtime.mutableStateMapOf<Subject, List<Tag>>()
    /** Counts the pictures of the display while something lies over the canvas. */ var beat by mutableIntStateOf(0)
    /** The graphics chip cannot; the processor paints the very same scene. */ var flat by mutableStateOf(Engine3.broken || io.atmos.weather.ui.LiquidGlassKit.softwareRenderedDevice); val scene get() = stage.scene; val place get() = stage.scene.place; val slowEye = FloatArray(22)
    /** Paints where the graphics chip cannot. */ val painter by lazy { MeltFlat(points) }
    fun post(f: MeltScene.() -> Unit) = stage.post(f)
    fun drain() = stage.drain()
    fun eye() = if (flat) slowEye else stage.eye()
    /** Where the finger is on the island; null beside it. */ fun ground(px: Float, py: Float, w: Float, h: Float): FloatArray? { val e = eye(); return Orbit.ground(points.land, e, floatArrayOf(e[16], e[17]), px, py, w, h) }
}
internal val LocalMeltUi = androidx.compose.runtime.staticCompositionLocalOf<MeltUi?> { null }

/** The strip: one canvas behind five pages. A swipe melts the points of one picture into those of the next. */
@Composable internal fun MeltStrip(control: MeltControl, feed: MeltFeed, on: Boolean, covered: Boolean, /** How many of the layers that cover the tabs are the strip's own. */ own: Int, back: (() -> Unit)?, search: () -> Unit, capture: io.atmos.weather.ui.ThinnBackdrop?, page: @Composable (Subject, MeltPageFrame) -> Unit) {
    val c = LocalContext.current; val points = feed.points; val dark = meltDark
    Box(Modifier.fillMaxSize().drawWithContent { if (io.atmos.weather.ui.DetailCover.count <= own) drawContent() }.background(MaterialTheme.colorScheme.background).testTag("melt-strip")) {
        if (points == null) { MeltHead(control, null, back, search); return@Box }
        val ui = remember(points) { control.canvas(points, c) }
        CompositionLocalProvider(LocalMeltUi provides ui, LocalMeltControl provides control) { MeltBody(control, feed, ui, on, covered || !on, dark, back, search, capture, page) } }
}

/** The system's own bars, where the page reaches under them; on a tablet the workspace keeps clear of them already. */
@Composable private fun edge(top: Boolean): Dp = if (io.atmos.weather.ui.LocalWorkspaceLayout.current.tablet) 0.dp else if (top) WindowInsets.statusBars.union(WindowInsets.displayCutout).asPaddingValues().calculateTopPadding() else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** What a page is given: how high its picture is, where its words may stand. */
internal class MeltPageFrame(val top: Dp, val stage: Dp, val foot: Dp, val wide: Dp)

@Composable private fun MeltBody(control: MeltControl, feed: MeltFeed, ui: MeltUi, on: Boolean, covered: Boolean, dark: Boolean, back: (() -> Unit)?, search: () -> Unit, capture: io.atmos.weather.ui.ThinnBackdrop?, page: @Composable (Subject, MeltPageFrame) -> Unit) {
    val still = io.atmos.weather.ui.rememberAppleReduceMotion(); val haptics = LocalHapticEngine.current; val scope = rememberCoroutineScope(); val density = LocalDensity.current; val pager = rememberPagerState(control.subject.ordinal) { 5 }; val clearance = LocalWorkspaceBottomClearance.current; val stage = ui.stage; if (ui.fullPage != null) io.atmos.weather.ui.HideDock()
    val hz = io.atmos.weather.ui.rememberDisplayRefreshRate(); LaunchedEffect(stage, hz) { hz?.let { stage.hz = it } }; io.atmos.weather.ui.HighRateMotion(!covered)
    // What came in is handed to the canvas as it comes; the island is there before the rain is.
    LaunchedEffect(feed.film) { feed.film?.let { f -> stage.give(f); ui.post { film = f } } }; LaunchedEffect(feed.field) { feed.field?.let { f -> stage.give(f); ui.post { field = f } } }; LaunchedEffect(feed.world) { feed.world?.let { w -> stage.give(w); ui.post { world = w } } }; LaunchedEffect(feed.light) { feed.light?.let { l -> ui.post { light = l } } }; LaunchedEffect(feed.stars) { feed.stars?.let(stage::give) }; LaunchedEffect(feed.near) { feed.near?.let { stage.home(feed.lat, feed.lon, it.first, it.second); ui.scene.apply { lat = feed.lat; lon = feed.lon; youX = land.x(feed.lon); youZ = land.z(feed.lat) } } }
    LaunchedEffect(feed.sea) { feed.sea?.let { s -> val h = s.hours.ifEmpty { listOf(s.current) }; val from = h[0].at.epochSecond; val high = FloatArray(h.size) { (h[it].waveHeight ?: s.current.waveHeight ?: .8).toFloat() }; val time = FloatArray(h.size) { (h[it].wavePeriod ?: s.current.wavePeriod ?: 6.0).toFloat() }; ui.post { seaFrom = from; seaHeight = high; seaPeriod = time } } }
    // The strip and whoever asks for a page keep the same mind.
    LaunchedEffect(control.goal) { val g = control.goal ?: return@LaunchedEffect; if (ui.fullPage != null) { ui.fullPage = null; ui.full.animateTo(0f, spring(1f, 500f)) }; if (still) pager.scrollToPage(g.ordinal) else pager.animateScrollToPage(g.ordinal, animationSpec = spring(.92f, 150f)); control.goal = null }
    LaunchedEffect(pager) { var first = true; snapshotFlow { pager.settledPage }.collect { p -> val s = Subject.entries[p]; if (control.goal == null || control.goal == s) control.subject = s; if (!first) { haptics?.play(HapticEngine.Event.LAND); ui.post { flash() } }; first = false } }
    LaunchedEffect(on) { if (on) { if (pager.settledPage != control.subject.ordinal && control.goal == null) pager.scrollToPage(control.subject.ordinal); if (!still) ui.post { seen = min(seen, .42f); flash(.8f) } } else { ui.fullPage = null; ui.full.snapTo(0f); ui.bars.values.forEach { if (it.playing) it.play() } } }
    val grow: (Subject?) -> Unit = { s -> haptics?.play(if (s != null) HapticEngine.Event.OPEN else HapticEngine.Event.LAND); if (s != null) ui.fullPage = s; scope.launch { ui.full.animateTo(if (s != null) 1f else 0f, if (still) androidx.compose.animation.core.snap() else spring(.84f, 230f)); if (s == null) ui.fullPage = null } }
    BackHandler(on && !covered && ui.fullPage != null && ui.full.targetValue > .5f) { grow(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) { val wide = maxWidth; val high = maxHeight; val top = edge(true) + 58.dp; val stageHigh = if (wide >= 700.dp) (high * .5f).coerceIn(300.dp, 560.dp) else (high * .43f).coerceIn(250.dp, 400.dp); val foot = 190.dp + clearance.coerceAtLeast(edge(false)); val frame = remember(top, stageHigh, foot, wide) { MeltPageFrame(top, stageHigh, foot, wide) }; var box by remember { mutableStateOf(IntSize.Zero) }
        SideEffect { run { val p = stage.place; p.wide = wide.value; p.high = high.value; p.top = top.value; p.stage = stageHigh.value; p.foot = foot.value; p.dark = if (dark) 1f else 0f; p.still = still }; stage.running = !covered }
        // The one clock: it steps the time strips and tells the canvas where the pages stand. Nothing is composed again for it.
        LaunchedEffect(ui, covered) { if (covered) return@LaunchedEffect; var last = 0L; while (true) withFrameNanos { n -> val dt = if (last == 0L) 1 / 60f else ((n - last) / 1e9f).coerceIn(.001f, .05f); last = n; if (DecorFrames.atRest) return@withFrameNanos; val p = ui.place; p.pos = pager.currentPage + pager.currentPageOffsetFraction; p.full = ui.full.value; p.fullPage = (ui.fullPage ?: control.subject).ordinal
            for (s in Subject.entries) { val i = s.ordinal; ui.scrolls[i]?.let { p.scroll[i] = it.value / density.density }; ui.curves.getValue(s).step(dt); ui.bars[s]?.let { b -> b.step(dt); p.part[i] = b.now; p.time[i] = b.time(b.now) } }; ui.beat++ } }
        Box(Modifier.fillMaxSize().onSizeChanged { box = it }) { MeltCanvas(ui, covered, box); MeltWords(ui, box) }
        val home by rememberUpdatedState(back); val nested = remember(pager) { object : NestedScrollConnection { var far = 0f
            // Pulled on past the first page, the strip goes back to where it came from.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (source == NestedScrollSource.UserInput && pager.currentPage == 0 && home != null) far = (far + available.x).coerceAtLeast(0f); return Offset.Zero }
            override suspend fun onPreFling(available: Velocity): Velocity { val go = far > 84 * density.density || far > 24 * density.density && available.x > 1200; far = 0f; if (go) home?.invoke(); return Velocity.Zero } } }
        // The page that is asked for is made at once; those beside it when everything lies still, one after the other, so that no picture of the display is late for them.
        val made = remember(pager) { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
        LaunchedEffect(pager, on) { if (!on) return@LaunchedEffect; delay(620); snapshotFlow { if (pager.isScrollInProgress) -1 else pager.settledPage }.collectLatest { at -> if (at < 0) return@collectLatest; delay(180); for (q in intArrayOf(at + 1, at - 1)) if (q in 0..4 && made[q] != true) { made[q] = true; delay(200) } } }
        CaptureHere(capture) { HorizontalPager(pager, Modifier.fillMaxSize().nestedScroll(nested), userScrollEnabled = ui.fullPage == null, beyondViewportPageCount = 1, key = { it }) { i ->
            val near by remember(i) { derivedStateOf { abs(pager.currentPage + pager.currentPageOffsetFraction - i) < .999f } }
            if (near || made[i] == true) { androidx.compose.runtime.DisposableEffect(Unit) { onDispose { made.remove(i) } }; LaunchedEffect(near) { if (near) made[i] = true }; page(Subject.entries[i], frame) } } }
        MeltHead(control, { pager }, back, search) }
}

/** What the tab bar's glass sees of the strip: the cards, not the points behind them, so a picture that moves never has the glass made again. */
@Composable private fun CaptureHere(capture: io.atmos.weather.ui.ThinnBackdrop?, content: @Composable () -> Unit) { if (capture == null) content() else io.atmos.weather.ui.ThinnBackdropCapture(capture, Modifier.fillMaxSize()) { content() } }

/** The page's name row: back, the five subjects with one line that runs along under them, and the search. */
@Composable private fun MeltHead(control: MeltControl, pager: (() -> PagerState)?, back: (() -> Unit)?, search: () -> Unit) { val ink = meltInk; val soft = meltSoft; val paper = MaterialTheme.colorScheme.background; val accent = MaterialTheme.colorScheme.primary; val lefts = remember { FloatArray(5) }; val wides = remember { FloatArray(5) }; var laid by remember { mutableIntStateOf(0) }; val scroll = rememberScrollState(); val haptics = LocalHapticEngine.current; val ui = LocalMeltUi.current
    fun at() = pager?.invoke()?.let { it.currentPage + it.currentPageOffsetFraction } ?: control.subject.ordinal.toFloat()
    LaunchedEffect(control.subject, laid) { val i = control.subject.ordinal; if (wides[i] > 0f) scroll.animateScrollTo((lefts[i] + wides[i] / 2 - scroll.viewportSize / 2f).toInt().coerceAtLeast(0), spring(.9f, 300f)) }
    Box(Modifier.fillMaxWidth().graphicsLayer { alpha = 1f - (ui?.full?.value ?: 0f).coerceIn(0f, 1f); translationY = -(ui?.full?.value ?: 0f) * 40.dp.toPx() }.drawBehind { drawRect(Brush.verticalGradient(0f to paper, .72f to paper.copy(alpha = .94f), 1f to paper.copy(alpha = 0f))) }.padding(top = edge(true)).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)).padding(bottom = 14.dp)) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) { if (back != null) MeltKnob(Icons.Rounded.ArrowBackIosNew, "返回", onClick = back)
            Row(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp).horizontalScroll(scroll).drawBehind { laid; if (wides[0] <= 0f) return@drawBehind; val p = at().coerceIn(0f, 4f); val i = min(3, p.toInt()); val f = p - i
                // The line hurries ahead and is caught up: long while it travels, short where it rests.
                val a = lefts[i] + wides[i] / 2; val b = lefts[i + 1] + wides[i + 1] / 2; val w = 22.dp.toPx(); fun e(x: Float) = x * x * (3 - 2 * x)
                    val l = a + (b - a) * e((f * 1.5f - .5f).coerceIn(0f, 1f)); val r = a + (b - a) * e((f * 1.5f).coerceIn(0f, 1f)); drawRoundRect(accent, Offset(l - w / 2, size.height - (if (fontScale > 1.5f) 4.dp else 7.dp).toPx()), Size(r - l + w, 3.5.dp.toPx()), CornerRadius(3.dp.toPx())) }, Arrangement.SpaceEvenly) {
                Subject.entries.forEach { s -> val i = s.ordinal; val hot = control.goal ?: control.subject; Box(Modifier.onGloballyPositioned { q -> val x = q.positionInParent().x; if (lefts[i] != x || wides[i] != q.size.width.toFloat()) { lefts[i] = x; wides[i] = q.size.width.toFloat(); laid++ } }.clip(RoundedCornerShape(16.dp)).clickable { haptics?.play(HapticEngine.Event.SELECT); control.go(s) }.semantics { role = Role.Tab; selected = hot == s }.testTag("melt-tab-${s.name}").fillMaxHeight().padding(horizontal = 11.dp), Alignment.Center) { Text(s.label, Modifier.graphicsLayer { val near = 1f - min(1f, abs(at() - i)); alpha = .62f + .38f * near }, color = if (hot == s) ink else soft, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } } }
            MeltKnob(Icons.Rounded.Search, "搜尋", onClick = search) } } }

/** The canvas itself: painted by the graphics chip, or by the processor where that cannot. */
@Composable private fun MeltCanvas(ui: MeltUi, covered: Boolean, box: IntSize) { val label = trd("由四萬多個光點組成的畫面，會隨時間改變")
    if (!ui.flat) { AndroidView({ TextureView(it).apply { isOpaque = false; surfaceTextureListener = object : TextureView.SurfaceTextureListener { override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { ui.stage.open(t, w, h); io.atmos.weather.ui.HighRefreshWindow.vote(this@apply) }; override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) = ui.stage.size(w, h); override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { ui.stage.close(t); return false }; override fun onSurfaceTextureUpdated(t: SurfaceTexture) {} } } }, Modifier.fillMaxSize().semantics { contentDescription = label }) { ui.stage.onFail = { ui.flat = true } }; return }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }; val flat = ui.painter
    LaunchedEffect(ui, covered, box) { if (covered || box.width < 2) return@LaunchedEffect; val k = (460f / box.width).coerceAtMost(1f); val w = (box.width * k).toInt(); val h = (box.height * k).toInt(); val m = Moment(); var last = System.nanoTime(); while (true) { withFrameNanos { }; if (DecorFrames.atRest && picture != null) continue; val now = System.nanoTime(); val dt = ((now - last) / 1e9f).coerceIn(.001f, .09f); last = now
        picture = withContext(Dispatchers.Default) { ui.drain(); val s = ui.scene; flat.near = ui.stage.around?.first; flat.roads = ui.stage.around?.second; flat.stars = ui.stage.sky; s.step(dt, w, h, m); ui.slowEye.let { e -> s.wordPose.m.copyInto(e); e[16] = s.wordPose.sh[0]; e[17] = s.wordPose.sh[1]; e[18] = s.words; e[19] = (s.worded ?: Pic.RIDGE).ordinal.toFloat(); e[20] = s.looks[1].near; e[21] = s.time }; flat.picture(s, m, w, h, 2) }.asImageBitmap() } }
    // Read where it is drawn: a new picture has nothing composed again.
    Spacer(Modifier.fillMaxSize().semantics { contentDescription = label }.drawBehind { picture?.let { drawImage(it, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt())) } })
}

/** The names over the picture. They are drawn with every picture of the display and go with the island; nothing is laid out again for it. */
@Composable private fun MeltWords(ui: MeltUi, box: IntSize) { val measure = rememberTextMeasurer(96); val dark = meltDark; val ink = if (dark) Color.White else Color(0xFF16302B); val halo = Shadow(if (dark) Color.Black.copy(alpha = .85f) else Color.White.copy(alpha = .95f), Offset.Zero, with(LocalDensity.current) { 4.dp.toPx() }); val name = rollStyle(14.sp, FontWeight.SemiBold).copy(shadow = halo); val mine = MeltTone.blue; val taken = remember { FloatArray(400) }
    Spacer(Modifier.fillMaxSize().drawBehind { ui.beat; val e = ui.eye(); val clear = e[18]; if (clear < .02f) return@drawBehind; val pic = Pic.entries[e[19].toInt()]; val all = ui.tags[subjectOf(pic, ui)] ?: return@drawBehind; val near = e[20]; var n = 0; val age = if (pic == Pic.QUAKE) ui.place.time[3].toFloat() else 0f; val readW = 190.dp.toPx(); val readH = ui.place.top.dp.toPx() + 84.dp.toPx(); val sill = ui.place.run { top + stage + (max(stage, high - top - foot) - stage) * full - 45f }.dp.toPx() - ui.place.scroll[subjectOf(pic, ui).ordinal].dp.toPx()
        for (t in all) { if (t.pic != pic) continue; var a = clear; if (t.kind == 3) a *= Orbit.ramp(.7f, 1f, near) else if (t.kind == 0 && pic == Pic.RAINISLE) a *= 1f - Orbit.ramp(.1f, .5f, near); if (t.after >= 0) a *= Orbit.ramp(t.after, t.after + 2f, age); if (a < .03f) continue
            val y0 = t.y * (1 - .45f * near); val w = e[3] * t.x + e[7] * y0 + e[11] * t.z + e[15]; if (w <= 1f) continue; val x = (((e[0] * t.x + e[4] * y0 + e[8] * t.z + e[12]) / w + e[16]) * .5f + .5f) * size.width; val y = (.5f - ((e[1] * t.x + e[5] * y0 + e[9] * t.z + e[13]) / w + e[17]) * .5f) * size.height
            if (x < 8 || x > size.width - 8 || y < ui.place.top.dp.toPx() * .7f || y > size.height) continue; val r: TextLayoutResult = measure.measure(trd(t.text()), name, maxLines = 1); val tw = r.size.width; val th = r.size.height; val flip = x + 12.dp.toPx() + tw > size.width - 6; val lx: Float; val ly: Float
            if (t.kind == 2) { lx = x - tw / 2f; ly = y - th - 5.dp.toPx() } else if (t.kind == 1) { lx = if (flip) x - 12.dp.toPx() - tw else x + 12.dp.toPx(); ly = y - th / 2f } else { lx = (x - tw / 2f).coerceIn(4f, size.width - tw - 4f); ly = y - th - 4.dp.toPx() }
            // Names that would lie on each other, under the number at the top or under the switch at the bottom step aside.
            if (t.kind != 1 && lx < min(size.width, 390.dp.toPx()) && ly + th - 4.dp.toPx() > sill && ly < sill + 48.dp.toPx()) continue
            if (t.kind != 1 && lx < readW && ly < readH) continue; var free = true; for (k in 0 until n) { val o = k * 4; if (lx < taken[o + 2] && lx + tw > taken[o] && ly < taken[o + 3] && ly + th > taken[o + 1]) { free = false; break } }; if (!free) continue; if (n < 100) { val o = n * 4; taken[o] = lx - 3; taken[o + 1] = ly - 2; taken[o + 2] = lx + tw + 3; taken[o + 3] = ly + th + 2; n++ }
            when (t.kind) { 1 -> { val s = 1f + .18f * kotlin.math.sin(e[21] * 2.6f); drawCircle(mine.copy(alpha = .24f * a), 10.dp.toPx() * s, Offset(x, y)); drawCircle(Color.White.copy(alpha = a), 6.dp.toPx(), Offset(x, y)); drawCircle(mine.copy(alpha = a), 4.2.dp.toPx(), Offset(x, y)); drawText(r, ink, Offset(lx, ly), a * a); drawText(r, ink, Offset(lx, ly), a) }
                2 -> { val p = 6.dp.toPx(); drawRoundRect(t.tint.copy(alpha = a), Offset(lx - p, ly - 1.dp.toPx()), Size(tw + p * 2, th + 2.dp.toPx()), CornerRadius(8.dp.toPx())); drawText(r, if (t.tint.red * .3f + t.tint.green * .59f + t.tint.blue * .11f > .6f) Color(0xFF15201C) else Color.White, Offset(lx, ly), a, shadow = Shadow.None) }
                else -> { drawCircle((if (t.tint == Color.Unspecified) ink else t.tint).copy(alpha = .9f * a), 2.2.dp.toPx(), Offset(x, y)); val hue = if (t.tint == Color.Unspecified) ink else t.tint; /* Twice: its halo has to hold on the brightest ground. */ drawText(r, hue, Offset(lx, ly), a * a); drawText(r, hue, Offset(lx, ly), a) } } } }) }
private fun subjectOf(p: Pic, ui: MeltUi) = when (p) { Pic.RIDGE -> Subject.DAY; Pic.RAINISLE, Pic.GLOBE -> Subject.RAIN; Pic.ISLE -> Subject.ISLE; Pic.CALM, Pic.QUAKE, Pic.STORM -> Subject.SAFE; Pic.SKY -> Subject.SKY }

/** What stands on a page besides its cards. */
internal class MeltTell(val small: () -> String, val big: () -> String, val under: () -> String, /** Words instead of a number: a little smaller. */ val words: Boolean = false)

/** A breath of the page's own colour behind the number, so it reads over any picture; it has no edge. */
private fun DrawScope.readable(paper: Color) { val mid = Offset(size.width * .34f, size.height - 42.dp.toPx()); val r = max(size.width * .8f, 110.dp.toPx()); scale(1f, min(1f, 74.dp.toPx() / r), mid) { drawCircle(Brush.radialGradient(0f to paper.copy(alpha = .90f), .5f to paper.copy(alpha = .74f), 1f to paper.copy(alpha = 0f), center = mid, radius = r), r, mid) } }

/**
 * One page: the picture with its number and its switch, the sentence, the time strip, the cards. Every page of the strip
 * is this and nothing else, so what is learned on one holds on all.
 */
@Composable internal fun MeltPage(s: Subject, control: MeltControl, frame: MeltPageFrame, tell: MeltTell, choices: List<Pair<String, String>>, say: String, bar: Bar?, label: (Float) -> String, ends: List<Pair<Float, String>>, draw: DrawScope.() -> Unit, tap: ((FloatArray?) -> Boolean)? = null, pinch: ((Float) -> Boolean)? = null, cards: @Composable () -> Unit) {
    val ui = LocalMeltUi.current ?: return; val i = s.ordinal; val scroll = rememberScrollState(); val haptics = LocalHapticEngine.current; val scope = rememberCoroutineScope(); val still = io.atmos.weather.ui.rememberAppleReduceMotion(); val ink = meltInk; val soft = meltSoft; val clearance = io.atmos.weather.ui.floatingDockContentClearance(); val density = LocalDensity.current
    SideEffect { ui.scrolls[i] = scroll; if (bar != null) { if (ui.bars[s] !== bar) ui.bars[s] = bar } else ui.bars.remove(s) }; val growing = ui.fullPage == s; val onTap by rememberUpdatedState(tap); val onPinch by rememberUpdatedState(pinch)
    fun grow(to: Boolean) { haptics?.play(if (to) HapticEngine.Event.OPEN else HapticEngine.Event.LAND); if (to) { ui.fullPage = s }; scope.launch { if (to) launch { scroll.animateScrollTo(0) }; ui.full.animateTo(if (to) 1f else 0f, if (still) androidx.compose.animation.core.snap() else spring(.84f, 230f)); if (!to) ui.fullPage = null } }
    // A page that comes up makes its cards one picture of the display after the other. One that is come back to has all of them, or it could not lie where it lay.
    val turn = remember { MeltTurn(still || scroll.value > 0) }; LaunchedEffect(turn) { while (turn.shown < 16) { withFrameNanos { }; turn.shown++ }; turn.shown = Int.MAX_VALUE }
    fun part() = if (ui.fullPage == s) ui.full.value else 0f
    BoxWithConstraints(Modifier.fillMaxSize().testTag("melt-page-${s.name}")) { val down = (maxHeight - frame.top - frame.foot - frame.stage).coerceAtLeast(0.dp); var box by remember { mutableStateOf(IntSize.Zero) }; val room = frame.wide
        Column(Modifier.fillMaxSize().onSizeChanged { box = it }.verticalScroll(scroll, enabled = !growing)) { Spacer(Modifier.height(frame.top)); Box(Modifier.fillMaxWidth().height(frame.stage)) { Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 16.dp).graphicsLayer { translationY = part() * down.toPx() + scroll.value * part() }, verticalAlignment = Alignment.Bottom) { if (choices.size > 1) { val k = choices.indexOfFirst { it.first == control.show(s) }.coerceAtLeast(0); val words = rememberTextMeasurer(); val face = rollStyle(15.sp, FontWeight.SemiBold); val needs = remember(choices, density, face) { FloatArray(choices.size) { words.measure(trd(choices[it].second), face, maxLines = 1).size.width / density.density + 26f } }; val even = needs.max() * choices.size <= 78f * choices.size; val length = if (even) 78f * choices.size else needs.sum(); io.atmos.weather.ui.LiquidSegments(choices.map { c -> trd(c.second).let { w -> if (w.firstOrNull()?.isLowerCase() == true) w.replaceFirstChar { it.uppercase() } else c.second } }, k, { control.pick(s, choices[it].first) }, Modifier.widthIn(max = length.dp).weight(1f, fill = false).fillMaxWidth().height(42.dp), needs = if (even) null else needs, fill = io.atmos.weather.ui.AppleFace.chosen(meltDark), track = if (meltDark) MaterialTheme.colorScheme.surface.copy(alpha = .80f) else androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.surface, ink, .08f).copy(alpha = .88f), ink = ink, inkOn = if (meltDark) Color.White else MaterialTheme.colorScheme.primary, darkGlass = meltDark, raised = true) }; Spacer(Modifier.weight(.001f)); Spacer(Modifier.width(10.dp)); MeltKnob(if (growing) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull, if (growing) "縮回去" else "把圖放大", size = 42.dp) { grow(!growing) } } }
            // The sentence and the time go down with the picture when it grows; the cards leave.
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).graphicsLayer { translationY = part() * down.toPx() + scroll.value * part() }) { Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { MeltSay(say, Modifier.weight(1f)); if (bar != null) { Spacer(Modifier.width(12.dp)); MeltKnob(if (bar.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (bar.playing) "暫停" else "播放", size = 46.dp, solid = true) { haptics?.play(HapticEngine.Event.TOGGLE_ON); bar.play() } } }; if (bar != null) MeltBar(bar, label, ends, tag = s.name, draw = draw) }
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 14.dp).graphicsLayer { val f = part(); translationY = f * (size.height * .3f + 300.dp.toPx()); alpha = (1f - f * 1.6f).coerceIn(0f, 1f) }) { CompositionLocalProvider(LocalMeltTurn provides turn) { MeltColumns(content = cards) } }; Spacer(Modifier.height(clearance + 28.dp)) }
        // The number at the top of the picture.
        val paper = MaterialTheme.colorScheme.background
        Column(Modifier.graphicsLayer { translationY = -scroll.value * (1f - part()) - part() * 44.dp.toPx(); alpha = 1f - Orbit.ramp(.25f, .8f, scroll.value / (frame.stage.toPx())) * (1 - part()) }.drawBehind { readable(paper) }.padding(start = 20.dp, top = frame.top + 2.dp)) { val wide = (room - 40.dp).coerceAtMost(330.dp); Roll(14.sp, FontWeight.Medium, soft, widest = wide) { tell.small() }; Roll(if (tell.words) 32.sp else 44.sp, FontWeight.Bold, ink, widest = wide) { tell.big() }; Roll(15.sp, FontWeight.Medium, soft, widest = wide) { tell.under() } }
        // Touch: a tap grows the picture, two fingers go nearer; grown, one finger turns it.
        Box(Modifier.fillMaxWidth().padding(top = frame.top).offset { androidx.compose.ui.unit.IntOffset(0, if (growing) 0 else -scroll.value) }.height(if (growing) frame.stage + down - 52.dp else frame.stage - 52.dp).semantics { contentDescription = trd("畫面") }.pointerInput(growing, box) { awaitEachGesture { val first = awaitFirstDown(requireUnconsumed = false); var far = 0f; var many = false; var zoom = 1f; val v = VelocityTracker(); v.addPosition(first.uptimeMillis, first.position); if (growing) ui.post { looks[i].held = true; looks[i].spinV = 0f }
            while (true) { val e = awaitPointerEvent(); val n = e.changes.count { it.pressed }; if (n == 0) break; val pan = e.calculatePan(); far += abs(pan.x) + abs(pan.y); if (n > 1) { many = true; zoom *= e.calculateZoom(); val z = e.calculateZoom(); if (onPinch == null || growing) ui.post { looks[i].held = true; looks[i].zoom = (looks[i].zoom * z).coerceIn(.62f, 3.6f) }; e.changes.forEach { if (it.positionChanged()) it.consume() } } else if (growing) { val dx = pan.x / density.density; val dy = pan.y / density.density; ui.post { val k = looks[i]; val f = 1f / k.zoom.coerceAtLeast(1f); k.spin -= dx * .0066f * f; k.spinV = -dx * .0066f * 60 * f; k.tip = (k.tip + dy * .0042f * f).coerceIn(-.75f, .5f) }; e.changes.forEach { if (it.positionChanged()) it.consume() } } else if (e.changes.any { it.isConsumed }) { far = 1e6f }; e.changes.firstOrNull()?.let { v.addPosition(it.uptimeMillis, it.position) } }
            if (growing || many) ui.post { looks[i].held = false }
            if (many) { if (onPinch?.invoke(zoom) == true) haptics?.play(HapticEngine.Event.SNAP) } else if (far <= viewConfiguration.touchSlop) { val x = first.position.x / box.width.coerceAtLeast(1); val y = (first.position.y + frame.top.toPx() - (if (growing) 0 else scroll.value)) / box.height.coerceAtLeast(1); val hit = onTap?.let { it(ui.ground(x, y, box.width.toFloat(), box.height.toFloat())) } == true; if (!hit) grow(!growing) } } }) }
}

/** The one sentence of a page; a new one comes up from below while the old one leaves. */
@Composable internal fun MeltSay(text: String, modifier: Modifier = Modifier) { androidx.compose.animation.AnimatedContent(text, modifier, transitionSpec = { (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260, 60)) + androidx.compose.animation.slideInVertically(spring(.85f, 380f)) { it / 3 }) togetherWithOut (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) + androidx.compose.animation.slideOutVertically(spring(.9f, 420f)) { -it / 3 }) }, label = "say") { Text(it, color = meltInk, fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold) } }
private infix fun androidx.compose.animation.EnterTransition.togetherWithOut(o: androidx.compose.animation.ExitTransition) = androidx.compose.animation.ContentTransform(this, o)
