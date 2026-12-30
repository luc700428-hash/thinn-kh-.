package io.atmos.weather.earthquake

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.maps.rememberTaiwanVectorAtlas
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.MapChrome
import io.atmos.weather.ui.MapPills
import io.atmos.weather.ui.MapRoundButton
import io.atmos.weather.ui.rasterCached
import io.atmos.weather.ui.trackTouch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot

/** What the map is showing: the live network, a past quake as it happened, or a drill. */
private enum class MonitorMode { LIVE, REPLAY, DRILL }

/**
 * 地震: one full-screen map, like the radar and satellite pages. The live network fills it, a
 * readout and the intensity scale float over it, and a sheet below holds 即時監測, 地震報告 and
 * 回放演練. A replay or a drill plays on the same map, with a timeline in the sheet.
 */
@Composable
fun SeismicLiveMapPage(
    onClose: () -> Unit,
    onSettings: () -> Unit,
    reports: List<EarthquakeReport>,
    reportSource: String = "ExpTech 第三方彙整報告",
    reportsLoading: Boolean = false,
    reportError: String? = null,
    onRefreshReports: () -> Unit,
    olderReports: SeismicOlderReports? = null,
    region: SeismicRegion.Kind = SeismicRegion.Kind.TAIWAN,
    onRegion: ((SeismicRegion.Kind?) -> Unit)? = null
) {
    // The controls share the map pages' dark design; the map itself keeps the app's own look.
    val appDark = MaterialTheme.colorScheme.background.red < .5f
    MaterialTheme(colorScheme = io.atmos.weather.ui.BrandPalette.dark) {
        MonitorScreen(appDark, onSettings, reports, reportSource, reportsLoading, reportError, onRefreshReports, olderReports, region, onRegion)
    }
}

