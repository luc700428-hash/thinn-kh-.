package io.atmos.weather.isle

import io.atmos.weather.ui.appleFace
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.FxSound
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.ui.AppSystemBars
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.WorkspacePageDialog
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.Pressable
import io.atmos.weather.widgets.game.say
import io.atmos.weather.widgets.game.three.Engine3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Where the one who looks is; null outside Taiwan. */
class Here(val lat: Double, val lon: Double)
private fun here(w: WeatherSnapshot?): Here? = w?.city?.coordinate?.let { inside(it.latitude, it.longitude) }
private fun inside(lat: Double, lon: Double): Here? = Here(lat, lon).takeIf { lat in 21.8..25.4 && lon in 119.3..122.1 }

/** 光點臺灣: the whole island in 42,000 points of light, showing what is measured on it now. */
@Composable fun IslePage(w: WeatherSnapshot?, onClose: () -> Unit, start: Layer = Layer.TEMP, /** An earthquake to show under the ground instead of the last one. */ about: Quake? = null) {
    WorkspacePageDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false), adaptiveContentWidth = null, edgeToEdge = true) { AppSystemBars(true); io.atmos.weather.haptics.FxSounds()
        val c = LocalContext.current; val mine by produceState(here(w), w) { value = here(w) ?: withContext(Dispatchers.IO) { runCatching { io.atmos.weather.earthquake.SeismicUserLocation.current(c) }.getOrNull() }?.let { inside(it.lat, it.lon) } }; var again by remember { mutableIntStateOf(0) }; var asked by remember { mutableStateOf(false) }
        val now by produceState<Measured?>(null, again) { while (true) { IsleData.measured(c)?.let { value = it }; asked = true; delay(if (value == null) 45_000 else 300_000) } }
        val year by produceState(emptyList<Quake>()) { value = withContext(Dispatchers.IO) { IsleData.packed(c).filter { it.at > Instant.now().epochSecond - 365L * 86_400 } }; value = IsleData.year(c) }; val latest by produceState<Quake?>(null) { while (true) { IsleData.latest(c)?.let { n -> if (value.let { o -> o == null || o.at != n.at || o.size != n.size || o.depth != n.depth }) value = n }; delay(60_000) } }; val live = rememberLive()
        val peaks by produceState(emptyList<io.atmos.weather.snow.PeakSnow>()) { while (true) { io.atmos.weather.snow.SnowPeaks.read().let { if (it.isNotEmpty()) value = it }; delay(600_000) } }
        IsleContent(now, asked && now == null, year, latest, mine, start, onClose, peaks, live, about) { asked = false; again++ } }
}

/** The warning that is out now, as an earthquake on the island; null when none is. */
@Composable private fun rememberLive(): Quake? { val d by io.atmos.weather.earthquake.ExpTechSeismicService.live.collectAsState(); val i = d.incident; val now by produceState<Quake?>(null, i?.id, i?.serial, i?.cancelled) { value = i?.let(::liveQuake); if (value != null) { delay((i!!.issuedAtMs + 120_000L - System.currentTimeMillis()).coerceIn(1000L, 135_000L)); value = null } }; return now }
internal fun liveQuake(i: io.atmos.weather.earthquake.EewIncident, now: Long = System.currentTimeMillis()): Quake? { val la = i.latitude; val lo = i.longitude; val d = i.depthKm; val m = i.magnitude; return if (la == null || lo == null || d == null || m == null || !io.atmos.weather.earthquake.ExpTechRealtimeParser.isFresh(i, now) || la !in 21.4..25.9 || lo !in 119.0..123.0) null else Quake(la, lo, d, m, (i.originAtMs ?: i.issuedAtMs) / 1000, i.epicenter) }

/** What the underground shows: the plates and faults, the earthquake pointed out, and where the ground is cut. */
private class Below(val ground: Underground, val all: Underground.Cloud, val quake: Quake?, val live: Boolean, val cut: Cut?)
private class Label(val name: String, val value: String, val x: Float, val y: Float, val z: Float, val right: Boolean, val mine: Boolean = false)
private class PlaceOf(val name: String, val lat: Double, val lon: Double, val right: Boolean, val also: List<String> = emptyList())
private val PLACES = listOf(PlaceOf("臺北", 25.04, 121.51, false), PlaceOf("宜蘭", 24.76, 121.76, true), PlaceOf("花蓮", 23.98, 121.61, true), PlaceOf("玉山", 23.49, 120.96, false), PlaceOf("臺中", 24.15, 120.68, false), PlaceOf("高雄", 22.63, 120.30, false), PlaceOf("恆春", 22.00, 120.75, true))
private val BlueInk = Color(0xFFC9D2DC); private val Gold = Color(0xFFFFE0A3)
internal fun windFrom(d: Int): String = listOf("北", "東北", "東", "東南", "南", "西南", "西", "西北")[Math.floorMod((d / 45.0).roundToInt(), 8)]

private val NIGHT = { s: Size -> Brush.radialGradient(listOf(Color(0xFF06131F), Color(0xFF02070C), Color.Black), Offset(s.width / 2, s.height * .40f), s.maxDimension * .52f) }
/** What stands on the picture and under it for one layer. */
private class Tale(val head: String, val text: String, val source: String, val labels: List<Label>)
private fun km(aLat: Double, aLon: Double, bLat: Double, bLon: Double) = RainKm.of(aLat, aLon, bLat, bLon)
private object RainKm { fun of(a: Double, b: Double, c: Double, d: Double) = io.atmos.weather.comfort.RainGauges.distanceKm(a, b, c, d) }
private fun degrees(c: Double) = "${io.atmos.weather.ui.Temp.of(c)}°"

