package io.atmos.weather.presentation.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.History
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.comfort.RainSoon
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.insights.HeatStress
import io.atmos.weather.insights.WeatherCompare
import io.atmos.weather.ui.Temp
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.tr
import io.atmos.weather.ui.AppText as Text
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

private fun zoneOf(w: WeatherSnapshot) = runCatching { ZoneId.of(w.timeZoneId) }.getOrDefault(ZoneId.systemDefault())

/** Bars rise one after another; with 減少動態效果 they are simply there. */
@Composable
private fun rise(key: Any?, count: Int, stagger: Int = 55): List<Float> {
    val reduce = rememberAppleReduceMotion()
    val anims = remember(key, count) { List(count) { Animatable(if (reduce) 1f else 0f) } }
    LaunchedEffect(key, count) {
        if (!reduce) anims.forEachIndexed { i, a ->
            launch { kotlinx.coroutines.delay(i * stagger.toLong()); a.animateTo(1f, spring(.62f, 220f)) }
        }
    }
    return anims.map { it.value }
}

/**
 * The three r93 extras, folded into 今日概況 instead of standing as cards of their own:
 * the minute rain forecast, heat stress on warm days, and today against yesterday and last year.
 * Loaded once per refresh; [TodayExtraRows] draws them inside 接下來, and 今日重點 mentions the
 * ones worth a sentence.
 */
internal data class TodayExtras(
    /** The next two hours, only when it is reachable. */
    val rain: RainSoon.Outlook? = null,
    /** Heat stress now, only on days that get near 注意. */
    val heat: HeatStress.Reading? = null,
    val compare: ComparePicture? = null,
) {
    /** For 今日重點: rain on its way, real heat, and a change from yesterday people will feel. */
    val rainSoonSentence get() = rain?.takeIf { !it.dry }?.sentence()
    val heatSentence get() = heat?.level?.takeIf { it >= HeatStress.Level.CAUTION }?.let {
        when (it) {
            HeatStress.Level.CAUTION -> "熱傷害注意，多補水、適時休息"
            HeatStress.Level.WARNING -> "熱傷害警戒，避免正午曝曬"
            else -> "熱傷害危險，盡量待在涼爽室內"
        }
    }
    val compareSentence get() = compare?.takeIf { abs(it.nowDelta ?: 0.0) >= 4.0 }?.headline
}

@Composable
internal fun rememberTodayExtras(snapshot: WeatherSnapshot, rainPreview: List<RainSoon.Slot>? = null, comparePreview: WeatherCompare.Result? = null): TodayExtras {
    val ctx = LocalContext.current
    val point = snapshot.city.coordinate
    val zone = zoneOf(snapshot)
    // The day's worst heat (now or later today), only once it reaches 注意.
    val heat = remember(snapshot.fetchedAt) {
        val from = maxOf(snapshot.observedAt, Instant.now().minusSeconds(3 * 3600L))
        listOfNotNull(HeatStress.now(snapshot), HeatStress.peakToday(snapshot, from, zone)).maxByOrNull { it.wbgt }
            ?.takeIf { it.level >= HeatStress.Level.CAUTION }
    }
    var rainAbout by remember { mutableStateOf(false) }
    val beat = io.atmos.weather.alerts.rememberRainBeat(rainPreview == null) { rainAbout }
    val rain by produceState<RainSoon.Outlook?>(null, point, snapshot.fetchedAt, beat) {
        // r120: the same blend of forecast and rain gauges as the 即時降雨 card and the sky.
        value = if (rainPreview != null) RainSoon.outlook(rainPreview, rainPreview.firstOrNull()?.at ?: Instant.now())
            else io.atmos.weather.comfort.RainNow.outlook(point.latitude, point.longitude)
        rainAbout = io.atmos.weather.comfort.RainNow.about(value)
    }
    val compare by produceState<WeatherCompare.Result?>(comparePreview, point, snapshot.fetchedAt) {
        if (comparePreview == null) value = WeatherCompare.load(ctx, point.latitude, point.longitude, zone)
    }
    return TodayExtras(rain, heat, compare?.takeIf { it.any }?.let { comparePicture(snapshot, it) })
}

/**
 * The rain line of 接下來: the minute forecast's sentence when rain is due within two hours (with a
 * small strip of 15-minute bars), otherwise the hour-by-hour sentence it already had.
 */
