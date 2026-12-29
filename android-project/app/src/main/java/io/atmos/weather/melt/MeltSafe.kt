package io.atmos.weather.melt

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backpack
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Cyclone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MapsHomeWork
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.alerts.LiveNotices
import io.atmos.weather.comfort.RainGauges
import io.atmos.weather.earthquake.CwaEarthquakeParser
import io.atmos.weather.earthquake.EarthquakeReport
import io.atmos.weather.earthquake.SeismicDisplayFormat
import io.atmos.weather.earthquake.SeismicIntensityColors
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.life.DisasterKit
import io.atmos.weather.life.LifeSources
import io.atmos.weather.life.LifeStore
import io.atmos.weather.life.NcdrFeed
import io.atmos.weather.life.Reservoirs
import io.atmos.weather.life.Shelters
import io.atmos.weather.life.WaterLook
import io.atmos.weather.life.WorkSchoolClosure
import io.atmos.weather.typhoon.StormTimeline
import io.atmos.weather.typhoon.TaiwanStormRelevance
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.say
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import io.atmos.weather.ui.AppText as Text

/** What an earthquake was at one's own place: the nearest station's reading, else the county's. */
internal object Shaken {
    const val S = 3.5; const val P = 6.0
    fun here(q: EarthquakeReport, lat: Double, lon: Double, county: String?): String? { val s = q.stations.filter { it.latitude != null && it.longitude != null }.minByOrNull { RainGauges.distanceKm(lat, lon, it.latitude!!, it.longitude!!) }; if (s != null && RainGauges.distanceKm(lat, lon, s.latitude!!, s.longitude!!) < 14) return s.intensity.removeSuffix("級"); return county?.let { q.countyIntensity[it.replace('台', '臺')] } ?: s?.intensity?.removeSuffix("級")?.takeIf { RainGauges.distanceKm(lat, lon, s.latitude!!, s.longitude!!) < 40 } }
    /** The strongest reading of each county, where it was read. */
    fun marks(q: EarthquakeReport) = q.stations.filter { it.latitude != null && it.longitude != null }.groupBy { it.county }.mapNotNull { (_, l) -> l.maxByOrNull { CwaEarthquakeParser.intensityRank(it.intensity) } }.sortedByDescending { CwaEarthquakeParser.intensityRank(it.intensity) }
    fun power(m: Double) = ((m - 2.6) / 2.7).toFloat().coerceIn(.4f, 1.3f)
    /** When the slower, stronger waves reach a place [km] away from what happened [deep] kilometres down. */ fun arrives(km: Double, deep: Double) = (hypot(km, deep) / S).toFloat()
}

/** How a storm passes one's own place. */
internal class Passing(val way: StormWay, lat: Double, lon: Double) { val from = way.times.first().toDouble(); val to = max(way.times.last().toDouble(), from + 3600); val km = FloatArray(97); val nearest: Int; private val eye = FloatArray(5)
    init { for (i in 0..96) { way.at(from + (to - from) * i / 96, eye); km[i] = RainGauges.distanceKm(lat, lon, eye[0].toDouble(), eye[1].toDouble()).toFloat() }; nearest = km.indices.minBy { km[it] } }
    fun time(i: Int) = from + (to - from) * i / 96; fun at(u: Float): Float { val x = (u.coerceIn(0f, 1f) * 96).coerceAtMost(95.999f); val i = x.toInt(); return km[i] + (km[i + 1] - km[i]) * (x - i) } }

private fun tint(k: LiveNotices.Kind) = when (k) { LiveNotices.Kind.RAIN -> MeltTone.blue; LiveNotices.Kind.STORM -> MeltTone.violet; LiveNotices.Kind.WIND -> MeltTone.teal; LiveNotices.Kind.COLD -> Color(0xFF3E7FD6); LiveNotices.Kind.HEAT -> MeltTone.orange; LiveNotices.Kind.TYPHOON -> MeltTone.red; LiveNotices.Kind.CLOSURE -> MeltTone.amber; else -> MeltTone.orange }