private fun tell(l: Island, layer: Layer, m: Measured?, lost: Boolean, year: List<Quake>, latest: Quake?, home: Here?, peaks: List<io.atmos.weather.snow.PeakSnow>, picked: Here?, below: Below?): Tale { val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Asia/Taipei"))
    fun top(lat: Double, lon: Double): Triple<Float, Float, Float> { val x = l.x(lon); val z = l.z(lat); return Triple(x, l.height(x, z) * Island.EX + 1f, z) }
    fun near(lat: Double, lon: Double, within: Double, ok: (Spot) -> Boolean = { true }) = m?.spots?.filter(ok)?.minByOrNull { km(lat, lon, it.lat, it.lon) }?.takeIf { km(lat, lon, it.lat, it.lon) <= within }
    fun label(n: String, v: String, lat: Double, lon: Double, right: Boolean, mine: Boolean = false): Label { val (x, y, z) = top(lat, lon); return Label(n, v, x, y, z, right, mine) }
    fun places(v: (Spot) -> String, ok: (Spot) -> Boolean = { true }): List<Label> { val me = home?.let { h -> near(h.lat, h.lon, 15.0, ok)?.let { label("你在這裡", v(it), h.lat, h.lon, l.x(h.lon) > 63, true) } }; return PLACES.filter { p -> me == null || km(p.lat, p.lon, home.lat, home.lon) > 26 }.mapNotNull { p -> near(p.lat, p.lon, if (p.name == "玉山") 4.0 else 14.0) { ok(it) && (p.name == "玉山" || it.high < 400) }?.let { label(p.name, v(it), p.lat, p.lon, p.right) } } + listOfNotNull(me) }
    val wait = if (lost) "觀測資料暫時拿不到，點一下再試" else "正在取得觀測資料"; fun seenAt(t: Long) = if (t > 0) say("{time} 實測，中央氣象署", "time" to clock.format(Instant.ofEpochSecond(t))) else ""
    // What was measured nearest to the finger.
    if (picked != null && layer != Layer.WAVE && layer != Layer.DEEP && m != null) { val s = near(picked.lat, picked.lon, 25.0); val g = m.rain.minByOrNull { km(picked.lat, picked.lon, it.lat, it.lon) }?.takeIf { km(picked.lat, picked.lon, it.lat, it.lon) <= 15 }; if (s != null || g != null) return Tale(trd(s?.name ?: g!!.name), listOfNotNull(s?.let { say("氣溫 {t}°", "t" to io.atmos.weather.ui.Temp.of(it.temp)) }, g?.let { if (it.hour > 0) say("這一小時雨量 {mm} mm", "mm" to "%.1f".format(java.util.Locale.US, it.hour)) else trd("這一小時沒有下雨") }, s?.from?.let { say("{dir}風每秒 {v} 公尺", "dir" to trd(windFrom(it)), "v" to s.wind.roundToInt()) }).joinToString("\n"), seenAt(m.spotsAt), listOf(label(s?.name ?: g!!.name, s?.let { degrees(it.temp) } ?: "", picked.lat, picked.lon, l.x(picked.lon) < 40))) }
    return when (layer) {
        Layer.SNOW -> { val a = peaks.maxWithOrNull(compareBy({ it.snow }, { it.ice }, { it.peak.high })); val hour = DateTimeFormatter.ofPattern("M/d HH:mm").withZone(ZoneId.of("Asia/Taipei"))
            if (a == null) Tale("哪裡會下雪？", "正在取得高山預報", "", emptyList()) else { val yang = peaks.firstOrNull { it.peak == io.atmos.weather.snow.Peak.DATUN }; Tale("哪裡會下雪？", (if (a.snow <= 0) trd("未來 24 小時，這幾座山下雪的機會都很低。") else say("未來 24 小時最有機會的是{name}，{time} 左右。", "name" to trd(a.peak.label), "time" to (a.at?.let { hour.format(it) } ?: "")) ) + (if (yang != null) "\n" + (if (yang.ice > yang.snow && yang.ice >= 15) say("陽明山降雪 {n}%，下冰霰 {i}%，最低 {t}°。", "n" to yang.snow, "i" to yang.ice, "t" to io.atmos.weather.ui.Temp.of(yang.low)) else say("陽明山降雪 {n}%，最低 {t}°。", "n" to yang.snow, "t" to io.atmos.weather.ui.Temp.of(yang.low))) else ""), "推估，非氣象署預報", peaks.filter { it.peak != io.atmos.weather.snow.Peak.SIYUAN && it.peak != io.atmos.weather.snow.Peak.LALA || it.snow >= 30 && it.snow > a.snow - 10 }.map { label(it.peak.label, "${it.snow}%", it.peak.lat, it.peak.lon, it.peak == io.atmos.weather.snow.Peak.TAIPING || it.peak == io.atmos.weather.snow.Peak.HEHUAN || it.peak == io.atmos.weather.snow.Peak.YUSHAN) }) } }
        Layer.TEMP -> { val s = m?.spots.orEmpty().filter { l.height(l.x(it.lon), l.z(it.lat)) > 0f }; val a = s.maxByOrNull { it.temp }; val b = s.minByOrNull { it.temp }; if (a == null || b == null) Tale("同一座島，兩個季節。", wait, "", emptyList()) else { val x = io.atmos.weather.ui.Temp.of(a.temp); val y = io.atmos.weather.ui.Temp.of(b.temp); Tale(if (a.temp - b.temp >= 10) "同一座島，兩個季節。" else "同一座島，冷暖不同。", say("此刻{a} {x}°，{b} {y}°。同一刻，差了 {d} 度。", "a" to trd(a.name), "x" to x, "b" to trd(b.name), "y" to y, "d" to x - y), seenAt(m!!.spotsAt), places({ degrees(it.temp) })) } }
        Layer.RAIN -> { val g = m?.rain.orEmpty(); val wet = g.filter { it.hour >= .5 }.sortedByDescending { it.hour }; if (g.isEmpty()) Tale("雨下在哪，一眼就懂。", wait, "", emptyList()) else { val shown = ArrayList<Wet>(); for (q in wet) { if (shown.size >= 4) break; if (l.height(l.x(q.lon), l.z(q.lat)) > 0f && shown.all { km(it.lat, it.lon, q.lat, q.lon) > 34 }) shown += q }
            Tale("雨下在哪，一眼就懂。", if (wet.isEmpty()) say("這一小時，{all} 個雨量站都沒有量到雨。", "all" to g.size) else say("這一小時，{all} 個雨量站裡有 {n} 個量到雨，{name}最多。", "all" to g.size, "n" to wet.size, "name" to trd(wet[0].name)), seenAt(m!!.rainAt), shown.map { label(it.name, "%.1f mm".format(java.util.Locale.US, it.hour), it.lat, it.lon, l.x(it.lon) > 8) } + (if (home != null && shown.none { km(it.lat, it.lon, home.lat, home.lon) < 48 }) listOf(label("你在這裡", "", home.lat, home.lon, l.x(home.lon) > 63, true)) else emptyList())) } }
        Layer.WIND -> { val s = m?.spots.orEmpty().filter { it.from != null }; val a = s.maxByOrNull { it.wind }; if (a == null) Tale("風走過的路，看得見。", wait, "", emptyList()) else { val mine = home?.let { near(it.lat, it.lon, 15.0) { q -> q.from != null } }; Tale("風走過的路，看得見。", (if (mine != null) (if (mine.wind < .3) trd("你這裡幾乎沒有風。") else say("你這裡吹{dir}風，每秒 {v} 公尺。", "dir" to trd(windFrom(mine.from!!)), "v" to mine.wind.roundToInt().coerceAtLeast(1))) + "\n" else "") + say("風最大的是{name}，每秒 {v} 公尺。", "name" to trd(a.name), "v" to a.wind.roundToInt()), seenAt(m!!.spotsAt), places({ "${it.wind.roundToInt()} m/s" }) { it.from != null }) } }
        Layer.DEEP -> if (below != null) deepTale(l, below, year, home) else { val big = year.maxByOrNull { it.size }; val deep = year.maxOfOrNull { it.depth } ?: 0.0; Tale("腳底下，也一直在動。", if (year.isEmpty()) wait else say("過去一年，臺灣周圍規模 4 以上的地震有 {n} 次，最深的在地下 {d} 公里。", "n" to year.size, "d" to deep.roundToInt()), if (year.isEmpty()) "" else "地震紀錄，USGS", listOfNotNull(big?.let { Label(say("規模 {m}", "m" to "%.1f".format(java.util.Locale.US, it.size)), DateTimeFormatter.ofPattern("yyyy/M/d").withZone(ZoneId.of("Asia/Taipei")).format(Instant.ofEpochSecond(it.at)), l.x(it.lon), -it.depth.toFloat() * Island.DEEP, l.z(it.lat), l.x(it.lon) < 60) })) }
        Layer.WAVE -> Tale("", "", "情境示意，不是真的警報", listOfNotNull(label(if (home != null) "你在這裡" else "臺北", "", home?.lat ?: 25.04, home?.lon ?: 121.51, home != null && l.x(home.lon) > 63, true), latest?.let { val x = l.x(it.lon); val z = l.z(it.lat); Label(say("規模 {m}", "m" to "%.1f".format(java.util.Locale.US, it.size)), "", x, 1f, z, x < 70) }))
    } }

