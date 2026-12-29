package io.atmos.weather.melt

import io.atmos.weather.ui.appleFace
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.atmos.weather.alerts.LiveNotices
import io.atmos.weather.comfort.RainNow
import io.atmos.weather.comfort.RainSoon
import io.atmos.weather.comfort.rain.RainNowcast
import io.atmos.weather.data.DataPace
import io.atmos.weather.comfort.rain.RainRadar
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.earthquake.RecentEarthquakeNotice
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.isle.IsleData
import io.atmos.weather.lifestyle.LifestyleAdvisor
import io.atmos.weather.lifestyle.LifestylePreferenceStore
import io.atmos.weather.presentation.home.HomeInk
import io.atmos.weather.presentation.home.HomeOutlook
import io.atmos.weather.presentation.home.HomeTile
import io.atmos.weather.presentation.home.HomeTileRow
import io.atmos.weather.presentation.home.NowcastBars
import io.atmos.weather.presentation.home.ShareTodayButton
import io.atmos.weather.presentation.home.TodayGlance
import io.atmos.weather.presentation.home.TodayExtras
import io.atmos.weather.typhoon.StormTimeline
import io.atmos.weather.typhoon.TyphoonWarningLevel
import io.atmos.weather.typhoon.VerifiedTyphoonWarning
import io.atmos.weather.ui.Temp
import io.atmos.weather.ui.ThinnAtmospherePanel
import io.atmos.weather.ui.ThinnDesignTokens
import io.atmos.weather.ui.WeatherCardPalettes
import io.atmos.weather.ui.iosAppear
import io.atmos.weather.ui.iosJellyPress
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.BuddyFrames
import io.atmos.weather.widgets.BuddyMood
import io.atmos.weather.widgets.Q3Resources
import io.atmos.weather.widgets.game.BuddyGame
import io.atmos.weather.widgets.game.say
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import io.atmos.weather.ui.AppText as Text

/** One thing the home page warns of. All of them share one card; the most pressing one is on it. */
internal class Alarm(val id: String, val icon: ImageVector, val title: String, /** A few words beside the title. */ val chip: String?, val big: String?, val text: String, val open: String, val safe: Boolean = false, val shut: Boolean = false)

internal object Alarms {
    /** The typhoon first, then the ground, then what the weather office warns of for this county, then its news. */
    fun gather(typhoon: VerifiedTyphoonWarning?, county: String?, storm: StormTimeline?, quake: RecentEarthquakeNotice?, notices: List<LiveNotices.Notice>, news: List<Triple<String, String, Instant>>, now: Instant, clock: Clock): List<Alarm> {
        val o = ArrayList<Alarm>()
        if (typhoon != null) { val land = typhoon.level == TyphoonWarningLevel.LAND; val here = typhoon.localLandWarning(county); val areas = if (land) typhoon.landCounties else typhoon.seaAreas
            o += Alarm("typhoon", Icons.Rounded.Cyclone, "颱風警報", if (land) "陸上警報" else "海上警報", typhoon.name.ifBlank { storm?.name.orEmpty() }.ifBlank { null },
                if (here) trd("你這裡在警戒區裡") else if (areas.isEmpty()) trd(if (land) "看看哪些縣市在警戒區裡" else "先別去海邊") else areas.take(6).joinToString("、") { trd(it) } + if (areas.size > 6) "…" else "", "melt:SAFE:storm") }
        if (quake != null) o += Alarm("quake", Icons.Rounded.Sensors, "地震", clock.hm(quake.originAt / 1000.0), say("規模 {n}", "n" to "%.1f".format(java.util.Locale.ROOT, quake.magnitude)),
            trd(quake.location) + "\n" + trd(if (quake.sourceOfficial) "中央氣象署震後報告" else "震後報告"), "melt:SAFE:quake:s-quake", safe = true, shut = true)
        val official = notices.filter { it.id != "rain" && LiveNotices.official(it) && !it.over(now) }
        official.filter { typhoon == null || it.kind != LiveNotices.Kind.TYPHOON }.forEach { n -> o += Alarm(n.id, iconOf(n.kind), n.title, LiveNotices.headline(n, now).takeIf { it != n.title }, null, n.sentence, "melt:SAFE:calm:s-now") }
        news.filter { (t, _, _) -> official.none { it.title in t || t in it.title } }.forEach { (t, s, at) -> o += Alarm("news-$t", Icons.Rounded.Warning, t, clock.hm(at.epochSecond.toDouble()), null, s, "melt:SAFE:calm:s-list+alerts:$t") }
        // No warning yet, but a storm is forecast to come close.
        if (typhoon == null && storm != null) o += Alarm("storm", Icons.Rounded.Cyclone, "颱風動向", "還沒有警報", storm.name.ifBlank { null }, trd("預報會接近臺灣"), "melt:SAFE:storm")
        return o }
    fun iconOf(k: LiveNotices.Kind) = when (k) { LiveNotices.Kind.RAIN -> Icons.Rounded.Umbrella; LiveNotices.Kind.STORM -> Icons.Rounded.Thunderstorm; LiveNotices.Kind.WIND -> Icons.Rounded.Air; LiveNotices.Kind.COLD -> Icons.Rounded.AcUnit; LiveNotices.Kind.HEAT -> Icons.Rounded.WbSunny; LiveNotices.Kind.FOG -> Icons.Rounded.Dehaze; LiveNotices.Kind.TYPHOON -> Icons.Rounded.Cyclone; LiveNotices.Kind.CLOSURE -> Icons.Rounded.School; LiveNotices.Kind.AIR -> Icons.Rounded.Masks; LiveNotices.Kind.UV -> Icons.Rounded.WbSunny; else -> Icons.Rounded.Warning }
}

