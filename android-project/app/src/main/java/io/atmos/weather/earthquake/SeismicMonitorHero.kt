package io.atmos.weather.earthquake

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.MapChrome
import kotlin.math.log10

/** The network's largest acceleration over the last two minutes, one sample per frame. */
@Stable
internal class SeismicTrace(private val capacity: Int = 120) {
    private val values = FloatArray(capacity)
    private var head = 0
    var count by mutableIntStateOf(0); private set
    /** Bumped on every sample so the drawing (and only the drawing) follows. */
    var revision by mutableIntStateOf(0); private set

    fun push(pga: Double) {
        values[head] = (if (pga.isFinite()) pga.coerceIn(0.0, 2000.0) else 0.0).toFloat()
        head = (head + 1) % capacity
        if (count < capacity) count++
        revision++
    }

    /** Oldest first. */
    fun snapshot(): FloatArray = FloatArray(count) { i -> values[(head - count + i + capacity) % capacity] }
}

/**
 * 即時監測 at the top of the sheet: whether the land is quiet or shaking, how many stations are
 * reporting, the on/off switch, and a seismograph of the last two minutes underneath.
 */
@Composable
internal fun MonitorHero(region: SeismicRegion.Kind, health: SeismicFeedState, maxI: Double?, stations: Int, trace: SeismicTrace,
                         graph: Boolean, reduceMotion: Boolean, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val shaking = (maxI ?: -9.0) >= 1.0 && health == SeismicFeedState.LIVE
    val accent by animateColorAsState(when {
        !enabled -> Color(0xFF9AA8B4)
        shaking -> if ((maxI ?: 0.0) >= 3.0) Color(0xFFFFB551) else Color(0xFF60CFFF)
        health == SeismicFeedState.LIVE -> Color(0xFF59E8AD)
        else -> Color(0xFFFFC069)
    }, tween(400), label = "hero-accent")
    val title = when {
        !enabled -> "即時監測已關閉"
        region == SeismicRegion.Kind.MALAYSIA -> if (health == SeismicFeedState.LIVE) "監看鄰近地震中" else "正在連線"
        health != SeismicFeedState.LIVE && health != SeismicFeedState.STALE -> "正在連線測站"
        shaking -> "偵測到搖晃 · 震度 ${SeismicLiveIntensity.grade(maxI!!)}"
        region == SeismicRegion.Kind.JAPAN -> "日本各地平靜"
        else -> "全台平靜"
    }
    val subtitle = when (health) {
        SeismicFeedState.LIVE -> if (region == SeismicRegion.Kind.MALAYSIA) "EMSC · MetMalaysia" else "$stations 個測站即時更新"
        SeismicFeedState.STALE -> "測站暫停更新"
        SeismicFeedState.STOPPED -> "開啟後會即時顯示測站搖晃"
        else -> "連線中"
    }
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape)
        .background(Brush.verticalGradient(listOf(accent.copy(alpha = .16f), Color.White.copy(alpha = .03f))))
        .border(.6.dp, accent.copy(alpha = .28f), shape).testTag("seismic-monitor-hero").padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(accent.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(accent))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("即時監測", color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
                Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp)
                Text(subtitle, color = accent, fontSize = 14.sp)
            }
            io.atmos.weather.ui.GlassSwitch(checked = enabled, onCheckedChange = onToggle)
        }
        if (graph && enabled) {
            Spacer(Modifier.height(10.dp))
            Seismograph(trace, accent, Modifier.fillMaxWidth().height(54.dp))
        }
    }
}

/** A thin trace on a faint grid, quiet near the baseline; a log scale so a jolt stands out. */
@Composable
private fun Seismograph(trace: SeismicTrace, ink: Color, modifier: Modifier) {
    Canvas(modifier.semantics { contentDescription = "最近兩分鐘的最大地動加速度" }) {
        trace.revision
        val w = size.width; val h = size.height
        val grid = Color.White.copy(alpha = .07f)
        for (k in 1..3) drawLine(grid, Offset(0f, h * k / 4f), Offset(w, h * k / 4f), 1f)
        val v = trace.snapshot()
        if (v.size < 2) { drawLine(ink.copy(alpha = .5f), Offset(0f, h * .78f), Offset(w, h * .78f), 2.dp.toPx()); return@Canvas }
        // 0.1 gal at the baseline, 1000 gal at the top.
        fun y(g: Float) = h * .9f - ((log10(g.coerceAtLeast(.1f)) + 1f) / 4f).coerceIn(0f, 1f) * h * .82f
        val step = w / 119f
        val start = w - (v.size - 1) * step
        val line = Path(); val area = Path()
        v.forEachIndexed { i, g ->
            val x = start + i * step; val yy = y(g)
            if (i == 0) { line.moveTo(x, yy); area.moveTo(x, h); area.lineTo(x, yy) } else { line.lineTo(x, yy); area.lineTo(x, yy) }
        }
        area.lineTo(w, h); area.close()
        drawPath(area, Brush.verticalGradient(listOf(ink.copy(alpha = .28f), Color.Transparent)))
        drawPath(line, ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(ink, 3.5.dp.toPx(), Offset(w, y(v.last())))
    }
}

/** 台灣 ▾ in the header: which monitor to show (automatic follows the viewed city). */
@Composable
internal fun SeismicRegionButton(region: SeismicRegion.Kind, automatic: Boolean, onRegion: (SeismicRegion.Kind?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.height(MapChrome.ButtonSize).clip(RoundedCornerShape(99.dp)).background(MapChrome.Glass)
            .border(.6.dp, Color.White.copy(alpha = .18f), RoundedCornerShape(99.dp))
            .clickable(onClickLabel = "切換地區") { open = true }.padding(start = 12.dp, end = 8.dp).testTag("seismic-region-button"),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Public, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(region.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Icon(Icons.Rounded.ExpandMore, null, tint = Color.White.copy(alpha = .7f), modifier = Modifier.size(20.dp))
        }
        DropdownMenu(open, { open = false }, containerColor = Color(0xFF1B222C), shape = RoundedCornerShape(18.dp)) {
            @Composable fun item(label: String, on: Boolean, pick: SeismicRegion.Kind?) = DropdownMenuItem(
                text = { Text(label, color = Color.White, fontSize = 16.sp) },
                trailingIcon = { if (on) Icon(Icons.Rounded.Check, null, tint = MapChrome.Sky) },
                onClick = { open = false; onRegion(pick) })
            item("自動（依所在城市）", automatic, null)
            SeismicRegion.Kind.entries.forEach { k -> item(k.label, !automatic && k == region, k) }
        }
    }
}