@Composable
private fun MonitorScreen(appDark: Boolean, onSettings: () -> Unit, reports: List<EarthquakeReport>, reportSource: String, reportsLoading: Boolean,
    reportError: String?, onRefreshReports: () -> Unit, olderReports: SeismicOlderReports?,
    region: SeismicRegion.Kind, onRegion: ((SeismicRegion.Kind?) -> Unit)?) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reduceMotion = io.atmos.weather.ui.rememberAppleReduceMotion()
    val live by ExpTechSeismicService.live.collectAsState()

    var section by rememberSaveable { mutableIntStateOf(0) }
    // Taiwan alone is known down to its plates and faults: the island cut open is one of the parts of this page.
    val isle = region == SeismicRegion.Kind.TAIWAN; var deepFrom by remember { mutableStateOf(io.atmos.weather.isle.Layer.DEEP) }; var deepOf by remember { mutableStateOf<io.atmos.weather.isle.Quake?>(null) }
    LaunchedEffect(isle) { if (!isle && section == 3) section = 0 }; LaunchedEffect(io.atmos.weather.isle.IsleJump.wanted, isle) { io.atmos.weather.isle.IsleJump.wanted?.let { if (isle) { deepFrom = it; section = 3; io.atmos.weather.isle.IsleJump.wanted = null } } }; LaunchedEffect(section) { if (section != 3) { deepOf = null; deepFrom = io.atmos.weather.isle.Layer.DEEP } }
    var layer by rememberSaveable { mutableStateOf("綜合") }
    // A new region opens fitted to that whole country.
    var zoom by remember(region) { mutableFloatStateOf(1f) }
    var pan by remember(region) { mutableStateOf(Offset.Zero) }
    var selected by remember { mutableStateOf<String?>(null) }
    var details by remember { mutableStateOf<EarthquakeReport?>(null) }
    var drillAlert by remember { mutableStateOf<EewIncident?>(null) }

    // A second ticker for the clock and freshness; the waves use the display clock instead.
    var now by remember { mutableLongStateOf(SeismicClock.now()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = SeismicClock.now() } }

    // ---------- Playback (replay and drill share the timeline) ----------
    var mode by remember { mutableStateOf(MonitorMode.LIVE) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var report by remember { mutableStateOf<EarthquakeReport?>(null) }
    var bulletins by remember { mutableStateOf<List<EewIncident>>(emptyList()) }
    var drill by remember { mutableStateOf<EewIncident?>(null) }
    var originMs by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableFloatStateOf(90f) }
    val position = remember { mutableFloatStateOf(-3f) }
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var feed by remember { mutableStateOf<RtsReplayFeed?>(null) }
    // ---------- In Japan: NIED strong-motion stations, JMA warnings and reports, Japanese map ----------
    // The region comes from the tab (the viewed city, or the person's pick); the phone's own position
    // only places the "you are here" mark when it is inside that region.
    val abroadRegion = SeismicRegion.abroad(region)
    val japan = region == SeismicRegion.Kind.JAPAN
    // Malaysia: no public station network; the map shows each state's estimate during an event.
    val malaysia = region == SeismicRegion.Kind.MALAYSIA
    val japanPlace = remember(now / 60_000, region) { AbroadEew.place(ctx)?.takeIf { abroadRegion != null && AbroadEew.region(it.lat, it.lon) == abroadRegion } }
    // Watching Japan from elsewhere: JMA's warnings still play on this map (no notification).
    var watched by remember { mutableStateOf<EewIncident?>(null) }
    LaunchedEffect(japan, japanPlace == null) {
        watched = null
        if (japan && japanPlace == null) AbroadEew.watch(AbroadEew.Region.JAPAN).collect { watched = it }
    }
    var japanFrame by remember { mutableStateOf<JapanStrongMotion.Frame?>(null) }
    var japanFrameAt by remember { mutableLongStateOf(0L) }
    var japanReplay by remember { mutableStateOf(false) }
    val japanFrames = remember { HashMap<Long, List<SeismicStation>>() }
    LaunchedEffect(japan, live.enabled) {
        if (japan && live.enabled) JapanStrongMotion.live(ctx).collect { japanFrame = it; japanFrameAt = SeismicClock.now() }
    }
    // The last two minutes of the network's largest shaking, drawn as a seismograph in the sheet.
    val trace = remember(region) { SeismicTrace() }
    var network by remember { mutableStateOf<Map<String, SeismicStation>>(emptyMap()) }
    var playStations by remember { mutableStateOf<List<SeismicStation>>(emptyList()) }
    var shown by remember { mutableStateOf<EewIncident?>(null) }
    var spoken by remember { mutableStateOf("") }

    fun stopPlayback() {
        playing = false; mode = MonitorMode.LIVE; report = null; drill = null; bulletins = emptyList(); feed = null
        playStations = emptyList(); shown = null; note = ""; japanReplay = false; japanFrames.clear(); SeismicSound.stop()
    }
    fun beginDrill(incident: EewIncident) {
        scope.launch {
            playing = false
            network = if (incident.id == "TRAINING_MALAYSIA") MalaysiaDrills.statePoints(ctx, null).associateBy { it.id }
                else if (japan && incident.id == "TRAINING_JAPAN") JapanStrongMotion.points(ctx).associate { p ->
                    p.code to SeismicStation(p.code, p.pref, p.lat, p.lon, null, null, StationAvailability.ONLINE) }
                else SeismicStationIndex.get().ifEmpty { live.stations.associateBy { it.id } }
            japanReplay = incident.id == "TRAINING_JAPAN" || incident.id == "TRAINING_MALAYSIA"
            report = null; feed = null; bulletins = listOf(incident); drill = incident
            originMs = incident.originAtMs ?: incident.issuedAtMs
            duration = 75f + ((incident.magnitude ?: 6.0) - 5.0).coerceAtLeast(0.0).toFloat() * 10f
            position.floatValue = 0f; speed = 1f; shown = null; spoken = ""
            mode = MonitorMode.DRILL; section = 2; playing = true; if (!japanReplay) drillAlert = incident
            if (!SeismicSpeech.audible(ctx)) note = "手機為靜音，演練不會發出聲音"
        }
    }
    fun beginReplay(target: EarthquakeReport?) {
        // A JMA report replays from NIED's archived strong-motion images.
        if (target?.category == "MetMalaysia" || (target == null && malaysia)) {
            val r = target ?: reports.firstOrNull { it.category == "MetMalaysia" && it.latitude != null }
            val inc = r?.let { MalaysiaDrills.fromReport(ctx, it, SeismicClock.now()) }
            if (inc == null) { note = "找不到這筆地震的紀錄"; return }
            beginDrill(inc); return
        }
        val jmaPool = if (target != null) listOf(target).filter { it.category == "日本氣象廳" }
            else if (japan) reports.take(30).filter { it.category == "日本氣象廳" }.shuffled().take(6) else emptyList()
        if (jmaPool.isNotEmpty()) {
            scope.launch {
                busy = true; note = ""; playing = false
                var picked: EarthquakeReport? = null
                for (r in jmaPool) {
                    val probe = JapanStrongMotion.frame(ctx, r.origin.toEpochMilli() + 10_000L)
                    if (probe != null) { japanFrames.clear(); japanFrames[(r.origin.toEpochMilli() + 10_000L) / 1000] = probe.stations; picked = r; break }
                }
                busy = false
                val r = picked ?: run { note = "找不到這筆地震的紀錄"; return@launch }
                japanReplay = true; feed = null; report = r; bulletins = emptyList(); drill = null
                originMs = r.origin.toEpochMilli()
                duration = (40f + (r.magnitude.toFloat() - 4f).coerceAtLeast(0f) * 20f).coerceIn(60f, 180f)
                position.floatValue = -3f; speed = 1f; spoken = ""; shown = null; playStations = emptyList()
                mode = MonitorMode.REPLAY; section = 2; playing = true; selected = null
                SeismicSound.play(ctx, SeismicSound.Kind.DRILL_START)
            }
            return
        }
        scope.launch {
            busy = true; note = ""; playing = false; japanReplay = false
            val pool = if (target != null) listOf(target)
                else reports.take(30).filter { SeismicGeo.visible(it.latitude, it.longitude) }.shuffled().take(6)
            val index = SeismicStationIndex.get()
            var picked: Pair<EarthquakeReport, List<EewIncident>>? = null
            for (r in pool) {
                val frames = try { SeismicHistoricalReplay.findFor(r) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { emptyList() }
                // The station archive alone is enough for a replay; the bulletins are a bonus.
                val probe = RtsReplayFeed(index); probe.fetch(r.origin.epochSecond + 5)
                if (frames.isNotEmpty() || probe.loadedCount() > 0) { picked = r to frames; break }
            }
            busy = false
            val (r, frames) = picked ?: run { note = "找不到這筆地震的紀錄"; return@launch }
            network = index; feed = RtsReplayFeed(index)
            report = r; bulletins = frames; drill = null
            originMs = r.origin.toEpochMilli()
            val lastIssue = frames.lastOrNull()?.let { (it.issuedAtMs - originMs) / 1000f } ?: 0f
            duration = maxOf(60f, lastIssue + 30f, 40f + (r.magnitude.toFloat() - 4f).coerceAtLeast(0f) * 15f).coerceAtMost(180f)
            position.floatValue = -3f; speed = 1f; spoken = ""; shown = null; playStations = emptyList()
            mode = MonitorMode.REPLAY; section = 2; playing = true
            selected = null
            SeismicSound.play(ctx, SeismicSound.Kind.DRILL_START)
        }
    }
    // The playhead moves with the display, so waves and the timeline glide instead of ticking.
    LaunchedEffect(mode, playing, speed) {
        if (mode == MonitorMode.LIVE || !playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (playing) {
            val t = withFrameNanos { it }
            val next = position.floatValue + (t - last) / 1e9f * speed
            last = t
            if (next >= duration) { position.floatValue = duration; playing = false } else position.floatValue = next
        }
    }
    // Stations and bulletins follow the whole second (replay) or half second (drill).
    LaunchedEffect(mode, feed, drill) {
        if (mode == MonitorMode.LIVE) return@LaunchedEffect
        snapshotFlow { (position.floatValue * 2).toInt() }.distinctUntilChanged().collectLatest { half ->
            val sec = originMs / 1000 + half / 2
            val atMs = originMs + half * 500L
            shown = bulletins.lastOrNull { it.issuedAtMs <= atMs }
            when (mode) {
                MonitorMode.REPLAY -> if (japanReplay) {
                    val key = originMs / 1000 + half / 2
                    japanFrames[key]?.let { playStations = it } ?: JapanStrongMotion.frame(ctx, key * 1000)?.let { f ->
                        japanFrames[key] = f.stations; if (japanFrames.size > 240) japanFrames.remove(japanFrames.keys.min()); playStations = f.stations }
                } else feed?.let { f ->
                    f.at(sec)?.let { playStations = it }
                    launch { f.fetchRange(sec, sec + 8) }
                    f.fetch(sec); f.at(sec)?.let { playStations = it }
                }
                MonitorMode.DRILL -> drill?.let { d ->
                    playStations = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        SeismicDrillField.stations(d, network.values, atMs)
                    }
                }
                else -> {}
            }
        }
    }
    // A replay reads its first bulletin aloud, once.
    LaunchedEffect(shown?.id, shown?.serial, mode) {
        val inc = shown ?: return@LaunchedEffect; val r = report ?: return@LaunchedEffect
        val replaySpoken = spoken.isNotEmpty()
        if (mode == MonitorMode.REPLAY && playing && !replaySpoken && SeismicSpeech.enabled(ctx, "replay_voice_enabled")) {
            spoken = "${inc.id}:${inc.serial}"; SeismicSpeech.speak(ctx, SeismicSpeech.replay(r, inc))
        }
    }
    // Abroad drills and JMA replays have no full-screen page, so their start tone and spoken practice
    // warning (in the phone's language) play here. Silent mode keeps them quiet: say so.
    LaunchedEffect(mode, drill?.id, report?.id, japanReplay) {
        if (!japanReplay || !playing || (mode != MonitorMode.DRILL && mode != MonitorMode.REPLAY)) return@LaunchedEffect
        if (!SeismicSpeech.audible(ctx)) { note = "手機為靜音，演練不會發出聲音"; return@LaunchedEffect }
        val grade = drill?.localGrade ?: report?.let { r ->
            val here = AbroadEew.place(ctx); val la = r.latitude; val lo = r.longitude
            if (here == null || la == null || lo == null) null
            else AbroadEew.estimate(r.magnitude, r.depthKm, SeismicWavePhysics.epicentralKm(here.lat, here.lon, la, lo))?.let { AbroadEew.cwaGrade(it) }
        }
        if (mode == MonitorMode.DRILL) SeismicSound.play(ctx, SeismicSound.Kind.DRILL_START)
        kotlinx.coroutines.delay(1400)
        if (SeismicSpeech.enabled(ctx, if (mode == MonitorMode.DRILL) "eew_voice_enabled" else "replay_voice_enabled"))
            SeismicSpeech.speak(ctx, EewVoiceText.practice(io.atmos.weather.ui.I18n.current, grade))
    }
    DisposableEffect(Unit) { onDispose { SeismicSound.stop() } }
    // A real warning always wins: it stops whatever is playing here.
    val interrupting by SeismicAlertDelivery.active.collectAsState()
    LaunchedEffect(interrupting?.key) { if (interrupting != null) { drillAlert = null; playing = false } }

    // ---------- What the map shows ----------
    val devicePlace = remember(now / 30_000) { SeismicUserLocation.current(ctx) }
    val missingSetup = remember(now / 5000) { SeismicReadiness.missing(ctx) }
    // Malaysia has no station stream: the feed is live while MetMalaysia's bulletins arrive (or the
    // in-country EMSC link is up), not "connecting" forever.
    val rtsHealth = if (malaysia) (if (!live.enabled) SeismicFeedState.STOPPED
            else if (live.abroadStatus.contains("即時連線") || (reports.isNotEmpty() && reportError == null)) SeismicFeedState.LIVE
            else if (reportError != null) SeismicFeedState.STALE else SeismicFeedState.CONNECTING)
        else if (japan) (if (!live.enabled) SeismicFeedState.STOPPED else if (now - japanFrameAt < 8000) SeismicFeedState.LIVE
            else if (japanFrameAt > 0) SeismicFeedState.STALE else SeismicFeedState.CONNECTING)
        else SeismicFeedHealth.rts(live.enabled, live.rtsStatus, live.lastRtsAt, now)
    val fresh = rtsHealth == SeismicFeedState.LIVE
    val liveIncident = live.incident?.takeIf { !(japan && japanPlace == null) } ?: watched
    val liveQuake = liveIncident?.takeIf { (SeismicGeo.visible(it.latitude, it.longitude) || ((japan && it.id.startsWith("jma-") || malaysia && (it.id.startsWith("emsc-") || it.id.startsWith("metmy-"))) && it.latitude != null && it.longitude != null)) && !it.test && !it.cancelled && now - it.issuedAtMs in 0..120_000 }
    val playback = mode != MonitorMode.LIVE
    var malaysiaStates by remember { mutableStateOf<List<SeismicStation>>(emptyList()) }
    LaunchedEffect(malaysia, live.incident?.id, live.incident?.serial) {
        if (malaysia) malaysiaStates = MalaysiaDrills.statePoints(ctx, live.incident?.takeIf { now - it.issuedAtMs in 0..600_000 })
    }
    val stations = if (playback) playStations else if (malaysia) malaysiaStates else if (japan) japanFrame?.stations.orEmpty() else live.stations.filter { SeismicGeo.visible(it.latitude, it.longitude) }
        .map { s -> when (StationFreshness.state(s, now, live.lastRtsAt)) {
            StationViewState.LIVE, StationViewState.OFFLINE -> s
            else -> s.copy(intensity = null, accelerationGal = null) } }
    val counted = if (playback || japan || malaysia) stations.filter { it.intensity != null } else stations.filter { StationFreshness.state(it, now, live.lastRtsAt) == StationViewState.LIVE }
    val staleNote = !playback && !fresh && live.lastRtsAt > 0L
    // Each fresh frame from the network gives the quiet stations a brief glow, so a working feed is visible.
    val stationFlash = remember { Animatable(0f) }
    val lastBreath = remember { mutableLongStateOf(0L) }
    val breathScope = rememberCoroutineScope()
    LaunchedEffect(live.lastRtsAt) {
        // A calm breath, at most every few seconds: a soft brightening that fades slowly, not a
        // ring per network frame (frames arrive every second and that looked frantic).
        if (stations.isNotEmpty() && fresh && !reduceMotion && !playback && !stationFlash.isRunning &&
            SeismicClock.now() - lastBreath.longValue > 3200L) {
            lastBreath.longValue = SeismicClock.now()
            // On its own scope: the next frame (a second later) must not cut the breath short.
            breathScope.launch { stationFlash.animateTo(1f, tween(900, easing = FastOutSlowInEasing)); stationFlash.animateTo(0f, tween(1600, easing = FastOutSlowInEasing)) }
        }
    }
    val incident = if (playback) shown else liveQuake
    val epicenter: Pair<Double, Double>? = when (mode) {
        MonitorMode.REPLAY -> report?.let { r -> r.latitude?.let { la -> r.longitude?.let { lo -> la to lo } } }
        MonitorMode.DRILL -> drill?.let { d -> d.latitude!! to d.longitude!! }
        MonitorMode.LIVE -> liveQuake?.let { q -> q.latitude!! to q.longitude!! }
            ?: reports.firstOrNull { (SeismicGeo.visible(it.latitude, it.longitude) || (japan && it.category == "日本氣象廳") || (malaysia && it.category == "MetMalaysia")) && it.latitude != null && it.longitude != null }
                ?.let { r -> r.latitude!! to r.longitude!! }
    }
    val depth = when (mode) { MonitorMode.REPLAY -> report?.depthKm; MonitorMode.DRILL -> drill?.depthKm; else -> liveQuake?.depthKm } ?: 10.0
    val waveOrigin = when (mode) { MonitorMode.LIVE -> liveQuake?.originAtMs; else -> originMs }
    val shakingLive by ShakingLive.found.collectAsState()
    val countyValues = remember(incident?.id, incident?.serial, shakingLive) { incident?.let { SeismicCountyEstimate.view(it).values }.orEmpty() }
    val liveClock = io.atmos.weather.ui.rememberDisplayWallClock(liveQuake != null && !playback && !reduceMotion)
    // The clock the map, the warning card and the countdown read.
    val clock: State<Long> = if (playback) remember(originMs) { derivedStateOf { originMs + (position.floatValue * 1000).toLong() } } else liveClock
    val maxI = counted.mapNotNull { it.intensity }.maxOrNull()
    val maxPga = counted.mapNotNull { it.accelerationGal }.maxOrNull()
    val pulse: State<Float> = if (reduceMotion) rememberUpdatedState(.55f) else io.atmos.weather.ui.rememberDecorPhase(2800, from = .18f, to = 1f)
    LaunchedEffect(live.lastRtsAt, japanFrameAt, playback) { if (!playback && (live.lastRtsAt > 0 || japanFrameAt > 0)) trace.push(maxPga ?: 0.0) }

    BoxWithConstraints(Modifier.fillMaxSize().background(MapChrome.Back)) {
        val wide = maxWidth >= 840.dp
        val panelWidth = 400.dp
        var headerH by remember { mutableIntStateOf(0) }
        var hudH by remember { mutableIntStateOf(0) }
        var headerBottom by remember { mutableFloatStateOf(0f) }
        var sheetH by remember { mutableIntStateOf(0) }
        val bottomClear = io.atmos.weather.ui.workspaceBottomPadding(if (io.atmos.weather.ui.LocalWorkspaceLayout.current.tablet) 16.dp else 104.dp)
        // The map frames Taiwan in the space the header and sheet leave free, and glides when that space changes.
        val iosSpring = spring<Float>(dampingRatio = 1f, stiffness = 300f)
        // On a phone the readout strip sits under the header, so the map frames the land below it.
        val hudShown = (section == 0 || playback) && (incident == null) && !wide
        val insetTop by animateFloatAsState(headerH.toFloat() + if (hudShown) hudH.toFloat() else 0f, iosSpring, label = "inset-top")
        val insetBottom by animateFloatAsState(if (wide) with(density) { bottomClear.toPx() } else sheetH.toFloat(), iosSpring, label = "inset-bottom")
        val insetLeft by animateFloatAsState(if (wide) with(density) { (panelWidth + 16.dp).toPx() } else 0f, iosSpring, label = "inset-left")

        if (isle && section == 3) Unit else if ((japan || malaysia) && (!playback || japanReplay) || japanReplay) JapanMonitorMap(appDark, stations, incident, epicenter, depth, waveOrigin, clock, japanPlace, pulse,
            zoom, pan, { z, p -> zoom = z; pan = p }, insetLeft, insetTop, insetBottom,
            if (incident?.id == "TRAINING_MALAYSIA" || (malaysia && incident?.id != "TRAINING_JAPAN")) AbroadEew.Region.MALAYSIA else AbroadEew.Region.JAPAN)
        else MonitorMap(appDark, now, live.lastRtsAt, fresh, playback, reduceMotion, stations, layer, epicenter, depth, waveOrigin, clock, incident != null, countyValues, devicePlace, pulse, stationFlash.asState(),
            zoom, pan, { z, p -> zoom = z; pan = p }, insetLeft, insetTop, insetBottom,
            onPick = { selected = it }, stationsForTap = stations)
        Box(Modifier.fillMaxWidth().height(220.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(if (appDark) Color.Black.copy(alpha = .5f) else Color.White.copy(alpha = .55f), Color.Transparent))))

        /** The ground cut open fills the page; the map's own buttons and its sheet are not there. */
        val ground = isle && section == 3
        // 地底: the plates, the faults and the waves lie on this page, under the same switch, where the map is:
        // behind the header by its place here, never by a z-index, which would lift the header over the pages that open above it.
        if (ground) MaterialTheme(colorScheme = if (appDark) io.atmos.weather.ui.BrandPalette.dark else io.atmos.weather.ui.BrandPalette.light) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { io.atmos.weather.isle.IsleLive(null, deepFrom, null, deepOf, top = with(density) { headerBottom.toDp() } + 4.dp, foot = bottomClear + 8.dp) } }

        // ---------- Header ----------
        Column(Modifier.onGloballyPositioned { headerBottom = it.boundsInParent().bottom }.widthIn(max = 560.dp).fillMaxWidth().statusBarsPadding().onSizeChanged { headerH = it.height + with(density) { 40.dp.roundToPx() } }
            .padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("地震", color = if (appDark) Color.White else io.atmos.weather.ui.brandColor(0xFF163F34), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                SeismicStateCapsule(when { mode == MonitorMode.REPLAY -> "回放"; mode == MonitorMode.DRILL -> "演練"; !live.enabled -> "未開啟"; fresh -> "即時"; else -> "連線中" },
                    when { playback -> seismicCautionInk; fresh -> seismicHealthyInk; appDark -> Color(0xFF9AA8B4); else -> Color(0xFF4E5D66) }, pulse = fresh && !playback && !reduceMotion)
                Spacer(Modifier.weight(1f))
                if (onRegion != null) { SeismicRegionButton(region, SeismicRegion.choice == null, onRegion); Spacer(Modifier.width(10.dp)) }
                MapRoundButton(Icons.Rounded.Tune, "地震設定", onSettings)
            }
            MapPills(if (isle) listOf("監測", "報告", "地底", "演練") else listOf("即時監測", "地震報告", "回放演練"), if (!isle) section else intArrayOf(0, 1, 3, 2)[section], { section = if (!isle) it else intArrayOf(0, 1, 3, 2)[it] })
        }

        // ---------- Readout, scale and zoom, over the map ----------
        val headTop = with(density) { headerBottom.toDp() } + 2.dp
        val mapTop = with(density) { insetTop.toDp() }
        // The live readout and colour key belong to the monitor (and to a running replay);
        // reports and the replay list get the room instead.
        val monitorOverlays = (section == 0 || playback) && (incident == null || wide)
        var bannerH by remember { mutableIntStateOf(0) }
        val bannerShift by animateDpAsState(if (incident != null && !wide) with(density) { bannerH.toDp() } + 10.dp else 0.dp, spring(.9f, 380f), label = "banner-shift")
        AnimatedVisibility(monitorOverlays, Modifier.padding(start = with(density) { insetLeft.toDp() } + 12.dp, end = 12.dp, top = headTop)
            .then(if (wide) Modifier.widthIn(max = 460.dp) else Modifier.fillMaxWidth()).onSizeChanged { hudH = it.height + with(density) { 8.dp.roundToPx() } },
            enter = fadeIn(tween(220)) + slideInVertically(spring(.9f, 420f)) { -it / 3 }, exit = fadeOut(tween(160))) {
            Column(Modifier.testTag("seismic-observation-summary"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MonitorReadout(maxI, maxPga, counted.size, stations.size, if (playback) clock.value else (if (japan) japanFrameAt else live.lastRtsAt).takeIf { it > 0 } ?: now, playback)
                if (staleNote) Text("上次觀測，非即時", color = Color(0xFFFFC069), fontSize = 14.sp, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(MapChrome.Card).padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
        val hudBottom = if (monitorOverlays) with(density) { hudH.toDp() } else 0.dp
        Column(Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = (if (wide) mapTop + 4.dp else headTop + hudBottom) + bannerShift), horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Phones pinch to zoom; the buttons only earn their space on big screens.
            if (wide && !ground) {
                io.atmos.weather.ui.AppleZoom({ zoom = (zoom * 1.5f).coerceAtMost(32f) }, { zoom = (zoom / 1.5f).coerceAtLeast(1f); if (zoom == 1f) pan = Offset.Zero },
                    wide = MapChrome.ButtonSize, fill = MapChrome.Glass, ink = Color.White)
            }
            if (!ground) MapRoundButton(Icons.Rounded.CenterFocusStrong, "重置地圖", { zoom = 1f; pan = Offset.Zero; selected = null })
        }
        // The colour key: on a big screen, one slim bar along the bottom of the map. On a phone it
        // lives in the sheet and shows only once the sheet is pulled up (it hid the readout before).
        AnimatedVisibility(wide && monitorOverlays && !malaysia, Modifier.align(Alignment.BottomStart)
            .padding(start = with(density) { insetLeft.toDp() } + 12.dp, bottom = with(density) { insetBottom.toDp() } + 10.dp),
            enter = fadeIn(tween(220)), exit = fadeOut(tween(160))) { IntensityScale(japan) }

        // ---------- 地震速報 (live, replay or drill): one full-width card over the map ----------
        AnimatedVisibility(incident != null, Modifier.align(Alignment.TopStart).padding(top = if (wide) headTop + hudBottom else mapTop + 4.dp)
            .padding(start = with(density) { insetLeft.toDp() } + 12.dp, end = if (wide) 70.dp else 12.dp)
            .then(if (wide) Modifier.widthIn(max = 460.dp) else Modifier.fillMaxWidth()).onSizeChanged { bannerH = it.height },
            enter = fadeIn(tween(220)) + slideInVertically(spring(.78f, 340f)) { -it / 2 } + androidx.compose.animation.scaleIn(spring(.72f, 380f), .92f),
            exit = fadeOut(tween(160)) + slideOutVertically(spring(1f, 500f)) { -it / 3 }) {
            val inc = incident
            if (inc != null) SeismicEewBanner(inc, devicePlace, clock, when (mode) { MonitorMode.REPLAY -> "replay"; MonitorMode.DRILL -> "drill"; else -> "live" }, pulse)
        }

        // ---------- A tapped station ----------
        val picked = stations.firstOrNull { it.id == selected }
        AnimatedVisibility(picked != null, Modifier.align(Alignment.BottomCenter)
            .padding(bottom = with(density) { insetBottom.toDp() } + 10.dp, start = with(density) { insetLeft.toDp() } + 16.dp, end = 16.dp).widthIn(max = 420.dp),
            enter = fadeIn(tween(200)) + slideInVertically(spring(1f, 380f)) { it / 2 } + androidx.compose.animation.scaleIn(spring(.86f, 380f), .94f),
            exit = fadeOut(tween(160)) + slideOutVertically(spring(1f, 500f)) { it / 3 }) {
            picked?.let { StationCard(it) { selected = null } }
        }

        // ---------- The sheet ----------
        val sheetModifier = if (wide) Modifier.padding(start = 16.dp, top = mapTop, bottom = bottomClear).width(panelWidth).fillMaxHeight()
            else Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { sheetH = it.height }
        // Reports and the replay list leave only a strip of map; the monitor keeps more of it.
        val mapReserve by animateDpAsState(if (incident != null && !wide) bannerShift + 70.dp else if (section == 0 || playback) 150.dp else 96.dp, spring(.9f, 380f), label = "map-reserve")
        val maxSheet = if (wide) maxHeight else (maxHeight - with(density) { headerH.toDp() } - bottomClear - mapReserve).coerceAtLeast(220.dp)
        // r62: on a phone the sheet runs to the bottom of the screen; the space behind the floating
        // buttons is used, and the content scrolls clear of them.
        if (!ground) MonitorSheet(sheetModifier, wide, maxSheet, section, bottomClear = if (wide) 0.dp else bottomClear,
            legend = if (!wide && monitorOverlays && !malaysia) ({ IntensityScale(japan) }) else null,
            header = if (section == 0 && !playback) ({
            MapPills(listOf("綜合", "測站", "震央"), listOf("綜合", "測站", "震央").indexOf(layer), { layer = listOf("綜合", "測站", "震央")[it]; selected = null })
        }) else null) {
            AnimatedContent(section to playback, transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(spring(.9f, 400f)) { it / 8 }) togetherWith fadeOut(tween(140))
            }, label = "monitor-section") { (s, inPlayback) ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when {
                        s == 0 -> {
                            if (missingSetup.isNotEmpty()) SetupRow(missingSetup, onSettings)
                            MonitorHero(region, rtsHealth, maxI, counted.size, trace, !malaysia, reduceMotion, live.enabled) { on ->
                                if (on) ExpTechSeismicService.start(ctx) else ExpTechSeismicService.stop(ctx) }
                            if (japan) Text("測站：防災科研 強震モニタ · 地圖：地球地圖日本（國土地理院）", color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
                            if (malaysia) Text("馬來西亞沒有公開即時測站；地震資訊：EMSC 與 MetMalaysia，各州震度為本機推算", color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
                            SeismicCountyMaxPanel(counted, if (japan) remember { JapanStrongMotion.prefectures(ctx) } else if (malaysia) malaysiaStates.map { it.label } else SeismicWarningCounties.counties,
                                if (japan) "各都道府縣即時最大震度" else if (malaysia) "各州預估最大震度" else "各縣市即時最大震度")
                            SeismicLatestReportCard(reports.firstOrNull(), reportsLoading, { details = it }, { section = 1 })
                        }
                        s == 1 -> SeismicReportsPanel(reports, reportsLoading, reportError, reportSource, onRefreshReports, onOpen = { details = it }, older = olderReports)
                        inPlayback -> SeismicReplayPlayer(
                            report = report, serial = shown?.serial, position = position.floatValue.coerceAtLeast(0f), duration = duration,
                            playing = playing, finished = !playing && position.floatValue >= duration, speed = speed,
                            onSeek = { position.floatValue = it.coerceIn(-3f, duration); spoken = "-" },
                            onToggle = { if (position.floatValue >= duration) position.floatValue = if (mode == MonitorMode.REPLAY) -3f else 0f; playing = !playing },
                            onSpeed = { speed = it },
                            onVoice = if (mode == MonitorMode.REPLAY && shown != null && report != null) ({ SeismicSpeech.speak(ctx, SeismicSpeech.replay(report!!, shown!!)) }) else null,
                            onStop = { stopPlayback() },
                            marks = bulletins.map { ((it.issuedAtMs - originMs) / 1000f).coerceIn(0f, duration) }.distinct(),
                            incident = shown, drill = drill)
                        else -> {
                            SeismicReplayPicker(reports, note, busy, onPick = { beginReplay(it) }, onRandom = { beginReplay(null) })
                            SeismicDrillPanel(onDeep = { deepFrom = it; section = 3 }, 
                                onGeneral = { beginDrill(if (malaysia) MalaysiaDrills.scenario(ctx, SeismicClock.now(), sumatra = false) else if (japan) JapanDrills.scenario(ctx, SeismicClock.now(), nankai = false) else SeismicSimulation.scenario(SeismicClock.now())) },
                                onChiChi = { beginDrill(if (malaysia) MalaysiaDrills.scenario(ctx, SeismicClock.now(), sumatra = true) else if (japan) JapanDrills.scenario(ctx, SeismicClock.now(), nankai = true) else SeismicSimulation.scenario(SeismicClock.now(), strong = true)) },
                                japan = japan, malaysia = malaysia,
                                onCustom = { place, m -> beginDrill(SeismicSimulation.custom(SeismicClock.now(), place, m)) })
                        }
                    }
                }
            }
        }

        drillAlert?.let { event -> SeismicWarningOverlay(event, replay = true, userCounty = devicePlace?.name, onClose = { drillAlert = null }, simulation = true) }
        details?.let { r -> SeismicReportDetailPage(r, devicePlace, onClose = { details = null }, onReplay = { target -> details = null; section = 2; beginReplay(target) }, onDeep = if (isle) ({ q -> details = null; deepOf = q; deepFrom = io.atmos.weather.isle.Layer.DEEP; section = 3 }) else null) }
    }
}

