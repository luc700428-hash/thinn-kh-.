package io.atmos.weather.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.melt.MeltTone
import io.atmos.weather.melt.OwnRain
import io.atmos.weather.widgets.game.say
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import io.atmos.weather.ui.AppText as Text

/** How much fell here in the last two days, hour by hour. Part of the card of the radar, so it needs no place of its own. */
@Composable internal fun PastRain(lat: Double, lon: Double, ink: Color, soft: Color) { val c = LocalContext.current
    val past by produceState<List<Pair<Instant, Double>>?>(null, lat, lon) { value = withContext(Dispatchers.IO) { try { PastHours.read(c, lat, lon) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } } }
    past?.let { PastRainBars(it.map { h -> h.second }, ink, soft) }
}
@Composable internal fun PastRainBars(list: List<Double>, ink: Color, soft: Color) { val sum = list.sum(); if (list.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 14.dp).testTag("past-rain")) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text("這兩天下了多少", Modifier.weight(1f), color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text(if (sum <= 0.0) "沒有下雨" else say("{n} 毫米", "n" to if (sum < 10) "%.1f".format(Locale.ROOT, sum) else sum.roundToInt().toString()), color = if (sum <= 0.0) soft else ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        if (sum > 0.0) { Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(44.dp)) { val top = max(2.0, list.max()); val step = size.width / list.size; list.forEachIndexed { i, mm -> val dry = mm < .05; val h = if (dry) 3.dp.toPx() else 5.dp.toPx() + (mm / top).pow(.6).toFloat() * (size.height - 5.dp.toPx()); drawRoundRect(if (dry) soft else MeltTone.rain(OwnRain.dbz(mm)), Offset(i * step + step * .16f, size.height - h), Size(step * .68f, h), CornerRadius(step * .34f), alpha = if (dry) .3f else 1f) } }
            Row(Modifier.fillMaxWidth().padding(top = 5.dp), Arrangement.SpaceBetween) { listOf("前天", "昨天", "現在").forEach { Text(it, color = soft, fontSize = 14.sp) } } } }
}
internal object PastHours { @Volatile private var kept: Triple<String, Long, List<Pair<Instant, Double>>>? = null
    suspend fun read(c: Context, lat: Double, lon: Double): List<Pair<Instant, Double>> { val key = "%.2f,%.2f".format(Locale.ROOT, lat, lon); val now = System.currentTimeMillis(); kept?.takeIf { it.first == key && now - it.second < 1_800_000L }?.let { return it.third }
        val s = io.atmos.weather.satellite.SatelliteSource.request("https://api.open-meteo.com/v1/forecast?latitude=${"%.3f".format(Locale.ROOT, lat)}&longitude=${"%.3f".format(Locale.ROOT, lon)}&hourly=precipitation&past_hours=48&forecast_hours=1&timezone=GMT", 200_000).toString(Charsets.UTF_8); val h = org.json.JSONObject(s).getJSONObject("hourly"); val t = h.getJSONArray("time"); val v = h.getJSONArray("precipitation")
        return (0 until min(48, t.length())).map { java.time.LocalDateTime.parse(t.getString(it)).toInstant(java.time.ZoneOffset.UTC) to v.optDouble(it, 0.0).let { x -> if (x.isFinite()) x else 0.0 } }.also { kept = Triple(key, now, it) } }
}