/** The one warning card of the home page. */
@Composable internal fun HomeAlert(list: List<Alarm>, open: (String) -> Unit, shut: (Alarm) -> Unit, safe: () -> Unit) {
    val still = rememberAppleReduceMotion(); val first = list.firstOrNull(); var last by remember { mutableStateOf(first) }; if (first != null) last = first
    androidx.compose.animation.AnimatedVisibility(first != null, enter = fadeIn(tween(220)) + androidx.compose.animation.expandVertically(spring(.9f, 320f)), exit = fadeOut(tween(160)) + androidx.compose.animation.shrinkVertically(spring(1f, 380f))) {
        val shown = first ?: last ?: return@AnimatedVisibility; val shape = RoundedCornerShape(ThinnDesignTokens.radiusCard); val beat = if (still) null else io.atmos.weather.ui.rememberDecorPhase(1800)
        Column(Modifier.padding(bottom = 12.dp).fillMaxWidth().iosJellyPress().testTag("home-alert").clip(shape).background(WeatherCardPalettes.alert.brush).border(1.dp, Color(0xFFFFB6B2).copy(alpha = .6f), shape)
            .clickable(role = Role.Button, onClickLabel = trd("平安")) { open(shown.open) }.padding(16.dp)) {
            AnimatedContent(shown, transitionSpec = { (fadeIn(tween(240, 60)) + slideInVertically(spring(.86f, 380f)) { it / 4 }) togetherWith (fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it / 5 }) }, contentKey = { it.id }, label = "alert") { a -> Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).drawBehind { val b = beat?.value ?: 0f; drawCircle(Color.White.copy(alpha = .22f * (1f - b)), size.minDimension / 2 * (1f + .32f * b)); drawCircle(Color.White.copy(alpha = .2f)) }, contentAlignment = Alignment.Center) { Icon(a.icon, null, Modifier.size(20.dp), tint = Color.White) }
                    Text(a.title, Modifier.weight(1f).padding(horizontal = 11.dp), color = Color.White, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                    if (a.chip != null) Text(a.chip, Modifier.clip(CircleShape).background(Color.White.copy(alpha = .2f)).padding(horizontal = 11.dp, vertical = 4.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { if (a.big != null) { Text(a.big, Modifier.padding(end = 14.dp).widthIn(max = 180.dp), color = Color.White, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, maxLines = 1) }; Text(a.text, Modifier.weight(1f), color = Color.White.copy(alpha = .94f), fontSize = 15.sp, lineHeight = 22.sp, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                if (a.safe || a.shut || list.size > 1) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    @Composable fun word(t: String, solid: Boolean, icon: ImageVector?, tap: () -> Unit) = Row(Modifier.iosJellyPress().appleFace(if (solid) Color.White else Color.White.copy(alpha = .18f), dark = !solid).clickable(role = Role.Button, onClick = tap).heightIn(min = 40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { val ink = if (solid) Color(0xFF8E1F27) else Color.White; if (icon != null) Icon(icon, null, Modifier.padding(end = 6.dp).size(17.dp), tint = ink); Text(t, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    if (a.safe) word("報平安", true, Icons.Rounded.Favorite, safe); if (a.shut) word("關閉", !a.safe, null) { shut(a) }
                    if (list.size > 1) { Spacer(Modifier.weight(1f)); Text(say("還有 {n} 個", "n" to list.size - 1), color = Color.White.copy(alpha = .9f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold) } }
            } } } }
}

/** The one line of the card that says what to do next, and where it leads. */
private class Next(val icon: ImageVector, val tint: Color, val title: String, val text: String?, val open: String, val bars: List<RainSoon.Slot>? = null)

/** 今天 on the home page: how the day runs, what comes next and what to put on. Each part leads to its own place in the strip. */
@Composable internal fun HomeDayCard(weather: WeatherSnapshot, stale: Boolean, warnings: List<String>, warned: Boolean, place: String, extras: TodayExtras, news: MeltNews?, open: (String) -> Unit) {
    val c = LocalContext.current; val turn by LifestylePreferenceStore.changes.collectAsState(); val ink = HomeInk.primary; val soft = HomeInk.secondary
    val plan = remember(weather, stale, turn) { LifestyleAdvisor.recommend(weather, LifestylePreferenceStore.mode(c), stale, preferences = LifestylePreferenceStore.load(c)) }; val glance = remember(weather, plan) { TodayGlance.build(weather, plan) }
    val fresh = !stale && LifestyleAdvisor.isFresh(weather); val alarm = warned || warnings.isNotEmpty(); val accent = io.atmos.weather.life.todayAccent(weather, alarm); val here = remember(weather.city) { rainPlace(weather) }
    val outlook = remember(weather) { HomeOutlook.build(weather, Instant.now()) }; val own = news?.all.orEmpty().firstOrNull { it.id != "rain" && !it.id.startsWith("wave") && !LiveNotices.official(it) && !it.over(Instant.now()) }
    val next = when { stale -> null
        extras.rain?.dry == false -> Next(Icons.Rounded.Umbrella, Color(0xFF2F8CFF), extras.rain.sentence(), null, here, extras.rain.slots)
        own != null -> Next(Alarms.iconOf(own.kind), Color(0xFFE8803B), own.title, own.sentence, "melt:SAFE:calm:s-now")
        "不太會下雨" !in outlook.rain && "暫時沒有" !in outlook.rain -> Next(Icons.Rounded.Umbrella, Color(0xFF2F8CFF), outlook.rain, null, "melt:DAY:pop")
        else -> outlook.tiles.firstOrNull { it.label == "最佳出門" }?.let { Next(Icons.Rounded.DirectionsWalk, Color(0xFF23A96F), say("{a} 出門最舒服", "a" to it.value + " " + trd(it.caption)), outlook.tomorrow, "melt:DAY:temp:d-best") } ?: outlook.tomorrow?.let { Next(Icons.Rounded.Bedtime, Color(0xFF7F7BE8), it, null, "melt:DAY:temp:d-week") } }
    ThinnAtmospherePanel(Modifier.testTag("home-today"), accent = accent) {
        // The seam: one colour along the top edge says what kind of day it is.
        Box(Modifier.fillMaxWidth().height(4.dp).background(Brush.horizontalGradient(listOf(accent, accent.copy(alpha = .35f), Color.Transparent))))
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("今天", color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clickable(role = Role.Button) { open("melt:DAY:temp") }.padding(vertical = 4.dp))
                Text(if (stale) "待更新" else glance.mood, color = if (alarm) Color(0xFFE5554F) else ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(CircleShape).background(HomeInk.tile).padding(horizontal = 11.dp, vertical = 5.dp)); Spacer(Modifier.width(8.dp)); ShareTodayButton(weather, place) }
            Spacer(Modifier.height(10.dp))
            if (fresh) io.atmos.weather.life.TodayHeroStrip(weather, ink, soft, HomeInk.tile) { k -> open(if (k == "降雨") here else "melt:DAY:" + if (k == "紫外線") "uv" else "temp:d-more") }
            else Text("目前顯示舊資料，請重新整理後再確認外出安排。", color = soft, fontSize = 15.sp, lineHeight = 22.sp)
            if (next != null) { Spacer(Modifier.height(10.dp)); NextLine(next, open) }
            Spacer(Modifier.height(10.dp)); DayRibbon(weather) { open("melt:DAY:temp") }
            Spacer(Modifier.height(10.dp))
            HomeTileRow { @Composable fun tile(i: Int, label: String, value: String, note: String, icon: ImageVector, tint: Color) = HomeTile(label, if (stale) "—" else value, note, Modifier.weight(1f).iosAppear(i).iosJellyPress().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { open("melt:DAY:temp:d-wear") }, icon = icon, tint = tint)
                tile(0, "穿什麼", glance.wear, glance.wearNote, Icons.Rounded.Checkroom, Color(0xFFE58A5B)); tile(1, "外套", glance.coat, glance.coatNote, Icons.Rounded.Layers, Color(0xFF7C8FD0)); tile(2, "雨具", glance.rain, glance.rainNote, Icons.Rounded.Umbrella, Color(0xFF4F95E0)) }
        } }
}
private fun rainPlace(w: WeatherSnapshot) = if (RainNowcast.covers(w.city.coordinate.latitude, w.city.coordinate.longitude)) "melt:RAIN:near" else "melt:RAIN:globe"

@Composable private fun NextLine(next: Next, open: (String) -> Unit) { val ink = HomeInk.primary; val soft = HomeInk.secondary; val tile = HomeInk.tile; val go by androidx.compose.runtime.rememberUpdatedState(next)
    Column(Modifier.fillMaxWidth().iosJellyPress().clip(RoundedCornerShape(18.dp)).drawBehind { drawRect(tile); drawRect(Brush.horizontalGradient(listOf(go.tint.copy(alpha = .17f), Color.Transparent), endX = size.width * .7f)) }.clickable(role = Role.Button) { open(go.open) }.padding(horizontal = 13.dp, vertical = 12.dp).testTag("home-next")) {
        AnimatedContent(next, transitionSpec = { (fadeIn(tween(240, 60)) + slideInVertically(spring(.86f, 380f)) { it / 3 }) togetherWith (fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it / 4 }) }, contentKey = { it.title }, label = "next") { n -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(n.tint.copy(alpha = .2f)), contentAlignment = Alignment.Center) { Icon(n.icon, null, Modifier.size(21.dp), tint = n.tint) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(n.title, color = ink, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold); if (n.text != null) Text(n.text, color = soft, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = soft) } }
        androidx.compose.animation.AnimatedVisibility(next.bars != null, enter = fadeIn(tween(260)) + androidx.compose.animation.expandVertically(spring(1f, 300f)), exit = fadeOut(tween(160)) + androidx.compose.animation.shrinkVertically(spring(1f, 300f))) { var kept by remember { mutableStateOf(next.bars.orEmpty()) }; if (next.bars != null) kept = next.bars; Column(Modifier.padding(top = 10.dp)) { NowcastBars(kept)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) { Text("現在", Modifier.weight(1f), color = soft, fontSize = 14.sp); Text("1 小時", Modifier.weight(1f), color = soft, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center); Text("2 小時", Modifier.weight(1f), color = soft, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End) } } } }
}