/** The map: coastline, counties tinted by the estimate, P and S waves, stations and the epicentre. */
@Composable
private fun MonitorMap(dark: Boolean, now: Long, lastRtsAt: Long, fresh: Boolean, playback: Boolean, reduceMotion: Boolean, stations: List<SeismicStation>, layer: String, epicenter: Pair<Double, Double>?, depthKm: Double, waveOrigin: Long?,
    clock: State<Long>, warning: Boolean, counties: Map<String, String>, place: SeismicPlace?, pulse: State<Float>, flash: State<Float>,
    zoom: Float, pan: Offset, onView: (Float, Offset) -> Unit, insetLeft: Float, insetTop: Float, insetBottom: Float,
    onPick: (String?) -> Unit, stationsForTap: List<SeismicStation>) {
    val ctx = LocalContext.current
    val atlas = rememberTaiwanVectorAtlas()
    val countyAtlas by produceState<io.atmos.weather.alerts.WarningCountyAtlas?>(null) { value = runCatching { io.atmos.weather.alerts.WarningCountyAtlas.load(ctx) }.getOrNull() }
    val latestZoom by rememberUpdatedState(zoom); val latestPan by rememberUpdatedState(pan)
    val tapTargets by rememberUpdatedState(stationsForTap)
    fun proj(w: Float, h: Float) = MonitorProjection(w, h, insetLeft, insetTop, insetBottom)
    val fill = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.FILL } }
    val touching = io.atmos.weather.ui.rememberTouching()
    // Each station's colour, worked out once per frame of readings (not once per drawn frame).
    val dotsGeo = remember(stations, now / 1000, lastRtsAt, playback, dark) {
        stations.mapNotNull { station ->
            val lon = station.longitude ?: return@mapNotNull null; val lat = station.latitude ?: return@mapNotNull null
            val offline = station.availability == StationAvailability.OFFLINE || station.availability == StationAvailability.MAINTENANCE
            val i = station.intensity
            val hue = when {
                offline -> Color(0xFFFF7682)
                !playback && StationFreshness.state(station, now, lastRtsAt) != StationViewState.LIVE -> Color(0xFF9BACBD)
                i == null -> if (dark) Color(0xFF7FD3C0) else io.atmos.weather.ui.brandColor(0xFF2E826A)
                i >= 5 -> Color(0xFFFF776F)
                i >= 3 -> Color(0xFFFFB551)
                i >= 1 -> Color(0xFF60CFFF)
                else -> Color(0xFF59E8AD)
            }
            Triple(lon to lat, hue, offline)
        }
    }
    val offlineGeo = remember(dotsGeo) { dotsGeo.filter { it.third }.map { it.first } }
    // Black in dark mode, the brand's mint in light mode, with the earlier monitor's station colours.
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
        if (dark) listOf(Color.Black, Color.Black)
        else listOf(io.atmos.weather.ui.brandColor(0xFFD8F1EA), io.atmos.weather.ui.brandColor(0xFFC5EADF))))) {
        // Coastline and counties: their own layer, redrawn only when the view moves or the estimate changes.
        // Drawn once into a bitmap; redrawn only when the view or the estimate changes (live while a finger moves it).
        Spacer(Modifier.fillMaxSize().rasterCached(touching.value) {
            val p = proj(size.width, size.height)
            withTransform({ translate(pan.x, pan.y); scale(zoom, zoom, pivot = p.center) }) {
                val ca = countyAtlas
                if (ca != null && counties.isNotEmpty()) {
                    val canvas = drawContext.canvas.nativeCanvas
                    ca.counties.forEach { shape ->
                        val grade = counties[shape.name] ?: counties[shape.name.replace('臺', '台')] ?: return@forEach
                        if (CwaEarthquakeParser.intensityRank(grade) <= 0) return@forEach
                        val c = SeismicIntensityColors.color(grade)
                        fill.color = android.graphics.Color.argb(120, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
                        shape.rings.forEach { ring ->
                            val path = android.graphics.Path()
                            var k = 0
                            while (k < ring.size) {
                                val x = p.x(ring[k].toDouble()); val y = p.y(ring[k + 1].toDouble())
                                if (k == 0) path.moveTo(x, y) else path.lineTo(x, y); k += 2
                            }
                            path.close(); canvas.drawPath(path, fill)
                        }
                    }
                }
                // Dark mode: black land with white county lines; light mode keeps the mint map.
                atlas?.draw(this, dark = dark, landArgb = if (dark) 0xFF0E0E10.toInt() else null, edgeArgb = if (dark) 0xD9FFFFFF.toInt() else null) { lon, lat -> Offset(p.x(lon), p.y(lat)) }
            }
        })
        Canvas(Modifier.fillMaxSize().testTag("seismic-monitor-map").trackTouch(touching)
            .semantics { contentDescription = io.atmos.weather.ui.trd("臺灣測站與震央地圖"); stateDescription = io.atmos.weather.ui.trd("縮放 %.1f×".format(Locale.US, zoom)) }
            .pointerInput(Unit) {
                detectTapGestures { at ->
                    val p = proj(size.width.toFloat(), size.height.toFloat())
                    val x = (at.x - latestPan.x - p.center.x) / latestZoom + p.center.x
                    val y = (at.y - latestPan.y - p.center.y) / latestZoom + p.center.y
                    val hit = tapTargets.minByOrNull { hypot(p.x(it.longitude!!) - x, p.y(it.latitude!!) - y) }
                    onPick(hit?.takeIf { hypot(p.x(it.longitude!!) - x, p.y(it.latitude!!) - y) < 28.dp.toPx() / latestZoom }?.id)
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, move, factor, _ ->
                    if (!factor.isFinite() || factor <= 0 || !move.x.isFinite() || !move.y.isFinite()) return@detectTransformGestures
                    val p = proj(size.width.toFloat(), size.height.toFloat())
                    val next = (latestZoom * factor).coerceIn(1f, 32f)
                    val anchor = centroid - p.center
                    val ratio = next / latestZoom
                    val np = Offset(anchor.x + (latestPan.x - anchor.x) * ratio + move.x, anchor.y + (latestPan.y - anchor.y) * ratio + move.y)
                    onView(next, Offset(np.x.coerceIn(-size.width * next, size.width * next), np.y.coerceIn(-size.height * next, size.height * next)))
                }
            }) {
            // Stations: redrawn only when a new frame of readings arrives (once a second) or the view
            // moves. Nothing animated is read here, so the breathing and pulses below never make the
            // phone redraw hundreds of stations every frame (that was what made this page stutter).
            val p = proj(size.width, size.height)
            withTransform({ translate(pan.x, pan.y); scale(zoom, zoom, pivot = p.center) }) {
                val dotScale = 1f / zoom.coerceAtLeast(1f).let { kotlin.math.sqrt(it) }
                place?.takeIf { SeismicGeo.visible(it.lat, it.lon) }?.let { here ->
                    val at = Offset(p.x(here.lon), p.y(here.lat))
                    drawCircle(if (dark) Color(0xAAFFFFFF) else io.atmos.weather.ui.brandColor(0xFF297661), 9.dp.toPx() * dotScale, at, style = Stroke(2.dp.toPx() * dotScale))
                    drawCircle(if (dark) io.atmos.weather.ui.brandColor(0xFFBBE7DB) else io.atmos.weather.ui.brandColor(0xFF256956), 4.dp.toPx() * dotScale, at)
                }
                if (layer != "震央") dotsGeo.forEach { (ll, hue, _) ->
                    val at = Offset(p.x(ll.first), p.y(ll.second))
                    drawCircle(hue.copy(alpha = .20f), 6.dp.toPx() * dotScale, at)
                    drawCircle(hue, 3.1.dp.toPx() * dotScale, at)
                }
            }
        }
        // The breath after each frame: drawn once, faded in and out by the layer (no redraw per frame).
        if (layer != "震央") Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = (.22f * flash.value).coerceIn(0f, 1f) }) {
            val p = proj(size.width, size.height)
            withTransform({ translate(pan.x, pan.y); scale(zoom, zoom, pivot = p.center) }) {
                val dotScale = 1f / zoom.coerceAtLeast(1f).let { kotlin.math.sqrt(it) }
                dotsGeo.forEach { (ll, hue, offline) ->
                    // An offline station never glows: it keeps its red ring.
                    if (offline) return@forEach
                    drawCircle(hue, 6.dp.toPx() * dotScale, Offset(p.x(ll.first), p.y(ll.second)))
                }
            }
        }
        // What moves: the waves, the few offline rings and the epicentre — cheap to redraw each frame.
        Canvas(Modifier.fillMaxSize()) {
            val p = proj(size.width, size.height)
            withTransform({ translate(pan.x, pan.y); scale(zoom, zoom, pivot = p.center) }) {
                val dotScale = 1f / zoom.coerceAtLeast(1f).let { kotlin.math.sqrt(it) }
                // P (light blue) and S (amber) waves.
                if (epicenter != null && waveOrigin != null && layer != "測站") {
                    val wave = SeismicWavePhysics.wavefront(waveOrigin, clock.value, depthKm)
                    val at = Offset(p.x(epicenter.second), p.y(epicenter.first))
                    if (wave != null) {
                        val km = p.kmPerPx
                        if (wave.pSurfaceRadiusKm > 0) drawCircle(Color(0xFF68E4FF).copy(alpha = .75f), (wave.pSurfaceRadiusKm / km).toFloat(), at, style = Stroke(2.dp.toPx() * dotScale))
                        if (wave.sSurfaceRadiusKm > 0) drawCircle(Color(0xFFFFB35B).copy(alpha = .75f), (wave.sSurfaceRadiusKm / km).toFloat(), at, style = Stroke(2.dp.toPx() * dotScale))
                    }
                }
                // A station the network reports offline (or in maintenance) is a red ring, never a reading.
                if (layer != "震央") {
                    val beat = if (!fresh || reduceMotion) null else pulse.value
                    offlineGeo.forEach { ll ->
                        val at = Offset(p.x(ll.first), p.y(ll.second))
                        drawCircle(Color(0xFFFF7682).copy(alpha = if (beat == null) .55f else .25f + .6f * beat),
                            (5f + 3f * (beat ?: pulse.value)).dp.toPx() * dotScale, at, style = Stroke(1.8.dp.toPx() * dotScale))
                    }
                }
                if (epicenter != null && layer != "測站") {
                    val at = Offset(p.x(epicenter.second), p.y(epicenter.first))
                    val mark = if (warning) Color(0xFFFFAB62) else Color(0xFFD3B1FD)
                    val d = 9.dp.toPx() * dotScale
                    if (warning && !reduceMotion) drawCircle(mark.copy(alpha = .55f * (1f - pulse.value)), (11f + 35f * pulse.value).dp.toPx() * dotScale, at, style = Stroke(2.dp.toPx() * dotScale))
                    drawLine(mark, Offset(at.x - d, at.y), Offset(at.x + d, at.y), 2.dp.toPx() * dotScale)
                    drawLine(mark, Offset(at.x, at.y - d), Offset(at.x, at.y + d), 2.dp.toPx() * dotScale)
                    drawCircle(mark, 4.dp.toPx() * dotScale, at)
                }
            }
        }
    }
}

