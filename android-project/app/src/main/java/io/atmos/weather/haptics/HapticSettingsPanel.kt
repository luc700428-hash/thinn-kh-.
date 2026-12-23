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
private class Sample(val event: HapticEngine.Event, val name: String, val icon: ImageVector, val colour: Long, val moves: Moves, val lasts: Int = 900)

private val samples = listOf(
    Sample(HapticEngine.Event.TAP, "點按", Icons.Rounded.TouchApp, 0xFF0A84FF, Moves.PRESS, 620),
    Sample(HapticEngine.Event.GEAR, "齒輪", Icons.Rounded.Settings, 0xFF8E8E93, Moves.SPIN, 900),
    Sample(HapticEngine.Event.TOGGLE_ON, "開關", Icons.Rounded.ToggleOn, 0xFF34C759, Moves.FLIP, 700),
    Sample(HapticEngine.Event.BUBBLE, "氣泡", Icons.Rounded.BubbleChart, 0xFF32ADE6, Moves.POP, 900),
    Sample(HapticEngine.Event.SNAP, "喀嚓", Icons.Rounded.ContentCut, 0xFFFF9F0A, Moves.SNIP, 620),
    Sample(HapticEngine.Event.SUCCESS, "成功", Icons.Rounded.CheckCircle, 0xFF30D158, Moves.CHECK, 900),
    Sample(HapticEngine.Event.CELEBRATE, "慶祝", Icons.Rounded.Celebration, 0xFFFF375F, Moves.BURST, 1200),
    Sample(HapticEngine.Event.WARNING, "提醒", Icons.Rounded.NotificationsActive, 0xFFFFB300, Moves.SWING, 1100),
    Sample(HapticEngine.Event.ERROR, "錯誤", Icons.Rounded.Close, 0xFFFF453A, Moves.SHAKE, 760),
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
    FxSounds()
    IOSV25SettingsGroup {
        FeelRow(engine, "震動回饋", "點按、滑動與天氣效果", Icons.Rounded.Vibration, 0xFFAF52DE, Moves.SHAKE, HapticEngine.Event.TOGGLE_ON, Fx.TOGGLE_ON, settings.enabled) { onChange(settings.copy(enabled = it)) }
        if (settings.enabled) {
            GlassDivider()
            // The slider answers with the strength it stands at, when it is let go.
            GlassTrackingSlider("觸覺強度", settings.master, onFinished = { engine.play(HapticEngine.Event.TAP, preview = true); FxSound.play(Fx.DRUM, .3f + .7f * settings.master) }) { onChange(settings.copy(master = it)) }
            GlassDivider()
            FeelRow(engine, "超強震動", "所有回饋、鬧鐘與地震警報都用馬達最大力道", Icons.Rounded.Bolt, 0xFFFF9500, Moves.PUNCH, HapticEngine.Event.ERROR, Fx.CRIT, settings.strong) { onChange(settings.copy(strong = it)) }
            GlassDivider()
            FeelRow(engine, "自然觸感回饋", "滾輪像齒輪、長按像氣泡彈開、刪除有喀嚓收尾", Icons.Rounded.BubbleChart, 0xFF34C759, Moves.POP, HapticEngine.Event.BUBBLE, Fx.BUBBLE, settings.natural) { onChange(settings.copy(natural = it)) }
            GlassDivider()
            FeelRow(engine, "鬧鐘隨音樂震動", "跟著內建鈴聲的鼓點與強弱跳動", Icons.Rounded.MusicNote, 0xFFFF2D55, Moves.BOUNCE, HapticEngine.Event.CELEBRATE, Fx.BEAT, settings.music) { onChange(settings.copy(music = it)) }
        }
    }
    if (settings.enabled) {
        Spacer(Modifier.height(18.dp))
        Text("試試每一種手感", color = palette.onSurface, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        samples.chunked(3).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { c, s -> SampleTile(s, engine, r * 3 + c, Modifier.weight(1f)) }
            }
        }
        IOSV25SettingsGroup {
            FeelRow(engine, "雨滴觸感", "下雨畫面的雨滴落下時", Icons.Rounded.WaterDrop, 0xFF32ADE6, Moves.FALL, HapticEngine.Event.RAIN_DROP, Fx.RAIN, settings.rainDrops) { onChange(settings.copy(rainDrops = it)) }
            GlassDivider()
            FeelRow(engine, "雷聲震動", "雷雨畫面打雷時", Icons.Rounded.Thunderstorm, 0xFF5856D6, Moves.FLASH, HapticEngine.Event.THUNDER, Fx.THUNDER, settings.thunder) { onChange(settings.copy(thunder = it)) }
            GlassDivider()
            FeelRow(engine, "靜音時安靜", "手機靜音時不播放天氣震動", Icons.Rounded.NotificationsOff, 0xFF8E8E93, Moves.SWING, HapticEngine.Event.SELECT, Fx.CARD, settings.respectSilentMode) { onChange(settings.copy(respectSilentMode = it)) }
        }
    }
    if (!engine.available) Text("此裝置目前未提供可用的震動馬達。", color = palette.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
}

/** How a picture moves with its feel. */
private enum class Moves { PRESS, SPIN, FLIP, POP, SNIP, CHECK, BURST, SWING, SHAKE, PUNCH, BOUNCE, FALL, FLASH }

/** One icon acting out its feel: [t] goes 0 to 1 once per try. Everything is read while drawing, so nothing recomposes. */
@Composable
private fun MovingIcon(icon: ImageVector, moves: Moves, t: () -> Float, size: androidx.compose.ui.unit.Dp, tint: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color = tint) {
    val pi = Math.PI.toFloat()
    fun ring(k: Float, turns: Float) = kotlin.math.sin(k * turns * 2f * pi) * (1f - k) * (1f - k)
    Box(contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size).graphicsLayer {
            val k = t(); if (k <= 0f || k >= 1f) return@graphicsLayer
            val u = this.size.height
            when (moves) {
                Moves.PRESS -> { val p = if (k < .22f) k / .22f else 1f - (k - .22f) / .78f; scaleX = 1f - .20f * p + .10f * ring(k, 2f); scaleY = scaleX; translationY = u * .10f * p }
                Moves.SPIN -> { val steps = 6; val s = k * steps; val f = s - kotlin.math.floor(s); val snap = (f * 3.2f).coerceAtMost(1f); rotationZ = (kotlin.math.floor(s) + snap + .12f * kotlin.math.sin(snap * pi)) / steps * 180f }
                Moves.FLIP -> { rotationY = 180f * (1f - (1f - k) * (1f - k)); translationX = u * .16f * ring(k, 2f); cameraDistance = 10f * density }
                Moves.POP -> { val s = if (k < .34f) 1f + .38f * k / .34f else if (k < .42f) 1.38f * (1f - (k - .34f) / .08f) else { val r = (k - .42f) / .58f; 1f - (1f - r).let { it * it * it } + .22f * ring(r, 1.5f) }; scaleX = s; scaleY = s }
                Moves.SNIP -> { val s = kotlin.math.abs(kotlin.math.sin(k * 2f * pi)) * (1f - k * .4f); scaleY = 1f - .34f * s; scaleX = 1f + .08f * s; rotationZ = -14f * s }
                Moves.CHECK -> { val s = if (k < .3f) k / .3f else 1f; val e = 1f + 2.4f * (s - 1f) * (s - 1f) * (s - 1f) + 1.4f * (s - 1f) * (s - 1f); scaleX = e.coerceAtLeast(0f) + .14f * ring(((k - .3f) / .7f).coerceIn(0f, 1f), 1.5f); scaleY = scaleX; rotationZ = -40f * (1f - s) }
                Moves.BURST -> { rotationZ = -20f * kotlin.math.sin(k.coerceAtMost(.25f) / .25f * pi) + 26f * ring(k, 3f); val s = 1f + .30f * kotlin.math.sin((k * 2f).coerceAtMost(1f) * pi); scaleX = s; scaleY = s }
                Moves.SWING -> { transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, .08f); rotationZ = 34f * ring(k, 4f) }
                Moves.SHAKE -> { translationX = u * .24f * ring(k, 7f); rotationZ = 9f * ring(k, 5f) }
                Moves.PUNCH -> { val s = 1f + .5f * ring(k, 3f); scaleX = s; scaleY = s; rotationZ = 16f * ring(k, 4f) }
                Moves.BOUNCE -> { val h = kotlin.math.abs(kotlin.math.sin(k * 3f * pi)) * (1f - k); translationY = -u * .46f * h; scaleY = 1f + .16f * h; scaleX = 1f - .10f * h; rotationZ = 12f * ring(k, 3f) }
                Moves.FALL -> { if (k < .34f) { val f = k / .34f; translationY = -u * 1.1f * (1f - f * f); alpha = (f * 3f).coerceAtMost(1f); scaleY = 1.12f; scaleX = .92f } else { val r = (k - .34f) / .66f; scaleY = 1f - .42f * ring(r, 2f).coerceAtLeast(-.5f); scaleX = 1f + .34f * ring(r, 2f); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f) } }
                Moves.FLASH -> { alpha = if (k < .5f && (k * 14f).toInt() % 2 == 1) .25f else 1f; val s = 1f + .24f * ring(k, 3f); scaleX = s; scaleY = s; translationX = u * .12f * ring(k, 8f) }
            }
        }, tint = tint)
        // Sparks, droplets and confetti that fly off it.
        if (moves == Moves.BURST || moves == Moves.POP || moves == Moves.FALL || moves == Moves.CHECK) androidx.compose.foundation.Canvas(Modifier.size(size)) {
            val k = t(); val from = when (moves) { Moves.POP -> .36f; Moves.FALL -> .34f; Moves.CHECK -> .26f; else -> .08f }
            if (k <= from || k >= 1f) return@Canvas
            val r = (k - from) / (1f - from); val out = 1f - (1f - r) * (1f - r); val n = if (moves == Moves.BURST) 14 else 8; val u = this.size.height
            for (i in 0 until n) {
                val a = if (moves == Moves.FALL) (-170f + i * 23f) * pi / 180f else (i * 360f / n + 12f) * pi / 180f; val far = u * (if (moves == Moves.BURST) .95f + (i % 3) * .28f else .82f) * out
                val at = center + androidx.compose.ui.geometry.Offset(kotlin.math.cos(a) * far, kotlin.math.sin(a) * far + (if (moves == Moves.FALL || moves == Moves.BURST) u * .9f * r * r else 0f) + (if (moves == Moves.FALL) u * .42f else 0f))
                val colour = if (moves == Moves.BURST) listOf(0xFFFF375F, 0xFFFFCC00, 0xFF34C759, 0xFF0A84FF, 0xFFBF5AF2)[i % 5].let { androidx.compose.ui.graphics.Color(it) } else ink
                drawCircle(colour.copy(alpha = (1f - r)), u * .07f * (1f - r * .5f), at)
            }
        }
    }
}