/** The next twenty-four hours at a glance: night and day, the temperature as one line, rain under it. A tap makes it the time strip of 今天. */
@Composable internal fun DayRibbon(w: WeatherSnapshot, open: () -> Unit) {
    val now = remember(w.fetchedAt) { Instant.now().epochSecond.toDouble() }; val line = remember(w, now) { DayLine.of(Measure.of("temp"), w, null, now) } ?: return; val pop = remember(w, now) { FloatArray(25) { i -> val t = now + i * 3600; (w.hourly.minByOrNull { kotlin.math.abs(it.at.epochSecond - t) }?.precipitationProbabilityPct ?: 0) / 100f } }
    val ink = HomeInk.primary; val soft = HomeInk.secondary; val tile = HomeInk.tile; val clock = remember(w.timeZoneId) { Clock(w.timeZoneId) }; val measure = rememberTextMeasurer(16); val big = rollStyle(15.sp, FontWeight.Bold); val small = rollStyle(14.sp, FontWeight.Medium); val still = rememberAppleReduceMotion(); val lit = ink.luminance() > .5f
    val night = remember(w, now) { val rise = w.sunrise?.epochSecond?.toDouble(); val set = w.sunset?.epochSecond?.toDouble(); if (rise == null || set == null) null else { fun of(x: Double, y: Double) = ((x - y) % DayLine.DAY + DayLine.DAY) % DayLine.DAY
        val r = of(now, rise); val s = of(now, set); val long = of(set, rise); BooleanArray(49) { i -> of(now + i * 1800, rise) >= long } } }
    val grow = remember { Animatable(if (still) 1f else 0f) }; LaunchedEffect(Unit) { grow.animateTo(1f, tween(900, easing = io.atmos.weather.ui.AppleMotion.fluid)) }
    val words = trd("一整天的溫度") + " " + say("最低 {a}，最高 {b}", "a" to "${Temp.of(line.least)}°", "b" to "${Temp.of(line.most)}°")
    Spacer(Modifier.fillMaxWidth().height(118.dp).iosJellyPress().clip(RoundedCornerShape(18.dp)).background(tile).clickable(role = Role.Button, onClick = open).semantics { contentDescription = words }.testTag("home-ribbon").drawWithCache {
        val side = 14.dp.toPx(); val foot = 26.dp.toPx(); val wide = size.width - side * 2; val base = size.height - foot; val top = 27.dp.toPx(); fun x(i: Float) = side + wide * i / 32f
            fun y(i: Int) = base - 20.dp.toPx() - line.heights[i.coerceIn(0, 32)].coerceIn(0f, 1f) * (base - 20.dp.toPx() - top)
        val path = Path().apply { moveTo(x(0f), y(0)); for (i in 0 until 32) { val d = wide / 96; cubicTo(x(i.toFloat()) + d, y(i) + (y(i + 1) - y(i - 1)) / 6, x(i + 1f) - d, y(i + 1) - (y(i + 2) - y(i)) / 6, x(i + 1f), y(i + 1)) } }; val under = Path().apply { addPath(path); lineTo(x(32f), base); lineTo(x(0f), base); close() }
        val tone = Brush.horizontalGradient(List(17) { MeltTone.heat((line.low + (line.high - line.low) * line.heights[it * 2]).toFloat()) }, side, side + wide); val fade = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (lit) .16f else .28f), Color.Transparent), top, base); val dark = if (lit) Color.Black.copy(alpha = .16f) else Color(0xFF1B2A4A).copy(alpha = .07f)
        fun spot(at: Double) = (((at - line.from) / DayLine.DAY) * 32).toFloat().coerceIn(0f, 32f)
            val marks = listOf(line.highAt to line.most, line.lowAt to line.least).map { (t, v) -> val r = measure.measure("${Temp.of(v)}°", big, maxLines = 1); val p = spot(t); Triple(p, r, (x(p) - r.size.width / 2f).coerceIn(side, size.width - side - r.size.width)) }
        val hours = listOf(0f to trd("現在"), .25f to clock.hm(now + 21600), .5f to clock.hm(now + 43200), .75f to clock.hm(now + 64800)).map { (u, s) -> val r = measure.measure(s, small, maxLines = 1); r to (side + wide * u - if (u == 0f) 0f else r.size.width / 2f) }
        onDrawBehind { val k = grow.value
            night?.let { n -> var a = -1; for (i in 0..49) { val d = i < 49 && n[i]; if (d && a < 0) a = i; if (!d && a >= 0) { val l = if (a == 0) 0f else x(a * 32f / 48); val r = if (i > 48) size.width else x(i * 32f / 48); drawRect(dark, Offset(l, 0f), Size(r - l, size.height)); a = -1 } } }
            for (i in 0 until 24) { val p = pop[i]; if (p < .15f) continue; val h = (5.dp.toPx() + p * 22.dp.toPx()) * (k * 1.6f - i / 40f).coerceIn(0f, 1f); val cw = wide / 24; drawRoundRect(Color(0xFF3F9BFF).copy(alpha = .25f + .55f * p), Offset(side + cw * i + cw * .22f, base - h), Size(cw * .56f, h), CornerRadius(cw * .28f)) }
            // The line is drawn from now on to tomorrow.
            clipRect(right = side + (wide + side) * k) { drawPath(under, tone, alpha = .2f); drawPath(under, fade); drawPath(path, tone, alpha = .3f, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(path, tone, style = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            val m = ((k - .6f) / .4f).coerceIn(0f, 1f); marks.forEach { (p, r, l) -> val q = Offset(x(p), y(p.roundToInt())); drawCircle(Color.White, 4.2.dp.toPx() * m, q); drawCircle(MeltTone.heat((line.low + (line.high - line.low) * line.heights[p.roundToInt()]).toFloat()), 2.6.dp.toPx() * m, q); drawText(r, ink, Offset(l, q.y - r.size.height - 6.dp.toPx() * m), m) }
            hours.forEach { (r, l) -> drawText(r, soft, Offset(l, base + (foot - r.size.height) / 2 - 1.dp.toPx())) } } })
}