/** What the authorities say right now, once for the whole app: the red card on the home page and the page 平安 read the same list. */
@androidx.compose.runtime.Stable internal class MeltNews { var all by mutableStateOf<List<LiveNotices.Notice>>(emptyList()); var at by mutableStateOf(Instant.now()); var known by mutableStateOf(false)
    /** Warnings, not the rain that is on its way and not what the forecast alone makes of the day. */ val warnings get() = all.filter { it.id != "rain" && !it.id.startsWith("wave") && LiveNotices.official(it) && !it.over(at) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SafePage(control: MeltControl, feed: MeltFeed, frame: MeltPageFrame, zone: String?, news: MeltNews, acts: MeltActs) {
    val ui = LocalMeltUi.current ?: return; val c = LocalContext.current; val haptics = LocalHapticEngine.current; val clock = remember(zone) { Clock(zone) }; val seg = control.show(Subject.SAFE); val now = feed.now; val soft = meltSoft; val ink = meltInk; val county = remember(feed.place) { LifeSources.county(feed.place.name) }; val warnings = news.warnings
    val quake = feed.quakes.firstOrNull { it.id == control.quake } ?: feed.quakes.firstOrNull(); val here = quake?.let { Shaken.here(it, feed.lat, feed.lon, county) }; val fresh = feed.quakes.firstOrNull()?.takeIf { now - it.origin.epochSecond < 1800 }
    val tracks = remember(feed.storms) { feed.storms.filter { it.fixes.size > 1 } }; val storm = tracks.firstOrNull { it.stormId == control.storm } ?: tracks.firstOrNull { TaiwanStormRelevance.isMovingTowardTaiwan(it) } ?: tracks.firstOrNull(); val pass = remember(storm?.signature, feed.place) { storm?.let { Passing(StormWay.of(it), feed.lat, feed.lon) } }
    /** A wave let go by hand, where the finger was. */ var thrown by remember(feed.place) { mutableStateOf<FloatArray?>(null) }; val land = ui.points.land; val youX = land.x(feed.lon); val youZ = land.z(feed.lat); val source = thrown ?: quake?.takeIf { it.latitude != null && it.longitude != null }?.let { floatArrayOf(land.x(it.longitude!!), land.z(it.latitude!!)) }; val deep = if (thrown != null) 10.0 else quake?.depthKm ?: 10.0
    val km = if (thrown != null) hypot(thrown!![0] - youX, thrown!![1] - youZ).toDouble() else quake?.takeIf { it.latitude != null && it.longitude != null }?.let { RainGauges.distanceKm(feed.lat, feed.lon, it.latitude!!, it.longitude!!) }; val hit = km?.let { Shaken.arrives(it, deep) }; val first = km?.let { (hypot(it, deep) / Shaken.P).toFloat() }
    val length = 60f; val shake = remember(quake?.id, thrown) { Bar(0f, .1f, once = true, clicks = 12) { u -> (u * length).toDouble() } }; val track = remember(pass) { pass?.let { p -> Bar(((now - p.from) / (p.to - p.from)).toFloat().coerceIn(0f, 1f), .09f, clicks = max(6, ((p.to - p.from) / 10800).roundToInt())) { u -> p.from + (p.to - p.from) * u } } }; val calm = remember(feed.minute / 600) { val t = now; Bar(0f, .07f, clicks = 24) { u -> t + 86400.0 * u } }
    val bar = when (seg) { "quake" -> if (source != null) shake else null; "storm" -> track; else -> if (warnings.isNotEmpty()) calm else null }
    LaunchedEffect(seg) { ui.post { looks[3].show(when (seg) { "quake" -> Pic.QUAKE; "storm" -> Pic.STORM; else -> Pic.CALM }, looks[3].pic == null) } }
    LaunchedEffect(seg, source?.get(0), source?.get(1), quake?.id) { val s = source; val w = if (seg == "quake" && s != null) floatArrayOf(s[0], s[1], if (thrown != null) 1f else Shaken.power(quake?.magnitude ?: 5.0)) else null; ui.post { wave = w } }
    LaunchedEffect(pass) { val w = pass?.way; ui.post { this.storm = w } }
    // It runs from the start as soon as one looks at it, and again for every new one.
    LaunchedEffect(shake, seg, control.replay, control.subject) { if (seg == "quake" && control.subject == Subject.SAFE && source != null) { kotlinx.coroutines.delay(if (control.goal != null) 900 else 260); shake.jump(0f); if (!shake.playing) shake.play() } }
    LaunchedEffect(shake, hit) { val t = hit ?: return@LaunchedEffect; if (t >= length) return@LaunchedEffect; while (true) { snapshotFlow { shake.now * length >= t }.first { !it }; snapshotFlow { shake.now * length >= t }.first { it }; if (control.subject == Subject.SAFE && control.show(Subject.SAFE) == "quake") haptics?.play(HapticEngine.Event.THUNDER) } }
    LaunchedEffect(pass) { val p = pass ?: return@LaunchedEffect; val most = max(300f, p.km.max()); ui.curves.getValue(Subject.SAFE).to(FloatArray(33) { (1f - p.at(it / 32f) / most).coerceIn(.04f, 1f) }) }
    LaunchedEffect(quake?.id, thrown, seg, feed.place, storm?.signature) { val l = ui.points.land; fun up(x: Float, z: Float) = l.height(x, z) * 3.4f
        val list = ArrayList<Tag>(); for (p in listOf(Pic.QUAKE, Pic.STORM)) if (feed.here || p == Pic.STORM) list += Tag(p, youX, up(youX, youZ), youZ, 1) { feed.spot }
        val q = quake; if (thrown == null && q != null && source != null) { list += Tag(Pic.QUAKE, source[0], up(source[0], source[1]), source[1], 0, MeltTone.red) { "震央" }; for (s in Shaken.marks(q)) { val x = l.x(s.longitude!!); val z = l.z(s.latitude!!); val g = s.intensity.removeSuffix("級"); list += Tag(Pic.QUAKE, x, up(x, z), z, 2, SeismicIntensityColors.color(g), after = Shaken.arrives(RainGauges.distanceKm(q.latitude!!, q.longitude!!, s.latitude!!, s.longitude!!), deep)) { SeismicDisplayFormat.symbol(g) } } }; ui.tags[Subject.SAFE] = list }
    fun DrawScope.shakes() { val s = hit ?: 60f; val p = first ?: 40f; val n = (size.width / 5.dp.toPx()).toInt().coerceIn(40, 160); val mid = size.height / 2; val power = if (thrown != null) .8f else (CwaEarthquakeParser.intensityRank(here ?: "2") / 7f).coerceIn(.18f, 1f); val col = if (thrown != null) MeltTone.orange else here?.let { SeismicIntensityColors.color(it) } ?: MeltTone.orange; val u = shake.now
        for (i in 0 until n) { val t = i / (n - 1f) * length; val a = .03f + (if (t > p) .2f * exp(-(t - p) / 13f) else 0f) + (if (t > s) exp(-(t - s) / 10f) else 0f); val v = (abs(sin(i * 2.399f)) * .55f + .45f) * a * power; val h = max(1.5.dp.toPx(), v * mid * .96f); val x = i / (n - 1f) * size.width; val past = i / (n - 1f) <= u; drawLine(if (t > s) col else if (t > p) MeltTone.amber else soft, Offset(x, mid - h), Offset(x, mid + h), 2.5.dp.toPx(), StrokeCap.Round, alpha = if (past) 1f else .32f) } }
    val path = remember { Path() }; val under = remember { Path() }
    fun DrawScope.warns() { val row = min(18.dp.toPx(), size.height / max(1, min(3, warnings.size))); warnings.take(3).forEachIndexed { i, n -> val a = ((n.startsAt.epochSecond - now) / 86400.0).toFloat().coerceIn(0f, 1f) * size.width; val b = ((n.endsAt?.epochSecond ?: Long.MAX_VALUE).let { if (it == Long.MAX_VALUE) 1.0 else (it - now) / 86400.0 }).toFloat().coerceIn(0f, 1f) * size.width; val y = size.height - row * (min(3, warnings.size) - i); drawRoundRect(tint(n.kind), Offset(a, y + 3), Size(max(8.dp.toPx(), b - a), row - 5.dp.toPx()), CornerRadius(row / 2), alpha = .85f) } }
    fun kilometres(v: Float) = say("{n} 公里", "n" to if (v < 100) v.roundToInt() else (v / 10).roundToInt() * 10)
    val tell = when (seg) {
        "quake" -> if (thrown != null) MeltTell({ "你放的震波" }, { kilometres(km?.toFloat() ?: 0f) }, { hit?.let { say("大約 {n} 秒後搖到你那裡", "n" to it.roundToInt()) }.orEmpty() }, words = true) else if (quake == null) MeltTell({ "" }, { "—" }, { "" }) else MeltTell({ clock.moment(quake.origin.epochSecond.toDouble(), now) }, { here?.let { say("這裡 {n}", "n" to degree(it)) } ?: say("規模 {n}", "n" to "%.1f".format(java.util.Locale.ROOT, quake.magnitude)) }, { quake.shortLocation }, words = true)
        "storm" -> if (pass == null || track == null) MeltTell({ "" }, { "沒有颱風" }, { "" }, words = true) else MeltTell({ clock.moment(track.time(track.now), now) }, { say("離這裡 {n}", "n" to kilometres(pass.at(track.now))) }, { storm?.name.orEmpty() }, words = true)
        else -> MeltTell({ if (warnings.isEmpty()) trd("現在") else clock.moment(calm.time(calm.now), now) }, { if (!news.known && warnings.isEmpty()) "—" else if (warnings.isEmpty()) "平安" else say("{n} 個警報", "n" to warnings.size) }, { trd(feed.name) }, words = true) }
    val sentence = when (seg) {
        "quake" -> if (thrown != null) "點島上任何地方，看震波怎麼走" else if (quake == null) if (feed.quakesKnown) "地震報告暫時拿不到" else "正在取得地震報告" else quakeSay(quake, here, now)
        "storm" -> if (pass == null) if (feed.stormsKnown) "西北太平洋現在沒有颱風" else "正在取得颱風路徑" else stormSay(pass, clock, now, feed.name)
        else -> when { !news.known && warnings.isEmpty() -> "正在看有沒有警報"; warnings.isEmpty() && fresh != null -> "搖過了，現在沒有新的警報"; warnings.isEmpty() -> "現在沒有任何警報"; warnings.size == 1 -> warnings[0].title; else -> say("{a}，還有 {n} 個", "a" to trd(warnings[0].title), "n" to warnings.size - 1) } }
    MeltPage(Subject.SAFE, control, frame, tell, if (feed.here) listOf("calm" to "現在", "quake" to "地震", "storm" to "颱風") else listOf("calm" to "現在", "storm" to "颱風"), sentence, bar,
        { u -> when (seg) { "quake" -> say("第 {n} 秒", "n" to (u * length).roundToInt()); "storm" -> track?.let { clock.moment(it.time(u), now) }.orEmpty(); else -> clock.moment(calm.time(u), now) } },
        when (seg) { "quake" -> listOfNotNull(0f to "開始搖", hit?.takeIf { it < length * .94f }?.let { it / length to "搖到這裡" }, 1f to say("{n} 秒", "n" to length.toInt())); "storm" -> pass?.let { p -> listOf(0f to clock.name(p.from, now), p.nearest / 96f to "最靠近", 1f to clock.name(p.to, now)) }.orEmpty(); else -> listOf(0f to "現在", .5f to clock.moment(now + 43200, now), 1f to clock.moment(now + 86400, now)) },
        { when (seg) { "quake" -> shakes(); "storm" -> { val c0 = ui.curves.getValue(Subject.SAFE); curve(c0, path, under, 0f) { v -> androidx.compose.ui.graphics.lerp(MeltTone.teal, MeltTone.red, ((v - .45f) / .45f).coerceIn(0f, 1f)) } }; else -> warns() } },
        tap = if (seg == "quake") { g -> if (g != null) { thrown = floatArrayOf(g[0], g[1]); haptics?.play(HapticEngine.Event.SNAP); true } else if (thrown != null) { thrown = null; true } else false } else null) {
        if (warnings.isNotEmpty()) MeltCard("s-now", tint = tint(warnings[0].kind)) { CardTitle("現在的警報"); warnings.forEachIndexed { i, n -> MeltRow(if (n.kind == LiveNotices.Kind.TYPHOON) Icons.Rounded.Cyclone else if (n.kind == LiveNotices.Kind.CLOSURE) Icons.Rounded.School else Icons.Rounded.Warning, tint(n.kind), n.title, n.sentence, onClick = { acts.open(if (n.kind == LiveNotices.Kind.TYPHOON) "typhoon" else if (n.kind == LiveNotices.Kind.CLOSURE) "life:closure" else "alerts:" + (n.hazardTitle ?: n.title)) }, last = i == warnings.lastIndex) } }
        val shaken = fresh != null && CwaEarthquakeParser.intensityRank(Shaken.here(fresh, feed.lat, feed.lon, county) ?: "0") >= 3
        if (shaken) SafeSelf(feed, acts, shaken = true)
        if (feed.here) MeltCard("s-quake", tint = if (shaken) MeltTone.red else null) { CardTitle("地震", action = { acts.open("monitor") }, trailing = "即時監測"); if (quake != null && seg == "quake" && thrown == null) { TileGrid { MeltTile("規模", "%.1f".format(java.util.Locale.ROOT, quake.magnitude), null); MeltTile("深度", quake.depthKm?.let { say("{n} 公里", "n" to it.roundToInt()) } ?: "—", null); MeltTile("最大", quake.maxIntensity?.let { degree(it) } ?: "—", null) }; Spacer(Modifier.height(6.dp)) }
            val list = feed.quakes.take(4); list.forEachIndexed { i, q -> val h = Shaken.here(q, feed.lat, feed.lon, county); QuakeRow(q, clock.moment(q.origin.epochSecond.toDouble(), now), h, seg == "quake" && thrown == null && q.id == quake?.id, i == list.lastIndex) { haptics?.play(HapticEngine.Event.SELECT); thrown = null; control.quake = q.id; control.pick(Subject.SAFE, "quake"); control.replay++ } }
            FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) { MeltPill("放一道震波", Icons.Rounded.Sensors, on = thrown != null) { haptics?.play(HapticEngine.Event.SNAP); control.pick(Subject.SAFE, "quake"); thrown = if (thrown == null) floatArrayOf(land.x(121.62), land.z(23.95)) else null }; MeltPill("腳底下", Icons.Rounded.Layers) { acts.open("life:isle-deep") }; MeltPill("警報設定", Icons.Rounded.Tune) { acts.open("push") } } }
        else MeltCard("s-quake") { CardTitle("地震", action = { acts.open("monitor") }); Text("看這一帶最近的地震", color = soft, fontSize = 15.sp) }
        MeltCard("s-storm", tint = if (storm != null && pass != null && pass.km[pass.nearest] < 500) MeltTone.red else null) { CardTitle("颱風", action = { acts.open("typhoon") }, trailing = if (storm != null) "完整路徑" else if (feed.stormsKnown) "現在沒有" else null)
            if (tracks.size > 1) FlowRow(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) { tracks.forEach { t -> MeltPill(t.name, on = t === storm && seg == "storm") { haptics?.play(HapticEngine.Event.SELECT); control.storm = t.stormId; control.pick(Subject.SAFE, "storm") } } }
            // The office's own chance that the storm's strong winds pass over this place; only a real area of its map gives a number.
            val circle by androidx.compose.runtime.produceState<String?>(null, storm?.name, feed.lat, feed.lon) { value = null; if (feed.here && storm != null) while (true) { value = calmly { io.atmos.weather.typhoon.CwaWindProbability.read()?.at(feed.lon, feed.lat, feed.place.name) }; kotlinx.coroutines.delay(io.atmos.weather.data.DataPace.WEATHER * 60_000L) } }
            if (pass != null && storm != null) TileGrid { val i = pass.nearest; val wind = storm.fixes.mapNotNull { it.gustMs ?: it.windMs }.maxOrNull(); MeltTile("離這裡", kilometres(pass.at(((now - pass.from) / (pass.to - pass.from)).toFloat())), null, onClick = { control.pick(Subject.SAFE, "storm") }); MeltTile("最靠近", kilometres(pass.km[i]), clock.moment(pass.time(i), now)); if (wind != null) MeltTile("最大陣風", say("{n} 級", "n" to (io.atmos.weather.insights.WeatherInsightMath.beaufort(wind * 3.6) ?: 0)), null) ; circle?.let { MeltTile("七級風圈", it, "通過機率") } } }
        SafeList(feed, county, warnings, acts); if (!shaken) SafeSelf(feed, acts, shaken = false)
        TellCard(Subject.SAFE, acts.open) { MeltRow(Icons.Rounded.Sensors, MeltTone.red, "地震速報", onClick = { acts.open("push") }); MeltRow(Icons.Rounded.Warning, MeltTone.orange, "豪大雨、強風和颱風", onClick = { acts.open("briefing") }) }
        Text("颱風和警報：中央氣象署。地震：中央氣象署震後報告，震波的速度是大約的。停班停課：人事行政總處。", Modifier.padding(horizontal = 8.dp), color = soft, fontSize = 14.sp, lineHeight = 20.sp) }
}

private fun quakeSay(q: EarthquakeReport, here: String?, now: Double): String { val ago = ((now - q.origin.epochSecond) / 60).toInt(); return when { here != null && ago < 60 -> say("這裡搖了 {n}，已經停了", "n" to degree(here)); here != null -> say("規模 {m}，這裡搖了 {n}", "m" to "%.1f".format(java.util.Locale.ROOT, q.magnitude), "n" to degree(here)); else -> say("規模 {m}，這裡沒有搖到", "m" to "%.1f".format(java.util.Locale.ROOT, q.magnitude)) } }
private fun stormSay(p: Passing, clock: Clock, now: Double, place: String): String { val i = p.nearest; val km = (p.km[i] / 10).roundToInt() * 10; return if (p.time(i) < now - 3600) say("正在遠離，最近時離這裡 {n} 公里", "n" to km) else if (p.km[i] > 900) say("不會靠近，最近也有 {n} 公里", "n" to km) else say("{t} 最靠近，離這裡 {n} 公里", "t" to clock.moment(p.time(i), now), "n" to km) }

@Composable private fun QuakeRow(q: EarthquakeReport, time: String, here: String?, on: Boolean, last: Boolean, tap: () -> Unit) { val accent = androidx.compose.material3.MaterialTheme.colorScheme.primary; val line = meltInk.copy(alpha = .08f); val k = androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.spring(.8f, 420f), label = "quake")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).drawBehind { drawRect(accent.copy(alpha = .12f * k.value)); if (!last) drawLine(line, Offset(56.dp.toPx(), size.height), Offset(size.width, size.height), .75.dp.toPx()) }.clickable(onClick = tap).padding(horizontal = 6.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { io.atmos.weather.earthquake.SeismicIntensityTile(q.maxIntensity, 38.dp); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(q.shortLocation, color = meltInk, fontSize = 16.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis); Text(time, color = meltSoft, fontSize = 14.sp) }; Column(horizontalAlignment = Alignment.End) { Text("%.1f".format(java.util.Locale.ROOT, q.magnitude), color = meltInk, fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold); if (here != null) Text(say("這裡 {n}", "n" to degree(here)), color = meltSoft, fontSize = 14.sp) } } }
/** Schools and offices, water, and the official papers. Each line says how it stands; a tap opens all of it. */
@Composable private fun SafeList(feed: MeltFeed, county: String?, warnings: List<LiveNotices.Notice>, acts: MeltActs) { val c = LocalContext.current
    val closed by produceState<WorkSchoolClosure.Status?>(null, county, feed.minute / 300) { value = withContext(Dispatchers.IO) { runCatching { WorkSchoolClosure.statuses(LifeSources.alerts(c)).firstOrNull { it.county == county } }.getOrNull() } }
    val wet by produceState<List<NcdrFeed.Alert>?>(null, county, feed.minute / 300) { value = withContext(Dispatchers.IO) { runCatching { val n = Instant.now(); LifeSources.alerts(c).filter { it.activeAt(n) && it.category in WaterLook.categories && NcdrFeed.mentions(it, county) } }.getOrNull() } }
    val tanks by produceState<List<Reservoirs.Level>?>(null) { value = withContext(Dispatchers.IO) { runCatching { LifeSources.reservoirs(c) }.getOrNull() } }
    if (!feed.here) { MeltCard("s-list") { MeltRow(Icons.Rounded.Warning, MeltTone.orange, "天氣提醒與通知", onClick = { acts.open("briefing") }, last = true) }; return }
    val dry = tanks?.count { it.percent < 40 } ?: 0; val official = warnings.count { it.kind != LiveNotices.Kind.CLOSURE }
    MeltCard("s-list") { MeltRow(Icons.Rounded.Warning, MeltTone.orange, "警特報", value = if (official > 0) say("{n} 個", "n" to official) else "沒有", valueTint = if (official > 0) MeltTone.red else MeltTone.green, onClick = { acts.open("alerts") })
        MeltRow(Icons.Rounded.School, MeltTone.amber, "停班停課", county, closed?.let { if (it.closed) "停班停課" else if (it.updated != null) "照常" else "沒有公告" }, if (closed?.closed == true) MeltTone.red else MeltTone.green, { acts.open("life:closure") })
        MeltRow(Icons.Rounded.WaterDrop, MeltTone.blue, "水庫和水情", wet?.firstOrNull()?.let { trd(it.category) } ?: if (dry > 0) say("{n} 座水庫低於四成", "n" to dry) else null, wet?.let { if (it.isNotEmpty()) "留意" else "正常" }, if (wet?.isNotEmpty() == true) MeltTone.red else MeltTone.green, { acts.open("life:water") }, last = true) }
}