/** Taiwan fitted into the part of the screen the header and sheet leave free. */
private class MonitorProjection(w: Float, h: Float, val left: Float, val top: Float, bottom: Float) {
    private val aw = (w - left).coerceAtLeast(1f)
    private val ah = (h - top - bottom).coerceAtLeast(120f)
    val center = Offset(left + aw / 2, top + ah / 2)
    val kmPerPx = SeismicGeo.kmPerPixel(aw, ah).toDouble()
    fun x(lon: Double) = left + SeismicGeo.screenX(lon, aw, ah)
    fun y(lat: Double) = top + SeismicGeo.screenY(lat, aw, ah)
}

/**
 * 最大震度, PGA and stations in one slim glass strip over the top of the map, read at a glance like
 * a strong-motion monitor; the time of the frame sits at its end.
 */
@Composable
private fun MonitorReadout(maxI: Double?, maxPga: Double?, counted: Int, total: Int, at: Long, playback: Boolean) {
    val grade = maxI?.let { SeismicLiveIntensity.grade(it) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MapChrome.Card)
        .border(.6.dp, Color.White.copy(alpha = .1f), RoundedCornerShape(22.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(grade, transitionSpec = { (fadeIn(tween(160)) + androidx.compose.animation.scaleIn(spring(.6f, 500f), .8f)) togetherWith fadeOut(tween(120)) }, label = "max-grade") { g ->
            SeismicIntensityTile(g ?: "0", 40.dp)
        }
        Spacer(Modifier.width(10.dp))
        ReadoutCell("最大震度", maxI?.let { "%.1f".format(Locale.US, it) } ?: "—", Modifier.weight(1f))
        ReadoutRule()
        ReadoutCell("最大 PGA", maxPga?.let { if (it >= 100) "%.0f".format(Locale.US, it) else "%.1f".format(Locale.US, it) } ?: "—", Modifier.weight(1f))
        ReadoutRule()
        ReadoutCell("有效測站", if (total == 0) "—" else "$counted", Modifier.weight(1f))
        ReadoutRule()
        ReadoutCell(if (playback) "回放" else "更新", SimpleDateFormat(if (playback) "HH:mm:ss" else "HH:mm:ss", Locale.TAIWAN).format(Date(at)), Modifier.weight(1.25f))
    }
}

@Composable private fun ReadoutCell(label: String, value: String, modifier: Modifier) {
    Column(modifier.padding(horizontal = 4.dp)) {
        Text(label, color = Color.White.copy(alpha = .62f), fontSize = 14.sp, lineHeight = 17.sp, modifier = Modifier.fillMaxWidth())
        Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
    }
}

@Composable private fun ReadoutRule() = Box(Modifier.width(.6.dp).height(26.dp).background(Color.White.copy(alpha = .14f)))

/** What the station colours mean: one slim bar along the bottom of the map. */
@Composable
private fun IntensityScale(japan: Boolean) {
    Row(Modifier.clip(RoundedCornerShape(99.dp)).background(MapChrome.Glass).border(.6.dp, Color.White.copy(alpha = .1f), RoundedCornerShape(99.dp))
        .padding(horizontal = 10.dp, vertical = 5.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("0" to Color(0xFF59E8AD), "1–2" to Color(0xFF60CFFF), "3–4" to Color(0xFFFFB551), if (japan) "5弱+" to Color(0xFFFF776F) else "5+" to Color(0xFFFF776F)).forEach { (label, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                Spacer(Modifier.width(4.dp))
                Text(label, color = Color.White, fontSize = 14.sp, maxLines = 1, softWrap = false)
            }
        }
        Text("✚ 震央", color = Color(0xFFD3B1FD), fontSize = 14.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun StationCard(s: SeismicStation, onClose: () -> Unit) {
    val grade = s.intensity?.let { SeismicLiveIntensity.grade(it) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MapChrome.Card).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        SeismicIntensityTile(grade ?: "0", 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("震度 ${s.intensity?.let { "%.1f".format(Locale.US, it) } ?: "—"} · PGA ${s.accelerationGal?.let { "%.2f".format(Locale.US, it) } ?: "—"} gal",
                color = Color.White.copy(alpha = .72f), fontSize = 14.sp, maxLines = 1)
        }
        MapRoundButton(Icons.Rounded.Close, "關閉", onClose)
    }
}

/**
 * The sheet: a grab handle, then the section. Drag or tap the handle to give the content more room
 * or the map more room; on wide screens it is a side panel instead.
 */
@Composable
private fun MonitorSheet(modifier: Modifier, wide: Boolean, maxHeight: androidx.compose.ui.unit.Dp, section: Int,
                         bottomClear: androidx.compose.ui.unit.Dp = 0.dp, legend: (@Composable () -> Unit)? = null,
                         header: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    var tall by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(section) { if (section != 0) tall = true }
    val limit by animateDpAsState(if (wide) maxHeight else if (tall) maxHeight else (maxHeight * .22f).coerceAtLeast(132.dp), spring(.9f, 380f), label = "sheet")
    val shape = if (wide) RoundedCornerShape(26.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(modifier.clip(shape).background(MapChrome.Card).border(.6.dp, Color.White.copy(alpha = .1f), shape).testTag("seismic-sheet")) {
        if (!wide) Box(Modifier.fillMaxWidth().height(28.dp)
            .pointerInput(Unit) { detectVerticalDragGestures { _, d -> if (d < -6) tall = true else if (d > 6) tall = false } }
            .clickable(onClickLabel = if (tall) "縮小面板" else "展開面板") { tall = !tall }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 40.dp, height = 5.dp).clip(CircleShape).background(Color.White.copy(alpha = .3f)))
        }
        // The switch stays put while the content under it scrolls.
        header?.let { Box(Modifier.padding(horizontal = 16.dp).padding(top = if (wide) 14.dp else 0.dp, bottom = 10.dp)) { it() } }
        // The colour key: hidden while the sheet is low, revealed under the switch when it is pulled up.
        if (legend != null) AnimatedVisibility(tall, enter = fadeIn(tween(200)) + androidx.compose.animation.expandVertically(spring(.9f, 420f)),
            exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkVertically(spring(1f, 500f))) {
            Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp), contentAlignment = Alignment.Center) { legend() }
        }
        Column(Modifier.heightIn(max = limit + bottomClear).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
            .padding(bottom = 14.dp + bottomClear, top = if (wide && header == null) 14.dp else 0.dp)) {
            content()
        }
    }
}

@Composable
private fun SetupRow(missing: List<String>, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(seismicCautionInk.copy(alpha = .14f)).clickable(onClick = onOpen)
        .testTag("seismic-setup-reminder").padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Warning, null, tint = seismicCautionInk)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("還差 ${missing.size} 項設定", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(alpha = .6f))
    }
}

