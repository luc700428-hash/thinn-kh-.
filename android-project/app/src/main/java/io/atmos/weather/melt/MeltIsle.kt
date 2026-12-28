package io.atmos.weather.melt

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.snow.PeakSnow
import io.atmos.weather.snow.SnowPeaks
import io.atmos.weather.ui.Temp
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.say
import kotlin.math.max
import kotlin.math.roundToInt
import io.atmos.weather.ui.AppText as Text

/** The whole island at one moment of the next day: how warm, where it rains, where the wind goes, what the clouds cover. */
@Composable internal fun IslePage(control: MeltControl, feed: MeltFeed, frame: MeltPageFrame, zone: String?, acts: MeltActs) {
    val ui = LocalMeltUi.current ?: return; val clock = remember { Clock("Asia/Taipei") }; val seg = control.show(Subject.ISLE); val f = feed.field; val now = feed.now; val soft = meltSoft; val ink = meltInk; val land = ui.points.land; val from = remember(f, feed.minute / 1800) { now }
    val bar = remember(from) { val old = ui.bars[Subject.ISLE]?.takeIf { it.now > .01f }?.let { it.time(it.now) }; Bar((((old ?: from) - from) / DAY).toFloat().coerceIn(0f, 1f), .085f, clicks = 24) { u -> from + DAY * u } }
    class Spot(val town: Town) { val name = town.shown; val x = land.x(town.lon); val z = land.z(town.lat); val high = land.height(x, z); fun temp(t: Double) = f?.degrees(x, z, high, t); fun wind(t: Double) = f?.wind(x, z, t); fun rain(t: Double) = f?.rain(x, z, t); fun cloud(t: Double) = f?.cloud(x, z, t) }
    val spots = remember(f, ui) { Towns.big.map { Spot(it) } }; val mine = remember(f, feed.place) { if (feed.here) Spot(Town(feed.name, feed.lat, feed.lon)) else null }
    fun read(s: Spot, t: Double): String = when (seg) { "wind" -> s.wind(t)?.let { say("{n} 公尺", "n" to "%.1f".format(java.util.Locale.ROOT, it)) }; "rain" -> s.rain(t)?.let { if (it < .1f) trd(wetName(0f)) else say("{n} 毫米", "n" to if (it < 1) "<1" else it.roundToInt()) }; "cloud" -> s.cloud(t)?.let { "${(it * 100).roundToInt()}%" }; else -> s.temp(t)?.let { "${Temp.of(it.toDouble())}°" } } ?: "—"
    LaunchedEffect(seg) { ui.post { looks[2].apply { show(Pic.ISLE, pic == null); lGo[0] = if (seg == "temp") 1f else 0f; lGo[1] = if (seg == "rain") 1f else 0f; lGo[2] = if (seg == "wind") 1f else 0f; lGo[3] = if (seg == "cloud") 1f else 0f; fieldGo = 1f } } }
    LaunchedEffect(f, seg, spots) { val v = FloatArray(33) { k -> val t = from + DAY * k / 32; val all = spots.mapNotNull { s -> when (seg) { "wind" -> s.wind(t); "rain" -> s.rain(t); "cloud" -> s.cloud(t); else -> s.temp(t)?.takeIf { _ -> s.high < .5f } } }; if (all.isEmpty()) 0f else if (seg == "rain" || seg == "wind") all.max() else all.average().toFloat() }; val lo = if (seg == "temp") v.min() - 2 else 0f; val hi = when (seg) { "temp" -> max(lo + 9, v.max() + 1); "wind" -> max(8f, v.max()); "rain" -> max(4f, v.max()); else -> 1f }; heat = lo to hi; ui.curves.getValue(Subject.ISLE).to(FloatArray(33) { ((v[it] - lo) / (hi - lo)).coerceIn(0f, 1f) }) }
    LaunchedEffect(spots, seg, mine, f) { ui.tags[Subject.ISLE] = if (f == null) emptyList() else listOfNotNull(mine?.let { s -> Tag(Pic.ISLE, s.x, s.high * 3.4f, s.z, 1) { trd(feed.spot) + " " + read(s, bar.time(bar.now)) } }) + spots.map { s -> Tag(Pic.ISLE, s.x, s.high * 3.4f, s.z, 0) { s.name + " " + read(s, bar.time(bar.now)) } } }
    val path = remember { Path() }; val under = remember { Path() }
    fun DrawScope.line() = curve(ui.curves.getValue(Subject.ISLE), path, under, 0f) { v -> when (seg) { "temp" -> MeltTone.heat(heat.first + (heat.second - heat.first) * v); "cloud" -> soft; else -> MeltTone.rain(6f + 38f * v) } }
    val who = mine ?: spots[0]; val hot = spots.mapNotNull { s -> s.temp(from)?.let { s to it } }; val gale = spots.mapNotNull { s -> s.wind(from)?.let { s to it } }.maxByOrNull { it.second }; val wet = spots.mapNotNull { s -> s.rain(from)?.let { s to it } }.maxByOrNull { it.second }
    val sentence = if (f == null) if (feed.fieldLost) "測站資料暫時拿不到，稍後會自己再試" else "正在取得全臺的測站" else when (seg) { "temp" -> say("最熱{a} {x}°，最冷{b} {y}°", "a" to hot.maxBy { it.second }.first.name, "x" to Temp.of(hot.maxOf { it.second }.toDouble()), "b" to hot.minBy { it.second }.first.name, "y" to Temp.of(hot.minOf { it.second }.toDouble())); "wind" -> gale?.let { say("風最大的是{a}，每秒 {n} 公尺", "a" to it.first.name, "n" to "%.1f".format(java.util.Locale.ROOT, it.second)) }.orEmpty(); "rain" -> if ((wet?.second ?: 0f) < .3f) "現在各地幾乎沒下雨" else say("雨最大的是{a}，每小時 {n} 毫米", "a" to wet!!.first.name, "n" to max(1, wet.second.roundToInt())); else -> { val part = spots.mapNotNull { it.cloud(from) }.average(); if (part < .3) "大部分地方看得到天空" else if (part < .7) "雲蓋住一半的天空" else "整座島都在雲下面" } }
    MeltPage(Subject.ISLE, control, frame, MeltTell({ clock.moment(bar.time(bar.now), from) }, { read(who, bar.time(bar.now)) }, { if (mine != null) trd(feed.name) else who.name }, words = seg == "rain"), listOf("temp" to "溫度", "rain" to "雨", "wind" to "風", "cloud" to "雲"), sentence, if (f != null) bar else null, { u -> clock.moment(bar.time(u), from) }, listOf(0f to "現在", .25f to clock.hm(from + 21600), .5f to clock.hm(from + 43200), .75f to clock.hm(from + 64800), 1f to clock.name(from + 86400, from)), { line() }) {
        if (f != null) MeltCard("t-towns") { CardTitle("各地"); val list = remember(spots, seg) { if (seg == "wind") spots.sortedByDescending { it.wind(from) ?: 0f } else if (seg == "rain") spots.sortedByDescending { it.rain(from) ?: 0f } else spots.sortedByDescending { it.temp(from) ?: 0f } }; val rule = ink.copy(alpha = .07f)
            list.forEachIndexed { i, s -> Row(Modifier.fillMaxWidth().drawBehind { if (i < list.lastIndex) drawLine(rule, Offset(0f, size.height), Offset(size.width, size.height), .75.dp.toPx()) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).drawBehind { drawRect(s.temp(bar.time(bar.now))?.let(MeltTone::heat) ?: soft) }); Text(s.name, Modifier.weight(1f).padding(start = 10.dp), color = ink, fontSize = 16.sp, maxLines = 1); if (seg != "temp") Roll(15.sp, FontWeight.Normal, soft, Modifier.padding(end = 14.dp)) { read(s, bar.time(bar.now)) } else Roll(15.sp, FontWeight.Normal, soft, Modifier.padding(end = 14.dp)) { s.wind(bar.time(bar.now))?.let { say("風 {n}", "n" to "%.1f".format(java.util.Locale.ROOT, it)) }.orEmpty() }; Box(Modifier.width(44.dp), Alignment.CenterEnd) { Roll(17.sp, FontWeight.SemiBold, ink) { s.temp(bar.time(bar.now))?.let { "${Temp.of(it.toDouble())}°" } ?: "—" } } } } }
        SnowCard(acts)
        TellCard(Subject.ISLE, acts.open) { MeltRow(Icons.Rounded.Layers, Color(0xFFA2845E), "看島底下的板塊和斷層", onClick = { acts.open("life:isle-deep") }) }
        Text("現在的溫度和風：中央氣象署測站。之後：Open-Meteo 預報，再用測站修正。", Modifier.padding(horizontal = 8.dp), color = soft, fontSize = 14.sp, lineHeight = 20.sp) }
}
private const val DAY = 86400.0
/** What the strip's lowest and highest mean, kept beside the curve that is drawn from them. */ private var heat = 5f to 34f

