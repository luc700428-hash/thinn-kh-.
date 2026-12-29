package io.atmos.weather.melt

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.comfort.RainSoon
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.hanScript
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.say
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import io.atmos.weather.ui.AppText as Text

/** The rain over one's own place: what the radar saw for two hours, then what the app expects, both as strength of echo. */
internal class OwnRain(val from: Double, val now: Double, val to: Double, /** Every five minutes. */ val dbz: FloatArray) { fun at(t: Double): Float { val x = ((t - from) / STEP).toFloat().coerceIn(0f, dbz.size - 1.001f); val i = x.toInt(); return dbz[i] * (1 - (x - i)) + dbz[i + 1] * (x - i) }
    /** What the radar alone makes of the next hour, where nothing better is known. */
    fun sentence(): String { val ahead = (1..12).map { it * 5 to at(now + it * STEP) }; val wet = at(now) >= 12; val turn = ahead.firstOrNull { (it.second >= 12) != wet }?.first; val peak = trd(wetName(ahead.maxOf { it.second }))
        return if (wet) { if (turn == null) "正在下雨，看雷達一小時內不會停" else say("正在下雨，看雷達約 {n} 分鐘後停", "n" to turn) } else if (turn == null) "看雷達，一小時內不會下雨" else say("看雷達，約 {n} 分鐘後下{x}", "n" to turn, "x" to peak) }
    companion object { const val STEP = 300.0; const val AHEAD = 70 * 60.0
        fun dbz(mmh: Double) = if (mmh < .1) 0f else (23 + 16 * log10(mmh)).toFloat().coerceIn(9f, 60f)
        /** After now it follows the app's one answer about rain, so strip, sentence and notice agree. */
        fun of(film: RadarFilm, rain: RainSoon.Outlook?, lat: Double, lon: Double, now: Double): OwnRain { val from = film.times[0].toDouble(); val last = film.times.last().toDouble(); val to = max(now, last) + AHEAD; val n = ((to - from) / STEP).toInt() + 1
            fun ahead(t: Double): Float { val o = rain ?: return film.echo(lat, lon, t); val m = (t - now) / 60; val wet = if (o.rainingNow) o.stopsInMin?.let { m < it } ?: true else o.startsInMin?.let { m >= it && (o.stopsInMin == null || m < o.stopsInMin) } ?: false; val slot = o.slots.lastOrNull { it.at.epochSecond <= t }?.mm?.times(4) ?: 0.0; return if (!wet) 0f else dbz(max(slot, o.peakMmPerHour * .55).coerceAtLeast(.6)) }
            return OwnRain(from, now, to, FloatArray(n) { i -> val t = from + i * STEP; if (t <= last) film.echo(lat, lon, t) else ahead(t) }) } }
}
/** The same steps as everywhere in the app: 中雨 from 4 millimetres an hour, 大雨 from 15. */
internal fun wetName(dbz: Float) = when { dbz < 12 -> if (io.atmos.weather.ui.I18n.current == io.atmos.weather.ui.I18n.Lang.ZH_TW) "沒下雨" else "無雨"; dbz < 32.6f -> "小雨"; dbz < 41.8f -> "中雨"; else -> "大雨" }
internal fun mmh(dbz: Float) = (10.0.pow(dbz / 10.0) / 200).pow(.625)

/** The words of the strip's moments: 「現在」, a clock time, with the day in front where it is another one. */
internal class Clock(zone: String?) { val zone: ZoneId = runCatching { ZoneId.of(zone ?: "Asia/Taipei") }.getOrDefault(ZoneId.systemDefault()); private val hm = DateTimeFormatter.ofPattern("HH:mm").withZone(this.zone); fun hm(t: Double): String = hm.format(Instant.ofEpochSecond(t.toLong())); fun day(t: Double) = Instant.ofEpochSecond(t.toLong()).atZone(zone).toLocalDate(); fun hour(t: Double) = Instant.ofEpochSecond(t.toLong()).atZone(zone).hour
    fun name(t: Double, now: Double): String { val d = java.time.temporal.ChronoUnit.DAYS.between(day(now), day(t)).toInt(); return when (d) { -1 -> trd("昨天"); 0 -> trd("今天"); 1 -> trd("明天"); 2 -> trd("後天"); else -> trd("週" + "一二三四五六日"[Instant.ofEpochSecond(t.toLong()).atZone(zone).dayOfWeek.value - 1]) } }
    fun moment(t: Double, now: Double) = if (abs(t - now) < 240) trd("現在") else name(t, now) + " " + hm(t) }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun RainPage(control: MeltControl, feed: MeltFeed, frame: MeltPageFrame, zone: String?, acts: MeltActs) {
    val ui = LocalMeltUi.current ?: return; val haptics = LocalHapticEngine.current; val clock = remember(zone) { Clock(zone) }; val seg = control.show(Subject.RAIN); val globe = seg == "globe" || !feed.here; val film = feed.film; val now = feed.now; val soft = meltSoft; val ink = meltInk
    val own = remember(film, feed.rain, feed.minute / 60) { film?.let { OwnRain.of(it, feed.rain, feed.lat, feed.lon, now) } }; val world = feed.world
    // Pictures come in one by one; the strip keeps its moment while its beginning moves back.
    val from = film?.times?.first()?.toDouble() ?: (now - 7200); val to = max(now, film?.times?.last()?.toDouble() ?: now) + OwnRain.AHEAD; val nowU = ((now - from) / (to - from)).toFloat()
    val isle = remember(from, (to / 600).toLong()) { val was = ui.bars[Subject.RAIN]?.takeIf { it.clicks == 18 }; val old = was.kept(); Bar((((old ?: now) - from) / (to - from)).toFloat().coerceIn(0f, 1f), .115f, clicks = 18) { u -> from + (to - from) * u }.after(was) }; LaunchedEffect(isle, nowU) { isle.rest(nowU) }
    // Seen from afar the strip is longer: two hours of radar, then eleven days of forecast.
    val measured = world?.let { w -> w.times.take(w.seen) }.orEmpty(); val gFrom = measured.firstOrNull()?.toDouble() ?: (now - 7200); val gNow = measured.lastOrNull()?.toDouble() ?: now; val gTo = world?.times?.last()?.toDouble()?.takeIf { it > gNow + 3600 } ?: gNow; val far = remember(measured.size, gFrom, gNow, gTo) { val back = if (gTo > gNow) .2f else 1f; Bar(back, .09f, clicks = 22) { u -> if (u <= back) gFrom + (gNow - gFrom) * (u / back) else gNow + (gTo - gNow) * ((u - back) / (1 - back)) } }; val bar = if (globe) far else isle
    LaunchedEffect(seg, feed.here, control.cloud, control.wind, control.thick) { val close = seg == "near" && feed.here; ui.post { looks[1].apply { show(if (globe) Pic.GLOBE else Pic.RAINISLE, pic == null); nearGo = if (close) 1f else 0f; lGo[0] = 0f; lGo[1] = 1f; lGo[2] = if (control.wind) 1f else 0f; lGo[3] = if (control.cloud) .85f else 0f; thickGo = control.thick } } }
    LaunchedEffect(own, nowU) { val o = own ?: return@LaunchedEffect; ui.curves.getValue(Subject.RAIN).to(FloatArray(33) { val d = o.at(o.from + (o.to - o.from) * it / 32); if (d < 9) 0f else ((d - 6) / 42).coerceIn(.1f, 1f) }) }
    LaunchedEffect(feed.near, feed.place) { val l = ui.points.land; val list = ArrayList<Tag>(); if (feed.here) { for (p in Pic.entries) if (p == Pic.RAINISLE) list += Tag(p, l.x(feed.lon), l.height(l.x(feed.lon), l.z(feed.lat)) * 3.4f, l.z(feed.lat), 1) { feed.spot }; for (t in Towns.big) list += Tag(Pic.RAINISLE, l.x(t.lon), l.height(l.x(t.lon), l.z(t.lat)) * 3.4f, l.z(t.lat), 0) { t.shown }; for (t in Towns.near(feed.lat, feed.lon)) list += Tag(Pic.RAINISLE, l.x(t.lon), l.height(l.x(t.lon), l.z(t.lat)) * 3.4f, l.z(t.lat), 3) { t.shown } }; ui.tags[Subject.RAIN] = list }
    val grey = soft
    fun DrawScope.bars() { val o = own ?: return; val c = ui.curves.getValue(Subject.RAIN); c.turn; val n = 33; val step = size.width / (n - 1); val w = min(9.dp.toPx(), step * .62f); for (i in 0 until n) { val v = c.now[i]; val d = v * 42 + 6; val dry = v < .06f; val h = if (dry) 4.dp.toPx() else 8.dp.toPx() + v * (size.height - 14.dp.toPx()); val x = (i * step - w / 2).coerceIn(0f, size.width - w); val t = i / 32f; drawRoundRect(if (dry) grey else MeltTone.rain(d), Offset(x, size.height - h), Size(w, h), CornerRadius(w / 2), alpha = if (dry) .35f else if (t > nowU + .01f) .6f else 1f) }
        val x = nowU * size.width; var y = 2f; while (y < size.height) { drawLine(ink, Offset(x, y), Offset(x, y + 3.dp.toPx()), 1.5.dp.toPx(), alpha = .5f); y += 6.dp.toPx() } }
    val wave = remember(world) { world?.let { w -> FloatArray(33) { k -> val t = far.time(k / 32f); val f = FloatArray(3); w.at(t, f); rainAt(w, f, feed.lat, feed.lon) } } }
    fun DrawScope.globe() { val v = wave; val back = if (gTo > gNow) .2f else 1f; val step = size.width / 32; val w = min(9.dp.toPx(), step * .62f); for (i in 0..32) { val d = v?.get(i) ?: 0f; val dry = d < 9; val h = if (dry) 4.dp.toPx() else 8.dp.toPx() + ((d - 6) / 42).coerceIn(0f, 1f) * (size.height - 14.dp.toPx()); drawRoundRect(if (dry) grey else MeltTone.rain(d), Offset((i * step - w / 2).coerceIn(0f, size.width - w), size.height - h), Size(w, h), CornerRadius(w / 2), alpha = if (dry) .35f else if (i / 32f > back) .6f else 1f) }; if (back < 1f) { val x = back * size.width; var y = 2f; while (y < size.height) { drawLine(ink, Offset(x, y), Offset(x, y + 3.dp.toPx()), 1.5.dp.toPx(), alpha = .5f); y += 6.dp.toPx() } } }
    val late = max(0.0, (now - (film?.times?.last()?.toDouble() ?: now)) / 60).toInt(); val o = feed.rain
    val say = when { globe && world == null -> if (feed.worldLost) "全球雷達暫時拿不到" else "正在取得全球雷達"; globe -> if (gTo > gNow) "往後 11 天的東亞降雨" else "全球兩小時內的雨"; o != null -> o.sentence(); film == null && feed.filmLost -> "雷達暫時拿不到，稍後會自己再試"; film == null -> "正在取得雷達"; feed.rainKnown && own != null -> own.sentence(); feed.rainKnown -> "拿不到這裡的降雨推估"; else -> "正在看雨會不會來" }
    val tell = if (globe) MeltTell({ val t = far.time(far.now); if (t <= gNow + 60) clock.moment(t, now) + " " + trd("實測") else clock.name(t, now) + " " + clock.hm(t) + " " + trd("預報") }, { trd(if (far.time(far.now) <= gNow + 60) "全球" else "東亞") }, { "" }, words = true)
        else MeltTell({ val t = isle.time(isle.now); clock.moment(t, now) + " " + trd(if (t > (film?.times?.last() ?: 0L) + 60) "推估" else "實測") }, { trd(own?.let { wetName(it.at(isle.time(isle.now))) } ?: "—") }, { trd(feed.name) }, words = true)
    val steps = listOf("near", "isle", "globe")
    MeltPage(Subject.RAIN, control, frame, tell, if (feed.here) listOf("near" to "這裡", "isle" to "臺灣", "globe" to "全球") else emptyList(), say, bar, { u -> val t = bar.time(u); if (globe && t > gNow + 60) clock.name(t, now) + " " + clock.hour(t).toString().padStart(2, '0') + trd("時") else clock.moment(t, now) },
        if (globe) listOfNotNull(0f to clock.hm(gFrom), if (gTo > gNow) .2f to "現在" else null, if (gTo > gNow) .6f to clock.name(far.time(.6f), now) else null, 1f to if (gTo > gNow) clock.name(gTo, now) else clock.hm(gNow)) else listOf(0f to clock.hm(from), nowU to clock.hm(now), 1f to say("{n} 分鐘後", "n" to ((to - now) / 60).roundToInt())), { if (globe) globe() else bars() },
        tap = null, pinch = if (feed.here) { z -> val i = steps.indexOf(seg); val k = if (z > 1.12f) i - 1 else if (z < .9f) i + 1 else i; if (k in 0..2 && k != i) { control.pick(Subject.RAIN, steps[k]); true } else false } else null) {
        if (o != null && !o.dry) MeltCard("r-tiles", pad = 10.dp) { TileGrid { val t0 = now; MeltTile("開始", if (o.rainingNow) trd("正在下") else o.startsInMin?.let { clock.hm(t0 + it * 60) } ?: "—", o.startsInMin?.takeIf { !o.rainingNow }?.let { say("{n} 分鐘後", "n" to it) }); MeltTile("最大", trd(wetName(OwnRain.dbz(o.peakMmPerHour).coerceAtLeast(12f))), if (o.peakMmPerHour < 1) "每小時不到 1 毫米" else say("每小時 {n} 毫米", "n" to o.peakMmPerHour.roundToInt())); MeltTile("停", o.stopsInMin?.let { clock.hm(t0 + it * 60) } ?: trd("還看不出來"), o.stopsInMin?.let { s -> val d = s - (if (o.rainingNow) 0 else o.startsInMin ?: 0); if (d > 0) say("下 {n} 分鐘", "n" to d) else null }) } }
        if (feed.here && !globe) MeltCard("r-layer") { CardTitle("疊在島上"); FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { MeltPill("雲", Icons.Rounded.Cloud, on = control.cloud) { haptics?.play(if (control.cloud) HapticEngine.Event.TOGGLE_OFF else HapticEngine.Event.TOGGLE_ON); control.cloud = !control.cloud }; MeltPill("風", Icons.Rounded.Air, on = control.wind) { haptics?.play(if (control.wind) HapticEngine.Event.TOGGLE_OFF else HapticEngine.Event.TOGGLE_ON); control.wind = !control.wind } }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text("雨的濃淡", color = ink, fontSize = 16.sp); Spacer(Modifier.width(14.dp)); io.atmos.weather.ui.GlassSlider(control.thick, { control.thick = it }, Modifier.weight(1f), valueRange = .2f..1f) }
            MeltRow(Icons.Rounded.Public, Color(0xFF32ADE6), "衛星雲圖、等壓線和等溫線", onClick = { acts.open("satellite") }); MeltRow(Icons.Rounded.Map, Color(0xFF0A84FF), "街道地圖上的雷達", onClick = { acts.open("map") }, last = true) }
        else MeltCard("r-layer") { MeltRow(Icons.Rounded.Public, Color(0xFF32ADE6), "衛星雲圖、等壓線和等溫線", onClick = { acts.open("satellite") }); MeltRow(Icons.Rounded.Map, Color(0xFF0A84FF), "街道地圖上的雷達", onClick = { acts.open("map") }, last = true) }
        TellCard(Subject.RAIN, acts.open)
        MeltCard("r-report") { CardTitle("你那裡呢"); FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { MeltPill("回報天氣", Icons.Rounded.Umbrella) { acts.report() } } }
        PastRain(feed)
        Column(Modifier.padding(horizontal = 8.dp)) { Text(if (globe) "雷達：RainViewer。預報：Open-Meteo，只有東亞。" else if (late > 25) say("雷達：中央氣象署，{t} 的圖比較舊。之後是推估。", "t" to clock.hm(film?.times?.last()?.toDouble() ?: now)) else "雷達：中央氣象署實測，之後是推估。雲和風：測站與 Open-Meteo。", color = soft, fontSize = 14.sp, lineHeight = 20.sp) } }
}