/** What the picture on the home page needs, at the pace of the weather. Nothing is asked for while [on] is false or the app is away. */
@Composable internal fun HomePictureFeed(feed: MeltFeed, on: Boolean, rain: Boolean) { val c = LocalContext.current; val owner = LocalLifecycleOwner.current
    LaunchedEffect(feed, on, rain) { if (!on) return@LaunchedEffect; owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { delay(1_600); while (true) {
        val p = feed.points ?: withContext(Dispatchers.Default) { MeltStore.points(c) }.also { feed.points = it }; feed.minute = System.currentTimeMillis() / 1000
        if (feed.light.let { it == null || feed.minute - it.from > 5 * 3600 }) feed.light = withContext(Dispatchers.Default) { runCatching { DayLight.of(feed.place, feed.minute) }.getOrNull() }
        if (feed.here) { loadField(c, feed, p); if (rain && RainNowcast.covers(feed.lat, feed.lon)) { RainRadar.attach(c); calmly { RainRadar.film { f -> val film = withContext(Dispatchers.Default) { RadarFilm.of(f) }; if (film != null) feed.film = film } } } }
        val t = System.currentTimeMillis(); delay(if (rain) DataPace.OFFICIAL * DataPace.MINUTE else DataPace.pause(t, t, t, DataPace.WEATHER).coerceAtLeast(20_000L)) } } }
}

