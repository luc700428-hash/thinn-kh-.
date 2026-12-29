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

/** The towns whose names lie on the island: a few from afar, those round one's own place from close by. */
internal class Town(val name: String, val lat: Double, val lon: Double, /** In Latin letters, for languages that do not read Han. */ private val latin: String? = null) { val shown get() = if (latin != null && !I18n.current.hanScript()) latin else trd(name) }
internal object Towns { val big = listOf(Town("臺北", 25.04, 121.52), Town("新竹", 24.81, 120.97), Town("臺中", 24.15, 120.67), Town("嘉義", 23.48, 120.45), Town("臺南", 22.99, 120.20), Town("高雄", 22.63, 120.30), Town("恆春", 22.00, 120.74), Town("臺東", 22.76, 121.14), Town("花蓮", 23.98, 121.60), Town("宜蘭", 24.75, 121.75), Town("玉山", 23.47, 120.957), Town("澎湖", 23.57, 119.58)); @Volatile private var all: List<Town>? = null
    fun load(c: android.content.Context) { if (all == null) all = runCatching { val a = org.json.JSONObject(c.assets.open("locations/taiwan_townships.json").bufferedReader().use { it.readText() }).getJSONArray("places"); (0 until a.length()).map { a.getJSONObject(it) }.map { Town(it.getString("name").substringAfterLast("· "), it.getDouble("lat"), it.getDouble("lon"), it.optJSONArray("aliases")?.optString(0)?.removeSuffix(" District")?.removeSuffix(" Township")?.removeSuffix(" City")?.takeIf { n -> n.isNotBlank() && n[0] < 'ɐ' }) } }.getOrDefault(emptyList()) }
    /** Up to nine, not nearer to each other than a name is wide. */ fun near(lat: Double, lon: Double): List<Town> { val o = ArrayList<Town>(); for (t in all.orEmpty().sortedBy { far(lat, lon, it.lat, it.lon) }) { if (o.size >= 9 || far(lat, lon, t.lat, t.lon) > 32) break; if (far(lat, lon, t.lat, t.lon) > 5 && o.all { far(it.lat, it.lon, t.lat, t.lon) > 6.5 }) o += t }; return o }
    fun far(a: Double, b: Double, c: Double, d: Double) = io.atmos.weather.comfort.RainGauges.distanceKm(a, b, c, d) }

internal suspend fun <T> calmly(f: suspend () -> T): T? = try { f() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
