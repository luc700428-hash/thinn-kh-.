package io.atmos.weather.transit

import io.atmos.weather.ui.locale

import android.speech.tts.TextToSpeech
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.animateDp
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.comfort.RainSoon
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.IOSColors
import io.atmos.weather.ui.IOSIconTile
import io.atmos.weather.ui.rememberAppleReduceTransparency
import io.atmos.weather.ui.thinnGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * 駕車模式 card: large, glanceable. Always the live speed (GPS, every second) against the posted
 * limit; speed cameras, 區間測速 and red-light cameras ahead with a countdown and a voice warning;
 * on a freeway the green road sign (next interchange, service area, rest stop); and whether rain
 * lies ahead in about 15 and 45 minutes.
 */
/** Where the dashboard is shown: a card on the weather page, the full-screen 駕車模式, or its floating window. */
enum class DriveLayout { CARD, FULL, PIP }

/** Weather where the car will be at one time ahead. */
private data class Road(val ahead: DrivingMode.Ahead, val text: String, val wet: Boolean)

@Composable
fun DrivingModeCard(drive: DrivingMode.Drive?, ink: Color, motion: TransitMotion? = null, layout: DriveLayout = DriveLayout.CARD) {
    val ctx = LocalContext.current
    var road by remember { mutableStateOf<List<Road>>(emptyList()) }
    val network by produceState<Freeways.Network?>(null) { value = withContext(Dispatchers.IO) { Freeways.load(ctx) } }
    var cameras by remember { mutableStateOf<SpeedCameras.Index?>(null) }
    var marksVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(network, marksVersion) {
        if (network == null) return@LaunchedEffect
        cameras = withContext(Dispatchers.IO) { SpeedCameras.load(ctx) }
        if (SpeedCameras.refresh(ctx)) cameras = withContext(Dispatchers.IO) { SpeedCameras.load(ctx) }
    }
    val prefs = remember { ctx.getSharedPreferences("thinn_settings", android.content.Context.MODE_PRIVATE) }
    var voiceOn by remember { mutableStateOf(prefs.getBoolean("drive_voice", true)) }
    val voice = rememberDriveVoice(voiceOn && drive != null)
    // The freeway the car is on; held through one or two wobbly fixes (tunnels, viaducts).
    var spot by remember { mutableStateOf<Freeways.Spot?>(null) }
    var spotAt by remember { mutableLongStateOf(0L) }
    var alert by remember { mutableStateOf<SpeedCameras.Alert?>(null) }
    var firstSeen by remember { mutableStateOf(0.0) }
    var zone by remember { mutableStateOf<SpeedCameras.ZoneRun?>(null) }
    val announced = remember { HashMap<SpeedCameras.Camera, Long>() }
    val stage = remember { HashMap<SpeedCameras.Camera, Int>() }
    val passedSaid = remember { HashSet<SpeedCameras.Camera>() }
    val zoneEndSaid = remember { HashSet<Int>() }
    // The street's name, asked of the phone's geocoder about every 200 m (never more than every 8 s).
    var streetName by remember { mutableStateOf<String?>(null) }
    val streetAsked = remember { longArrayOf(0L) }
    var mapBig by rememberSaveable { mutableStateOf(false) }
    val lastAlert = remember { arrayOfNulls<SpeedCameras.Alert>(1) }
    val live = motion?.speedKmh ?: drive?.speedKmh ?: 0
    val heading = motion?.heading ?: drive?.recentHeading ?: 0.0
    val lat = motion?.lat ?: drive?.lat; val lon = motion?.lon ?: drive?.lon
    LaunchedEffect(drive, network, cameras, motion?.atMs) {
        val d = drive; val net = network
        if (d == null || net == null || lat == null || lon == null) { spot = null; alert = null; zone = null; return@LaunchedEffect }
        val found = if (live >= 35) withContext(Dispatchers.Default) { Freeways.match(net, lat, lon, heading) } else null
        val now = System.currentTimeMillis()
        if (found != null) { spot = found; spotAt = now } else if (now - spotAt > 20_000L) spot = null
        val idx = cameras ?: return@LaunchedEffect
        val ahead = if (live < 5) alert else withContext(Dispatchers.Default) {
            SpeedCameras.ahead(idx, net, spot, lat, lon, heading, maxOf(SpeedCameras.lookahead(maxOf(live, 40)), DriveSound.read(ctx).early.metres.toDouble()))
        }
        if (ahead?.camera != alert?.camera) firstSeen = ahead?.metres ?: 0.0
        alert = ahead
        zone = SpeedCameras.followZone(zone, idx, lat, lon, motion?.atMs ?: now)
        // Half a kilometre before a zone's far end: say where it ends and the limit to keep.
        zone?.let { run ->
            val left = SpeedCameras.zoneLeft(run, motion?.atMs ?: now)
            val st = DriveSound.read(ctx).style
            if (left.metres < 500 && zoneEndSaid.add(run.zone.id) && st != DriveSound.Style.TONES)
                voice.say(SpeedCameras.zoneEnd(run.zone, st, run.averageKmh(motion?.atMs ?: now)), chime = true)
            if (left.metres < 500 && st == DriveSound.Style.TONES && zoneEndSaid.add(run.zone.id)) voice.chime()
        }
        // Announced like a dedicated radar detector (Mio, 神盾): a chime and the full sentence when
        // the camera is first found, a reminder at about 300 m (or "您已超速" if too fast), ticks that
        // quicken over the last 200 m, and "已通過" once it is behind. Each camera again only after 10 minutes.
        val sound = DriveSound.read(ctx)
        val previous = lastAlert[0]
        if (previous != null && previous.camera != ahead?.camera && previous.metres < 120 && sound.passed &&
            now - (announced[previous.camera] ?: 0L) < 10 * 60_000L && passedSaid.add(previous.camera)) {
            when (sound.style) {
                DriveSound.Style.TONES -> voice.tick()
                DriveSound.Style.BRIEF -> {}
                else -> voice.say("已通過${previous.camera.kind.label}", chime = false)
            }
        }
        lastAlert[0] = ahead
        ahead?.let { a ->
            val last = announced[a.camera]
            if (last == null || now - last > 10 * 60_000L) {
                announced[a.camera] = now; stage[a.camera] = 1; passedSaid.remove(a.camera)
                if (sound.style == DriveSound.Style.TONES) voice.chime() else voice.say(SpeedCameras.speech(a, sound.style), chime = true)
            }
            val lim = a.camera.limit
            if (stage[a.camera] == 1 && a.metres <= 320) {
                stage[a.camera] = 2
                val tooFast = sound.slowDown && lim != null && live > lim
                when (sound.style) {
                    DriveSound.Style.TONES -> if (tooFast) voice.knock() else voice.chime()
                    DriveSound.Style.BRIEF -> if (tooFast) voice.say("超速", chime = false)
                    DriveSound.Style.DETAILED -> voice.say(if (tooFast) "您已超速 ${live - lim!!} 公里，請減速" else "剩下 ${((a.metres / 50).roundToInt() * 50)} 公尺，目前時速 $live", chime = tooFast)
                    DriveSound.Style.NORMAL -> if (tooFast) voice.say("您已超速，請減速", chime = true)
                        else if (a.metres > 150) voice.say("剩下 ${((a.metres / 50).roundToInt() * 50)} 公尺", chime = false)
                }
            }
        }
    }
    LaunchedEffect(lat?.let { (it * 500).roundToInt() }, lon?.let { (it * 500).roundToInt() }) {
        val la = lat ?: return@LaunchedEffect; val lo = lon ?: return@LaunchedEffect
        if (spot != null || !DriveSound.read(ctx).map) return@LaunchedEffect
        delay((streetAsked[0] + 8000L - System.currentTimeMillis()).coerceAtLeast(0L))
        streetAsked[0] = System.currentTimeMillis()
        DriveMap.streetName(ctx, la, lo)?.let { streetName = it }
    }
    // The freeway ahead for the map's route line: a point every 60 m for the next 2.4 km.
    val aheadLine = remember(spot, network) {
        val sp = spot; val n = network
        if (sp == null || n == null) emptyList() else (0..40).mapNotNull { Freeways.pointAlong(n, sp, it * 60.0) }
    }
    val status = remember(spot, network) { val s = spot; val n = network; if (s == null || n == null) null else Freeways.status(n, s) }
    // The limit to hold now: the zone you are in, a camera close ahead, the freeway's posted limit.
    // A camera's limit is the police's own figure for that spot, so it wins within a kilometre of it.
    val limit = zone?.zone?.limit ?: alert?.takeIf { it.metres < 1000 }?.camera?.limit ?: spot?.let { it.chain.limitAt(it.at) } ?: alert?.camera?.limit
    // Approach ticks: from 200 m they speed up as the camera nears (only with voice on).
    val ticking = alert?.takeIf { it.metres < 210 }
    LaunchedEffect(ticking?.camera, voiceOn) {
        if (ticking == null || !voiceOn || !DriveSound.read(ctx).approachTicks) return@LaunchedEffect
        while (true) {
            val m = alert?.takeIf { it.camera == ticking.camera }?.metres ?: break
            if (m < 25) break
            voice.tick()
            delay((m / 210.0 * 1300).toLong().coerceIn(320L, 1300L))
        }
    }
    // 區間測速: entering, a reminder each minute while the average is too high, and the result at the end.
    val zoneKey = zone?.zone
    val lastZone = remember { arrayOfNulls<SpeedCameras.ZoneRun>(1) }
    LaunchedEffect(zoneKey) {
        val z = zone
        val ended = lastZone[0]
        if (z == null && ended != null) {
            val avg = ended.averageKmh(System.currentTimeMillis())
            val style = DriveSound.read(ctx).style
            if (DriveSound.read(ctx).passed && style != DriveSound.Style.TONES)
                voice.say(if (style == DriveSound.Style.BRIEF) "區間結束" else "離開區間測速" + (avg?.let { "，平均時速 $it" } ?: ""), chime = true)
        }
        lastZone[0] = z
        if (z == null) return@LaunchedEffect
        val span = Freeways.metres(z.zone.fromLat, z.zone.fromLon, z.zone.toLat, z.zone.toLon)
        when (DriveSound.read(ctx).style) {
            DriveSound.Style.TONES -> voice.chime()
            DriveSound.Style.BRIEF -> voice.say("區間測速，限速 ${z.zone.limit}", chime = true)
            DriveSound.Style.DETAILED -> voice.say("已進入區間測速路段，全長 ${Freeways.distance(span)}，本路段速限 ${z.zone.limit} 公里", chime = true)
            else -> voice.say("進入區間測速，全長 ${Freeways.distance(span)}，速限 ${z.zone.limit} 公里", chime = true)
        }
        while (true) {
            delay(60_000L)
            val run = zone ?: break
            lastZone[0] = run
            val avg = run.averageKmh(System.currentTimeMillis()) ?: continue
            if (avg > run.zone.limit) when (DriveSound.read(ctx).style) {
                DriveSound.Style.TONES -> voice.knock()
                DriveSound.Style.BRIEF -> voice.say("平均超速", chime = false)
                DriveSound.Style.DETAILED -> voice.say("您已超速，目前還在區間測速路段，速限 ${run.zone.limit} 公里", chime = true)
                else -> voice.say("平均時速 $avg，請減速", chime = true)
            }
        }
    }
    // Full screen and floating window: the speed as a Live Update, and a soft knock while over the limit.
    val lastKnock = remember { longArrayOf(0L, 0L) }
    LaunchedEffect(live, limit, alert?.camera, alert?.metres?.let { (it / 100).toInt() }) {
        if (layout == DriveLayout.CARD || drive == null) return@LaunchedEffect
        io.atmos.weather.notifications.LiveStatus.drive(ctx, live, limit,
            alert?.let { "${it.camera.kind.label} ${Freeways.distance(it.metres)}" })
        val now = System.currentTimeMillis()
        if (voiceOn && limit != null && live > limit + 2 && DriveSound.read(ctx).overSpeedBeep && now - lastKnock[0] > 8000L) {
            lastKnock[0] = now; voice.knock()
            // Well over the limit for a while: say it, at most every 45 seconds.
            if (live >= limit + 10 && now - lastKnock[1] > 45_000L && DriveSound.read(ctx).style != DriveSound.Style.TONES) {
                val st = DriveSound.read(ctx).style
                lastKnock[1] = now
                voice.say(when {
                    st == DriveSound.Style.BRIEF -> "超速"
                    st == DriveSound.Style.DETAILED && zone != null -> "您已超速，目前還在區間測速路段，速限 $limit 公里"
                    st == DriveSound.Style.DETAILED -> "您已超速，速限 $limit 公里，請減速"
                    else -> "您已超速"
                }, chime = false)
            }
        }
    }
    // Rain re-checked every 5 minutes; along the freeway itself when on one, else straight ahead.
    val key = drive?.let { "${(it.lat * 20).toInt()}:${(it.lon * 20).toInt()}:${(it.headingDeg / 45).toInt()}:${spot?.chain?.id}" }
    LaunchedEffect(key) {
        val d = drive ?: return@LaunchedEffect
        while (true) {
            val s = spot; val n = network
            road = DrivingMode.aheads(d).map { a ->
                val along = if (s != null && n != null) Freeways.pointAlong(n, s, d.speedKmh.coerceAtLeast(30) * a.minutes / 60.0 * 1000) else null
                val target = along?.let { DrivingMode.Ahead(a.minutes, a.km, it.first, it.second) } ?: a
                // 26.1.006: radar and gauges where there are any; the forecast elsewhere.
                val slots = io.atmos.weather.comfort.RainNow.outlook(target.lat, target.lon)?.slots ?: RainSoon.fetch(target.lat, target.lon)
                val at = Instant.now().plusSeconds(a.minutes * 60L)
                val slot = slots?.minByOrNull { kotlin.math.abs(it.at.epochSecond - at.epochSecond) }
                val mm = slot?.mm?.times(4)
                Road(target, DrivingMode.describe(mm, slot?.chance), (mm ?: 0.0) >= .8)
            }
            delay(5 * 60_000L)
        }
    }
    // The floating window: only what a glance can take — speed, the limit, and the next camera.
    if (layout == DriveLayout.PIP) {
        val over = limit != null && live > limit
        Column(Modifier.fillMaxSize().background(Color(0xFF0E1015)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$live", style = tabular, fontSize = 44.sp, fontWeight = FontWeight.Bold, color = if (over) Color(0xFFFF453A) else Color.White)
                if (limit != null) { Spacer(Modifier.width(8.dp)); LimitSign(limit, 40.dp) }
            }
            Text("km/h", fontSize = 14.sp, color = Color.White.copy(alpha = .6f))
            alert?.let { a -> Text("${a.camera.kind.label} ${Freeways.distance(a.metres)}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = a.camera.kind.color(), maxLines = 1) }
        }
        return
    }
    AnimatedVisibility(drive != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        if (drive == null) return@AnimatedVisibility
        val st = status
        val full = layout == DriveLayout.FULL
        val now = motion?.atMs ?: System.currentTimeMillis()
        val current = alert?.camera ?: lastAlert[0]?.camera
        val report: ((SpeedCameras.Report) -> Unit)? = if (lat != null && lon != null) ({ r ->
            SpeedCameras.report(ctx, r, lat, lon, heading, current); marksVersion++
        }) else null
        // The header and the dial: who you are on the road and how fast.
        val top: @Composable ColumnScope.() -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Brush.verticalGradient(listOf(Color(0xFF3D9BFF), Color(0xFF0A60D6)))),
                    contentAlignment = Alignment.Center) { Icon(Icons.Rounded.DirectionsCar, null, Modifier.size(19.dp), tint = Color.White) }
                Spacer(Modifier.width(9.dp))
                Text("駕車模式", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.width(8.dp))
                if (st != null) { RoadShield(st.road); Spacer(Modifier.width(6.dp)) }
                HeadingPill(heading, st?.direction?.takeIf { it.isNotEmpty() } ?: "往${DrivingMode.headingWord(heading)}")
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = if (voiceOn) .14f else .06f))
                    .clickable(onClickLabel = if (voiceOn) "關閉語音提醒" else "開啟語音提醒") { voiceOn = !voiceOn; prefs.edit().putBoolean("drive_voice", voiceOn).apply() },
                    contentAlignment = Alignment.Center) {
                    Icon(if (voiceOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff, if (voiceOn) "語音提醒開啟" else "語音提醒關閉", Modifier.size(21.dp),
                        tint = if (voiceOn) Color.White else Color.White.copy(alpha = .5f))
                }
            }
            Spacer(Modifier.height(6.dp))
            val ds = DriveSound.read(ctx)
            val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
            if (ds.map && lat != null && lon != null) {
                val roadName = st?.let { "${it.road} ${it.direction}".trim() } ?: streetName
                val near = remember(cameras, (lat * 200).roundToInt(), (lon * 200).roundToInt()) {
                    cameras?.near(lat, lon, if (mapBig) 2500.0 else 1200.0).orEmpty().map { Triple(it.lat, it.lon, it.kind.color()) }
                }
                // Tap the map for a large one under the dial; tap again for the small one.
                val map: @Composable (Modifier, @Composable () -> Unit) -> Unit = { m, corner ->
                    DriveMiniMap(lat, lon, heading, live, ds.arrow, roadName, aheadLine, alert?.camera?.let { it.lat to it.lon },
                        alert?.camera?.kind?.color() ?: Color.White, m.clickable(onClickLabel = if (mapBig) "縮小地圖" else "放大地圖") { mapBig = !mapBig },
                        ds.look, ds.tilt, near, corner)
                }
                if (mapBig) {
                    Speedometer(live, limit, if (full) 232.dp else 172.dp)
                    Spacer(Modifier.height(12.dp))
                    map(Modifier.fillMaxWidth().height(if (full) 360.dp else 280.dp)) {}
                } else {
                    val dial = if (full) (if (wide) 232.dp else 196.dp) else 156.dp
                    Speedometer(live, limit, dial) { corner -> map(Modifier.weight(1f).height(dial), corner) }
                }
            } else Speedometer(live, limit, if (full) 232.dp else 172.dp)
            // Full screen: a quiet "nothing ahead" line keeps the driver sure the watch is on.
            if (full) AnimatedVisibility(alert == null && zone == null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(Modifier.padding(top = 12.dp)) { DashGroup {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IOSIconTile(Icons.Rounded.Shield, IOSColors.green, 30.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("前方沒有測速", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("偵測到測速照相、區間測速或科技執法會立即提醒", fontSize = 14.sp, color = Color.White.copy(alpha = .6f))
                        }
                    }
                } }
            }
        }
        // Everything ahead: the camera, the zone, the freeway signs, the weather and reporting.
        val rest: @Composable ColumnScope.() -> Unit = {
            AnimatedVisibility(alert != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                alert?.let { a -> CameraAlert(a, firstSeen, live, big = full) }
            }
            AnimatedVisibility(zone != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                zone?.let { z -> ZonePanel(z, now) }
            }
            AnimatedVisibility(st != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                val s = st ?: return@AnimatedVisibility
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    s.exit?.let { ExitSign(it, s.then) }
                    val stops = listOfNotNull(
                        s.service?.let { Triple(Icons.Rounded.LocalCafe, IOSColors.orange, "下個服務區" to it) },
                        s.rest?.takeIf { r -> s.service == null || r.metres < s.service.metres }?.let { Triple(Icons.Rounded.Weekend, IOSColors.teal, "下個休息站" to it) },
                        s.end?.takeIf { it.metres < 8000 }?.let { Triple(Icons.Rounded.Flag, IOSColors.gray, "道路終點" to it) })
                    if (stops.isNotEmpty()) DashGroup {
                        stops.forEachIndexed { i, (icon, tint, p) -> if (i > 0) Hairline(); StopRow(icon, tint, p.first, p.second) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (road.isEmpty()) DashGroup(Modifier.weight(1f).heightIn(min = TileHeight).fillMaxHeight()) { Text("正在查看前方路段的天氣…", fontSize = 15.sp, color = Color.White.copy(alpha = .75f)) }
                road.forEach { r -> RainTile(r.ahead, r.text, r.wet, Modifier.weight(1f).heightIn(min = TileHeight).fillMaxHeight()) }
                if (full) RideFeelTile(live, Modifier.weight(1f).heightIn(min = TileHeight).fillMaxHeight())
            }
            report?.let { ReportPanel(current, it, onUndo = { SpeedCameras.undoLastReport(ctx); marksVersion++ }) }
            Spacer(Modifier.height(8.dp))
            if (st != null) Text("© OpenStreetMap", fontSize = 14.sp, color = Color.White.copy(alpha = .5f))
        }
        // A night dashboard in any theme: deep graphite glass, white type, colour only where it means something.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val split = full && maxWidth > 600.dp
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(30.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF1B1E25), Color(0xFF0E1015))))
                .drawBehind {
                    // Top light: a hairline highlight and a soft wash of the speed colour.
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .07f), Color.Transparent), endY = 90.dp.toPx()))
                }
                .border(.75.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .22f), Color.White.copy(alpha = .05f))), RoundedCornerShape(30.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp).semantics {
                    contentDescription = io.atmos.weather.ui.trd("駕車模式，時速 $live" + (limit?.let { "，速限 $it" } ?: "") +
                        (alert?.let { "，" + SpeedCameras.speech(it) } ?: "") +
                        (st?.let { s -> "，${s.road}${s.direction}" + (s.exit?.let { "，下個出口${it.place.name}，${Freeways.distance(it.metres)}" } ?: "") +
                            (s.service?.let { "，${it.place.name}${Freeways.distance(it.metres)}" } ?: "") } ?: "") +
                        "，" + road.joinToString("，") { "${it.ahead.minutes} 分鐘後${it.text}" })
                }) {
                // Landscape (a car mount, a tablet, an unfolded phone): the dial on the left, the road on the right.
                if (split) Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.weight(.45f), content = top)
                    Column(Modifier.weight(.55f), content = rest)
                } else { top(); rest() }
            }
        }
    }
}