@Composable
internal fun TodayRainLine(hourly: String, extras: TodayExtras, ink: Color, soft: Color) {
    val soon = extras.rain?.takeIf { !it.dry }
    Row(verticalAlignment = Alignment.Top) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Umbrella, null, Modifier.padding(top = 2.dp).size(18.dp), tint = Color(0xFF4F95E0))
        Spacer(Modifier.width(8.dp))
        Text(soon?.let { tr(it.sentence()) } ?: hourly, color = ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    }
    androidx.compose.animation.AnimatedVisibility(soon != null,
        enter = fadeIn(tween(260)) + androidx.compose.animation.expandVertically(spring(1f, 300f)),
        exit = fadeOut(tween(160)) + androidx.compose.animation.shrinkVertically(spring(1f, 300f))) {
        Column(Modifier.padding(start = 26.dp, top = 8.dp)) {
            NowcastBars(soon?.slots.orEmpty())
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("現在", color = soft, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("1 小時", color = soft, fontSize = 14.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text("2 小時", color = soft, fontSize = 14.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
}

/** 接下來's other lines: how today compares, and heat stress on warm days. */
@Composable
internal fun TodayExtraRows(extras: TodayExtras, ink: Color, soft: Color) {
    extras.compare?.let { c ->
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Top) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.History, null, Modifier.padding(top = 2.dp).size(18.dp), tint = Color(0xFFE8A23B))
            Spacer(Modifier.width(8.dp))
            Text(c.line, color = ink, fontSize = 15.sp, lineHeight = 22.sp)
        }
    }
    extras.heat?.let { h ->
        Spacer(Modifier.height(4.dp))
        val color = Color(h.level.color)
        Row(verticalAlignment = Alignment.Top) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Thermostat, null, Modifier.padding(top = 2.dp).size(18.dp), tint = color)
            Spacer(Modifier.width(8.dp))
            Text("熱傷害" + h.level.word, color = color, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Text(h.level.advice, color = ink, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun NowcastBars(slots: List<RainSoon.Slot>) {
    val count = 9
    val grow = rise(slots.map { it.mm }, count)
    val track = HomeInk.tile
    val describe = slots.mapIndexed { i, s -> "${i * 15} 分 ${"%.1f".format(s.mm * 4)} mm/h" }.joinToString("，")
    Canvas(Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = describe }) {
        val gap = 5.dp.toPx()
        val bw = (size.width - gap * (count - 1)) / count
        val maxH = size.height
        val base = 3.dp.toPx()
        for (i in 0 until count) {
            val x = i * (bw + gap)
            val mmh = (slots.getOrNull(i)?.mm ?: 0.0) * 4
            if (mmh < .1) { // dry: a quiet baseline dash
                drawRoundRect(track, Offset(x, maxH - base), Size(bw, base), CornerRadius(base / 2))
                continue
            }
            // Logarithmic height: drizzle is visible, a downpour fills the bar.
            val k = (ln(1 + mmh) / ln(1 + 30.0)).toFloat().coerceIn(.14f, 1f)
            val h = (maxH * k * grow[i]).coerceAtLeast(base)
            val top = when { mmh >= 15 -> Color(0xFF2A5BFF); mmh >= 4 -> Color(0xFF3D86FF); else -> Color(0xFF6CB8FF) }
            drawRoundRect(Brush.verticalGradient(listOf(top, top.copy(alpha = .55f)), maxH - h, maxH), Offset(x, maxH - h), Size(bw, h), CornerRadius(5.dp.toPx()))
        }
    }
}

/**
 * Today against yesterday and last year, said in one line with the numbers this page already
 * shows. The differences come from one model run over both days (so they measure weather, not
 * two thermometers) and are applied to this page's own figures: today's high is the 7 天預報 high.
 */
internal data class ComparePicture(val headline: String, val nowDelta: Double?, val line: String)

internal fun comparePicture(snapshot: WeatherSnapshot, r: WeatherCompare.Result): ComparePicture? {
    val zone = zoneOf(snapshot)
    val today = snapshot.fetchedAt.atZone(zone).toLocalDate()
    val high = snapshot.daily.firstOrNull { it.date == today }?.highC ?: snapshot.maxTempC ?: r.highTodayC
    val headline = WeatherCompare.headline(r) ?: return null
    val parts = mutableListOf(headline)
    // The high against yesterday and against this date last year, in this page's numbers.
    if (high != null) {
        r.vsYesterdayHigh?.let { d -> parts += "昨天最高 ${Temp.of(high - d)}°" }
        r.vsLastYearHigh?.let { d -> parts += "去年今天 ${Temp.of(high - d)}°" }
    }
    return ComparePicture(headline, r.vsYesterdayNow, parts.joinToString(" · "))
}