/** The mountains where it may snow within a day. */
@Composable private fun SnowCard(acts: MeltActs) { val peaks by produceState<List<PeakSnow>?>(null) { value = runCatching { SnowPeaks.read() }.getOrNull() }; val list = peaks ?: return; if (list.isEmpty()) return; val some = list.sortedByDescending { max(it.snow, it.ice) }; val top = some.take(if (some[0].snow >= 10) 5 else 3); val track = meltInk.copy(alpha = .1f)
    MeltCard("t-snow", tint = if (some[0].snow >= 30) Color(0xFF7FC4FF) else null) { CardTitle("哪裡會下雪", action = { acts.open("life:isle-snow") }, trailing = "24 小時內"); if (some[0].snow < 5 && some[0].ice < 5) Text("高山這一天都不會下雪", color = meltSoft, fontSize = 15.sp) else top.forEach { p -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Text(p.peak.label, Modifier.width(92.dp), color = meltInk, fontSize = 16.sp, maxLines = 1); Box(Modifier.weight(1f).height(8.dp).drawBehind { drawRoundRect(track, cornerRadius = CornerRadius(size.height)); drawRoundRect(Color(0xFF7FC4FF), Offset.Zero, Size(max(size.height, size.width * p.snow / 100f), size.height), CornerRadius(size.height), alpha = if (p.snow > 0) 1f else 0f) }); Text("${p.snow}%", Modifier.width(58.dp).padding(start = 12.dp), color = meltInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } }
        Spacer(Modifier.height(2.dp)) } }