private val tabular = TextStyle(fontFeatureSettings = "tnum")
/** One corner for every panel and tile on the dashboard, so they line up as a set. */
private val PanelShape = RoundedCornerShape(20.dp)
/** Every small tile (weather ahead, riding feel) has the same height. */
private val TileHeight = 118.dp

/**
 * A number that changes like a mechanical counter seen through glass: each digit that changes
 * slides out upward while blurring, and the new one rises from below and comes into focus.
 * Digits that stay the same do not move. Reduce Motion shows the new value at once.
 */
@Composable
private fun RollingNumber(text: String, color: Color, fontSize: androidx.compose.ui.unit.TextUnit, weight: FontWeight = FontWeight.Bold,
                          lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified, modifier: Modifier = Modifier) {
    val reduce = io.atmos.weather.ui.rememberAppleReduceMotion()
    // Read as one number by screen readers (and tests), not digit by digit.
    Row(modifier.clearAndSetSemantics { this.text = androidx.compose.ui.text.AnnotatedString(text) }) {
        // Right-aligned digits keep their place when the number grows (99 → 100).
        text.forEachIndexed { i, ch ->
            key(text.length - i) {
                AnimatedContent(ch, transitionSpec = {
                    if (reduce) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else {
                        val up = targetState > initialState
                        (androidx.compose.animation.slideInVertically(spring(.82f, 520f)) { h -> if (up) h / 2 else -h / 2 } + fadeIn(tween(160))) togetherWith
                            (androidx.compose.animation.slideOutVertically(spring(.82f, 520f)) { h -> if (up) -h / 2 else h / 2 } + fadeOut(tween(140)))
                    }
                }, label = "digit") { c ->
                    val blur by transition.animateDp(transitionSpec = { tween(220) }, label = "digit-blur") { st ->
                        if (st == androidx.compose.animation.EnterExitState.Visible) 0.dp else 6.dp }
                    Text(c.toString(), color = color, fontSize = fontSize, fontWeight = weight, lineHeight = lineHeight, style = tabular,
                        modifier = if (blur > .2.dp) Modifier.blur(blur, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded) else Modifier)
                }
            }
        }
    }
}

