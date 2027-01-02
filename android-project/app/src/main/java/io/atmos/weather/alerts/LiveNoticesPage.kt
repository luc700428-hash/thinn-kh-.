package io.atmos.weather.alerts

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Dehaze
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Cyclone
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.text.drawText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.comfort.RainSoon
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.iosAppear
import kotlinx.coroutines.delay
import io.atmos.weather.data.DataPace
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import io.atmos.weather.ui.AppText as Text

/**
 * 26.1.006: counts up while the page is looked at; the rain is worked out anew each time. Every three minutes while
 * rain is [about] (the rain radars take a picture every two), otherwise every five.
 */
@Composable
internal fun rememberRainBeat(on: Boolean = true, about: () -> Boolean): Int {
    val near by rememberUpdatedState(about)
    var beat by remember { mutableIntStateOf(0) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(owner, on) { if (on) owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { var last = System.currentTimeMillis(); while (true) { delay(15_000); if (rainBeatDue(last, System.currentTimeMillis(), near())) { last = System.currentTimeMillis(); beat++ } } } }
    return beat
}
internal fun rainBeatDue(last: Long, now: Long, about: Boolean): Boolean = now - last !in 0 until (if (about) DataPace.RAIN else DataPace.OFFICIAL) * DataPace.MINUTE
/** The same for the official notices: every five minutes. */
@Composable private fun rememberOfficialBeat(on: Boolean): Int {
    var beat by remember { mutableIntStateOf(0) }; val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(owner, on) { if (on) owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { while (true) { delay(DataPace.OFFICIAL * DataPace.MINUTE); beat++ } } }
    return beat
}

/** Everything the page and the home card need, refreshed with the weather and every half minute. */
@Composable
fun rememberLiveNotices(snapshot: WeatherSnapshot?, previewNow: Instant? = null, previewRain: List<RainSoon.Slot>? = null,
                        previewBulletins: List<CwaBulletin>? = null): Pair<List<LiveNotices.Notice>, Instant> {
    var now by remember { mutableStateOf(previewNow ?: Instant.now()) }
    LaunchedEffect(previewNow) { if (previewNow == null) while (true) { delay(30_000); now = Instant.now() } }
    val point = snapshot?.city?.coordinate
    var rainAbout by remember { mutableStateOf(false) }
    val beat = rememberRainBeat(previewNow == null && previewRain == null) { rainAbout }
    val rain by produceState<Pair<LiveNotices.Notice?, List<LiveNotices.Notice>>>(null to emptyList(), point, snapshot?.fetchedAt, beat) {
        if (point == null) return@produceState
        val fetched = previewNow ?: Instant.now()
        // r120: the same blend of forecast and rain gauges the home page and the sky use.
        val outlook = if (previewRain != null) RainSoon.outlook(previewRain, fetched)
            else io.atmos.weather.comfort.RainNow.outlook(point.latitude, point.longitude, fetched)
        rainAbout = io.atmos.weather.comfort.RainNow.about(outlook)
        value = LiveNotices.rain(outlook, fetched, fetched) to LiveNotices.waves(outlook, fetched, fetched)
    }
    val official = rememberOfficialBeat(previewNow == null && previewBulletins == null)
    val bulletins by produceState(previewBulletins ?: emptyList(), point, official) {
        if (previewBulletins == null && point != null) CwaBulletins.fetch().let { if (!it.failed || it.bulletins.isNotEmpty()) value = it.bulletins }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val county = remember(snapshot?.city?.name) { snapshot?.city?.name?.let { io.atmos.weather.typhoon.TyphoonWarningStore.county(it) } }
    val typhoon = remember(now) { if (previewNow != null) null else io.atmos.weather.typhoon.TyphoonWarningStore.current(ctx) }
    val closures by produceState(emptyList<String>(), point, snapshot?.fetchedAt) {
        if (previewNow == null && snapshot != null) value = runCatching {
            io.atmos.weather.life.LifeDigest.gather(ctx, snapshot, snapshot.city.name).closures
        }.getOrDefault(emptyList())
    }
    val list = remember(rain, LiveNotices.hazards, bulletins, typhoon, closures, now, snapshot?.fetchedAt, WarningChoice.changes) {
        val zone = zoneOf(snapshot)
        val official = LiveNotices.severe(LiveNotices.hazards, bulletins, now)
        val extra = LiveNotices.bulletins(bulletins, county, official, now)
        val storm = listOfNotNull(LiveNotices.typhoon(typhoon, county))
        val shut = LiveNotices.closures(closures, now, zone)
        val covered = (official + extra + storm).map { it.kind }.toSet()
        val forecast = snapshot?.let { LiveNotices.fromForecast(it, now, covered) }.orEmpty()
        WarningChoice.shown(ctx, LiveNotices.all(rain.first, rain.second + storm + official + extra + shut + forecast, now))
    }
    // Kept for 最近 48 小時 on the page.
    LaunchedEffect(list.map { it.id }) {
        if (previewNow == null && list.isNotEmpty()) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { LiveNoticeHistory.record(ctx, list, now) }
        }
    }
    return list to now
}

/**
 * 即時通知, in the manner of the Weather app's own alerts: an atmospheric page in the colour of
 * what is happening, a large title, and quiet glass cards. Each card has a small label line with
 * its symbol and time, one large statement, one plain sentence, and then the detail that matters:
 * for rain the next two hours as a precipitation chart, for an official alert its time range on a
 * thin line that fills as it runs, with the issuer and the way to the full notice.
 */
@Composable
fun LiveNoticesPage(snapshot: WeatherSnapshot?, onClose: () -> Unit) {
    // r125: full screen, behind the status and navigation bars, over the weather page's own sky.
    io.atmos.weather.ui.WorkspacePageDialog(onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        edgeToEdge = true) {
        io.atmos.weather.ui.AppSystemBars(true, transparentNavigation = true)
        val (notices, now) = rememberLiveNotices(snapshot)
        LiveNoticesContent(snapshot?.city?.name, notices, now, zoneOf(snapshot), scene = snapshot, onClose = onClose)
    }
}

internal fun zoneOf(snapshot: WeatherSnapshot?): ZoneId =
    runCatching { ZoneId.of(snapshot?.timeZoneId) }.getOrNull() ?: ZoneId.of("Asia/Taipei")

private val Ink = Color(0xFFFFFFFF)
private val Soft = Color(0xB3FFFFFF)
private val Faint = Color(0x66FFFFFF)

/** The page's sky: storm violet, rain slate blue, or a calm night blue when nothing is happening. */
private fun skyOf(k: LiveNotices.Kind?): List<Color> = when (k) {
    LiveNotices.Kind.STORM -> listOf(Color(0xFF1B1838), Color(0xFF2E2A5C), Color(0xFF3B3570))
    LiveNotices.Kind.RAIN -> listOf(Color(0xFF14243A), Color(0xFF1F3A5A), Color(0xFF2B5078))
    LiveNotices.Kind.WIND -> listOf(Color(0xFF102C33), Color(0xFF1C4A52), Color(0xFF2A6670))
    LiveNotices.Kind.COLD -> listOf(Color(0xFF16263F), Color(0xFF27446B), Color(0xFF3C6491))
    LiveNotices.Kind.HEAT -> listOf(Color(0xFF3A1A10), Color(0xFF6A2E16), Color(0xFF94461F))
    LiveNotices.Kind.FOG -> listOf(Color(0xFF22272F), Color(0xFF3A414C), Color(0xFF555E6B))
    LiveNotices.Kind.TYPHOON, LiveNotices.Kind.OTHER -> listOf(Color(0xFF2C1616), Color(0xFF4E2525), Color(0xFF6E3430))
    LiveNotices.Kind.CLOSURE -> listOf(Color(0xFF2A1E12), Color(0xFF4A3420), Color(0xFF6A4A2C))
    LiveNotices.Kind.AIR -> listOf(Color(0xFF221A30), Color(0xFF3A2E50), Color(0xFF524470))
    LiveNotices.Kind.UV -> listOf(Color(0xFF3A2A10), Color(0xFF6A4A16), Color(0xFF94681F))
    null -> listOf(Color(0xFF0E1A2E), Color(0xFF1A2C48), Color(0xFF27426A))
}

@Composable
internal fun LiveNoticesContent(place: String?, notices: List<LiveNotices.Notice>, now: Instant, zone: ZoneId,
                                previewOnly: Boolean = false, scene: WeatherSnapshot? = null, onClose: () -> Unit) {
    // r125: with the weather at hand, the page stands on the weather page's own sky and animation
    // (the same scene as the home page); without it (previews), its own colour and rain as before.
    if (scene != null) {
        io.atmos.weather.presentation.home.WeatherSceneBackground(scene, Modifier.testTag("live-notices")) {
            LiveNoticesBody(place, notices, now, zone, previewOnly, onClose)
        }
        return
    }
    val sky = skyOf(notices.firstOrNull()?.kind)
    val top by animateColorAsState(sky[0], tween(700), label = "live-sky-0")
    val mid by animateColorAsState(sky[1], tween(700), label = "live-sky-1")
    val low by animateColorAsState(sky[2], tween(700), label = "live-sky-2")
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, mid, low))).testTag("live-notices")) {
        val wet = notices.filter { it.kind == LiveNotices.Kind.RAIN || it.kind == LiveNotices.Kind.STORM }
        if (wet.isNotEmpty()) {
            val storm = wet.any { it.kind == LiveNotices.Kind.STORM }
            val peak = wet.flatMap { it.slots }.maxOfOrNull { it.mm * 4 } ?: 0.0
            RealRain(Modifier.matchParentSize(), if (storm) .9f else (kotlin.math.ln(1 + peak) / kotlin.math.ln(31.0)).toFloat().coerceIn(.3f, 1f), storm)
        }
        LiveNoticesBody(place, notices, now, zone, previewOnly, onClose)
    }
}