/** What one needs after it happened, or before. */
@Composable private fun SafeSelf(feed: MeltFeed, acts: MeltActs, shaken: Boolean) { val c = LocalContext.current; val turn by LifeStore.changes.collectAsState(); val kit = remember(turn) { LifeStore.kit(c) }; val old = remember(turn) { DisasterKit.expiring(kit, java.time.LocalDate.now()).size }
    val near by produceState<Shelters.Near?>(null, feed.place) { if (feed.here) value = withContext(Dispatchers.IO) { runCatching { Shelters.nearest(LifeSources.shelters(c), feed.lat, feed.lon, limit = 1).firstOrNull() }.getOrNull() } }
    val ok: @Composable (Boolean) -> Unit = { last -> MeltRow(Icons.Rounded.Favorite, Color(0xFFFF2D55), "報平安", "傳一句話給家人", onClick = { tellFamily(c) }, last = last) }
    MeltCard("s-self", tint = if (shaken) MeltTone.green else null) { if (shaken) ok(false); if (feed.here) MeltRow(Icons.Rounded.MapsHomeWork, MeltTone.green, "避難收容處所", near?.shelter?.name, near?.let { Shelters.distance(it.km) }, onClick = { acts.open("life:shelter") }); MeltRow(Icons.Rounded.Backpack, Color(0xFFA2845E), "防災包", if (old > 0) say("{n} 樣快過期", "n" to old) else null, "${kit.count { it.packed }} / ${kit.size}", if (old > 0) MeltTone.orange else null, { acts.open("life:kit") }); MeltRow(Icons.Rounded.BatterySaver, Color(0xFF34C759), "災難省電模式", onClick = { acts.open("life:disaster") }, last = shaken); if (!shaken) ok(true) }
}
/** 「3 級」, but 「5 弱」 stands by itself. */
internal fun degree(s: String): String { val g = s.removeSuffix("級").trim(); return if (g.lastOrNull()?.isDigit() == true) say("{n} 級", "n" to g) else trd(g) }
internal fun tellFamily(c: Context) { val s = trd("我平安，我這裡沒事。（thinn-khì 報平安）"); runCatching { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), trd("報平安")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