/** A quiet inset group, like an iOS grouped list on a dark dashboard. */
@Composable
private fun DashGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(PanelShape).background(Color.White.copy(alpha = .06f))
        .border(.5.dp, Color.White.copy(alpha = .09f), PanelShape).padding(horizontal = 14.dp, vertical = 10.dp), content = content)

@Composable
private fun Hairline() = Box(Modifier.fillMaxWidth().padding(start = 42.dp, top = 8.dp, bottom = 8.dp).height(.5.dp).background(Color.White.copy(alpha = .12f)))

/** Which way you are heading: a small arrow turned to the compass bearing, then 南下 / 往東. */
@Composable
private fun HeadingPill(deg: Double, text: String) {
    val turn by animateFloatAsState(deg.toFloat(), tween(600), label = "heading")
    Row(Modifier.clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = .10f)).padding(start = 6.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Navigation, null, Modifier.size(15.dp).rotate(turn), tint = Color(0xFF64B5FF))
        Spacer(Modifier.width(3.dp))
        Text(text, fontSize = 14.sp, color = Color.White.copy(alpha = .9f), maxLines = 1)
    }
}

/**
 * The speed on a dial with fine ticks, the arc filling toward the limit: green, amber within
 * 5 km/h, red (pulsing) over it; the round limit sign and a status capsule beside it.
 */