@Composable
private fun LiveNoticesBody(place: String?, notices: List<LiveNotices.Notice>, now: Instant, zone: ZoneId, previewOnly: Boolean, onClose: () -> Unit) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                io.atmos.weather.ui.IOS27RoundControl("‹", onClose, fill = Color.White.copy(alpha = .14f), foreground = Ink)
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp + io.atmos.weather.ui.LocalWorkspaceBottomClearance.current)
                .wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Large title, then where.
                Column(Modifier.padding(start = 4.dp, top = 4.dp, bottom = 10.dp)) {
                    Text("即時通知", color = Ink, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
                    place?.let { io.atmos.weather.location.LocationLabels.display(it) }?.takeIf { it.isNotBlank() }?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NearMe, null, tint = Soft, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(it, color = Soft, fontSize = 15.sp)
                        }
                    }
                }
                if (notices.isNotEmpty()) Summary(notices, now)
                if (notices.isEmpty()) CalmCard()
                notices.forEachIndexed { i, n -> NoticeCard(n, now, zone, Modifier.iosAppear(i)) }
                if (!previewOnly) {
                    LiveNoticeHistorySection(notices, now, zone)
                    LiveNoticeSettingsSection()
                }
            }
        }
}

/** One line under the title: how many are on now, how many are coming, and how many are official. */
@Composable
private fun Summary(notices: List<LiveNotices.Notice>, now: Instant) {
    val on = notices.count { it.started(now) }
    val soon = notices.size - on
    val official = notices.count { LiveNotices.official(it) }
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)) {
        if (on > 0) Chip("進行中 $on", Color(0xFFFF6B5E))
        if (soon > 0) Chip("即將開始 $soon", Color(0xFFFFC94D))
        if (official > 0) Chip("中央氣象署 $official", Color(0xFF7FE0E6))
    }
}

@Composable
private fun Chip(text: String, dot: Color) {
    Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = .12f)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Glass: a faint white veil with a hairline edge, as the Weather app's modules. */
@Composable
private fun Glass(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = .10f))
        .border(.5.dp, Color.White.copy(alpha = .18f), shape).padding(horizontal = 18.dp, vertical = 16.dp), content = content)
}

@Composable
private fun CalmCard() {
    Glass(Modifier.padding(top = 8.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = Ink, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("目前沒有即時通知", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("快下雨，或中央氣象署對你所在的縣市發布特報時，這裡會列出開始與結束時間。",
                color = Soft, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
        }
    }
}

private val clock = DateTimeFormatter.ofPattern("HH:mm")

internal fun liveSymbolOf(k: LiveNotices.Kind) = symbolOf(k)
internal fun liveAccentOf(k: LiveNotices.Kind) = accentOf(k)
private fun symbolOf(k: LiveNotices.Kind) = when (k) {
    LiveNotices.Kind.RAIN -> Icons.Rounded.Umbrella
    LiveNotices.Kind.STORM -> Icons.Rounded.Thunderstorm
    LiveNotices.Kind.WIND -> Icons.Rounded.Air
    LiveNotices.Kind.COLD -> Icons.Rounded.AcUnit
    LiveNotices.Kind.HEAT -> Icons.Rounded.WbSunny
    LiveNotices.Kind.FOG -> Icons.Rounded.Dehaze
    LiveNotices.Kind.TYPHOON -> Icons.Rounded.Cyclone
    LiveNotices.Kind.CLOSURE -> Icons.Rounded.School
    LiveNotices.Kind.AIR -> Icons.Rounded.Masks
    LiveNotices.Kind.UV -> Icons.Rounded.WbSunny
    LiveNotices.Kind.OTHER -> Icons.Rounded.Warning
}
private fun accentOf(k: LiveNotices.Kind) = when (k) {
    LiveNotices.Kind.RAIN -> Color(0xFF64B5FF)
    LiveNotices.Kind.STORM -> Color(0xFFFFD43B)
    LiveNotices.Kind.WIND -> Color(0xFF7FE0E6)
    LiveNotices.Kind.COLD -> Color(0xFFA9D8FF)
    LiveNotices.Kind.HEAT -> Color(0xFFFF9F43)
    LiveNotices.Kind.FOG -> Color(0xFFD3DAE4)
    LiveNotices.Kind.TYPHOON -> Color(0xFFFF6B5E)
    LiveNotices.Kind.CLOSURE -> Color(0xFFFFB35C)
    LiveNotices.Kind.AIR -> Color(0xFFC9A0FF)
    LiveNotices.Kind.UV -> Color(0xFFFFC94D)
    LiveNotices.Kind.OTHER -> Color(0xFFFF6B5E)
}

@Composable
internal fun NoticeCard(n: LiveNotices.Notice, now: Instant, zone: ZoneId, modifier: Modifier = Modifier) {
    val accent = accentOf(n.kind)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    /** What of 警特報類型 this is; empty for typhoons and for rain on its way. */
    val types = remember(n.id, n.title) { if (n.id.startsWith("rain")) emptyList() else WarningChoice.types(n.hazardTitle ?: n.title) }
    var choosing by remember(n.id) { mutableStateOf(false) }
    Glass(modifier.testTag("live-${n.id}")) {
        // Label line: symbol and kind on the left, when it was issued on the right.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(symbolOf(n.kind), null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(n.title, color = Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
            Text(clock.format(n.issuedAt.atZone(zone)) + " 發布", color = Faint, fontSize = 14.sp)
        }
        // Where it comes from: an official warning, or our own reading of the forecast.
        Spacer(Modifier.height(6.dp))
        Text(if (LiveNotices.official(n)) "中央氣象署發布" else if (n.told) "依你剛才的回報" else if (n.kind == LiveNotices.Kind.RAIN && n.radarAt != null) "氣象署雷達 ${clock.format(n.radarAt.atZone(zone))} 與全台雨量站即時推算" else if (n.unsure) "依天氣預報推估" else if (n.kind == LiveNotices.Kind.RAIN && n.approaching) "附近雨量站測到雨帶正朝你這裡移動" else if (n.kind == LiveNotices.Kind.RAIN && n.measured) "附近雨量站測到雨，之後依每 15 分鐘降雨預報" else if (n.kind == LiveNotices.Kind.RAIN) "依每 15 分鐘降雨預報" else "依天氣預報推估",
            color = Faint, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(.5.dp).background(Color.White.copy(alpha = .16f)))
        Spacer(Modifier.height(12.dp))
        Text(LiveNotices.headline(n, now), color = Ink, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(n.sentence, color = Soft, fontSize = 16.sp, lineHeight = 23.sp)
        Spacer(Modifier.height(16.dp))
        when {
            n.kind == LiveNotices.Kind.RAIN && n.slots.size >= 3 -> RainChart(n.slots, now)
            // Still going with no announced end: say so rather than draw an empty line.
            n.endsAt == null && n.started(now) -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
                Spacer(Modifier.width(8.dp))
                Text("持續中 · ${clock.format(n.startsAt.atZone(zone))} 起", color = Soft, fontSize = 14.sp)
            }
            else -> RangeLine(n, now, zone, accent)
        }
        n.hazardTitle?.let { title ->
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(.5.dp).background(Color.White.copy(alpha = .16f)))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = title) { LiveNotices.openHazard(title) }
                .padding(top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("中央氣象署", color = Faint, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("查看完整公告", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ChevronRight, null, tint = Soft, modifier = Modifier.size(20.dp))
            }
        }
        // Right here, where it bothers someone: no search through the settings.
        if (types.isNotEmpty()) {
            val way = remember(types, WarningChoice.changes) { WarningChoice.way(ctx, n.hazardTitle ?: n.title) }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(.5.dp).background(Color.White.copy(alpha = .16f)))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "這類特報要怎麼通知") { choosing = !choosing }.testTag("notice-way")
                .padding(top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("這類特報要怎麼通知", color = Faint, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(way.label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ChevronRight, null, tint = Soft, modifier = Modifier.size(20.dp))
            }
            androidx.compose.animation.AnimatedVisibility(choosing, enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(),
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically()) {
                WarningWays(types.joinToString("、") { it.label }, way, Modifier.fillMaxWidth().padding(top = 10.dp)) { WarningChoice.set(ctx, types, it) }
            }
        }
    }
}

/**
 * The next two hours of rain like the Weather app's chart: a soft area rising with the rain,
 * light / moderate / heavy guide lines, and the time along the bottom.
 */
@Composable
private fun RainChart(slots: List<RainSoon.Slot>, now: Instant) {
    val reduce = rememberAppleReduceMotion()
    val grow = remember(slots) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(slots) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val levels = listOf("大雨" to 15.0, "中雨" to 4.0, "小雨" to 1.0)
    fun h(mmh: Double) = (kotlin.math.ln(1 + mmh) / kotlin.math.ln(1 + 30.0)).toFloat().coerceIn(0f, 1f)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = androidx.compose.ui.text.TextStyle(color = Faint, fontSize = 14.sp)
    Column {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val left = 0f; val right = size.width - 34.dp.toPx(); val bottom = size.height; val topY = 6.dp.toPx()
            fun y(v: Float) = bottom - (bottom - topY) * v
            levels.forEach { (name, mm) ->
                val yy = y(h(mm))
                drawLine(Color.White.copy(alpha = .14f), Offset(left, yy), Offset(right, yy), .8.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
                val lay = measurer.measure(name, labelStyle)
                drawText(lay, topLeft = Offset(right + 6.dp.toPx(), yy - lay.size.height / 2f))
            }
            drawLine(Color.White.copy(alpha = .3f), Offset(left, bottom), Offset(right, bottom), 1.dp.toPx())
            val pts = slots.take(9).mapIndexed { i, s -> Offset(left + (right - left) * i / 8f, y(h(s.mm * 4) * grow.value)) }
            val line = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (k in 1 until pts.size) {
                    val a = pts[k - 1]; val b = pts[k]; val mx = (a.x + b.x) / 2
                    cubicTo(mx, a.y, mx, b.y, b.x, b.y)
                }
            }
            val area = Path().apply { addPath(line); lineTo(pts.last().x, bottom); lineTo(pts.first().x, bottom); close() }
            drawPath(area, Brush.verticalGradient(listOf(Color(0xFF64B5FF).copy(alpha = .75f), Color(0xFF64B5FF).copy(alpha = .10f)), topY, bottom))
            drawPath(line, Color(0xFFB5DDFF), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            // Now: a short tick at the start.
            drawCircle(Ink, 3.5.dp.toPx(), Offset(pts.first().x + 3.5.dp.toPx(), pts.first().y))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(end = 34.dp)) {
            listOf("現在", "30 分", "1 小時", "1.5 小時", "2 小時").forEachIndexed { i, t ->
                Text(t, color = Faint, fontSize = 14.sp, modifier = Modifier.weight(1f),
                    textAlign = when (i) { 0 -> TextAlign.Start; 4 -> TextAlign.End; else -> TextAlign.Center })
            }
        }
    }
}

/** 今天 / 明天 / 12/18: which day a time falls on, as seen from now. */
private fun dayWord(t: Instant, now: Instant, zone: ZoneId): String {
    val d = t.atZone(zone).toLocalDate(); val today = now.atZone(zone).toLocalDate()
    return when (d) { today -> "今天"; today.plusDays(1) -> "明天"; today.minusDays(1) -> "昨天"; else -> DateTimeFormatter.ofPattern("MM/dd").format(d) }
}

/** 19:43 ──●──── 21:43, with how long it lasts and how much has passed. */
@Composable
private fun RangeLine(n: LiveNotices.Notice, now: Instant, zone: ZoneId, accent: Color) {
    val end = n.endsAt
    val p = if (end == null || !n.started(now)) 0f
        else ((now.epochSecond - n.startsAt.epochSecond).toFloat() / (end.epochSecond - n.startsAt.epochSecond).coerceAtLeast(1)).coerceIn(0f, 1f)
    val shown by animateFloatAsState(p, spring(1f, 80f), label = "live-progress")
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(clock.format(n.startsAt.atZone(zone)), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
            Spacer(Modifier.weight(1f))
            Text(end?.let { clock.format(it.atZone(zone)) } ?: "—", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
        }
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val y = size.height / 2; val hgt = 6.dp.toPx()
            drawLine(Color.White.copy(alpha = .18f), Offset(hgt / 2, y), Offset(size.width - hgt / 2, y), hgt, StrokeCap.Round)
            if (shown > 0f) {
                val x = hgt / 2 + (size.width - hgt) * shown
                drawLine(Brush.horizontalGradient(listOf(accent.copy(alpha = .7f), accent)), Offset(hgt / 2, y), Offset(x, y), hgt, StrokeCap.Round)
                drawCircle(Ink, hgt * .9f, Offset(x, y))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            Text("${dayWord(n.startsAt, now, zone)} 開始", color = Faint, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            // The countdown is already the headline above; here only how long it lasts.
            Text(LiveNotices.length(n).orEmpty().let { if (it.isEmpty()) "" else io.atmos.weather.ui.trd("共 {time}").replace("{time}", io.atmos.weather.ui.trd(it)) },
                color = Soft, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(end?.let { "${dayWord(it, now, zone)} 結束" } ?: "結束", color = Faint, fontSize = 14.sp)
        }
    }
}

/**
 * Rain as it looks outside a window: three depths of drops (far ones fine, faint and slow; near
 * ones long and bright), all leaning a little with the wind, at real speeds, with a light mist low
 * on the page. A storm adds the odd double flash of lightning. Still with reduced motion.
 */
@Composable
private fun RealRain(modifier: Modifier, intensity: Float, storm: Boolean) {
    val reduce = rememberAppleReduceMotion()
    // One minute of real time, so every drop falls at its own true speed.
    val minute = if (reduce) null else io.atmos.weather.ui.rememberDecorPhase(60_000, fps = { io.atmos.weather.ui.DecorFrames.PARTICLES })
    io.atmos.weather.ui.HighRateMotion(!reduce)
    val drops = remember { List(260) { i -> floatArrayOf(((i * 7919) % 1000) / 1000f, ((i * 104729 + 13) % 1000) / 1000f, ((i * 31337) % 1000) / 1000f) } }
    Canvas(modifier) {
        val t = (minute?.value ?: .2f) * 60f
        val count = (70 + 190 * intensity.coerceIn(0f, 1f)).toInt()
        val lean = .16f
        for (i in 0 until count) {
            val (sx, sy, sv) = drops[i].let { Triple(it[0], it[1], it[2]) }
            val layer = i % 3
            val speed = (when (layer) { 0 -> 620f; 1 -> 900f; else -> 1300f } + 260f * sv) * density
            val len = (when (layer) { 0 -> 9f; 1 -> 16f; else -> 26f } + 8f * sv) * density
            val alpha = when (layer) { 0 -> .10f; 1 -> .17f; else -> .26f } * (.75f + .5f * intensity)
            val width = when (layer) { 0 -> .7f; 1 -> 1.0f; else -> 1.5f } * density
            val span = size.height + len
            val y = ((sy * span + t * speed) % span) - len
            val x = ((sx * (size.width + 80f * density) - y * lean) % (size.width + 80f * density)).let { if (it < -40f * density) it + size.width + 80f * density else it }
            val end = Offset(x - len * lean, y + len)
            drawLine(Brush.linearGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = alpha)), Offset(x, y), end),
                Offset(x, y), end, width, StrokeCap.Round)
        }
        // Mist where the rain meets the ground.
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .05f + .05f * intensity)), size.height * .7f, size.height),
            Offset(0f, size.height * .7f), Size(size.width, size.height * .3f))
        if (storm) {
            // A double flash every eleven seconds or so.
            val p = t % 11f
            val flash = when { p < .08f -> .22f; p in .16f..0.22f -> .14f; else -> 0f }
            if (flash > 0f) drawRect(Color.White.copy(alpha = flash))
        }
    }
}

