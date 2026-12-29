package io.atmos.weather.melt

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.alerts.LiveNotices
import io.atmos.weather.alerts.rememberLiveNotices
import io.atmos.weather.ui.trd
import java.time.Instant
import kotlin.math.max

/** What the authorities say right now, asked for once: the red card on the home page and 今天 read the same list. */
@Stable internal class MeltNews { var all by mutableStateOf<List<LiveNotices.Notice>>(emptyList()); var at by mutableStateOf(Instant.now()) }

/** Keeps the list that the cards of the home page share, without making either of them again for it. */
@Composable internal fun NewsLoop(news: MeltNews, weather: WeatherSnapshot?) { val (list, at) = rememberLiveNotices(weather); SideEffect { if (news.all != list) news.all = list; news.at = at } }

/** The warmth of the next twenty-four hours, as heights between 0 and 1 with what they stand for. */
internal class DayLine(val from: Double, private val at: DoubleArray, private val v: DoubleArray) {
    val low: Double; val high: Double; val heights: FloatArray; val lowAt: Double; val highAt: Double; val least: Double; val most: Double
    init { val s = DoubleArray(33) { value(it / 32f) }; val a = s.indices.minBy { s[it] }; val b = s.indices.maxBy { s[it] }; least = s[a]; most = s[b]; lowAt = from + DAY * a / 32; highAt = from + DAY * b / 32; val span = max(7.0, (most - least) * 1.15); low = (least + most) / 2 - span / 2; high = low + span; heights = FloatArray(33) { ((s[it] - low) / (high - low)).toFloat().coerceIn(0f, 1f) } }
    fun value(u: Float): Double { val t = from + DAY * u; if (t <= at[0]) return v[0]; for (i in 1 until at.size) if (t <= at[i]) { val f = (t - at[i - 1]) / (at[i] - at[i - 1]); return v[i - 1] * (1 - f) + v[i] * f }; return v.last() }
    companion object { const val DAY = 86400.0
        fun of(w: WeatherSnapshot, from: Double): DayLine? { val p = listOf(from to w.temperatureC) + w.hourly.mapNotNull { h -> h.temperatureC?.takeIf { it.isFinite() }?.let { h.at.epochSecond.toDouble() to it } }.filter { it.first > from + 600 }
            val q = p.sortedBy { it.first }.distinctBy { it.first }.filter { it.first < from + DAY + 7200 }; return if (q.size < 6 || q.last().first < from + DAY * .6) null else DayLine(from, DoubleArray(q.size) { q[it].first }, DoubleArray(q.size) { q[it].second }) } }
}

/** One sentence to the family that all is well. */
internal fun tellFamily(c: Context) { val s = trd("我平安，我這裡沒事。（thinn-khì 報平安）"); runCatching { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), trd("報平安")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