@Composable
private fun Speedometer(speed: Int, limit: Int?, dial: androidx.compose.ui.unit.Dp = 172.dp,
                        side: (@Composable RowScope.(corner: @Composable () -> Unit) -> Unit)? = null) {
    val k = dial.value / 172f
    val over = limit != null && speed > limit
    val near = limit != null && !over && speed >= limit - 5
    val tone by animateColorAsState(when { over -> Color(0xFFFF453A); near -> Color(0xFFFFB340); limit != null -> Color(0xFF32D74B); else -> Color(0xFF0A84FF) }, label = "tone")
    val scale = maxOf(140, ((limit ?: 100) * 1.4 / 20).roundToInt() * 20)
    val shown by animateFloatAsState(speed.toFloat(), spring(stiffness = Spring.StiffnessMediumLow), label = "speed")
    // Only an over-limit arc pulses (and not with Reduce Motion): nothing animates forever otherwise.
    val reduce = io.atmos.weather.ui.rememberAppleReduceMotion()
    val pulse = if (over && !reduce) rememberInfiniteTransition(label = "over").animateFloat(1f, .45f,
        infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "pulse") else remember { mutableFloatStateOf(1f) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(dial), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 11.dp.toPx(); val inset = stroke / 2 + 12.dp.toPx()
                val arc = Size(size.width - inset * 2, size.height - inset * 2); val tl = Offset(inset, inset)
                val c = Offset(size.width / 2, size.height / 2); val r = arc.width / 2
                // Ticks every 10 km/h, longer every 20, just outside the track.
                for (v in 0..scale step 10) {
                    val a = Math.toRadians(135.0 + 270.0 * v / scale)
                    val major = v % 20 == 0
                    val r1 = r + stroke * .9f; val r2 = r1 + (if (major) 7.dp else 4.dp).toPx()
                    drawLine(Color.White.copy(alpha = if (v <= shown) .75f else if (major) .35f else .18f),
                        c + Offset((cos(a) * r1).toFloat(), (sin(a) * r1).toFloat()), c + Offset((cos(a) * r2).toFloat(), (sin(a) * r2).toFloat()),
                        (if (major) 1.6f else 1f).dp.toPx(), StrokeCap.Round)
                }
                drawArc(Color.White.copy(alpha = .08f), 135f, 270f, false, tl, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                val sweep = 270f * (shown / scale).coerceIn(0f, 1f)
                // A soft glow under the value arc, then the arc itself.
                drawArc(tone.copy(alpha = .22f * pulse.value), 135f, sweep, false, tl, arc, style = Stroke(stroke * 2.2f, cap = StrokeCap.Round))
                drawArc(Brush.sweepGradient(listOf(tone.copy(alpha = .55f), tone, tone), c), 135f, sweep, false, tl, arc,
                    style = Stroke(stroke, cap = StrokeCap.Round), alpha = pulse.value.coerceIn(.45f, 1f))
                limit?.let { l ->
                    val a = Math.toRadians(135.0 + 270.0 * l.coerceAtMost(scale) / scale)
                    val r1 = r - stroke * .8f; val r2 = r + stroke * .8f
                    drawLine(Color(0xFFFF453A), c + Offset((cos(a) * r1).toFloat(), (sin(a) * r1).toFloat()), c + Offset((cos(a) * r2).toFloat(), (sin(a) * r2).toFloat()), 3.dp.toPx(), StrokeCap.Round)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RollingNumber("$speed", if (over) Color(0xFFFF6961) else Color.White, (56 * k).sp, lineHeight = (58 * k).sp)
                Text("km/h", color = Color.White.copy(alpha = .55f), fontSize = 14.sp, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        // With the map: the limit sign sits in its corner, as in Google Maps.
        if (side != null) side {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (limit != null) LimitSign(limit, 50.dp * k)
                if (limit != null && (over || near)) Text(if (over) "超速 ${speed - limit}" else "接近速限", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(tone.copy(alpha = .9f)).padding(horizontal = 9.dp, vertical = 3.dp))
            }
        } else Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            if (limit != null) {
                LimitSign(limit, 78.dp * k)
                Spacer(Modifier.height(10.dp))
                Text(when { over -> "超速 ${speed - limit}"; near -> "接近速限"; else -> "速限內" }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(tone.copy(alpha = if (over) .85f else .28f)).padding(horizontal = 12.dp, vertical = 4.dp))
            } else {
                Box(Modifier.size(78.dp * k).clip(CircleShape).border(2.dp, Color.White.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("—", color = Color.White.copy(alpha = .4f), fontSize = 26.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text("速限未知", color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
            }
        }
    }
}

/** The round speed-limit sign: white face, thick red ring, black numerals. */
@Composable
private fun LimitSign(limit: Int, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).shadow(8.dp, CircleShape).clip(CircleShape).background(Color.White).border(size * .1f, Color(0xFFE5232B), CircleShape),
        contentAlignment = Alignment.Center) {
        Text("$limit", color = Color.Black, fontSize = (size.value * (if (limit >= 100) .32f else .38f)).sp, fontWeight = FontWeight.Black, style = tabular)
    }
}

private fun SpeedCameras.Kind.color() = when (this) {
    SpeedCameras.Kind.SPEED -> Color(0xFFFF453A); SpeedCameras.Kind.ZONE -> Color(0xFFBF5AF2); SpeedCameras.Kind.TECH -> Color(0xFFFF9F0A)
    SpeedCameras.Kind.RED_LIGHT -> Color(0xFFFF9F0A); SpeedCameras.Kind.RAIL -> Color(0xFFFFD60A)
    SpeedCameras.Kind.MOBILE -> Color(0xFF0A84FF); SpeedCameras.Kind.POLICE -> Color(0xFF5E5CE6)
}
private fun SpeedCameras.Kind.icon() = when (this) {
    SpeedCameras.Kind.SPEED -> Icons.Rounded.PhotoCamera; SpeedCameras.Kind.ZONE -> Icons.Rounded.Timer; SpeedCameras.Kind.TECH -> Icons.Rounded.Videocam
    SpeedCameras.Kind.RED_LIGHT -> Icons.Rounded.Traffic; SpeedCameras.Kind.RAIL -> Icons.Rounded.Train
    SpeedCameras.Kind.MOBILE -> Icons.Rounded.Speed; SpeedCameras.Kind.POLICE -> Icons.Rounded.LocalPolice
}

/** The camera ahead: a glowing panel in its colour, what it catches, the limit and a countdown that drains. */
@Composable
private fun CameraAlert(a: SpeedCameras.Alert, firstSeen: Double, speed: Int, big: Boolean = false) {
    val k = if (big) 1.35f else 1f
    val c = a.camera; val tint = c.kind.color()
    val over = c.limit != null && speed > c.limit
    val left by animateFloatAsState((a.metres / firstSeen.coerceAtLeast(a.metres).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f), tween(900, easing = LinearEasing), label = "left")
    val reduce = io.atmos.weather.ui.rememberAppleReduceMotion()
    val flash = if (over && !reduce) rememberInfiniteTransition(label = "flash").animateFloat(1f, .3f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "edge")
        else remember { mutableFloatStateOf(1f) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(PanelShape)
        .background(Brush.linearGradient(listOf(tint.copy(alpha = .38f), tint.copy(alpha = .14f), Color.White.copy(alpha = .04f))))
        // Drawn, not a border modifier: its colour changes every frame, and that rebuilt the whole card.
        .drawWithContent { drawContent()
            drawOutline(PanelShape.createOutline(size, layoutDirection, this), tint.copy(alpha = if (over) flash.value else .55f), style = Stroke((if (over) 4.dp else 1.5.dp).toPx())) }
        .padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(Brush.verticalGradient(listOf(tint.lighten(.15f), tint))), contentAlignment = Alignment.Center) {
                Icon(c.kind.icon(), null, Modifier.size(27.dp), tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.kind.label, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(listOf(c.label, c.catches.takeIf { c.kind == SpeedCameras.Kind.TECH && it.isNotEmpty() }).filterNotNull().joinToString(" · ").ifBlank { c.kind.label },
                    color = Color.White.copy(alpha = .78f), fontSize = 14.sp, maxLines = 2, lineHeight = 18.sp, overflow = TextOverflow.Ellipsis)
            }
            if (c.limit != null) { Spacer(Modifier.width(8.dp)); LimitSign(c.limit, 52.dp * k) }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            val m = a.metres
            RollingNumber(if (m >= 1000) String.format(java.util.Locale.US, "%.1f", m / 1000) else "${((m / 10).roundToInt() * 10)}", Color.White, (38 * k).sp,
                lineHeight = (40 * k).sp)
            Text(if (m >= 1000) " 公里" else " 公尺", color = Color.White.copy(alpha = .75f), fontSize = 16.sp, modifier = Modifier.padding(bottom = 5.dp))
            Spacer(Modifier.weight(1f))
            if (over) Text("請減速", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.padding(bottom = 4.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFFFF453A)).padding(horizontal = 12.dp, vertical = 3.dp))
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = .14f))) {
            Box(Modifier.fillMaxWidth(left).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(Brush.horizontalGradient(listOf(tint, Color.White))))
        }
    }
}