private fun rainAt(w: WorldRain, f: FloatArray, lat: Double, lon: Double): Float { val i = ((lon + 180) / 360 * WorldRain.W).toInt().coerceIn(0, WorldRain.W - 1); val j = ((90 - lat) / 180 * WorldRain.H).toInt().coerceIn(0, WorldRain.H - 1); val n = j * WorldRain.W + i; return ((w.maps[f[0].toInt()][n].toInt() and 255) * (1 - f[2]) + (w.maps[f[1].toInt()][n].toInt() and 255) * f[2]) / 4f }

/** How much fell in the last two days, hour by hour, as the nearest gauge or the weather model has it. */
@Composable private fun PastRain(feed: MeltFeed) { val c = LocalContext.current; val past by produceState<List<Pair<Instant, Double>>?>(null, feed.place) { value = withContext(Dispatchers.IO) { runCatching { PastHours.read(c, feed.lat, feed.lon) }.getOrNull() } }; val list = past ?: return; val sum = list.sumOf { it.second }; val soft = meltSoft;
    MeltCard("r-past") { CardTitle("這兩天下了多少", say("{n} 毫米", "n" to if (sum < 10) "%.1f".format(java.util.Locale.ROOT, sum) else sum.roundToInt().toString())); androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(64.dp)) { val top = max(2.0, list.maxOf { it.second }); val step = size.width / list.size; list.forEachIndexed { i, (_, mm) -> val h = if (mm < .05) 3.dp.toPx() else 5.dp.toPx() + (mm / top).pow(.6).toFloat() * (size.height - 5.dp.toPx()); drawRoundRect(if (mm < .05) soft else MeltTone.rain(OwnRain.dbz(mm)), Offset(i * step + step * .16f, size.height - h), Size(step * .68f, h), CornerRadius(step * .34f), alpha = if (mm < .05) .3f else 1f) } }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) { listOf("前天", "昨天", "現在").forEach { Text(it, color = soft, fontSize = 14.sp) } }; if (sum <= 0.0) Text("這兩天沒有下雨", Modifier.padding(top = 6.dp), color = soft, fontSize = 14.sp) } }