private val one = { v: Double -> "%.1f".format(java.util.Locale.US, v) }
/** The words of the underground: where the earthquake stands among plates and faults, or what lies under a chosen place. */
private fun deepTale(l: Island, b: Below, year: List<Quake>, home: Here?): Tale { val q = b.quake; val c = b.cut; val y = { d: Double -> -d.toFloat() * Island.DEEP }; val shown = q != null && (c == null || abs(c.off(l.x(q.lon), l.z(q.lat))) < 26f); val out = ArrayList<Label>()
    if (q != null && shown) { val x = l.x(q.lon); val z = l.z(q.lat); if (c != null) out += Label("震央", "", x, l.height(x, z) * Island.EX + 1f, z, true); out += Label(say("規模 {m}", "m" to one(q.size)), say("深 {d} km", "d" to q.depth.roundToInt()), x, y(q.depth), z, if (c == null) x < 40 else true) }
    if (c == null) { fun name(p: Plate, lat: Double, lon: Double, right: Boolean) { b.ground.slab(p).depth(lat, lon)?.let { out += Label(p.label, "", l.x(lon), y(it.toDouble()), l.z(lat), right) } }; name(Plate.SEA, 25.5, 122.1, false); name(Plate.EURASIA, 21.7, 121.3, true); val deep = year.maxOfOrNull { it.depth } ?: 0.0
        return Tale("腳底下，也一直在動。", (if (year.isEmpty()) "" else say("過去一年，臺灣周圍規模 4 以上的地震有 {n} 次，最深的在地下 {d} 公里。", "n" to year.size, "d" to deep.roundToInt()) + "\n") + trd("點一下地面，就從那裡切開。"), "板塊 USGS，斷層 GEM", out) }
    var d = 50f; while (d <= c.deep) { val u = c.middle - Underground.HALF + 1; out += Label("", "${d.toInt()} km", c.x(u), -d * Island.DEEP, c.z(u), true); d += 50f }
    val edge = Underground.HALF - 3; out += Label(if (c.ns) "南" else "西", "", c.x(c.middle - edge), -7f, c.z(c.middle - edge), true); out += Label(if (c.ns) "北" else "東", "", c.x(c.middle + edge), -7f, c.z(c.middle + edge), false)
    // Each plate's name inside it, where there is room for it.
    b.ground.slabs.forEach { s -> var u = c.middle + Underground.HALF - 12; var best: Pair<Float, Float>? = null; while (u > c.middle - Underground.HALF + 12) { s.depth(l.lat(c.z(u)), l.lon(c.x(u)))?.let { t -> val m = t + 24f; if (m < c.deep - 8 && (best == null || abs(m - c.deep * .62f) < abs(best!!.second - c.deep * .62f))) best = u to m }; u -= 4f }; best?.let { (at, m) -> out += Label(s.plate.label, "", c.x(at), -m * Island.DEEP, c.z(at), at < c.middle) } }
    val mid = if (q != null && shown) (if (c.ns) -l.z(q.lat) else l.x(q.lon)) else c.middle; val near = b.ground.crossed(l, c, 95f).filter { abs(it.second - mid) > 24f }; val picked = ArrayList<Pair<Fault, Float>>(); for (f in near) if (picked.size < 2 && picked.all { abs(it.second - f.second) > 60f }) picked += f
    for ((f, u) in picked) { val x = c.x(u); val z = c.z(u); out += Label(f.name, "", x, l.height(x, z) * Island.EX + 9f, z, u < c.middle) }
    if (q == null || !shown) { val lat = l.lat(c.z); val lon = l.lon(c.x); val s = b.ground.slabs.mapNotNull { a -> a.depth(lat, lon)?.let { a.plate to it } }.minByOrNull { it.second }; val f = near.firstOrNull { abs(it.second - c.middle) < 30f }?.first ?: b.ground.crossed(l, c, 30f).firstOrNull()?.first
        return Tale("從這裡切開", listOfNotNull(if (s != null) say("{plate}在這裡的地下約 {d} 公里。", "plate" to trd(s.first.label), "d" to s.second.roundToInt()) else trd("這裡的地底下，沒有往下隱沒的板塊。"), f?.let { say("最靠近的斷層是{name}。", "name" to trd(it.name)) }).joinToString("\n"), "推估，非官方判定", out) }
    val s = b.ground.standing(l, b.all, q); val where = when (s.kind) { Underground.Kind.FACE -> say("它在{plate}往下隱沒的接觸面附近。", "plate" to trd(s.plate!!.label)); Underground.Kind.INSIDE -> say("它在往下隱沒的{plate}裡面。", "plate" to trd(s.plate!!.label)); Underground.Kind.ABOVE -> say("它在{plate}上方的地殼裡。", "plate" to trd(s.plate!!.label)); Underground.Kind.SHALLOW -> trd("它在比較淺的地殼裡。"); Underground.Kind.DEEP -> trd("它在比較深的地方。") }
    val time = DateTimeFormatter.ofPattern("M/d HH:mm").withZone(ZoneId.of("Asia/Taipei")).format(Instant.ofEpochSecond(q.at))
    return Tale(if (b.live) trd("剛剛發生的地震") else say("規模 {m}，深 {d} 公里", "m" to one(q.size), "d" to q.depth.roundToInt()), listOf((if (q.place.isBlank()) "" else trd(q.place) + " · ") + time, where + (s.fault?.let { say("離{name}約 {n} 公里。", "name" to trd(it.name), "n" to s.away.roundToInt().coerceAtLeast(1)) } ?: "")).joinToString("\n"), if (b.live) "速報推估，以官方公布為準" else "推估，非官方判定", out) }

@Composable internal fun IsleContent(m: Measured?, lost: Boolean, year: List<Quake>, latest: Quake?, home: Here?, start: Layer, onClose: () -> Unit, peaks: List<io.atmos.weather.snow.PeakSnow> = emptyList(), live: Quake? = null, subject: Quake? = null, retry: () -> Unit = {}) {
    val c = LocalContext.current; val land by produceState<Island?>(null) { value = withContext(Dispatchers.IO) { IsleStage.land(c) } }; var layer by rememberSaveable { mutableStateOf(start) }; var about by remember { mutableStateOf(false) }
    // The island and the night behind it are what all the glass on this page bends.
    val scene = io.atmos.weather.ui.rememberThinnBackdrop(); CompositionLocalProvider(io.atmos.weather.ui.LocalThinnBackdrop provides scene) { Box(Modifier.fillMaxSize().background(Color.Black).testTag("isle")) {
        land?.let { l -> IsleBody(l, scene, m, lost, year, latest, home, peaks, live, subject, layer, { layer = it }, retry) }
        Row(Modifier.fillMaxWidth().statusBarsPadding().displayCutoutPadding().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Knob(Icons.Rounded.ChevronLeft, "返回", onClose); Text("光點臺灣", Modifier.weight(1f).padding(horizontal = 12.dp), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold); Knob(Icons.Rounded.Info, "資料來源") { about = true } }
        if (about) io.atmos.weather.ui.ThinnDialog({ about = false }) { Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF14181F)).verticalScroll(rememberScrollState()).padding(22.dp), Arrangement.spacedBy(12.dp)) { Text("資料來源", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold); listOf("降雪機率：用該地實際海拔的氣溫、濕度與降水機率推估，資料來自 Open-Meteo。", "四萬兩千個光點，每一點都是臺灣真實的高度。", "溫度、風與雨：中央氣象署的氣象站與雨量站實測。", "地底的板塊：Slab2（Hayes 等人，2018，USGS）。板塊厚度只是示意。", "斷層：GEM 全球活動斷層資料庫與 Shyu 等人（2016），CC BY-SA 4.0；傾斜方向由我們補上。", "地底的深度與地面的高度比例不同，高度放大了 3 倍。", "一年內的地震：USGS。最近一次地震：中央氣象署。", "震波以每秒約 3.5 公里推估，畫面加快 9 倍播放。").forEach { Text(it, color = BlueInk, fontSize = 15.sp, lineHeight = 22.sp) }
            // The words the Copernicus licence asks for.
            Text(COPERNICUS, color = BlueInk.copy(alpha = .75f), fontSize = 14.sp, lineHeight = 19.sp); Pressable({ about = false }, Modifier.align(Alignment.End).appleFace(Color(0xFF2B7BE0), true).padding(horizontal = 24.dp, vertical = 12.dp)) { Text("知道了", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) } } } } }
}
private const val COPERNICUS = "Copernicus DEM GLO-90 © DLR e.V. 2010–2014 and © Airbus Defence and Space GmbH 2014–2018, provided under COPERNICUS by the European Union and ESA; all rights reserved."
@Composable private fun Knob(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, go: () -> Unit) = Pressable(go, Modifier.size(48.dp).clip(CircleShape), label = label) { Glass(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize(), Alignment.Center) { Icon(icon, null, Modifier.size(25.dp), tint = Color.White) } } }