private fun Color.lighten(t: Float) = Color(red + (1 - red) * t, green + (1 - green) * t, blue + (1 - blue) * t, alpha)

/** 區間測速 in progress: your average so far against the zone's limit, with how far you have come. */
@Composable
private fun ZonePanel(z: SpeedCameras.ZoneRun, now: Long) {
    val avg = z.averageKmh(now)
    val over = avg != null && avg > z.zone.limit
    val purple = Color(0xFFBF5AF2)
    val span = Freeways.metres(z.zone.fromLat, z.zone.fromLon, z.zone.toLat, z.zone.toLon).coerceAtLeast(1.0)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(PanelShape)
        .background(Brush.linearGradient(listOf(purple.copy(alpha = .32f), purple.copy(alpha = .10f))))
        .border(.75.dp, purple.copy(alpha = .55f), PanelShape).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IOSIconTile(Icons.Rounded.Timer, purple, 34.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("區間測速中", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(z.zone.name.substringBefore("區間測速").ifBlank { z.zone.name }, color = Color.White.copy(alpha = .75f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                RollingNumber(avg?.let { "$it" } ?: "—", if (over) Color(0xFFFF6961) else Color.White, 30.sp)
                Text("平均 · 速限 ${z.zone.limit}", color = Color.White.copy(alpha = .7f), fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = .14f))) {
            Box(Modifier.fillMaxWidth((z.metres / span).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(purple))
        }
        Text("已行駛 ${Freeways.distance(z.metres)}，全長約 ${Freeways.distance(span)}", color = Color.White.copy(alpha = .65f), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        // The countdown: how long the rest must still take at least, and the fastest average for it.
        val left = SpeedCameras.zoneLeft(z, now)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZoneStat("距終點", Freeways.distance(left.metres), Color.White, Modifier.weight(1f))
            ZoneStat("最快抵達倒數", if (left.waitSeconds > 0) "%d:%02d".format(left.waitSeconds / 60, left.waitSeconds % 60) else "0:00",
                if (left.waitSeconds > 0 && over) Color(0xFFFF6961) else Color.White, Modifier.weight(1f))
            ZoneStat("剩餘均速上限", left.maxKmh?.let { "$it" } ?: "—", if (left.maxKmh != null && left.maxKmh < z.zone.limit) Color(0xFFFFB340) else Color(0xFF32D74B), Modifier.weight(1f))
        }
    }
}

@Composable
private fun ZoneStat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .08f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
        RollingNumber(value, color, 20.sp)
        Text(label, color = Color.White.copy(alpha = .65f), fontSize = 14.sp, maxLines = 2)
    }
}

