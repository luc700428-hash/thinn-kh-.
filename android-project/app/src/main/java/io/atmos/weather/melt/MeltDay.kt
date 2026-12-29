package io.atmos.weather.melt

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.AppContainer
import io.atmos.weather.alarm.WeatherAlarmStore
import io.atmos.weather.alarm.WeatherAlarmTime
import io.atmos.weather.comfort.ComfortStore
import io.atmos.weather.domain.model.HourlyWeather
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.domain.repository.WeatherLoadResult
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.insights.OutdoorMode
import io.atmos.weather.insights.WeatherInsightMath
import io.atmos.weather.life.CalendarWeather
import io.atmos.weather.life.DailyDigest
import io.atmos.weather.life.LifeStore
import io.atmos.weather.life.LifeToday
import io.atmos.weather.life.PressurePain
import io.atmos.weather.life.TodayFeelRow
import io.atmos.weather.lifestyle.LifestyleAdvisor
import io.atmos.weather.lifestyle.LifestylePreferenceStore
import io.atmos.weather.lifestyle.OutfitPlan
import io.atmos.weather.presentation.home.HomeDetailTiles
import io.atmos.weather.presentation.home.TodayExtraRows
import io.atmos.weather.presentation.home.TodayGlance
import io.atmos.weather.presentation.home.forecastDays
import io.atmos.weather.presentation.home.hourlyWeatherName
import io.atmos.weather.presentation.home.icon
import io.atmos.weather.presentation.home.rememberTodayExtras
import io.atmos.weather.presentation.home.tint
import io.atmos.weather.presentation.home.weatherVector
import io.atmos.weather.task.TaskStore
import io.atmos.weather.ui.Temp
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.say
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import io.atmos.weather.ui.AppText as Text

/** What the whole day can be shown as. */
internal class Measure(val key: String, val label: String, /** How little it has to change to be seen as much. */ val least: Double, /** The points' colours: 1 warm and cold, 2 wet. */ val ramp: Float, val low: Double?, val read: (HourlyWeather) -> Double?, val say: (Double) -> String) {
    companion object {
        val all = listOf(
            Measure("temp", "溫度", 7.0, 1f, null, { it.temperatureC }) { "${Temp.of(it)}°" },
            Measure("pop", "降雨", 100.0, 2f, 0.0, { it.precipitationProbabilityPct?.toDouble() }) { "${it.roundToInt()}%" },
            Measure("wind", "風", 24.0, 2f, 0.0, { it.windKmh }) { say("{n} 級", "n" to (WeatherInsightMath.beaufort(it) ?: 0)) },
            Measure("hum", "濕度", 40.0, 2f, null, { it.humidityPct?.toDouble() }) { "${it.roundToInt()}%" },
            Measure("feel", "體感", 7.0, 1f, null, { it.feelsLikeC }) { "${Temp.of(it)}°" },
            Measure("uv", "紫外線", 9.0, 1f, 0.0, { it.uvIndex }) { it.roundToInt().toString() },
            Measure("press", "氣壓", 8.0, 2f, null, { null }) { "${it.roundToInt()} hPa" })
        fun of(k: String) = all.firstOrNull { it.key == k } ?: all[0]
    }
}