@Composable private fun IsleBody(land: Island, behind: io.atmos.weather.ui.ThinnBackdrop, m: Measured?, lost: Boolean, year: List<Quake>, latest: Quake?, home: Here?, peaks: List<io.atmos.weather.snow.PeakSnow>, live: Quake?, subject: Quake?, layer: Layer, choose: (Layer) -> Unit, retry: () -> Unit) {
    val c = LocalContext.current; val still = rememberAppleReduceMotion(); val haptics = LocalHapticEngine.current; val density = LocalDensity.current; val stage = remember(land) { IsleStage(land, still, c.getSystemService(android.os.PerformanceHintManager::class.java)) }; val hz = io.atmos.weather.ui.rememberDisplayRefreshRate(); LaunchedEffect(stage, hz) { hz?.let { stage.hz = it } }; DisposableEffect(stage) { onDispose { stage.quit() } }
    var flat by remember { mutableStateOf(Engine3.broken) }; val sky by produceState<IslePainter.Sky?>(null, m) { value = m?.let { withContext(Dispatchers.Default) { IslePainter.sky(land, Weather(land, it)) } } ?: value }; LaunchedEffect(sky) { sky?.let(stage::give) }; LaunchedEffect(year) { if (year.isNotEmpty()) stage.give(year) }
    // A finger on the land asks what it is like just there.
    var picked by remember { mutableStateOf<Here?>(null) }
    // Under the ground: first all of it, then it is cut open where the earthquake was; a new one is shown as it comes.
    var down by remember { mutableStateOf(layer == Layer.DEEP) }; LaunchedEffect(layer) { if (layer == Layer.DEEP) down = true }
    val ground by produceState<Pair<Underground, Underground.Cloud>?>(null, down) { if (down && value == null) value = withContext(Dispatchers.Default) { val u = IsleData.ground(c); u to u.cloud(land) } }; LaunchedEffect(ground) { ground?.let { stage.give(it.second) } }
    val quake = live ?: subject ?: latest ?: year.maxByOrNull { it.size }; var cut by remember { mutableStateOf<Cut?>(null) }; var whole by remember { mutableStateOf(false) }; var side by remember { mutableStateOf<Pair<FloatArray, FloatArray>?>(null) }
    LaunchedEffect(layer, quake?.at, quake?.size, quake?.depth, ground != null) { if (layer != Layer.DEEP) { cut = null; whole = false; return@LaunchedEffect }; val q = quake ?: return@LaunchedEffect; if (ground == null) return@LaunchedEffect; stage.post { scene.quake = q; scene.hit = time }; if (cut == null) delay(if (still) 0 else if (live != null) 900 else 3600); if (!whole || live != null) { whole = false; cut = Underground.best(land, q) } }
    LaunchedEffect(cut, ground) { val k = cut; val g = ground; if (k == null || g == null) stage.cut(null, null) else { side = withContext(Dispatchers.Default) { g.first.face(land, k, g.second) }; stage.cut(k, side); if (!still) { haptics?.play(HapticEngine.Event.THUNDER); FxSound.play(Fx.DRUM, .8f); stage.post { scene.hit = time + .9f } } } }
    val below = remember(ground, quake, live, cut) { ground?.let { Below(it.first, it.second, quake, live != null, cut) } }
    val tale = remember(layer, m, lost, year, latest, home, peaks, picked, below) { tell(land, layer, m, lost, year, latest, home, peaks, picked, below) }
    // The wave: where the last one began, and when; it is counted down to where one is.
    var struck by remember { mutableStateOf<Wave?>(null) }; var replay by remember { mutableStateOf(false) }; val goal = remember(home) { floatArrayOf(land.x(home?.lon ?: 121.51), land.z(home?.lat ?: 25.04)) }
    fun strike(x: Float, z: Float, strong: Float = 1.25f) { val t = if (flat) System.nanoTime() / 1e9f % 100_000f else stage.time; val w = Wave(x, z, t, strong); struck = w; stage.post { if (scene.waves.size > 4) scene.waves.removeAt(0); scene.waves += w } }
    LaunchedEffect(layer) { picked = null; stage.post { scene.layer = layer; if (layer == Layer.DEEP) scene.year = time; if (layer == Layer.SNOW) scene.snow = time } }
    LaunchedEffect(peaks) { if (peaks.isNotEmpty()) stage.snow(FloatArray(peaks.size * 3) { val p = peaks[it / 3]; when (it % 3) { 0 -> land.x(p.peak.lon); 1 -> land.z(p.peak.lat); else -> maxOf(p.snow, p.ice / 2) / 100f } }) }
    LaunchedEffect(layer, latest) { if (layer == Layer.WAVE && latest != null && struck == null) { delay(1500); replay = true; strike(land.x(latest.lon), land.z(latest.lat), 1.6f); haptics?.play(HapticEngine.Event.THUNDER) } }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, _ -> stage.running = owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }; io.atmos.weather.ui.HighRateMotion(true, always = true)
    BoxWithConstraints(Modifier.fillMaxSize()) { val wide = maxWidth > maxHeight * 1.05f && maxWidth > 600.dp; var box by remember { mutableStateOf(IntSize.Zero) }; var words by remember { mutableIntStateOf(0) }
        val nowOn by rememberUpdatedState(layer)
        // The island keeps to the room the words leave.
        SideEffect { stage.left = if (wide) .36f else 0f; stage.down = if (wide || box.height == 0) 0f else (words / box.height.toFloat() - .09f).coerceIn(.08f, .42f) }
        val flatEye = remember { Orbit() }; var frame by remember { mutableIntStateOf(0) }; val spot = remember { FloatArray(3) }
        LaunchedEffect(Unit) { while (true) withFrameNanos { if (!io.atmos.weather.ui.DecorFrames.atRest) frame++ } }
        // Drawn anew with every picture of the display, so the glass over it bends what is there now.
        io.atmos.weather.ui.ThinnBackdropCapture(behind, Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().drawBehind { frame; drawRect(Color.Black); drawRect(NIGHT(size)) }.onSizeChanged { box = it }.semantics { contentDescription = trd("由四萬多個光點組成的立體臺灣，左右拖曳可以旋轉") }.pointerInput(stage) { awaitEachGesture {
            val first = awaitFirstDown(); val o = if (flat) flatEye else stage.orbit; o.held = true; var far = 0f; val speed = VelocityTracker(); speed.addPosition(first.uptimeMillis, first.position); var many = false
            while (true) { val e = awaitPointerEvent(); val on = e.changes.count { it.pressed }; if (on == 0) break; val pan = e.calculatePan(); far += abs(pan.x) + abs(pan.y); if (on > 1) { many = true; o.zoom = (o.zoom * e.calculateZoom()).coerceIn(.7f, 4f) }; val k = 1f / density.density / o.zoom.coerceAtLeast(1f); if (far > viewConfiguration.touchSlop || many) { o.drag(pan.x * k, pan.y * k); e.changes.forEach { if (it.positionChanged()) it.consume() } }; e.changes.firstOrNull()?.let { speed.addPosition(it.uptimeMillis, it.position) } }
            o.held = false; if (far <= viewConfiguration.touchSlop && !many) { val eye = if (flat) flatEye.matrix + flatEye.shift else stage.eye(); Orbit.ground(land, eye, floatArrayOf(eye[16], eye[17]), first.position.x / size.width, first.position.y / size.height, size.width.toFloat(), size.height.toFloat()).let { p -> if (nowOn == Layer.WAVE) { if (p != null) { replay = false; strike(p[0], p[1]); haptics?.play(HapticEngine.Event.SNAP); FxSound.play(Fx.DRUM, .55f) } } else if (nowOn == Layer.DEEP) { if (p != null && cut == null) { whole = false; val q = quake; val at = Quake(land.lat(p[1]), land.lon(p[0]), 20.0, 0.0, 0); cut = if (q != null && hypot(land.x(q.lon) - p[0], land.z(q.lat) - p[1]) < 9f) Underground.best(land, q) else Underground.best(land, at) } } else { picked = p?.let { Here(land.lat(it[1]), land.lon(it[0])) }; if (p != null) stage.post { scene.tapX = p[0]; scene.tapZ = p[1]; scene.tap = time }; haptics?.play(HapticEngine.Event.SELECT) } } } else if (!many) o.fling(speed.calculateVelocity().x / density.density / 60f / o.zoom.coerceAtLeast(1f)) } }) {
            if (!flat) AndroidView({ TextureView(it).apply { isOpaque = false; surfaceTextureListener = object : TextureView.SurfaceTextureListener { override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { stage.open(t, w, h); io.atmos.weather.ui.HighRefreshWindow.vote(this@apply) }; override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) = stage.size(w, h); override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { stage.close(t); return false }; override fun onSurfaceTextureUpdated(t: SurfaceTexture) {} } } }, Modifier.fillMaxSize()) { stage.onFail = { flat = true } }
            else { var picture by remember { mutableStateOf<ImageBitmap?>(null) }; LaunchedEffect(layer, sky, year, box, cut, side, ground, quake) { flatEye.cut = cut; if (box.width < 2) return@LaunchedEffect; val k = (560f / box.width).coerceAtMost(1f); val w = (box.width * k).toInt(); val h = (box.height * k).toInt(); for (i in 0..90) flatEye.update(1 / 30f, 0f, layer, w, h, stage.left, stage.down, true)
                    while (true) { val t = System.nanoTime() / 1e9f % 100_000f; flatEye.update(.06f, 0f, layer, w, h, stage.left, stage.down, true); val waves = listOfNotNull(struck?.takeIf { (t - it.t) * Wave.FAST < 190f }); picture = withContext(Dispatchers.Default) { IsleFlat.paint(land, sky, year, flatEye, layer, waves, t, w, h, ground?.second, cut, side, quake) }.asImageBitmap(); delay(if (waves.isNotEmpty() || flatEye.held) 1 else 40) } }
                picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds) } }
            // The names lie over the island and go with it.
            key(layer, cut) { val come = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(if (still) 0 else if (cut != null) 1500 else 420); come.animateTo(1f, tween(480)) }
                fun GraphicsLayerScope.find(q: Label): Boolean { frame; val eye = if (flat) flatEye.matrix else stage.eye(); val s0 = if (flat) flatEye.shift[0] else eye[16]; val s1 = if (flat) flatEye.shift[1] else eye[17]; val w = eye[3] * q.x + eye[7] * q.y + eye[11] * q.z + eye[15]; if (w <= 1f || !flat && stage.shown < 2) { alpha = 0f; return false }; spot[0] = (((eye[0] * q.x + eye[4] * q.y + eye[8] * q.z + eye[12]) / w + s0) * .5f + .5f) * box.width; spot[1] = (.5f - ((eye[1] * q.x + eye[5] * q.y + eye[9] * q.z + eye[13]) / w + s1) * .5f) * box.height; alpha = come.value; return true }
                tale.labels.forEach { q -> key(q) { Box(Modifier.size(22.dp).graphicsLayer { if (find(q)) { translationX = spot[0] - size.width / 2; translationY = spot[1] - size.height / 2 } }.drawBehind { drawCircle((if (q.mine) Color(0xFF4DA3FF) else Color.White).copy(alpha = .26f)); drawCircle(if (q.mine) Color(0xFF4DA3FF) else Color.White, 4.2.dp.toPx()); if (q.mine) drawCircle(Color.White, 5.4.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx())) })
                    // The name stands on its own side of the dot, and on the other where the screen ends.
                    Row(Modifier.graphicsLayer { if (find(q)) { val gap = 14.dp.toPx(); val rim = 6.dp.toPx(); val toRight = spot[0] + gap; val toLeft = spot[0] - gap - size.width; val x = if (q.right) (if (toRight + size.width > box.width - rim && toLeft > rim) toLeft else toRight) else if (toLeft < rim) toRight else toLeft; translationX = x; translationY = spot[1] - size.height / 2 } }, verticalAlignment = Alignment.CenterVertically) { Text(q.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = Shade); if (q.value.isNotEmpty()) Text(q.value, Modifier.padding(start = 6.dp), color = Gold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = Shade) } } } } } }
        // The time the measurements were made.
        Text(tale.source, (if (wide) Modifier.align(Alignment.BottomEnd).navigationBarsPadding().displayCutoutPadding().padding(bottom = 14.dp, end = 22.dp) else Modifier.align(Alignment.TopEnd).statusBarsPadding().displayCutoutPadding().padding(top = 66.dp, end = 18.dp)), color = BlueInk.copy(alpha = .62f), fontSize = 14.sp)
        Column(Modifier.align(if (wide) Alignment.CenterStart else Alignment.BottomCenter).then(if (wide) Modifier.fillMaxWidth(.42f).padding(start = 24.dp) else Modifier.fillMaxWidth()).navigationBarsPadding().displayCutoutPadding().onSizeChanged { words = it.height }.padding(horizontal = 18.dp).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(layer, transitionSpec = { (fadeIn(tween(360, 90)) + slideInVertically(tween(420, 60)) { it / 5 }) togetherWith fadeOut(tween(160)) }, label = "words", contentAlignment = Alignment.BottomCenter) { q -> if (q == Layer.WAVE) Counting(struck, replay, latest, home != null, goal, { if (flat) System.nanoTime() / 1e9f % 100_000f else stage.time }, { haptics?.play(HapticEngine.Event.THUNDER) }) { latest?.let { replay = true; strike(land.x(it.lon), land.z(it.lat), 1.6f); haptics?.play(HapticEngine.Event.THUNDER) } } else { val t = if (q == layer) tale else remember { tale }; Column(Modifier.widthIn(max = 560.dp).then(if (lost && m == null && q != Layer.DEEP) Modifier.clickable(onClick = retry) else Modifier), horizontalAlignment = Alignment.CenterHorizontally) { Text(t.head, color = Color.White, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center); Text(t.text, Modifier.padding(top = 10.dp), color = BlueInk, fontSize = 17.sp, lineHeight = 26.sp, textAlign = TextAlign.Center) } } }
            if (layer == Layer.DEEP && ground != null) { Spacer(Modifier.height(14.dp)); val at = cut; IsleDock(CUTS, if (at == null) "ALL" else if (at.ns) "NS" else "EW", "isle-cuts") { id -> haptics?.play(HapticEngine.Event.SELECT); if (id == "ALL") { whole = true; cut = null; stage.post { scene.hit = time } } else { whole = false; val b = at ?: quake?.let { Underground.best(land, it) } ?: Cut(true, 0f, 0f); cut = b.copy(ns = id == "NS") } } }
            Spacer(Modifier.height(if (layer == Layer.DEEP) 10.dp else 18.dp)); IsleDock(LAYERS, layer.name, "isle-layers") { id -> val it = Layer.valueOf(id); if (it != layer) { haptics?.play(HapticEngine.Event.SELECT); FxSound.play(Fx.GEAR, .6f); choose(it) } } } }
}
private val LAYERS = Layer.shown.map { io.atmos.weather.next.NextToolAction(it.name, it.label, it.icon()) }
private val CUTS = listOf(io.atmos.weather.next.NextToolAction("ALL", "全景", Icons.Rounded.ViewInAr), io.atmos.weather.next.NextToolAction("NS", "南北剖面", Icons.Rounded.SwapVert), io.atmos.weather.next.NextToolAction("EW", "東西剖面", Icons.Rounded.SwapHoriz))
private val Shade = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color.Black.copy(alpha = .85f), Offset(0f, 1f), 9f))

private fun Layer.icon() = when (this) { Layer.TEMP -> Icons.Rounded.Thermostat; Layer.RAIN -> Icons.Rounded.WaterDrop; Layer.SNOW -> Icons.Rounded.AcUnit; Layer.WIND -> Icons.Rounded.Air; Layer.DEEP -> Icons.Rounded.Layers; Layer.WAVE -> Icons.Rounded.Sensors }
/** The app's own Dock, of the same liquid glass, over the island. Where the words need more room than there is, it is as long as they need and moves along to what is chosen. */
@Composable private fun IsleDock(items: List<io.atmos.weather.next.NextToolAction>, chosen: String, tag: String, choose: (String) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) { val d = LocalDensity.current; val measure = androidx.compose.ui.text.rememberTextMeasurer(); val names = items.map { trd(it.label) }
    val slot = remember(names, d.density, d.fontScale) { names.maxOf { with(d) { measure.measure(it, androidx.compose.ui.text.TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1).size.width.toDp() } } + (if (items.size > 4) 12.dp else 24.dp) }.coerceAtLeast(48.dp); val need = slot * items.size + 12.dp; val room = maxWidth; val length = maxOf(need, minOf(room, 74.dp * items.size + 12.dp)); val scroll = rememberScrollState()
    LaunchedEffect(chosen, need, room) { val at = items.indexOfFirst { it.id == chosen }; if (at >= 0 && length > room) with(d) { scroll.animateScrollTo((6.dp + (length - 12.dp) / items.size * (at + .5f) - room / 2).roundToPx().coerceAtLeast(0)) } }
    Box(if (length > room) Modifier.clip(CircleShape).horizontalScroll(scroll) else Modifier) { io.atmos.weather.next.NextReorderableToolDock(items, chosen, choose, {}, Modifier.width(length).height(io.atmos.weather.ui.FloatingDockContent.thickness(d.fontScale).dp).testTag(tag), maxVisible = items.size, fillAvailableHeight = true, darkBackdrop = true, reduceMotion = rememberAppleReduceMotion(), reduceTransparency = io.atmos.weather.ui.rememberAppleReduceTransparency()) } }