/** 國道 shields are green, expressway ones blue, as on the real signs. */
@Composable
private fun RoadShield(road: String) {
    val freeway = road.startsWith("國道")
    Box(Modifier.clip(RoundedCornerShape(7.dp)).background(if (freeway) Color(0xFF0B7A3E) else Color(0xFF1F5FBF))
        .border(1.5.dp, Color.White, RoundedCornerShape(7.dp)).padding(horizontal = 7.dp, vertical = 1.dp)) {
        Text(Freeways.short(road), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** The next interchange, drawn like the green overhead sign: exit tab, name, arrow, distance. */
@Composable
private fun ExitSign(exit: Freeways.Ahead, then: Freeways.Ahead?) {
    val green = Brush.verticalGradient(listOf(Color(0xFF11904D), Color(0xFF07622F)))
    Column(Modifier.fillMaxWidth().clip(PanelShape).background(green)
        .border(2.dp, Color.White.copy(alpha = .92f), PanelShape).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (exit.place.exit.isNotBlank()) {
                Text("出口 ${exit.place.exit}", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold, style = tabular,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFFFD60A)).padding(horizontal = 7.dp, vertical = 1.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text("下個出口", color = Color.White.copy(alpha = .85f), fontSize = 14.sp)
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.NorthEast, null, Modifier.size(30.dp), tint = Color.White)
            Spacer(Modifier.width(6.dp))
            AnimatedContent(exit.place.name, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "exit", modifier = Modifier.weight(1f)) { name ->
                Text(name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            val (num, unit) = Freeways.distance(exit.metres).split(' ').let { it[0] to it.getOrElse(1) { "" } }
            RollingNumber(num, Color.White, 30.sp)
            Text(" $unit", color = Color.White.copy(alpha = .9f), fontSize = 15.sp)
        }
        if (exit.place.towards.isNotBlank()) Text("往 ${exit.place.towards}", color = Color.White.copy(alpha = .92f), fontSize = 15.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 36.dp))
        then?.let {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Color.White.copy(alpha = .22f)))
            Text("再下一個　${it.place.name} · ${Freeways.distance(it.metres)}", color = Color.White.copy(alpha = .85f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StopRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, label: String, a: Freeways.Ahead) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IOSIconTile(icon, tint, 30.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, color = Color.White.copy(alpha = .6f))
            Text(a.place.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(Freeways.distance(a.metres), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, style = tabular)
    }
}

/** Weather where the car will be: a tile per time, dry green or wet blue. */
@Composable
private fun RainTile(a: DrivingMode.Ahead, text: String, wet: Boolean, modifier: Modifier) {
    val tint = if (wet) Color(0xFF64B5FF) else Color(0xFF32D74B)
    Column(modifier.clip(PanelShape).background(Brush.verticalGradient(listOf(tint.copy(alpha = .16f), Color.White.copy(alpha = .04f))))
        .border(.5.dp, tint.copy(alpha = .35f), PanelShape).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (wet) Icons.Rounded.WaterDrop else Icons.Rounded.WbSunny, null, Modifier.size(18.dp), tint = tint)
            Spacer(Modifier.width(6.dp))
            Text("${a.minutes} 分鐘後", fontSize = 14.sp, color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.SemiBold)
        }
        Text("前方約 ${a.km} 公里", fontSize = 14.sp, color = Color.White.copy(alpha = .55f))
        Spacer(Modifier.height(4.dp))
        Text(text, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, lineHeight = 23.sp)
    }
}

/**
 * 回報: four large targets a driver can hit without looking long — 流動測速, 警車臨檢, a new
 * camera, or "這裡沒有測速" for the camera ahead (or just passed). Each report is kept on this phone
 * and used from then on; a confirmation with 復原 stays for a few seconds.
 */
@Composable
private fun ReportPanel(current: SpeedCameras.Camera?, onReport: (SpeedCameras.Report) -> Unit, onUndo: () -> Unit) {
    val ctx = LocalContext.current
    val haptics = io.atmos.weather.haptics.LocalHapticEngine.current
    var done by remember { mutableStateOf<SpeedCameras.Report?>(null) }
    var count by remember { mutableIntStateOf(SpeedCameras.reportCount(ctx)) }
    LaunchedEffect(done) { if (done != null) { delay(6000); done = null } }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        DashGroup {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("回報這裡", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (count > 0) Text("已記錄 $count 處", color = Color.White.copy(alpha = .55f), fontSize = 14.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeedCameras.Report.entries.forEach { r ->
                    val enabled = r != SpeedCameras.Report.GONE || current != null
                    val tint = when (r) { SpeedCameras.Report.MOBILE -> Color(0xFF0A84FF); SpeedCameras.Report.POLICE -> Color(0xFF5E5CE6)
                        SpeedCameras.Report.NEW_CAMERA -> Color(0xFFFF453A); SpeedCameras.Report.GONE -> Color(0xFF8E8E93) }
                    val icon = when (r) { SpeedCameras.Report.MOBILE -> Icons.Rounded.Speed; SpeedCameras.Report.POLICE -> Icons.Rounded.LocalPolice
                        SpeedCameras.Report.NEW_CAMERA -> Icons.Rounded.PhotoCamera; SpeedCameras.Report.GONE -> Icons.Rounded.Block }
                    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = if (enabled) .18f else .06f))
                        .border(.75.dp, tint.copy(alpha = if (enabled) .55f else .15f), RoundedCornerShape(16.dp))
                        .clickable(enabled = enabled, onClickLabel = "回報${r.label}") {
                            haptics?.play(io.atmos.weather.haptics.HapticEngine.Event.RELEASE)
                            onReport(r); done = r; count = SpeedCameras.reportCount(ctx)
                        }.padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        Icon(icon, null, Modifier.size(26.dp), tint = if (enabled) Color.White else Color.White.copy(alpha = .3f))
                        Spacer(Modifier.height(5.dp))
                        Text(r.label, color = if (enabled) Color.White else Color.White.copy(alpha = .35f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 17.sp)
                    }
                }
            }
        }
        AnimatedVisibility(done != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            val r = done ?: return@AnimatedVisibility
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(PanelShape).background(Color.White.copy(alpha = .10f))
                .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.size(20.dp), tint = Color(0xFF32D74B))
                Spacer(Modifier.width(8.dp))
                Text(if (r == SpeedCameras.Report.GONE) "已移除這個測速點" else "已記錄${r.label}，下次經過會提醒", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("復原", color = Color(0xFF64D2FF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable { onUndo(); done = null; count = SpeedCameras.reportCount(ctx) }.padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
    }
}

/** The voice: a short chime, then the sentence, in the app's language. Created only while driving with voice on. */
private class DriveVoice(ctx: android.content.Context) {
    private var ready = false
    private val sound = DriveSound.read(ctx)
    private val player = runCatching { DriveSound.Player(ctx, sound.volume) }.getOrNull()
    private val tts = TextToSpeech(ctx.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
    }.also { t ->
        runCatching { t.language = io.atmos.weather.ui.I18n.locale; t.setSpeechRate(sound.pace.rate); t.setPitch(sound.pitch.pitch) }
        player?.let { p -> runCatching { t.setAudioAttributes(p.attributesForSpeech) } }
        t.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { player?.release() }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { player?.release() }
        })
    }
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    fun say(text: String, chime: Boolean) {
        player?.duck()
        if (chime) player?.play(sound.chime.sound)
        // Let the chime ring out before the voice starts.
        val delay = if (chime && sound.chime.sound != null) 420L else 0L
        handler.postDelayed({
            if (ready) runCatching {
                val params = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, sound.volume / 100f) }
                tts.speak(io.atmos.weather.ui.I18n.t(text), TextToSpeech.QUEUE_FLUSH, params, "drive-${text.hashCode()}")
            } else player?.release()
        }, delay)
    }
    /** Over the limit: a short low knock, no words (repeated at most every 8 seconds by the caller). */
    fun knock() { player?.play(io.atmos.weather.R.raw.drive_overspeed) }
    /** The chosen chime alone (the "只有音效" style). */
    fun chime() { player?.play(sound.chime.sound ?: io.atmos.weather.R.raw.drive_chime_beep) }
    /** One approach tick (the caller speeds them up as the camera nears). */
    fun tick() { player?.play(io.atmos.weather.R.raw.drive_tick) }
    fun close() { handler.removeCallbacksAndMessages(null); runCatching { tts.stop(); tts.shutdown() }; player?.close() }
}
private interface Voice { fun say(text: String, chime: Boolean); fun knock(); fun tick(); fun chime() }