/** One measure through the next twenty-four hours, as heights between 0 and 1 with what they stand for. */
internal class DayLine(val from: Double, private val at: DoubleArray, private val v: DoubleArray, m: Measure) {
    val low: Double; val high: Double; val heights: FloatArray; val lowAt: Double; val highAt: Double; val least: Double; val most: Double
    init { val s = DoubleArray(33) { value(it / 32f) }; val a = s.indices.minBy { s[it] }; val b = s.indices.maxBy { s[it] }; least = s[a]; most = s[b]; lowAt = from + DAY * a / 32; highAt = from + DAY * b / 32; val span = max(m.least, (most - least) * 1.15); val mid = (least + most) / 2; low = m.low ?: (mid - span / 2); high = max(low + span, if (m.low != null) most * 1.05 else low + span); heights = FloatArray(33) { ((s[it] - low) / (high - low)).toFloat().coerceIn(0f, 1f) } }
    fun value(u: Float): Double { val t = from + DAY * u; if (t <= at[0]) return v[0]; for (i in 1 until at.size) if (t <= at[i]) { val f = (t - at[i - 1]) / (at[i] - at[i - 1]); return v[i - 1] * (1 - f) + v[i] * f }; return v.last() }
    companion object { const val DAY = 86400.0
        fun of(m: Measure, w: WeatherSnapshot, pressure: PressurePain.Outlook?, from: Double): DayLine? { val p = if (m.key == "press") pressure?.series.orEmpty().map { it.at.epochSecond.toDouble() to it.hpa } else (if (m.key == "temp") listOf(from to w.temperatureC) else if (m.key == "feel" && w.feelsLikeC != null) listOf(from to w.feelsLikeC) else emptyList()) + w.hourly.mapNotNull { h -> m.read(h)?.takeIf { it.isFinite() }?.let { h.at.epochSecond.toDouble() to it } }.filter { it.first > from - 3600 && (it.first > from + 600 || m.key != "temp" && m.key != "feel") }
            val q = p.sortedBy { it.first }.distinctBy { it.first }.filter { it.first < from + DAY + 7200 && it.first > from - 7200 }; return if (q.size < 6 || q.last().first < from + DAY * .6) null else DayLine(from, DoubleArray(q.size) { q[it].first }, DoubleArray(q.size) { q[it].second }, m) } }
}

