package io.atmos.weather.haptics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.*
import io.atmos.weather.ui.AppText as Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One feel to try: its name and picture. */
private class Sample(val event: HapticEngine.Event, val name: String, val icon: ImageVector)

private val samples = listOf(
    Sample(HapticEngine.Event.TAP, "點按", Icons.Rounded.TouchApp),
    Sample(HapticEngine.Event.GEAR, "齒輪", Icons.Rounded.Settings),
    Sample(HapticEngine.Event.TOGGLE_ON, "開關", Icons.Rounded.ToggleOn),
    Sample(HapticEngine.Event.BUBBLE, "氣泡", Icons.Rounded.BubbleChart),
    Sample(HapticEngine.Event.SNAP, "喀嚓", Icons.Rounded.ContentCut),
    Sample(HapticEngine.Event.SUCCESS, "成功", Icons.Rounded.CheckCircle),
    Sample(HapticEngine.Event.CELEBRATE, "慶祝", Icons.Rounded.Celebration),
    Sample(HapticEngine.Event.WARNING, "提醒", Icons.Rounded.NotificationsActive),
    Sample(HapticEngine.Event.ERROR, "錯誤", Icons.Rounded.Close),
)

/**
 * 設定 → 震動回饋 (26.1): strength first, then every feel the app uses as a tile. A tile plays its
 * real pattern and moves with it, beat by beat, so what you see and what you feel are one thing.
 */
@Composable
internal fun HapticSettingsPanel(settings: HapticSettings, engine: HapticEngine, onChange: (HapticSettings) -> Unit) {
    val palette = MaterialTheme.colorScheme
    if (settings.enabled) {
        Text("自然觸感", color = palette.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("畫面和震動同一拍，也能直接用手指玩", color = palette.onSurfaceVariant, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        // Out to the edges of the page, past its side margins.
        NaturalStage(engine, Modifier.layout { m, c ->
            val more = 40.dp.roundToPx(); val p = m.measure(c.copy(maxWidth = c.maxWidth + more, minWidth = 0)); layout(p.width - more, p.height) { p.place(-more / 2, 0) }
        })
        Spacer(Modifier.height(20.dp))
    }
    IOSV25SettingsGroup {
        GlassToggle("震動回饋", "點按、滑動與天氣效果", settings.enabled) { onChange(settings.copy(enabled = it)) }
        if (settings.enabled) {
            GlassDivider()
            GlassTrackingSlider("觸覺強度", settings.master) { onChange(settings.copy(master = it)) }
            GlassDivider()
            GlassToggle("超強震動", "所有回饋、鬧鐘與地震警報都用馬達最大力道", settings.strong) { onChange(settings.copy(strong = it)) }
            GlassDivider()
            GlassToggle("自然觸感回饋", "滾輪像齒輪、長按像氣泡彈開、刪除有喀嚓收尾", settings.natural) { onChange(settings.copy(natural = it)) }
            GlassDivider()
            GlassToggle("鬧鐘隨音樂震動", "跟著內建鈴聲的鼓點與強弱跳動", settings.music) { onChange(settings.copy(music = it)) }
        }
    }
    if (settings.enabled) {
        Spacer(Modifier.height(18.dp))
        Text("試試每一種手感", color = palette.onSurface, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        samples.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { SampleTile(it, engine, Modifier.weight(1f)) }
            }
        }
        IOSV25SettingsGroup {
            GlassToggle("雨滴觸感", "下雨畫面的雨滴落下時", settings.rainDrops) { onChange(settings.copy(rainDrops = it)) }
            GlassDivider()
            GlassToggle("雷聲震動", "雷雨畫面打雷時", settings.thunder) { onChange(settings.copy(thunder = it)) }
            GlassDivider()
            GlassToggle("靜音時安靜", "手機靜音時不播放天氣震動", settings.respectSilentMode) { onChange(settings.copy(respectSilentMode = it)) }
        }
    }
    if (!engine.available) Text("此裝置目前未提供可用的震動馬達。", color = palette.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun SampleTile(sample: Sample, engine: HapticEngine, modifier: Modifier) {
    val palette = MaterialTheme.colorScheme
    val reduce = rememberAppleReduceMotion()
    val scope = rememberCoroutineScope()
    // One spring for the icon, kicked again by every beat with the speed of its strength; one ring.
    val punch = remember { Animatable(0f) }
    val ring = remember { Animatable(1f) }
    val source = remember { MutableInteractionSource() }
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(palette.surface)
        .drawBehind {
            val r = ring.value
            if (r < 1f) drawCircle(palette.primary.copy(alpha = .45f * (1f - r)), 26.dp.toPx() + 34.dp.toPx() * r,
                androidx.compose.ui.geometry.Offset(size.width / 2f, 42.dp.toPx()), style = Stroke(3.dp.toPx() * (1f - r) + .5f))
        }
        .clickable(source, null, role = Role.Button) {
            val beats = HapticSignatures.of(sample.event)
            engine.playBeats(beats)
            if (!reduce) scope.launch {
                beats.forEach { b ->
                    delay(b.delayMs.toLong())
                    launch { ring.snapTo(0f); ring.animateTo(1f, tween(420)) }
                    launch { punch.animateTo(0f, spring(dampingRatio = .28f, stiffness = 900f), initialVelocity = 7.5f * b.scale) }
                    delay(HapticSignatures.pulseMs(b.primitive))
                }
            }
        }
        .semantics(mergeDescendants = true) { contentDescription = trd("試震：${sample.name}") }
        .padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).graphicsLayer {
            val s = 1f + punch.value; scaleX = s; scaleY = s; rotationZ = punch.value * 40f
        }.clip(androidx.compose.foundation.shape.CircleShape).background(palette.onSurface.copy(alpha = .06f)),
            contentAlignment = Alignment.Center) { Icon(sample.icon, null, Modifier.size(26.dp), tint = palette.onSurface) }
        Text(sample.name, color = palette.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
    }
}