/** A switch with a picture that acts out what it does; switching it on plays a taste of it: seen, felt and heard at once. */
@Composable
private fun FeelRow(engine: HapticEngine, title: String, detail: String, icon: ImageVector, colour: Long, moves: Moves, event: HapticEngine.Event, fx: Fx, on: Boolean, change: (Boolean) -> Unit) {
    val palette = MaterialTheme.colorScheme; val reduce = rememberAppleReduceMotion(); val scope = rememberCoroutineScope()
    val act = remember { Animatable(0f) }; val source = remember { MutableInteractionSource() }
    fun taste() { engine.playBeats(HapticSignatures.of(event)); FxSound.play(fx); if (!reduce) scope.launch { act.snapTo(0f); act.animateTo(1f, tween(1100, easing = androidx.compose.animation.core.LinearEasing)); act.snapTo(0f) } }
    Row(Modifier.fillMaxWidth().clickable(source, null, role = Role.Button, onClickLabel = trd("試試看")) { taste() }.padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        val c = androidx.compose.ui.graphics.Color(colour)
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(c, androidx.compose.ui.graphics.Color.White, .24f), c))).graphicsLayer { alpha = if (on) 1f else .55f }, contentAlignment = Alignment.Center) {
            MovingIcon(icon, moves, { act.value }, 22.dp, androidx.compose.ui.graphics.Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 10.dp)) {
            Text(title, color = palette.onSurface, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = palette.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp)
        }
        GlassSwitch(on, { next -> change(next); if (next) taste() else FxSound.play(Fx.TOGGLE_OFF) }, Modifier.semantics { contentDescription = trd(title) })
    }
}

@Composable
private fun SampleTile(sample: Sample, engine: HapticEngine, index: Int, modifier: Modifier) {
    val palette = MaterialTheme.colorScheme
    val reduce = rememberAppleReduceMotion()
    val scope = rememberCoroutineScope()
    // One spring for the tile, kicked again by every beat with the speed of its strength; one ring; the icon acts out its feel.
    val punch = remember { Animatable(0f) }
    val ring = remember { Animatable(1f) }
    val act = remember { Animatable(0f) }
    val source = remember { MutableInteractionSource() }
    val colour = androidx.compose.ui.graphics.Color(sample.colour)
    // Now and then each picture shows by itself what it does, one after the other.
    if (!reduce) androidx.compose.runtime.LaunchedEffect(Unit) { delay(900L + index * 420L); while (true) { if (!act.isRunning) { act.snapTo(0f); act.animateTo(1f, tween(1000, easing = androidx.compose.animation.core.LinearEasing)); act.snapTo(0f) }; delay(7600) } }
    Column(modifier.graphicsLayer { val s = 1f + punch.value * .10f; scaleX = s; scaleY = s }.clip(RoundedCornerShape(20.dp)).background(palette.surface)
        .drawBehind {
            val r = ring.value
            if (r < 1f) { val at = androidx.compose.ui.geometry.Offset(size.width / 2f, 42.dp.toPx())
                drawCircle(colour.copy(alpha = .16f * (1f - r)), 26.dp.toPx() + 60.dp.toPx() * r, at)
                drawCircle(colour.copy(alpha = .55f * (1f - r)), 26.dp.toPx() + 34.dp.toPx() * r, at, style = Stroke(3.dp.toPx() * (1f - r) + .5f)) }
        }
        .clickable(source, null, role = Role.Button) {
            val beats = HapticSignatures.of(sample.event)
            engine.playBeats(beats); FxSound.play(Fx.of(sample.event))
            if (!reduce) scope.launch {
                launch { act.snapTo(0f); act.animateTo(1f, tween(sample.lasts, easing = androidx.compose.animation.core.LinearEasing)); act.snapTo(0f) }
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
        Box(Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colour.copy(alpha = .16f)), contentAlignment = Alignment.Center) { MovingIcon(sample.icon, sample.moves, { act.value }, 28.dp, colour) }
        Text(sample.name, color = palette.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
    }
}