/** 即時 / 連線中 / 未開啟 / 回放 / 演練 with a breathing dot while live. */
@Composable
internal fun SeismicStateCapsule(label: String, color: Color, pulse: Boolean) {
    val beat = if (pulse) io.atmos.weather.ui.rememberDecorPhase(1600, from = .35f, to = 1f) else rememberUpdatedState(1f)
    Row(Modifier.clip(RoundedCornerShape(99.dp)).background(color.copy(alpha = .16f)).padding(horizontal = 10.dp, vertical = 5.dp)
        .semantics { contentDescription = io.atmos.weather.ui.trd("狀態 $label") }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).graphicsLayer { alpha = beat.value }.clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The map control samples its own themed surface, never a weather page behind the map. */
@Composable internal fun SeismicLayerSelector(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val p = MaterialTheme.colorScheme
    val scene = io.atmos.weather.ui.rememberThinnBackdrop()
    Box(modifier.widthIn(max = io.atmos.weather.ui.TabletDockGeometry.contentLength(3, LocalDensity.current.fontScale).dp)
        .fillMaxWidth().clip(RoundedCornerShape(999.dp)).testTag("seismic-layer-selector")) {
        io.atmos.weather.ui.ThinnBackdropCapture(scene, Modifier.matchParentSize()) { Box(Modifier.fillMaxSize().background(p.surface)) }
        CompositionLocalProvider(io.atmos.weather.ui.LocalThinnBackdrop provides scene) {
            io.atmos.weather.next.NextReorderableToolDock(
                actions = listOf(
                    io.atmos.weather.next.NextToolAction("綜合", "綜合", Icons.Rounded.Layers),
                    io.atmos.weather.next.NextToolAction("測站", "測站", Icons.Rounded.Sensors),
                    io.atmos.weather.next.NextToolAction("震央", "震央", Icons.Rounded.MyLocation)),
                selectedId = selected, onSelected = onSelect, onOrderChanged = {}, modifier = Modifier.fillMaxWidth(), maxVisible = 3,
                darkBackdrop = p.background.red < .5f,
                reduceMotion = io.atmos.weather.ui.rememberAppleReduceMotion(),
                reduceTransparency = io.atmos.weather.ui.rememberAppleReduceTransparency())
        }
    }
}
