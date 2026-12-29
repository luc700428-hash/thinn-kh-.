package io.atmos.weather.melt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.ocean.CompassDirections
import io.atmos.weather.ocean.MarineHour
import io.atmos.weather.sky.MeteorShowers
import io.atmos.weather.sky.SkyEphemeris
import io.atmos.weather.sky.StarSky
import io.atmos.weather.ui.Temp
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.say
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import io.atmos.weather.ui.AppText as Text

/** The sun, the moon and the planets over one place for a day, every quarter of an hour. */
internal class Heavens(val from: Double, val sun: FloatArray, val moon: FloatArray, val lit: Float, val phase: Double, val planets: List<Wanderer>, /** Rises and sets, newest first is never needed: sorted. */ val marks: List<Pair<String, Double>>, val moons: List<Pair<LocalDate, Double>>) {
    /** One planet of the night: when it can be seen and where it stands best. */
    class Wanderer(val planet: StarSky.Planet, val first: Double, val best: Double, val alt: Double, val side: String, val dusk: Boolean, val high: FloatArray)
    fun sun(u: Float) = at(sun, u); fun moon(u: Float) = at(moon, u); private fun at(a: FloatArray, u: Float): Float { val x = u.coerceIn(0f, 1f) * (a.size - 1.001f); val i = x.toInt(); return a[i] + (a[i + 1] - a[i]) * (x - i) }
    companion object { const val DAY = 86400.0; const val N = 97
        fun of(feed: MeltFeed, now: Double, zone: ZoneId): Heavens { val sun = FloatArray(N); val moon = FloatArray(N); var lit = 0f; var phase = 0.0; val z0 = Instant.ofEpochSecond(now.toLong()).atZone(zone)
            for (i in 0 until N) { val p = SkyEphemeris.position(feed.place, z0.plusSeconds((DAY * i / (N - 1)).toLong())); sun[i] = p.sunAltitude.toFloat(); moon[i] = p.moonAltitude.toFloat(); if (i == 0) { lit = p.fraction.toFloat(); phase = p.phase } }
            fun cross(a: FloatArray, up: String, down: String): List<Pair<String, Double>> = (1 until N).mapNotNull { i -> val x = a[i - 1] + .8f; val y = a[i] + .8f; if (x < 0 == y < 0) null else (if (y >= 0) up else down) to now + DAY * (i - 1 + x / (x - y)) / (N - 1) }
            val list = listOf(StarSky.Planet.VENUS, StarSky.Planet.JUPITER, StarSky.Planet.SATURN, StarSky.Planet.MARS, StarSky.Planet.MERCURY).mapNotNull { p -> val high = FloatArray(N); val az = DoubleArray(N); val v = StarSky.planet(p, Instant.ofEpochSecond(now.toLong() + 43200)).first; for (i in 0 until N) { val m = StarSky.skyToHorizon(Instant.ofEpochSecond(now.toLong() + (DAY * i / (N - 1)).toLong()), feed.lat, feed.lon); val h = StarSky.apply(m, v[0], v[1], v[2]); val (a, e) = StarSky.azAlt(h[0], h[1], h[2]); az[i] = a; high[i] = e.toFloat() }
                val need = if (p == StarSky.Planet.VENUS || p == StarSky.Planet.JUPITER) -5f else -8f; val seen = (0 until N).filter { high[it] > 9 && sun[it] < need }; if (seen.isEmpty()) return@mapNotNull null
                // Tonight only: one unbroken stretch, the first that comes.
                var end = 0; while (end + 1 < seen.size && seen[end + 1] == seen[end] + 1) end++; val run = seen.subList(0, end + 1); if (run.size < 2 && seen.size < 3) return@mapNotNull null; val best = run.maxBy { high[it] }; val a = run.first(); Wanderer(p, now + DAY * a / (N - 1), now + DAY * best / (N - 1), high[best].toDouble(), StarSky.compass(az[best]), a == 0 || sun[max(0, a - 2)] > need, high) }.sortedBy { it.first }
            return Heavens(now, sun, moon, lit, phase, list, (cross(sun, "日出", "日落") + cross(moon, "月出", "月落")).sortedBy { it.second }, (0..7).map { d -> val t = z0.plusDays(d.toLong()).withHour(21); t.toLocalDate() to SkyEphemeris.position(feed.place, t).phase }) } }
}
private fun seaWord(h: Double) = when { h < .6 -> "平靜"; h < 1.3 -> "小浪"; h < 2.5 -> "有浪"; h < 4 -> "大浪"; else -> "很危險" }