/**
 * The island on the home page, in the same points of light as the page behind it. It is one still picture, worked out
 * beside the screen and only when the data are new, so it costs the page nothing while it is scrolled.
 */
@Composable internal fun HomeIsleCard(feed: MeltFeed, weather: WeatherSnapshot, rain: RainSoon.Outlook?, on: Boolean, open: (String) -> Unit) {
    val dark = HomeInk.primary.luminance() > .5f; val ink = HomeInk.primary; val soft = HomeInk.secondary; val wet = rain?.dry == false && (feed.film != null || !feed.here); var box by remember { mutableStateOf(IntSize.Zero) }; var picture by remember { mutableStateOf<ImageBitmap?>(null) }; val density = LocalDensity.current.density; val c = LocalContext.current
    HomePictureFeed(feed, on, rain?.dry == false)
    val cold = remember(weather) { weather.nextHours.take(24).any { (it.temperatureC ?: 99.0) <= 14.0 } }; val snow by androidx.compose.runtime.produceState(emptyList<io.atmos.weather.snow.PeakSnow>(), cold, feed.here) { if (cold && feed.here) value = runCatching { io.atmos.weather.snow.SnowPeaks.read() }.getOrNull().orEmpty() }
    LaunchedEffect(feed.points, feed.field, if (wet) feed.film else null, feed.light, dark, wet, box) { val p = feed.points ?: return@LaunchedEffect; if (box.width < 2 || feed.here && feed.field == null && picture != null) return@LaunchedEffect
        picture = withContext(Dispatchers.Default) { runCatching { still(p, feed, if (!feed.here) Pic.GLOBE else if (wet) Pic.RAINISLE else Pic.ISLE, dark, box, density) }.getOrNull() } ?: picture }
    val towns = remember(feed.field, feed.points) { val f = feed.field; val l = feed.points?.land; if (f == null || l == null) null else Towns.big.filter { it.name != "玉山" }.mapNotNull { t -> val x = l.x(t.lon); val z = l.z(t.lat); f.degrees(x, z, l.height(x, z), feed.minute.toDouble())?.let { t.shown to it } }.sortedByDescending { it.second }.takeIf { it.size > 2 } }
    val white = snow.filter { max(it.snow, it.ice) >= 10 }.sortedByDescending { max(it.snow, it.ice) }.take(2)
    val title = if (!feed.here) "雨" else if (wet) "雨" else if (white.isNotEmpty()) "哪裡會下雪" else "臺灣"
    val text = if (wet || !feed.here) rain?.sentence()?.let { trd(it) } ?: trd("全球的雨") else if (white.isNotEmpty()) white.joinToString("\n") { trd(it.peak.label) + " " + max(it.snow, it.ice) + "%" } else towns?.let { say("最熱{a} {x}°", "a" to it.first().first, "x" to Temp.of(it.first().second.toDouble())) + "\n" + say("最冷{b} {y}°", "b" to it.last().first, "y" to Temp.of(it.last().second.toDouble())) } ?: trd("全臺此刻的溫度、雨和風")
    val way = if (!feed.here) "melt:RAIN:globe" else if (wet) "melt:RAIN:isle" else if (white.isNotEmpty()) "melt:ISLE:temp:t-snow" else "melt:ISLE:temp"
    ThinnAtmospherePanel(Modifier.iosJellyPress().testTag("home-isle"), accent = if (wet) Color(0xFF6FB4FF) else Color(0xFF94D9C6)) { val deep = if (dark) Color(0xFF061512) else Color(0xFFF2F8F5)
        Box(Modifier.fillMaxWidth().height(212.dp).onSizeChanged { box = it }.clickable(role = Role.Button) { open(way) }.drawBehind { drawRect(Brush.radialGradient(listOf(deep.copy(alpha = if (dark) .5f else .42f), Color.Transparent), Offset(size.width * .72f, size.height * .5f), size.width * .6f)) }) {
            Crossfade(picture, Modifier.matchParentSize(), tween(520), label = "isle") { b -> if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds) }
            Column(Modifier.align(Alignment.BottomStart).padding(18.dp).widthIn(max = 230.dp)) { Text(title, color = ink, fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
                AnimatedContent(text, transitionSpec = { fadeIn(tween(240, 60)) togetherWith fadeOut(tween(140)) }, label = "isle-text") { Text(it, Modifier.padding(top = 3.dp), color = soft, fontSize = 15.sp, lineHeight = 22.sp) } }
            Icon(Icons.Rounded.ChevronRight, null, Modifier.align(Alignment.TopEnd).padding(14.dp).size(22.dp), tint = soft) } }
}