@Composable
private fun rememberDriveVoice(on: Boolean): Voice {
    val ctx = LocalContext.current
    val holder = remember { arrayOfNulls<DriveVoice>(1) }
    DisposableEffect(on) {
        if (on && !android.os.Build.FINGERPRINT.orEmpty().contains("robolectric")) holder[0] = runCatching { DriveVoice(ctx) }.getOrNull()
        onDispose { holder[0]?.close(); holder[0] = null }
    }
    return remember { object : Voice { override fun say(text: String, chime: Boolean) { holder[0]?.say(text, chime) }; override fun knock() { holder[0]?.knock() }; override fun tick() { holder[0]?.tick() }; override fun chime() { holder[0]?.chime() } } }
}


/** The air temperature, humidity and wind the widgets last saw (refreshed by the app every few minutes). */
@Composable
private fun rememberAmbient(): Triple<Double, Int?, Double?>? {
    val ctx = LocalContext.current
    var value by remember { mutableStateOf<Triple<Double, Int?, Double?>?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            val p = ctx.getSharedPreferences("weather_cache", android.content.Context.MODE_PRIVATE)
            val fresh = System.currentTimeMillis() - p.getLong("widget_time", 0L) < 3 * 3600_000L
            val t = p.getInt("widget_temp", Int.MIN_VALUE)
            value = if (fresh && t != Int.MIN_VALUE) Triple(t.toDouble(), p.getInt("widget_humidity", -1).takeIf { it in 0..100 },
                p.getFloat("widget_wind", -1f).takeIf { it >= 0f }?.toDouble()) else null
            delay(5 * 60_000L)
        }
    }
    return value
}