@Composable internal fun SkyPage(control: MeltControl, feed: MeltFeed, frame: MeltPageFrame, weather: WeatherSnapshot?, acts: MeltActs) {
    val ui = LocalMeltUi.current ?: return; val clock = remember(weather?.timeZoneId) { Clock(weather?.timeZoneId) }; val seg = control.show(Subject.SKY); val now = feed.now; val soft = meltSoft; val ink = meltInk; val from = remember(feed.minute / 1800, feed.place) { now }
    val sky by produceState<Heavens?>(null, from, feed.place) { value = withContext(Dispatchers.Default) { runCatching { Heavens.of(feed, from, clock.zone) }.getOrNull() } }
    val bar = remember(from) { val old = ui.bars[Subject.SKY]?.takeIf { it.now > .01f }?.let { it.time(it.now) }; Bar((((old ?: from) - from) / DAY).toFloat().coerceIn(0f, 1f), .06f, clicks = 24) { u -> from + DAY * u } }; val sea = feed.sea; val hours = remember(sea) { sea?.hours.orEmpty().filter { it.waveHeight != null } }
    fun wave(t: Double): MarineHour? = hours.minByOrNull { abs(it.at.epochSecond - t) } ?: sea?.current
    LaunchedEffect(seg) { val go = when (seg) { "star" -> 1f; "sea" -> -1f; else -> 0f }; ui.post { looks[4].apply { show(Pic.SKY, pic == null); lookGo = go } } }
    LaunchedEffect(seg, sky, hours) { val s = sky; ui.curves.getValue(Subject.SKY).to(FloatArray(33) { k -> val u = k / 32f; when (seg) { "sea" -> { val most = max(1.6, hours.maxOfOrNull { it.waveHeight ?: 0.0 } ?: 1.6); ((wave(from + DAY * u)?.waveHeight ?: 0.0) / most).toFloat().coerceIn(0f, 1f) }; "star" -> s?.let { (-it.sun(u) / 18f).coerceIn(0f, 1f) * (1f - .35f * it.lit * (it.moon(u) / 40f).coerceIn(0f, 1f)) } ?: 0f; else -> s?.let { ((it.moon(u) + 12f) / 100f).coerceIn(0f, 1f) } ?: 0f } }) }
    val path = remember { Path() }; val under = remember { Path() }; val day = remember { Path() }; val gold = Color(0xFFFFB02E); val silver = if (meltDark) Color(0xFFDDE6FF) else Color(0xFF6E7FB8)
    fun DrawScope.arcs() { val s = sky ?: return; if (seg == "moon") { day.rewind(); for (i in 0..64) { val y = size.height * (1 - ((s.sun(i / 64f) + 12f) / 100f).coerceIn(0f, 1f)); if (i == 0) day.moveTo(0f, y) else day.lineTo(size.width * i / 64f, y) }; drawPath(day, gold, style = Stroke(2.5.dp.toPx())); val y = size.height * (1 - .12f); drawLine(soft.copy(alpha = .35f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx()) }
        curve(ui.curves.getValue(Subject.SKY), path, under, 0f) { v -> when (seg) { "sea" -> MeltTone.rain(8f + 36f * v); "star" -> androidx.compose.ui.graphics.lerp(Color(0xFF7C8BD8), Color(0xFF5B49C9), v); else -> silver } } }
    val high = weather?.weatherCode?.let { it >= 3 } == true; val shower = remember(from) { val d = Instant.ofEpochSecond(from.toLong()).atZone(clock.zone).toLocalDate(); MeteorShowers.upcoming(d).firstOrNull { it.second >= d } }
    fun planetAt(u: Float): Heavens.Wanderer? { val s = sky ?: return null; if (s.sun(u) > -5f) return null; val i = (u * (Heavens.N - 1)).roundToInt(); return s.planets.filter { it.high[i] > 9 }.minByOrNull { StarSky.Planet.entries.indexOf(it.planet).let { k -> if (k == 1) 0 else if (k == 3) 1 else k + 2 } } }
    val tell = when (seg) { "sea" -> MeltTell({ clock.moment(bar.time(bar.now), from) }, { wave(bar.time(bar.now))?.waveHeight?.let { say("{n} 公尺", "n" to "%.1f".format(java.util.Locale.ROOT, it)) } ?: "—" }, { sea?.place?.name.orEmpty() }); "star" -> MeltTell({ clock.moment(bar.time(bar.now), from) }, { val s = sky; if (s == null) "—" else if (s.sun(bar.now) > -5f) "白天" else planetAt(bar.now)?.planet?.label ?: "星空" }, { val s = sky; if (s == null) "" else if (s.sun(bar.now) > -5f) s.marks.firstOrNull { it.first == "日落" && it.second > bar.time(bar.now) }?.let { say("{t} 日落", "t" to clock.hm(it.second)) }.orEmpty() else planetAt(bar.now)?.let { p -> val i = (bar.now * (Heavens.N - 1)).roundToInt(); say("高 {n}°", "n" to p.high[i].roundToInt()) } ?: "" }, words = true)
        else -> MeltTell({ clock.moment(bar.time(bar.now), from) }, { sky?.let { say("月亮 {n}%", "n" to (it.lit * 100).roundToInt()) } ?: "—" }, { sky?.let { trd(SkyEphemeris.phaseName(it.phase)) + " · " + (if (it.moon(bar.now) > 0) say("高 {n}°", "n" to it.moon(bar.now).roundToInt()) else trd("在地平線下")) }.orEmpty() }, words = true) }
    val s = sky; val sentence = when (seg) { "sea" -> if (sea == null) if (feed.seaLost) "海況暫時拿不到" else "正在取得海況" else { val most = hours.filter { it.at.epochSecond > now - 3600 && it.at.epochSecond < now + DAY }.maxByOrNull { it.waveHeight ?: 0.0 }; val v = most?.waveHeight ?: sea.current.waveHeight ?: 0.0; when { v < 1 -> "海面平靜，浪不到 1 公尺"; v < 2.5 -> say("浪最高 {n} 公尺，下水要小心", "n" to "%.1f".format(java.util.Locale.ROOT, v)); else -> say("浪最高 {n} 公尺，不要靠近海邊", "n" to "%.1f".format(java.util.Locale.ROOT, v)) } }
        "star" -> { val p = s?.planets?.minByOrNull { StarSky.Planet.entries.indexOf(it.planet).let { k -> if (k == 1) 0 else if (k == 3) 1 else k + 2 } }; if (s == null) "" else if (high) "雲太多，今晚不容易看到星星" else if (p == null) "今晚沒有亮的行星，看星座正好" else say(if (p.dusk) "天一黑就找得到{p}，在{d}方" else "{t} 以後看得到{p}，在{d}方", "t" to clock.hm(p.first), "p" to trd(p.planet.label), "d" to trd(p.side)) }
        else -> s?.marks?.firstOrNull { it.first.startsWith("月") && it.second > now }?.let { say(if (it.first == "月出") "月亮 {t} 升起" else "月亮 {t} 落下", "t" to clock.moment(it.second, from)).replace(Regex("(?<=[\\u4e00-\\u9fff]) (?=[\\u4e00-\\u9fff])"), "") } ?: "今天看不到月亮升起" }
    MeltPage(Subject.SKY, control, frame, tell, listOf("moon" to "日月", "star" to "星空", "sea" to "海"), sentence, if (seg == "sea" && sea == null) null else bar, { u -> clock.moment(bar.time(u), from) }, listOf(0f to "現在", .25f to clock.hm(from + 21600), .5f to clock.hm(from + 43200), .75f to clock.hm(from + 64800), 1f to clock.name(from + 86400, from)), { arcs() }) {
        MeltCard("k-moon") { CardTitle("日月", action = { acts.open("sky") }, trailing = "月相和方位"); TileGrid(140.dp) { s?.marks?.take(4)?.forEach { (n, t) -> MeltTile(n, clock.hm(t), clock.name(t, from), icon = if (n.startsWith("月")) Icons.Rounded.Bedtime else if (n == "日出") Icons.Rounded.WbSunny else Icons.Rounded.WbTwilight, tint = if (n.startsWith("月")) silver else gold, onClick = { control.pick(Subject.SKY, "moon"); bar.go(((t - from) / DAY).toFloat()) }) } }; if (s != null) { Spacer(Modifier.height(14.dp)); val dark = meltDark; Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { s.moons.forEachIndexed { i, (d, p) -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(28.dp)) { moon(p, dark) }; Text(if (i == 0) "今" else "一二三四五六日"[d.dayOfWeek.value - 1].toString(), Modifier.padding(top = 5.dp), color = soft, fontSize = 14.sp) } } } } }
        MeltCard("k-star") { CardTitle("今晚看得到", action = { acts.open("stars") }, trailing = "星圖"); if (s != null && s.planets.isEmpty()) Text("沒有亮的行星", color = soft, fontSize = 15.sp); s?.planets?.forEach { p -> val when0 = if (p.first <= s.from + 1) trd("現在") else if (p.dusk) trd("入夜後") else say("{t} 以後", "t" to clock.hm(p.first)); MeltRow(Icons.Rounded.Star, Color(p.planet.color).let { androidx.compose.ui.graphics.lerp(it, Color(0xFF8A6A3A), .35f) }, p.planet.label, say("{t}，{d}方，高 {n}°", "t" to when0, "d" to trd(p.side), "n" to p.alt.roundToInt()), onClick = { control.pick(Subject.SKY, "star"); bar.go(((p.best - from) / DAY).toFloat()) }) }
            if (shower != null) MeltRow(Icons.Rounded.AutoAwesome, Color(0xFF5B8DEF), shower.first.name, say("{m}/{d} 最多", "m" to shower.second.monthValue, "d" to shower.second.dayOfMonth), onClick = { acts.open("stars") }, last = true); MeltPill("舉起手機對著天空找", Icons.Rounded.Star, Modifier.padding(top = 12.dp)) { acts.open("stars") } }
        MeltCard("k-sea") { val h = wave(now); CardTitle(if (sea != null) "海 · " + sea.place.name else "海", action = { acts.open("marine") }, trailing = h?.waveHeight?.let(::seaWord)); if (sea == null) Text(if (feed.seaLost) "海況暫時拿不到" else "正在取得海況", color = soft, fontSize = 15.sp) else if (h != null) { TileGrid { MeltTile("浪高", h.waveHeight?.let { say("{n} 公尺", "n" to "%.1f".format(java.util.Locale.ROOT, it)) } ?: "—", h.waveDirection?.let { trd(CompassDirections.name(it)) }, on = seg == "sea", onClick = { control.pick(Subject.SKY, "sea") }); MeltTile("間隔", h.wavePeriod?.let { say("{n} 秒", "n" to it.roundToInt()) } ?: "—", null); MeltTile("海溫", h.seaTemperature?.let { "${Temp.of(it)}°" } ?: "—", null); if (h.swellHeight != null) MeltTile("湧浪", say("{n} 公尺", "n" to "%.1f".format(java.util.Locale.ROOT, h.swellHeight)), h.swellDirection?.let { trd(CompassDirections.name(it)) }); if (h.currentMs != null) MeltTile("海流", say("{n} 公尺/秒", "n" to "%.1f".format(java.util.Locale.ROOT, h.currentMs)), h.currentDirection?.let { trd(CompassDirections.name(it)) }) } } }
        TellCard(Subject.SKY, acts.open)
        Text("日月星辰是用曆書公式算的。海況：Open-Meteo 模式預報，下水前請看中央氣象署的公告。", Modifier.padding(horizontal = 8.dp), color = soft, fontSize = 14.sp, lineHeight = 20.sp) }
}
private const val DAY = 86400.0

/** The moon as it looks on one evening: [phase] runs from new at -180 through full at 0 to new again. */
private fun DrawScope.moon(phase: Double, dark: Boolean) { val r = size.minDimension / 2; val c = Offset(size.width / 2, size.height / 2); val lit = if (dark) Color(0xFFF3EFDF) else Color(0xFFF1C95A); drawCircle(if (dark) Color.White.copy(alpha = .13f) else Color.Black.copy(alpha = .10f), r, c); val k = cos(Math.toRadians(phase)).toFloat(); val p = Path(); val right = phase < 0; val box = Rect(c.x - r, c.y - r, c.x + r, c.y + r); p.arcTo(box, -90f, if (right) 180f else -180f, true); val w = abs(k) * r; p.arcTo(Rect(c.x - w, c.y - r, c.x + w, c.y + r), 90f, if ((k > 0) == right) 180f else -180f, false); p.close(); drawPath(p, lit) }