/** One still picture of [pic], see-through, the island to the right of the words. */
private fun still(p: MeltPoints, feed: MeltFeed, pic: Pic, dark: Boolean, box: IntSize, density: Float): ImageBitmap { val k = min(1f, 760f / box.width); val w = (box.width * k).roundToInt(); val h = (box.height * k).roundToInt(); val s = MeltScene(p.land); val m = Moment(); val now = feed.minute.toDouble(); val n = when (pic) { Pic.ISLE -> 2; else -> 1 }
    s.field = feed.field; s.film = feed.film; s.light = feed.light; s.world = feed.world; s.lat = feed.lat; s.lon = feed.lon; s.youX = p.land.x(feed.lon); s.youZ = p.land.z(feed.lat)
    s.place.apply { pos = n.toFloat(); wide = box.width / density; high = box.height / density; top = 0f; stage = high; foot = 0f; this.dark = if (dark) 1f else 0f; still = true; for (i in 0..4) time[i] = now; if (pic == Pic.RAINISLE) feed.film?.times?.lastOrNull()?.let { time[1] = it.toDouble() } }
    s.looks[n].apply { show(pic, true); if (pic == Pic.ISLE) lGo[0] = 1f else lGo[1] = 1f; fieldGo = if (pic == Pic.ISLE) 1f else 0f; thick = .85f; thickGo = .85f; zoom = if (pic == Pic.GLOBE) 1.05f else .99f; held = true; settle() }
    s.time = 7f; s.step(1 / 60f, w, h, m); for (q in listOf(m.a, m.b)) { q.sh[0] += if (pic == Pic.GLOBE) .42f else .36f; if (pic != Pic.GLOBE) q.sh[1] += .05f }
    val b = MeltFlat(p).picture(s, m, w, h, 1); return b.asImageBitmap().also { it.prepareToDraw() } }

/** The companion under the temperature: the very one the person shaped, and what it thinks of the day. It stirs once when the page is come back to. */
@Composable internal fun HomeBuddy(weather: WeatherSnapshot, warned: Boolean, on: Boolean, ink: Color, fill: Color, open: () -> Unit) { val c = LocalContext.current; val still = rememberAppleReduceMotion()
    class Words(val line: String, val kind: Q3Resources.Kind)
    val words = remember(weather, warned, on) { val w = BuddyMood.Weather(weather.condition, weather.temperatureC, alarm = warned); Words(BuddyMood.line(BuddyMood.face(BuddyMood.now(c), w), w, (System.currentTimeMillis() / 10_800_000L).toInt()), kindOf(weather)) }
    val clip by androidx.compose.runtime.produceState<BuddyFrames.Clip?>(null, words.kind) { value = withContext(Dispatchers.IO) { BuddyFrames.get(c, words.kind, null) } }
    val frame = remember { Animatable(0f) }; LaunchedEffect(on, clip) { if (on && clip != null && !still) { delay(900); frame.snapTo(0f); frame.animateTo(1f, tween(3_400, easing = LinearEasing)); frame.snapTo(0f) } }
    val shape = CircleShape
    Row(Modifier.iosJellyPress().clip(shape).background(fill).border(.75.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .34f), Color.White.copy(alpha = .08f))), shape).clickable(role = Role.Button, onClickLabel = trd("我的 Q 版夥伴"), onClick = open).padding(start = 8.dp, end = 18.dp, top = 6.dp, bottom = 6.dp).testTag("home-buddy"), verticalAlignment = Alignment.CenterVertically) {
        val now = clip; if (now != null) { val list = remember(now) { now.frames.map { it.asImageBitmap() } }; Canvas(Modifier.size(44.dp)) { val b = list[(frame.value * list.size).toInt().coerceIn(0, list.lastIndex)]; val k = min(size.width / b.width, size.height / b.height); val w = (b.width * k).roundToInt(); val h = (b.height * k).roundToInt(); drawImage(b, dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - w) / 2).roundToInt(), (size.height - h).roundToInt()), dstSize = IntSize(w, h), filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium) } }
        else { val form = remember { BuddyGame.peek(c).look.form }; val id = Q3Resources.of(form.drawn(words.kind), if (ink.luminance() > .5f) Q3Resources.Palette.DARK else Q3Resources.Palette.LIGHT).still; val b = remember(id) { runCatching { val d = c.getDrawable(id)!!; val b = android.graphics.Bitmap.createBitmap(132, 132, android.graphics.Bitmap.Config.ARGB_8888); d.setBounds(0, 0, 132, 132); d.draw(android.graphics.Canvas(b)); b.asImageBitmap() }.getOrNull() }; if (b != null) Image(b, null, Modifier.size(44.dp)) else Spacer(Modifier.size(44.dp)) }
        Text(words.line, Modifier.padding(start = 9.dp), color = ink, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, maxLines = 2) }
}
private fun kindOf(w: WeatherSnapshot): Q3Resources.Kind { val t = w.temperatureC; return when (w.condition) { WeatherCondition.CLEAR -> if (!w.isDay) Q3Resources.Kind.MOON else if (t >= 32) Q3Resources.Kind.SUN_HOT else Q3Resources.Kind.SUN; WeatherCondition.PARTLY_CLOUDY -> if (w.isDay) Q3Resources.Kind.PARTLY_DAY else Q3Resources.Kind.PARTLY_NIGHT; WeatherCondition.RAIN, WeatherCondition.FREEZING_RAIN, WeatherCondition.SLEET -> Q3Resources.Kind.RAIN; WeatherCondition.THUNDERSTORM, WeatherCondition.HAIL -> Q3Resources.Kind.STORM; WeatherCondition.SNOW -> Q3Resources.Kind.SNOW; WeatherCondition.FOG, WeatherCondition.HAZE, WeatherCondition.DUST, WeatherCondition.DUST_STORM -> Q3Resources.Kind.FOG; else -> if (t <= 12) Q3Resources.Kind.CLOUD_COLD else Q3Resources.Kind.CLOUD } }