/** 騎乘體感: what the air feels like at this speed on a scooter or bike, next to the air temperature. */
@Composable
private fun RideFeelTile(speed: Int, modifier: Modifier) {
    val ambient = rememberAmbient()
    val feel = ambient?.let { DrivingMode.ridingFeel(it.first, it.second, it.third, speed) }
    val tint = when { feel == null -> Color(0xFF8E8E93); feel < 10 -> Color(0xFF64B5FF); feel < 18 -> Color(0xFF5AC8FA); feel > 32 -> Color(0xFFFF9F0A); else -> Color(0xFF32D74B) }
    Column(modifier.clip(PanelShape).background(Brush.verticalGradient(listOf(tint.copy(alpha = .16f), Color.White.copy(alpha = .04f))))
        .border(.5.dp, tint.copy(alpha = .35f), PanelShape).padding(12.dp)
        .semantics { contentDescription = io.atmos.weather.ui.trd(feel?.let { "騎乘體感約 ${it.roundToInt()} 度" } ?: "騎乘體感暫無資料") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Air, null, Modifier.size(18.dp), tint = tint)
            Spacer(Modifier.width(6.dp))
            Text("騎乘體感", fontSize = 14.sp, color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.SemiBold)
        }
        Text(ambient?.let { "氣溫 ${io.atmos.weather.ui.Temp.of(it.first)}° · 時速 $speed" } ?: "等待天氣資料", fontSize = 14.sp, color = Color.White.copy(alpha = .55f))
        Spacer(Modifier.height(4.dp))
        Text(feel?.let { "約 ${io.atmos.weather.ui.Temp.of(it)}°" } ?: "—", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, style = tabular)
    }
}