/** Something that comes on the day, whatever part of the app it belongs to. */
internal class Ahead(val at: Double, val icon: ImageVector, val tint: Color, val title: String, val detail: String?, val open: String)
internal object Aheads {
    fun read(c: Context, w: WeatherSnapshot, now: Instant): List<Ahead> { val o = ArrayList<Ahead>(); val end = now.plusSeconds(36 * 3600); val zone = java.time.ZoneId.systemDefault()
        fun weatherAt(t: Instant): String? { val h = w.hourly.minByOrNull { abs(it.at.epochSecond - t.epochSecond) }?.takeIf { abs(it.at.epochSecond - t.epochSecond) < 5400 } ?: return null; val d = h.temperatureC ?: return null; val p = h.precipitationProbabilityPct ?: return "${Temp.of(d)}°"; return "${Temp.of(d)}°，" + (if (p >= 50) trd("記得帶傘") else if (p >= 30) say("降雨 {n}%", "n" to p) else trd("不太會下雨")) }
        runCatching { TaskStore.load(c).filter { !it.completed }.map { Instant.ofEpochMilli(it.dueMillis()) to it }.filter { it.first.isAfter(now.minusSeconds(3600)) && it.first.isBefore(end) }.forEach { (t, k) -> o += Ahead(t.epochSecond.toDouble(), Icons.Rounded.Checklist, Color(0xFF5856D6), k.title, k.note.ifBlank { null }, "tasks") } }
        runCatching { WeatherAlarmStore.load(c).mapNotNull { a -> WeatherAlarmTime.next(a, now.atZone(zone))?.takeIf { it.isBefore(end) }?.let { it to a } }.forEach { (t, a) -> o += Ahead(t.epochSecond.toDouble(), Icons.Rounded.Alarm, Color(0xFFFF9500), a.title.ifBlank { "天氣鬧鐘" }, weatherAt(t), "alarm") } }
        if (CalendarWeather.allowed(c)) runCatching { CalendarWeather.events(c, now, 2).filter { !it.allDay && it.begin.isBefore(end) && it.end.isAfter(now) }.take(6).forEach { e -> o += Ahead(e.begin.epochSecond.toDouble(), Icons.Rounded.CalendarMonth, Color(0xFFFF3B30), e.title, e.location.ifBlank { null }?.let(CalendarWeather::cleanPlace) ?: weatherAt(e.begin), "life:calendar") } }
        listOf(w.sunrise to "日出", w.sunset to "日落").forEach { (t, n) -> var x = t ?: return@forEach; while (x.isBefore(now)) x = x.plusSeconds(86400); if (x.isBefore(now.plusSeconds(24 * 3600))) o += Ahead(x.epochSecond.toDouble(), Icons.Rounded.WbTwilight, if (n == "日出") Color(0xFFFFB300) else Color(0xFFFF6B4A), n, null, "melt:SKY") }
        return o.sortedBy { it.at } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun DayPage(control: MeltControl, feed: MeltFeed, frame: MeltPageFrame, weather: WeatherSnapshot?, stale: Boolean, warnings: List<String>, acts: MeltActs) {
    val ui = LocalMeltUi.current ?: return; val c = LocalContext.current; val haptics = LocalHapticEngine.current; val clock = remember(weather?.timeZoneId) { Clock(weather?.timeZoneId) }; val now = feed.now; val soft = meltSoft; val ink = meltInk; val seg = control.show(Subject.DAY)
    if (weather == null) { MeltPage(Subject.DAY, control, frame, MeltTell({ "" }, { "—" }, { "" }), emptyList(), "正在取得天氣", null, { "" }, emptyList(), {}) {}; return }
    val gathered = LifeToday.rememberGathered(weather, warnings); val extras = rememberTodayExtras(weather); val from = remember(weather.fetchedAt, feed.minute / 1800) { now }; val m = Measure.of(seg); val lines = remember(weather, gathered?.pressure, from) { Measure.all.mapNotNull { q -> DayLine.of(q, weather, gathered?.pressure, from)?.let { q.key to it } }.toMap() }; val line = lines[seg] ?: lines["temp"]
    val bar = remember(from) { val old = ui.bars[Subject.DAY]?.takeIf { it.now > .01f }?.let { it.time(it.now) }; Bar((((old ?: from) - from) / DayLine.DAY).toFloat().coerceIn(0f, 1f), .1f, clicks = 24) { u -> from + DayLine.DAY * u } }
    LaunchedEffect(line) { val l = line ?: return@LaunchedEffect; val heat = when (m.key) { "temp", "feel" -> l.low.toFloat() to l.high.toFloat(); else -> 9f to 34f }; ui.curves.getValue(Subject.DAY).to(l.heights); ui.post { looks[0].apply { val new = pic == null; show(Pic.RIDGE, new); l.heights.copyInto(cGo); heat0 = heat.first; heat1 = heat.second; ramp = m.ramp; if (new) settle() } } }
    LaunchedEffect(weather.fetchedAt) { val cloud = when (weather.weatherCode) { 0 -> 0f; 1 -> .15f; 2 -> .45f; null -> .3f; else -> .9f }; ui.post { cloudy = cloud } }
    fun tone(v: Float) = if (m.key == "temp" || m.key == "feel") MeltTone.heat((line!!.low + (line.high - line.low) * v).toFloat()) else if (m.key == "uv") MeltTone.heat(9f + 25f * v) else MeltTone.rain(6f + 38f * v)
    /** The errand whose best hours lie on the strip. */ var errand by rememberSaveable { mutableStateOf<OutdoorMode?>(null) }; val best = remember(weather, feed.minute / 1800) { OutdoorMode.entries.associateWith { k -> WeatherInsightMath.windows(weather, k, Instant.ofEpochSecond(now.toLong())).firstOrNull()?.takeIf { !it.caution } } }; val span = errand?.let { best[it] }?.let { (it.hours.first().at.epochSecond.toDouble()) to (it.hours.last().at.epochSecond + 3600.0) }
    val opened = io.atmos.weather.ui.DetailCover.count; val events by produceState(emptyList<Ahead>(), weather.fetchedAt, feed.minute / 300, opened) { value = withContext(Dispatchers.IO) { Aheads.read(c, weather, Instant.now()) } }
    val night = remember(feed.light, from) { feed.light?.let { l -> val s = FloatArray(4); val o = FloatArray(4); BooleanArray(49) { l.at(from + DayLine.DAY * it / 48, s, o); s[1] < -.01f } } }; val path = remember { Path() }; val under = remember { Path() }; val shade = ink.copy(alpha = if (meltDark) .10f else .06f); val okay = MeltTone.green
    fun DrawScope.day() { night?.let { n -> var a = -1; for (i in 0..49) { val dark = i < 49 && n[i]; if (dark && a < 0) a = i; if (!dark && a >= 0) { drawRoundRect(shade, Offset(a / 48f * size.width, 0f), Size((min(48, i) - a) / 48f * size.width, size.height), CornerRadius(9.dp.toPx())); a = -1 } } }
        span?.let { (a, b) -> val x = ((a - from) / DayLine.DAY).toFloat().coerceIn(0f, 1f) * size.width; val y = ((b - from) / DayLine.DAY).toFloat().coerceIn(0f, 1f) * size.width; drawRoundRect(okay.copy(alpha = .22f), Offset(x, 0f), Size(max(4.dp.toPx(), y - x), size.height), CornerRadius(9.dp.toPx())) }
        if (line != null) curve(ui.curves.getValue(Subject.DAY), path, under, 5.dp.toPx()) { tone(it) }
        events.forEach { e -> val u = ((e.at - from) / DayLine.DAY).toFloat(); if (u in 0f..1f) drawCircle(e.tint, 3.dp.toPx(), Offset((u * size.width).coerceIn(3.dp.toPx(), size.width - 3.dp.toPx()), size.height - 3.dp.toPx())) } }
    fun hourAt(t: Double) = weather.hourly.minByOrNull { abs(it.at.epochSecond - t) }
    val tell = MeltTell({ clock.moment(bar.time(bar.now), from) }, { line?.let { m.say(it.value(bar.now)) } ?: "—" }, { if (bar.now < .01f) io.atmos.weather.domain.model.WeatherDescriptions.label(weather.condition, weather.weatherCode, weather.visibilityM, weather.isDay) else hourAt(bar.time(bar.now))?.let { hourlyWeatherName(it.weatherCode, clock.hour(bar.time(bar.now))) }.orEmpty() })
    fun oclock(t: Double) = clock.name(t, from) + " " + clock.hm((t / 1800).roundToInt() * 1800.0)
    /** The second time of a sentence says its day only when it is another one. */ fun then(t: Double, before: Double) = if (clock.name(t, from) == clock.name(before, from)) clock.hm((t / 1800).roundToInt() * 1800.0) else oclock(t)
    val sentence = if (line == null) "這裡拿不到往後的預報" else when (m.key) { "temp" -> if (line.lowAt < line.highAt) say("{a} 最涼 {x}，{b} 最熱 {y}", "a" to oclock(line.lowAt), "x" to m.say(line.least), "b" to then(line.highAt, line.lowAt), "y" to m.say(line.most)) else say("{b} 最熱 {y}，{a} 最涼 {x}", "a" to then(line.lowAt, line.highAt), "x" to m.say(line.least), "b" to oclock(line.highAt), "y" to m.say(line.most)); "feel" -> say("{b} 體感最熱，{y}", "b" to oclock(line.highAt), "y" to m.say(line.most)); "pop" -> if (line.most < 30) "24 小時內都不太會下雨" else say("{b} 最可能下雨，{y}", "b" to oclock(line.highAt), "y" to m.say(line.most)); "wind" -> say("{b} 風最大，{y}", "b" to oclock(line.highAt), "y" to m.say(line.most)); "hum" -> say("{b} 最潮濕，{y}", "b" to oclock(line.highAt), "y" to m.say(line.most)); "uv" -> if (line.most < 3) "紫外線不強" else say("{b} 紫外線最強，{y}", "b" to oclock(line.highAt), "y" to m.say(line.most)); else -> gathered?.pressure?.let { if (it.level == PressurePain.Level.CALM) "氣壓很穩" else it.level.advice } ?: "氣壓很穩" }
    val base = listOf("temp", "pop", "wind", "hum"); val shown = if (seg in base) base else base.take(3) + seg; fun pick(k: String) { haptics?.play(HapticEngine.Event.SELECT); control.pick(Subject.DAY, k) }
    MeltPage(Subject.DAY, control, frame, tell, shown.map { it to Measure.of(it).label }, sentence, if (line != null) bar else null, { u -> clock.moment(bar.time(u), from) }, listOf(0f to "現在", .25f to clock.hm(from + 21600), .5f to clock.hm(from + 43200), .75f to clock.hm(from + 64800), 1f to clock.name(from + 86400, from)), { day() }) {
        if (!stale && LifestyleAdvisor.isFresh(weather)) DayNote(weather, gathered, warnings, extras)
        MeltCard("d-best") { CardTitle("什麼時候出門", action = { acts.open("insights") }, trailing = "生活指數"); FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { OutdoorMode.entries.forEach { k -> MeltPill(k.title, when (k) { OutdoorMode.WALK -> Icons.Rounded.DirectionsWalk; OutdoorMode.COMMUTE -> Icons.Rounded.Work; else -> Icons.Rounded.LocalLaundryService }, on = errand == k, tint = MeltTone.green) { haptics?.play(HapticEngine.Event.SELECT); errand = if (errand == k) null else k; val w = best[k]; if (errand != null && w != null) bar.go(((w.hours[0].at.epochSecond - from) / DayLine.DAY).toFloat()) } } }
            val k = errand ?: OutdoorMode.WALK; val w = best[k]; Text(if (w == null) "24 小時內沒有合適的時段" else say("{a} 到 {b} 最合適", "a" to oclock(w.hours.first().at.epochSecond.toDouble()), "b" to clock.hm(w.hours.last().at.epochSecond + 3600.0)), Modifier.padding(top = 12.dp), color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold); if (w != null) Text(say("{t}°，降雨 {p}%", "t" to Temp.of(w.temperature), "p" to w.rain), color = soft, fontSize = 15.sp) }
        DayWear(weather, stale, acts)
        MeltCard("d-list") { CardTitle("接下來"); if (events.isEmpty()) Text("這一天半沒有別的事", Modifier.padding(bottom = 6.dp), color = soft, fontSize = 15.sp); events.take(8).forEachIndexed { i, e -> AheadRow(e, clock.name(e.at, from), clock.hm(e.at), i == min(8, events.size) - 1) { if (e.open.startsWith("melt:")) control.go(Subject.valueOf(e.open.substringAfter(':')), card = "k-moon") else acts.open(e.open) } }
            FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) { MeltPill("鬧鐘", Icons.Rounded.Alarm) { acts.open("alarm") }; MeltPill("事項", Icons.Rounded.Checklist) { acts.open("tasks") }; MeltPill("行事曆", Icons.Rounded.CalendarMonth) { acts.open("life:calendar") }; MeltPill("碼錶", Icons.Rounded.Timer) { acts.open("util:碼錶") } } }
        val tiles = remember(weather) { HomeDetailTiles.build(weather, Instant.now()) }
        MeltCard("d-more") { CardTitle("細節"); TileGrid(148.dp) { tiles.forEach { t -> val k = when (t.kind) { HomeDetailTiles.Kind.UV -> "uv"; HomeDetailTiles.Kind.FEELS -> "feel"; HomeDetailTiles.Kind.HUMIDITY -> "hum"; HomeDetailTiles.Kind.WIND -> "wind"; HomeDetailTiles.Kind.PRESSURE -> "press"; else -> null }?.takeIf { it in lines }
            MeltTile(t.label, t.value, t.caption, on = k != null && k == seg, tint = t.kind.tint(), icon = t.kind.icon(), onLong = { acts.open("util:氣象單位換算") }, onClick = if (k != null) ({ pick(k) }) else when (t.kind) { HomeDetailTiles.Kind.SUN -> ({ control.go(Subject.SKY, "moon", "k-moon") }); HomeDetailTiles.Kind.SNOW -> ({ control.go(Subject.ISLE, card = "t-snow") }); else -> null }) } }
            Spacer(Modifier.height(4.dp)); MeltRow(Icons.Rounded.Speed, Color(0xFFAF52DE), "氣壓不適", gathered?.pressure?.level?.label, onClick = { acts.open("life:pressure") }); MeltRow(Icons.Rounded.SwapHoriz, Color(0xFF00A5A0), "單位換算", onClick = { acts.open("util:氣象單位換算") }, last = true) }
        DayRoad(weather, acts); DayWeek(weather, clock)
        TellCard(Subject.DAY, acts.open)
    }
}

/** What matters today, in two or three plain lines. */
@Composable private fun DayNote(w: WeatherSnapshot, gathered: io.atmos.weather.life.LifeDigest.Context2?, warnings: List<String>, extras: io.atmos.weather.presentation.home.TodayExtras) { val c = LocalContext.current; val turn by LifeStore.changes.collectAsState(); val notes = listOfNotNull(extras.rainSoonSentence, extras.heatSentence, extras.compareSentence)
    val text = remember(w, gathered, turn, warnings, notes) { DailyDigest.build(DailyDigest.Inputs(w, gathered?.warnings ?: warnings, gathered?.pressure?.level, gathered?.closures ?: emptyList(), LifeStore.comfortBias(c), notes)) }.lines().filter { it.isNotBlank() }
    MeltCard("d-note") { CardTitle("今日重點"); text.forEachIndexed { i, s -> Text(s, Modifier.padding(top = if (i == 0) 0.dp else 5.dp), color = meltInk, fontSize = if (i == 0) 17.sp else 16.sp, lineHeight = 24.sp, fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal) }; TodayExtraRows(extras, meltInk, meltSoft) } }

/** What to put on and take along; how it feels today teaches the app the person's own scale. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun DayWear(w: WeatherSnapshot, stale: Boolean, acts: MeltActs) { val c = LocalContext.current; val turn by LifestylePreferenceStore.changes.collectAsState(); val plan: OutfitPlan = remember(w, stale, turn) { LifestyleAdvisor.recommend(w, LifestylePreferenceStore.mode(c), stale, preferences = LifestylePreferenceStore.load(c)) }; val g = remember(w, plan) { TodayGlance.build(w, plan) }; val tile = meltInk.copy(alpha = .07f)
    MeltCard("d-wear") { CardTitle("今日穿搭", action = { acts.open("outfit") }); TileGrid { MeltTile("穿什麼", if (stale) "—" else trd(g.wear), g.wearNote, icon = Icons.Rounded.Checkroom, tint = Color(0xFFFF7A59)); MeltTile("外套", if (stale) "—" else trd(g.coat), g.coatNote, icon = Icons.Rounded.Layers, tint = Color(0xFF5856D6)); MeltTile("雨具", if (stale) "—" else trd(g.rain), g.rainNote, icon = Icons.Rounded.Umbrella, tint = Color(0xFF0A84FF)) }
        if (!stale && plan.bring.isNotEmpty()) FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) { Text("記得帶", color = meltSoft, fontSize = 15.sp); plan.bring.forEach { Text(it, Modifier.clip(androidx.compose.foundation.shape.CircleShape).drawBehind { drawRect(tile) }.padding(horizontal = 11.dp, vertical = 6.dp), color = meltInk, fontSize = 15.sp) } }
        if (!stale) { Spacer(Modifier.height(12.dp)); TodayFeelRow(meltInk, meltSoft, tile) } } }

@Composable private fun AheadRow(e: Ahead, day: String, time: String, last: Boolean, tap: () -> Unit) = MeltRow(e.icon, e.tint, e.title, e.detail, "$time\n$day", onClick = tap, last = last)

/** Home, work and what lies between. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun DayRoad(w: WeatherSnapshot, acts: MeltActs) { val c = LocalContext.current; val opened = io.atmos.weather.ui.DetailCover.count; val home = remember(opened) { ComfortStore.place(c, "home") }; val work = remember(opened) { ComfortStore.place(c, "work") }
    val both by produceState<List<WeatherSnapshot?>>(listOf(null, null), home, work, w.fetchedAt) { value = listOf(home to "commute_home", work to "commute_work").map { (p, id) -> p?.let { (AppContainer.repository(c).load(it.city(id), false) as? WeatherLoadResult.Success)?.value } } }
    fun line(q: WeatherSnapshot?): String? { val p = q?.nextHours?.take(4)?.mapNotNull { it.precipitationProbabilityPct }?.maxOrNull() ?: return null; return if (p >= 50) "幾小時內會下雨" else if (p >= 30) say("降雨 {n}%", "n" to p) else "幾小時內不太會下雨" }
    MeltCard("d-go") { CardTitle("路上", action = { acts.open("briefing") }, trailing = if (home == null || work == null) null else "通勤設定"); if (home == null || work == null) Text("設定家和公司，這裡就會顯示兩邊的天氣。", Modifier.padding(bottom = 10.dp), color = meltSoft, fontSize = 15.sp, lineHeight = 21.sp) else listOf(Triple(home, both[0], true), Triple(work, both[1], false)).forEach { (p, q, first) -> MeltRow(if (first) Icons.Rounded.Home else Icons.Rounded.Work, if (first) MeltTone.green else MeltTone.violet, p.name, line(q), q?.let { "${Temp.of(it.temperatureC)}°" } ?: "—", last = !first) }
        FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) { if (home == null || work == null) MeltPill("設定家和公司", Icons.Rounded.Home) { acts.open("briefing") }; MeltPill("火車和高鐵", Icons.Rounded.Train) { acts.open("life:transit") }; MeltPill("開車", Icons.Rounded.DirectionsCar) { acts.open("life:transit") } } } }

/** The days after this one, on one scale. */
@Composable private fun DayWeek(w: WeatherSnapshot, clock: Clock) { val today = remember(w.fetchedAt) { w.fetchedAt.atZone(clock.zone).toLocalDate() }; val days = remember(w) { forecastDays(w, today) }; if (days.size < 2) return; val low = days.minOf { it.lowC!! }; val high = days.maxOf { it.highC!! }; val track = meltInk.copy(alpha = .1f); val ink = meltInk
    MeltCard("d-week") { CardTitle(say("{n} 天", "n" to days.size)); days.forEach { d -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { val noon = d.date.atTime(12, 0).atZone(clock.zone).toEpochSecond().toDouble(); Text(clock.name(noon, today.atTime(12, 0).atZone(clock.zone).toEpochSecond().toDouble()), Modifier.width(52.dp), color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1); Icon(weatherVector(d.weatherCode, 12), trd(hourlyWeatherName(d.weatherCode, 12)), Modifier.size(22.dp), tint = if ((d.precipitationProbabilityPct ?: 0) >= 50) MeltTone.blue else if ((d.weatherCode ?: 3) <= 2) MeltTone.amber else meltSoft)
        Text((d.precipitationProbabilityPct ?: 0).let { if (it >= 20) "$it%" else "" }, Modifier.width(48.dp).padding(start = 6.dp), color = MeltTone.blue, fontSize = 14.sp, maxLines = 1); Text("${Temp.of(d.lowC!!)}°", Modifier.width(36.dp), color = meltSoft, fontSize = 16.sp, maxLines = 1)
        Box(Modifier.weight(1f).height(6.dp).padding(horizontal = 6.dp).drawBehind { drawRoundRect(track, cornerRadius = CornerRadius(size.height)); val g = (high - low).coerceAtLeast(1.0); val a = ((d.lowC - low) / g * size.width).toFloat(); val b = ((d.highC!! - low) / g * size.width).toFloat(); drawRoundRect(Brush.horizontalGradient(listOf(MeltTone.heat(d.lowC.toFloat()), MeltTone.heat(d.highC.toFloat())), a, max(a + 1, b)), Offset(a, 0f), Size(max(size.height, b - a), size.height), CornerRadius(size.height)) }); Text("${Temp.of(d.highC!!)}°", Modifier.width(40.dp).padding(start = 6.dp), color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } } } }
