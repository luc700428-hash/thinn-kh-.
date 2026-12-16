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

@Composable
private fun CardTitle(title: String, note: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(title, color = HomeInk.primary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(note, color = HomeInk.secondary, fontSize = 14.sp, maxLines = 1)
    }
}

// ── 接下來 2 小時降雨 ─────────────────────────────────────────────────────────────

/**
 * The next two hours in 15-minute bars: when the rain starts, how long it lasts, how hard. Bars rise
 * left to right, the heaviest one glows, and a soft pulse marks 現在. One plain sentence says it all.
 */
@Composable
internal fun HomeNowcastCard(snapshot: WeatherSnapshot, preview: List<RainSoon.Slot>? = null) {
    val point = snapshot.city.coordinate
    val outlook by produceState<Result<RainSoon.Outlook?>?>(null, point, snapshot.fetchedAt) {
        val slots = preview ?: RainSoon.fetch(point.latitude, point.longitude)
        val at = preview?.firstOrNull()?.at ?: Instant.now()
        value = if (slots == null) Result.failure(IllegalStateException()) else Result.success(RainSoon.outlook(slots, at))
    }
    val o = outlook?.getOrNull()
    io.atmos.weather.ui.ThinnAtmospherePanel(accent = Color(0xFF4DA3FF)) {
        Column(Modifier.fillMaxWidth().padding(20.dp).testTag("home-nowcast")) {
            CardTitle("接下來 2 小時降雨", "每 15 分鐘")
            Spacer(Modifier.height(10.dp))
            AnimatedContent(when {
                outlook == null -> "正在讀取 15 分鐘降雨預報…"
                o == null -> "暫時無法取得 15 分鐘降雨預報"
                else -> tr(o.sentence())
            }, transitionSpec = { (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 3 }) togetherWith fadeOut(tween(140)) }, label = "nowcast") {
                Text(it, color = HomeInk.primary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp)
            }
            Spacer(Modifier.height(14.dp))
            NowcastBars(o?.slots.orEmpty(), loading = outlook == null)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("現在", "30 分", "1 小時", "1.5 小時", "2 小時").forEach { Text(it, color = HomeInk.secondary, fontSize = 14.sp) }
            }
        }
    }
}

@Composable
private fun NowcastBars(slots: List<RainSoon.Slot>, loading: Boolean) {
    val count = 9
    val grow = rise(slots.map { it.mm }, count)
    // 現在 brightens once when the bars arrive (no endless loop: the home page stays still and light).
    val pulse by animateFloatAsState(if (slots.isEmpty()) .35f else 1f, tween(900, easing = FastOutSlowInEasing), label = "pulse")
    val track = HomeInk.tile
    val peak = slots.indices.maxByOrNull { slots[it].mm }?.takeIf { slots[it].mm >= .2 }
    val describe = if (slots.isEmpty()) tr("降雨長條圖") else slots.mapIndexed { i, s -> "${i * 15} 分 ${"%.1f".format(s.mm * 4)} mm/h" }.joinToString("，")
    Canvas(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = describe }) {
        val gap = 6.dp.toPx()
        val bw = (size.width - gap * (count - 1)) / count
        val maxH = size.height
        for (i in 0 until count) {
            val x = i * (bw + gap)
            drawRoundRect(track, Offset(x, 0f), Size(bw, maxH), CornerRadius(bw / 2.4f))
            val s = slots.getOrNull(i) ?: continue
            val mmh = s.mm * 4
            if (mmh < .1) { // dry: a small resting stub
                val h = 4.dp.toPx() * grow[i]
                drawRoundRect(Color(0x664DA3FF), Offset(x, maxH - h), Size(bw, h), CornerRadius(bw / 2.4f))
                continue
            }
            // Logarithmic height: drizzle is visible, a downpour fills the bar.
            val k = (ln(1 + mmh) / ln(1 + 30.0)).toFloat().coerceIn(.12f, 1f)
            val h = maxH * k * grow[i]
            val top = when { mmh >= 15 -> Color(0xFF2A5BFF); mmh >= 4 -> Color(0xFF3D86FF); else -> Color(0xFF6CB8FF) }
            if (i == peak) drawCircle(Brush.radialGradient(listOf(top.copy(alpha = .45f), Color.Transparent), Offset(x + bw / 2, maxH - h), bw * 1.6f),
                bw * 1.6f, Offset(x + bw / 2, maxH - h))
            drawRoundRect(Brush.verticalGradient(listOf(top, Color(0xFF9AD0FF)), maxH - h, maxH), Offset(x, maxH - h), Size(bw, h), CornerRadius(bw / 2.4f))
        }
        // 現在: a soft pulsing line at the first bar.
        drawLine(Color(0xFF4DA3FF).copy(alpha = if (loading) .2f else pulse), Offset(bw / 2, 0f), Offset(bw / 2, maxH), 2.dp.toPx(), StrokeCap.Round)
    }
}

// ── 熱傷害指數 ─────────────────────────────────────────────────────────────────

/**
 * Heat stress now (a gauge whose needle swings to the reading), today's peak and the next twelve
 * hours as coloured capsules, with one line on what to do.
 */
@Composable
internal fun HomeHeatCard(snapshot: WeatherSnapshot) {
    val zone = zoneOf(snapshot)
    val now = remember(snapshot.fetchedAt) { HeatStress.now(snapshot) }
    // From the moment the reading was taken, so the strip and the gauge describe the same weather.
    val from = remember(snapshot.fetchedAt) { maxOf(snapshot.observedAt, Instant.now().minusSeconds(3 * 3600L)) }
    val peak = remember(snapshot.fetchedAt) { HeatStress.peakToday(snapshot, from, zone) }
    val ahead = remember(snapshot.fetchedAt) { HeatStress.ahead(snapshot, from, 12) }
    val reading = now ?: ahead.firstOrNull() ?: return
    val level = reading.level
    val color = Color(level.color)
    val reduce = rememberAppleReduceMotion()
    val needle = remember(reading.wbgt) { Animatable(if (reduce) reading.wbgt.toFloat() else 20f) }
    LaunchedEffect(reading.wbgt) { if (!reduce) needle.animateTo(reading.wbgt.toFloat(), spring(.55f, 90f)) }
    io.atmos.weather.ui.ThinnAtmospherePanel(accent = color) {
        Column(Modifier.fillMaxWidth().padding(20.dp).testTag("home-heat")) {
            CardTitle("熱傷害指數", "估算值")
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(118.dp), contentAlignment = Alignment.Center) {
                    HeatGauge(needle.value)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 18.dp)) {
                        Text("%.1f".format(reading.wbgt), color = HomeInk.primary, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                        Text(level.word, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(level.advice, color = HomeInk.primary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
                    peak?.takeIf { it.wbgt > reading.wbgt + .4 }?.let { p ->
                        Spacer(Modifier.height(6.dp))
                        val at = DateTimeFormatter.ofPattern("HH:mm").format(p.at.atZone(zone))
                        Text(tr("今天最高 %.1f（%s）").let { String.format(it, p.wbgt, at) } + " · " + tr(p.level.word),
                            color = HomeInk.secondary, fontSize = 14.sp)
                    }
                }
            }
            if (ahead.size >= 4) {
                Spacer(Modifier.height(14.dp))
                val grow = rise(ahead.map { it.wbgt }, ahead.size, 35)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ahead.forEachIndexed { i, r ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(HomeInk.tile)) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(grow[i].coerceIn(0f, 1f)).clip(RoundedCornerShape(5.dp)).background(Color(r.level.color)))
                            }
                            if (i % 3 == 0) Text(DateTimeFormatter.ofPattern("H").format(r.at.atZone(zone)) + tr("時"), color = HomeInk.secondary, fontSize = 14.sp, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("依溫度、濕度、風與日照估算；低 < 27、注意 27–31、警戒 31–33、危險 ≥ 33", color = HomeInk.secondary, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun HeatGauge(value: Float) {
    val track = HomeInk.tile
    Canvas(Modifier.fillMaxSize()) {
        val stroke = 11.dp.toPx()
        val r = size.minDimension / 2 - stroke
        val c = Offset(size.width / 2, size.height / 2 + 6.dp.toPx())
        val start = 150f; val sweep = 240f
        val lo = 20f; val hi = 36f
        fun angle(v: Float) = start + sweep * ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
        val tl = Offset(c.x - r, c.y - r); val sz = Size(r * 2, r * 2)
        drawArc(track, start, sweep, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        listOf(20f to 27f to 0xFF34C759, 27f to 31f to 0xFFFFCC00, 31f to 33f to 0xFFFF9500, 33f to 36f to 0xFFFF3B30).forEach { (range, col) ->
            val (a, b) = range
            drawArc(Color(col).copy(alpha = .9f), angle(a), angle(b) - angle(a) - .8f, false, tl, sz, style = Stroke(stroke * .55f, cap = StrokeCap.Butt))
        }
        val a = Math.toRadians(angle(value).toDouble())
        val tip = Offset(c.x + cos(a).toFloat() * (r - 2.dp.toPx()), c.y + sin(a).toFloat() * (r - 2.dp.toPx()))
        drawCircle(Color.White, 7.dp.toPx(), tip)
        drawCircle(Color(HeatStress.level(value.toDouble()).color), 4.5.dp.toPx(), tip)
    }
}

// ── 跟昨天、去年比 ──────────────────────────────────────────────────────────────

/** Today against yesterday and the same day last year: a headline, three rows and three rising bars. */
@Composable
internal fun HomeCompareCard(snapshot: WeatherSnapshot, preview: WeatherCompare.Result? = null) {
    val ctx = LocalContext.current
    val point = snapshot.city.coordinate
    val zone = zoneOf(snapshot)
    val result by produceState<Result<WeatherCompare.Result?>?>(null, point, snapshot.fetchedAt) {
        value = Result.success(preview ?: WeatherCompare.load(ctx, point.latitude, point.longitude, zone))
    }
    val r = result?.getOrNull()
    io.atmos.weather.ui.ThinnAtmospherePanel(accent = Color(0xFFFFB35C)) {
        Column(Modifier.fillMaxWidth().padding(20.dp).testTag("home-compare")) {
            CardTitle("跟昨天、去年比", "同一來源比較")
            Spacer(Modifier.height(10.dp))
            AnimatedContent(when {
                result == null -> tr("正在比較…")
                r == null || !r.any -> tr("暫時無法取得比較資料")
                else -> tr(WeatherCompare.headline(r) ?: "")
            }, transitionSpec = { (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 3 }) togetherWith fadeOut(tween(140)) }, label = "compare") {
                Text(it, color = HomeInk.primary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            if (r == null || !r.any) return@Column
            Spacer(Modifier.height(12.dp))
            val rows = listOfNotNull(
                r.vsYesterdayNow?.let { Triple("現在 vs 昨天這時候", r.sameHourYesterdayC to r.nowC, it) },
                r.vsYesterdayHigh?.let { Triple("今天最高 vs 昨天最高", r.highYesterdayC to r.highTodayC, it) },
                r.vsLastYearHigh?.let { Triple("今天最高 vs 去年今天", r.highLastYearC to r.highTodayC, it) })
            rows.forEachIndexed { i, (label, pair, delta) ->
                CompareRow(label, pair.first, pair.second, delta, i)
                if (i < rows.lastIndex) Spacer(Modifier.height(8.dp))
            }
            val bars = listOfNotNull(r.highLastYearC?.let { "去年今天" to it }, r.highYesterdayC?.let { "昨天" to it }, r.highTodayC?.let { "今天" to it })
            if (bars.size >= 2) {
                Spacer(Modifier.height(14.dp))
                Text("最高溫", color = HomeInk.secondary, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                val grow = rise(bars.map { it.second }, bars.size, 90)
                val lo = bars.minOf { it.second } - 3; val hi = bars.maxOf { it.second }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
                    bars.forEachIndexed { i, (label, v) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${Temp.of(v)}°", color = HomeInk.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            val frac = (((v - lo) / (hi - lo).coerceAtLeast(1.0)).toFloat().coerceIn(.18f, 1f) * grow[i])
                            val col = Color(io.atmos.weather.widgets.CardTheme.temperatureColor(v))
                            Box(Modifier.height(72.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth(.62f).fillMaxHeight(frac).clip(RoundedCornerShape(10.dp))
                                .background(Brush.verticalGradient(listOf(col, col.copy(alpha = .55f)))))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(label, color = if (i == bars.lastIndex) HomeInk.primary else HomeInk.secondary, fontSize = 14.sp,
                                fontWeight = if (i == bars.lastIndex) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareRow(label: String, before: Double?, after: Double?, deltaC: Double, index: Int) {
    val warmer = deltaC >= 1.0; val cooler = deltaC <= -1.0
    val tint = when { warmer -> Color(0xFFFF8A3D); cooler -> Color(0xFF3D9BFF); else -> HomeInk.secondary }
    val shown = deltaC
    val reduce = rememberAppleReduceMotion()
    val count = remember(deltaC) { Animatable(if (reduce) abs(shown).toFloat() else 0f) }
    LaunchedEffect(deltaC) { if (!reduce) { kotlinx.coroutines.delay(120L * index); count.animateTo(abs(shown).toFloat(), tween(700, easing = FastOutSlowInEasing)) } }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(HomeInk.tile).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = HomeInk.secondary, fontSize = 14.sp, maxLines = 1)
            Text("${before?.let { Temp.of(it).toString() + "°" } ?: "—"}  →  ${after?.let { Temp.of(it).toString() + "°" } ?: "—"}",
                color = HomeInk.primary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.clip(CircleShape).background(tint.copy(alpha = .16f)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(when { warmer -> "↑"; cooler -> "↓"; else -> "＝" }, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            Text(if (!warmer && !cooler) tr("差不多") else "${Temp.gap(count.value.toDouble())}°", color = tint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}