internal object PastHours { @Volatile private var kept: Triple<String, Long, List<Pair<Instant, Double>>>? = null
    suspend fun read(c: android.content.Context, lat: Double, lon: Double): List<Pair<Instant, Double>> { val key = "%.2f,%.2f".format(java.util.Locale.ROOT, lat, lon); val now = System.currentTimeMillis(); kept?.takeIf { it.first == key && now - it.second < 1_800_000L }?.let { return it.third }
        val s = io.atmos.weather.satellite.SatelliteSource.request("https://api.open-meteo.com/v1/forecast?latitude=${"%.3f".format(java.util.Locale.ROOT, lat)}&longitude=${"%.3f".format(java.util.Locale.ROOT, lon)}&hourly=precipitation&past_hours=48&forecast_hours=1&timezone=GMT", 200_000).toString(Charsets.UTF_8); val h = org.json.JSONObject(s).getJSONObject("hourly"); val t = h.getJSONArray("time"); val v = h.getJSONArray("precipitation"); return (0 until min(48, t.length())).map { java.time.LocalDateTime.parse(t.getString(it)).toInstant(java.time.ZoneOffset.UTC) to v.optDouble(it, 0.0).let { x -> if (x.isFinite()) x else 0.0 } }.also { kept = Triple(key, now, it) } } }