/**
 * The home page's line to this page, in the same glass as the other weather cards: the symbol of
 * the most pressing event, its statement and countdown, and how many more there are.
 */
@Composable
fun HomeLiveNoticesBanner(snapshot: WeatherSnapshot?, preview: Pair<List<LiveNotices.Notice>, Instant>? = null, onOpen: () -> Unit) {
    val live = rememberLiveNotices(if (preview != null) null else snapshot)
    val (notices, now) = preview ?: live
    val first = notices.firstOrNull() ?: return
    // Official warnings (特報、颱風、停班停課) are red, like an emergency alert; our own forecast
    // notices keep the calmer colour of what is happening, so red keeps its meaning.
    val urgent = notices.any { LiveNotices.official(it) }
    val accent = if (urgent) Color(0xFFFFE1DC) else accentOf(first.kind)
    val sky = if (urgent) listOf(Color(0xFF7A1410), Color(0xFFB3261E), Color(0xFFE0483A)) else skyOf(first.kind)
    val reduce = rememberAppleReduceMotion()
    // Read only while drawing: reading it here recomposed this card, shadow and all, on every frame
    // the home page showed a notice.
    val beat: State<Float> = if (reduce || preview != null) remember { mutableFloatStateOf(.4f) } else io.atmos.weather.ui.rememberDecorPhase(1600)
    val shape = RoundedCornerShape(22.dp)
    Column {
        // In the colour of what is happening, so it stands out from the calm cards around it.
        Row(Modifier.fillMaxWidth().shadow(10.dp, shape, ambientColor = sky[1], spotColor = sky[1]).clip(shape)
            .background(Brush.linearGradient(listOf(sky[1], sky[2]), Offset.Zero, Offset(900f, 200f)))
            .border(1.dp, accent.copy(alpha = .55f), shape)
            .clickable(onClickLabel = "即時通知", onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 14.dp).testTag("home-live-notices"), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                Icon(symbolOf(first.kind), null, tint = accent, modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // A live dot that breathes.
                    Canvas(Modifier.size(14.dp)) { val b = beat.value; drawCircle(accent.copy(alpha = (1f - b) * .5f), (3f + 4f * b).dp.toPx()); drawCircle(accent, 3.dp.toPx()) }
                    Spacer(Modifier.width(4.dp))
                    Text(first.title + if (notices.size > 1) " · +${notices.size - 1}" else "",
                        color = Color.White.copy(alpha = .85f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Text(LiveNotices.headline(first, now), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(alpha = .85f))
        }
        Spacer(Modifier.height(12.dp))
    }
}