/** A small piece of the same glass. */
@Composable private fun Glass(modifier: Modifier = Modifier, content: @Composable () -> Unit) = io.atmos.weather.next.NextOpticalSurface(modifier, 999f, reduceTransparency = io.atmos.weather.ui.rememberAppleReduceTransparency(), useBackdrop = true, calm = true, darkBackdrop = true, clearGlass = true, content = content)

/** Seconds until the strong wave is here. */
@Composable private fun Counting(w: Wave?, replay: Boolean, latest: Quake?, mine: Boolean, goal: FloatArray, time: () -> Float, arrive: () -> Unit, again: () -> Unit) { val all = w?.let { hypot(it.x - goal[0], it.z - goal[1]) / Wave.S }; // Whole seconds are all that is shown: only they compose it anew, not every picture of the display.
    val left by produceState(all ?: 0f, w) { value = all ?: 0f; if (w != null && all != null) { while (value > 0f) { value = ceil((all - (time() - w.t) * Wave.FAST).coerceAtLeast(0f)); withFrameNanos { } }; arrive() } }; val hot = when { w == null -> Color(0xFF8A8A90); left > 0f -> Color(0xFFFF9F0A); else -> Color(0xFFFF453A) }
    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Row(verticalAlignment = Alignment.Bottom) { androidx.compose.material3.Text("${ceil(left).toInt()}", color = hot, fontSize = 64.sp, lineHeight = 66.sp, fontWeight = FontWeight.Black, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")); Text("秒", Modifier.padding(start = 6.dp, bottom = 11.dp), color = hot, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        Text(when { w == null -> trd("點臺灣任何一個地方，放出一道震波"); left <= 0f -> trd(if (mine) "強震波到你這裡了。換個地方再點一次" else "強震波到臺北了。換個地方再點一次"); replay && latest != null -> say("重播最近的地震：{place}，規模 {m}", "place" to latest.place, "m" to "%.1f".format(java.util.Locale.US, latest.size)); else -> say(if (mine) "從這裡出發，強震波約 {n} 秒後到你這裡" else "從這裡出發，強震波約 {n} 秒後到臺北", "n" to all!!.roundToInt()) }, Modifier.padding(top = 4.dp), color = BlueInk, fontSize = 17.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
        if (latest != null) Pressable(again, Modifier.padding(top = 12.dp).heightIn(min = 48.dp).clip(CircleShape).testTag("isle-replay")) { Glass { Row(Modifier.padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Replay, null, Modifier.size(19.dp), tint = Color.White); Text("重播最近一次地震", Modifier.padding(start = 7.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } } } } }

/** The home page's way in: when snow or graupel is about on the mountains it says so, and opens there. */
@Composable fun IsleHomeCard(ink: Color, soft: Color, tile: Color, cold: Boolean, open: (Layer) -> Unit) { val peaks by produceState(emptyList<io.atmos.weather.snow.PeakSnow>(), cold) { if (cold) value = io.atmos.weather.snow.SnowPeaks.read() }; val top = peaks.filter { it.snow >= 10 }.sortedByDescending { it.snow }.take(2); val yang = peaks.firstOrNull { it.peak == io.atmos.weather.snow.Peak.DATUN && (it.snow >= 10 || it.ice >= 15) }
    if (top.isEmpty() && yang == null) IsleCard("光點臺灣", trd("全臺此刻的溫度、雨、風與震波"), ink, soft, tile) { open(Layer.TEMP) }
    else IsleCard("哪裡會下雪？", (top.filter { it !== yang }.map { trd(it.peak.label) + " ${it.snow}%" } + listOfNotNull(yang?.let { trd("陽明山") + " ${it.snow}%" + if (it.ice > it.snow) " · " + say("冰霰 {n}%", "n" to it.ice) else "" })).joinToString("\n") + "\n" + trd("未來 24 小時 · 推估"), ink, soft, tile) { open(Layer.SNOW) } }

/** The way in: a card with the island on it. */
@Composable fun IsleCard(title: String, text: String, ink: Color, soft: Color, tile: Color, modifier: Modifier = Modifier, picture: String = "card", go: () -> Unit) { val c = LocalContext.current; val b by produceState<ImageBitmap?>(null) { value = withContext(Dispatchers.IO) { runCatching { c.assets.open("isle/$picture.webp").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrNull() } }
    Pressable(go, modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(18.dp)).background(tile).testTag("isle-card"), label = title) { Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(112.dp).fillMaxHeight().heightIn(min = 96.dp).background(Color.Black)) { b?.let { Image(it, null, Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) } }
        Column(Modifier.weight(1f).padding(start = 14.dp, top = 12.dp, bottom = 12.dp)) { Text(title, color = ink, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold); Text(text, Modifier.padding(top = 3.dp), color = soft, fontSize = 14.sp, lineHeight = 20.sp) }; Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(horizontal = 10.dp).size(22.dp), tint = soft) } } }