/** The towns whose names lie on the island: a few from afar, those round one's own place from close by. */
internal class Town(val name: String, val lat: Double, val lon: Double, /** In Latin letters, for languages that do not read Han. */ private val latin: String? = null) { val shown get() = if (latin != null && !I18n.current.hanScript()) latin else trd(name) }
internal object Towns { val big = listOf(Town("臺北", 25.04, 121.52), Town("新竹", 24.81, 120.97), Town("臺中", 24.15, 120.67), Town("嘉義", 23.48, 120.45), Town("臺南", 22.99, 120.20), Town("高雄", 22.63, 120.30), Town("恆春", 22.00, 120.74), Town("臺東", 22.76, 121.14), Town("花蓮", 23.98, 121.60), Town("宜蘭", 24.75, 121.75), Town("玉山", 23.47, 120.957), Town("澎湖", 23.57, 119.58)); @Volatile private var all: List<Town>? = null
    fun load(c: android.content.Context) { if (all == null) all = runCatching { val a = org.json.JSONObject(c.assets.open("locations/taiwan_townships.json").bufferedReader().use { it.readText() }).getJSONArray("places"); (0 until a.length()).map { a.getJSONObject(it) }.map { Town(it.getString("name").substringAfterLast("· "), it.getDouble("lat"), it.getDouble("lon"), it.optJSONArray("aliases")?.optString(0)?.removeSuffix(" District")?.removeSuffix(" Township")?.removeSuffix(" City")?.takeIf { n -> n.isNotBlank() && n[0] < 'ɐ' }) } }.getOrDefault(emptyList()) }
    /** Up to nine, not nearer to each other than a name is wide. */ fun near(lat: Double, lon: Double): List<Town> { val o = ArrayList<Town>(); for (t in all.orEmpty().sortedBy { far(lat, lon, it.lat, it.lon) }) { if (o.size >= 9 || far(lat, lon, t.lat, t.lon) > 32) break; if (far(lat, lon, t.lat, t.lon) > 5 && o.all { far(it.lat, it.lon, t.lat, t.lon) > 6.5 }) o += t }; return o }
    fun far(a: Double, b: Double, c: Double, d: Double) = io.atmos.weather.comfort.RainGauges.distanceKm(a, b, c, d) }
