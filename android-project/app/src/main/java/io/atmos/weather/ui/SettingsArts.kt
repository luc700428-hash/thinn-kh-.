package io.atmos.weather.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.AppText as Text
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The animated pictures at the top of each settings page. Each one is a small scene built from
 * real glass surfaces (soft shadow, lit edge, gradient body), proper symbols and a lit
 * backdrop, and it acts out what the page changes. Every scene plays three times and rests
 * (tap to replay), animates only while laying out and drawing, and keeps still under 減少動態效果.
 */
enum class SettingsArtKind { HAPTICS, LANGUAGE, THEME, READING, SOUND, ACCESSIBILITY, DOCK, BRIEFINGS, SEISMIC, TONES, LIFESTYLE, REFRESH, HEALTH, FESTIVAL }

private const val TAU = (2 * PI).toFloat()
private fun ease(x: Float) = FastOutSlowInEasing.transform(x.coerceIn(0f, 1f))
/** 0 → 1 between [from] and [to] of the loop, eased. */
private fun State<Float>.step(from: Float, to: Float) = ease((value - from) / (to - from))

private class Scene(val top: Color, val bottom: Color, val glowA: Color, val glowB: Color)

private fun sceneFor(kind: SettingsArtKind, accent: Color): Scene = when (kind) {
    SettingsArtKind.LANGUAGE -> Scene(Color(0xFF0B3D91), Color(0xFF3E8BFF), Color(0xFF7FD4FF), Color(0xFFB59CFF))
    SettingsArtKind.THEME -> Scene(lerp(accent, Color.Black, .6f), lerp(accent, Color.Black, .2f), lerp(accent, Color.White, .45f), Color(0xFFFFD08A))
    SettingsArtKind.READING -> Scene(Color(0xFF2B1F6B), Color(0xFF6A5AE0), Color(0xFFC3B6FF), Color(0xFFFF9EC7))
    SettingsArtKind.SOUND -> Scene(Color(0xFF5A0F2E), Color(0xFFE0365F), Color(0xFFFF8FA8), Color(0xFFFFC37A))
    SettingsArtKind.HAPTICS -> Scene(Color(0xFF1C0B4A), Color(0xFF6B3BE8), Color(0xFFB79BFF), Color(0xFF6FE3FF))
    SettingsArtKind.TONES -> Scene(Color(0xFF3B0A3F), Color(0xFFB0306F), Color(0xFFFF7EB6), Color(0xFF9A7BFF))
    SettingsArtKind.ACCESSIBILITY -> Scene(Color(0xFF062F5E), Color(0xFF1C7DE0), Color(0xFF7FE3FF), Color(0xFF9CFFCB))
    SettingsArtKind.DOCK -> Scene(Color(0xFF16181D), Color(0xFF3A3F4B), Color(0xFF8AA4FF), Color(0xFFFFB38A))
    SettingsArtKind.BRIEFINGS -> Scene(Color(0xFF1B2B4B), Color(0xFF4B6CB7), Color(0xFFFFB86B), Color(0xFF8FD3FF))
    SettingsArtKind.SEISMIC -> Scene(Color(0xFF030405), Color(0xFF12161C), Color(0xFFFF8A3D), Color(0xFF3DC8FF))
    SettingsArtKind.LIFESTYLE -> Scene(Color(0xFF0D4A34), Color(0xFF2FB477), Color(0xFFB8FFD9), Color(0xFFFFE08A))
    SettingsArtKind.REFRESH -> Scene(Color(0xFF042C3A), Color(0xFF1592A8), Color(0xFF7FF0FF), Color(0xFF8AFFC1))
    SettingsArtKind.HEALTH -> Scene(Color(0xFF07351E), Color(0xFF1E9E55), Color(0xFF9DFFB8), Color(0xFF7FD4FF))
    SettingsArtKind.FESTIVAL -> Scene(Color(0xFF07071A), Color(0xFF231546), Color(0xFFFF6FA0), Color(0xFFFFC94D))
}

/** The shared backdrop: a deep gradient, two slow coloured lights and a sheen from the top-left. */
@Composable private fun Stage(scene: Scene, drift: State<Float>, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.drawBehind {
        drawRect(Brush.verticalGradient(listOf(scene.top, scene.bottom)))
        val a = drift.value * TAU
        val p1 = Offset(size.width * (.18f + .06f * sin(a)), size.height * (.2f + .08f * cos(a)))
        val p2 = Offset(size.width * (.86f - .05f * sin(a)), size.height * (.9f + .05f * cos(a)))
        drawCircle(Brush.radialGradient(listOf(scene.glowA.copy(alpha = .55f), Color.Transparent), p1, size.maxDimension * .55f), size.maxDimension * .55f, p1)
        drawCircle(Brush.radialGradient(listOf(scene.glowB.copy(alpha = .42f), Color.Transparent), p2, size.maxDimension * .5f), size.maxDimension * .5f, p2)
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .10f), Color.Transparent), Offset.Zero, Offset(size.width * .6f, size.height * .6f)))
    }, contentAlignment = Alignment.Center, content = content)
}

/** Liquid glass: a lit gradient body, a bright upper edge fading round the sides, and a soft shadow. */
private fun Modifier.glass(shape: Shape, elevation: Dp = 14.dp, tint: Color = Color.White, strength: Float = 1f): Modifier =
    this.shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = .35f), spotColor = Color.Black.copy(alpha = .45f))
        .clip(shape)
        .background(Brush.verticalGradient(listOf(tint.copy(alpha = .30f * strength), tint.copy(alpha = .14f * strength))))
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = .12f), Color.White.copy(alpha = .38f)),
            Offset.Zero, Offset(400f, 400f)), shape)

/** An app icon: a squircle with a bright gradient, an inner top light and a symbol. */
@Composable private fun AppIcon(icon: ImageVector, from: Color, to: Color, size: Dp = 34.dp) {
    Box(Modifier.size(size).shadow(6.dp, RoundedCornerShape(size * .28f), spotColor = Color.Black.copy(alpha = .5f))
        .clip(RoundedCornerShape(size * .28f)).background(Brush.verticalGradient(listOf(from, to)))
        .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent), 0f, this.size.height * .55f)) },
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * .58f))
    }
}

@Composable fun SettingsArt(kind: SettingsArtKind, modifier: Modifier = Modifier, fontScale: Float = 1f, fontWeight: Float = 400f,
                            refreshMinutes: Int = 30, reduceMotion: Boolean = false, reduceTransparency: Boolean = false, dock: String = "right") {
    var replay by remember { mutableIntStateOf(0) }
    val t = rememberArtLoop(when (kind) { SettingsArtKind.LANGUAGE -> 7800; SettingsArtKind.SEISMIC -> 5200; else -> 4600 }, when (kind) {
        SettingsArtKind.LANGUAGE -> .45f; SettingsArtKind.BRIEFINGS, SettingsArtKind.HEALTH, SettingsArtKind.LIFESTYLE -> .72f
        SettingsArtKind.SEISMIC -> .55f; else -> .6f }, replay)
    // The lights drift with the scene (three plays, then rest) rather than forever.
    val drift = t
    val palette = MaterialTheme.colorScheme
    val scene = remember(kind, palette.primary) { sceneFor(kind, palette.primary) }
    Stage(scene, drift, modifier.fillMaxWidth().height(196.dp).clip(RoundedCornerShape(26.dp))
        .clickable(onClickLabel = "重播") { replay++ }.semantics { contentDescription = io.atmos.weather.ui.trd("示範動畫，輕觸重播") }) {
        when (kind) {
            SettingsArtKind.LANGUAGE -> LanguageScene(t)
            SettingsArtKind.THEME -> ThemeScene(t, palette.primary)
            SettingsArtKind.READING -> ReadingScene(t, fontScale, fontWeight)
            SettingsArtKind.SOUND -> SoundScene(t)
            SettingsArtKind.HAPTICS -> HapticsScene(t)
            SettingsArtKind.TONES -> TonesScene(t)
            SettingsArtKind.ACCESSIBILITY -> AccessibilityScene(t, reduceMotion, reduceTransparency)
            SettingsArtKind.DOCK -> DockScene(t, dock)
            SettingsArtKind.BRIEFINGS -> BriefingsScene(t)
            SettingsArtKind.SEISMIC -> SeismicScene(t)
            SettingsArtKind.LIFESTYLE -> LifestyleScene(t)
            SettingsArtKind.REFRESH -> RefreshScene(t, refreshMinutes)
            SettingsArtKind.HEALTH -> HealthScene(t)
            SettingsArtKind.FESTIVAL -> FestivalScene(t)
        }
    }
}

// ---------------------------------------------------------------- 節慶

/**
 * A night skyline. Three shells rise one after another and open into glowing sparks that fall
 * and fade; lanterns drift up between them, and a glass card says the day.
 */
@Composable private fun FestivalScene(t: State<Float>) {
    val shells = remember { listOf(Triple(.24f, .34f, Color(0xFFFF6FA0)), Triple(.7f, .28f, Color(0xFFFFC94D)), Triple(.48f, .2f, Color(0xFF7FD4FF))) }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val p = t.value
            // Skyline.
            val ground = size.height * .86f
            val sky = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, size.height); lineTo(0f, ground)
                listOf(.06f to .8f, .12f to .74f, .18f to .78f, .26f to .66f, .3f to .66f, .34f to .76f, .44f to .7f, .5f to .58f, .52f to .58f,
                    .56f to .72f, .66f to .76f, .72f to .68f, .8f to .78f, .9f to .72f, 1f to .8f).forEach { (x, y) -> lineTo(size.width * x, size.height * y) }
                lineTo(size.width, size.height); close()
            }
            // Lanterns.
            repeat(5) { i ->
                val lp = ((p * 1.4f + i * .21f) % 1f)
                val c = Offset(size.width * (.12f + i * .19f) + sin(lp * TAU + i) * 6.dp.toPx(), size.height * (1.02f - lp * .95f))
                val a = (sin(lp * PI.toFloat())).coerceAtLeast(0f)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB04D).copy(alpha = .5f * a), Color.Transparent), c, 16.dp.toPx()), 16.dp.toPx(), c)
                drawRoundRect(Color(0xFFFF8A3D).copy(alpha = .95f * a), Offset(c.x - 4.dp.toPx(), c.y - 5.dp.toPx()), androidx.compose.ui.geometry.Size(8.dp.toPx(), 10.dp.toPx()),
                    androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            }
            // Shells: rise, burst, fall.
            shells.forEachIndexed { i, (sx, sy, col) ->
                val start = i * .26f; val q = ((p - start) / .5f)
                if (q <= 0f || q >= 1f) return@forEachIndexed
                val top = Offset(size.width * sx, size.height * sy)
                if (q < .28f) {
                    val r = ease(q / .28f)
                    val head = Offset(top.x, ground - (ground - top.y) * r)
                    drawLine(Brush.verticalGradient(listOf(col.copy(alpha = .8f), Color.Transparent), head.y, head.y + 34.dp.toPx()), head, Offset(head.x, head.y + 34.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                    drawCircle(Color.White, 2.dp.toPx(), head)
                } else {
                    val b = (q - .28f) / .72f
                    val reach = ease(b.coerceAtMost(.6f) / .6f) * minOf(size.width, size.height) * .3f
                    val fade = 1f - ease((b - .35f) / .65f)
                    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = .32f * fade), Color.Transparent), top, reach * 1.3f + 1f), reach * 1.3f + 1f, top)
                    val n = 22
                    repeat(n) { k ->
                        val ang = k * TAU / n + i
                        val drop = b * b * 26.dp.toPx()
                        val end = Offset(top.x + cos(ang) * reach, top.y + sin(ang) * reach + drop)
                        val tail = Offset(top.x + cos(ang) * reach * .72f, top.y + sin(ang) * reach * .72f + drop * .7f)
                        drawLine(Brush.linearGradient(listOf(Color.Transparent, col.copy(alpha = fade)), tail, end), tail, end, 2.2.dp.toPx(), StrokeCap.Round)
                        drawCircle(lerp(col, Color.White, .6f).copy(alpha = fade), 1.8.dp.toPx(), end)
                    }
                }
            }
            drawPath(sky, Color(0xFF05050D))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 14.dp).graphicsLayer { val a = t.step(.5f, .66f); alpha = a; translationY = (1f - a) * 14.dp.toPx() }
            .glass(RoundedCornerShape(18.dp), 10.dp).padding(horizontal = 14.dp, vertical = 9.dp)) {
            Text("新年快樂！", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("00:00:00", color = Color.White.copy(alpha = .85f), fontSize = 14.sp)
        }
    }
}

// ---------------------------------------------------------------- 語言

private val greetingSets = listOf(listOf("你好", "Hello", "こんにちは"), listOf("안녕하세요", "Xin chào", "Bonjour"), listOf("Hola", "สวัสดี", "Selamat pagi"))

/** Three message bubbles rise in turn, then the next three languages take their place. */
@Composable private fun LanguageScene(t: State<Float>) {
    val set by remember { derivedStateOf { (t.value * greetingSets.size).toInt().coerceIn(0, greetingSets.lastIndex) } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        greetingSets[set].forEachIndexed { i, g ->
            val right = i == 1
            Box(Modifier.fillMaxWidth(), contentAlignment = if (right) Alignment.CenterEnd else Alignment.CenterStart) {
                Box(Modifier.graphicsLayer {
                    val f = t.value * greetingSets.size - set
                    val a = ease((f - i * .1f) / .14f) * (1f - ease((f - .86f) / .12f))
                    alpha = a; translationY = (1f - a) * 14.dp.toPx(); scaleX = .92f + .08f * a; scaleY = .92f + .08f * a
                    transformOrigin = TransformOrigin(if (right) 1f else 0f, 1f)
                }.then(if (right) Modifier.shadow(10.dp, RoundedCornerShape(20.dp), spotColor = Color.Black.copy(alpha = .4f)).clip(RoundedCornerShape(20.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF4DA3FF), Color(0xFF0A6CFF))))
                    else Modifier.glass(RoundedCornerShape(20.dp), 10.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
                    androidx.compose.foundation.text.BasicText(g, style = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 主題顏色

/** A phone whose interface takes on the theme colour in one sweep, with swatches orbiting it. */
@Composable private fun ThemeScene(t: State<Float>, accent: Color) {
    val swatches = listOf(Color(0xFF34C759), Color(0xFF0A84FF), Color(0xFFFF9F0A), Color(0xFFFF375F), Color(0xFFBF5AF2), Color(0xFF64D2FF))
    val fill = { k: Int -> (t.step(.12f, .5f) * 4.4f - k).coerceIn(0f, 1f) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(230.dp, 180.dp)) {
            val a = t.value * TAU * .5f
            swatches.forEachIndexed { i, c ->
                val ang = a + i * (TAU / swatches.size)
                val p = Offset(center.x + cos(ang) * size.width * .44f, center.y + sin(ang) * size.height * .36f)
                drawCircle(c.copy(alpha = .28f), 14.dp.toPx(), p)
                drawCircle(Brush.radialGradient(listOf(lerp(c, Color.White, .35f), c), p - Offset(3.dp.toPx(), 3.dp.toPx()), 10.dp.toPx()), 9.dp.toPx(), p)
                drawCircle(Color.White.copy(alpha = .7f), 9.dp.toPx(), p, style = Stroke(1.dp.toPx()))
            }
        }
        PhoneFrame(Modifier.width(90.dp).height(176.dp)) {
            Column(Modifier.fillMaxSize().padding(horizontal = 9.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                ThemeBar(accent, fill, 0, 1f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = .25f)))
                    Spacer(Modifier.width(6.dp))
                    MiniSwitch(accent, fill, 1)
                }
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = .18f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(.62f).drawBehind { drawRect(lerp(Color(0xFF636366), accent, fill(2))) })
                }
                Canvas(Modifier.fillMaxWidth().height(36.dp)) {
                    val k = fill(3)
                    val pts = listOf(.7f, .45f, .55f, .25f, .35f, .15f)
                    val w = size.width / (pts.size - 1)
                    val path = androidx.compose.ui.graphics.Path()
                    pts.forEachIndexed { i, y -> if (i == 0) path.moveTo(0f, size.height * y) else path.lineTo(w * i, size.height * y) }
                    drawPath(path, lerp(Color(0xFF636366), accent, k), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                }
                ThemeBar(accent, fill, 4, 1f, 20.dp)
            }
        }
    }
}

@Composable private fun ThemeBar(accent: Color, fill: (Int) -> Float, k: Int, width: Float, height: Dp = 9.dp) {
    Box(Modifier.fillMaxWidth(width).height(height).clip(RoundedCornerShape(height / 2)).drawBehind {
        drawRect(lerp(Color(0xFF3A3A3C), accent, fill(k)))
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .25f), Color.Transparent)))
    })
}

@Composable private fun MiniSwitch(accent: Color, fill: (Int) -> Float, k: Int) {
    Box(Modifier.size(26.dp, 15.dp).clip(CircleShape).drawBehind { drawRect(lerp(Color(0xFF48484A), accent, fill(k))) }) {
        Box(Modifier.padding(2.dp).size(11.dp).graphicsLayer { translationX = 11.dp.toPx() * fill(k) }.shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White))
    }
}

/** A phone: black bezel with a metal rim, the dynamic island and a dark screen. */
@Composable private fun PhoneFrame(modifier: Modifier, screen: @Composable BoxScope.() -> Unit) {
    Box(modifier.shadow(18.dp, RoundedCornerShape(22.dp), spotColor = Color.Black.copy(alpha = .6f)).clip(RoundedCornerShape(22.dp))
        .background(Color(0xFF0C0C0E)).border(1.5.dp, Brush.linearGradient(listOf(Color(0xFF8E8E93), Color(0xFF2C2C2E), Color(0xFF636366))), RoundedCornerShape(22.dp))
        .padding(3.dp)) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(19.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1C1C1E), Color(0xFF111113))))) {
            screen()
            Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(28.dp, 8.dp).clip(CircleShape).background(Color.Black))
        }
    }
}

// ---------------------------------------------------------------- 字體與閱讀

/** A glass type specimen that breathes and settles at the chosen size and weight. */
@Composable private fun ReadingScene(t: State<Float>, scale: Float, weight: Float) {
    val s by animateFloatAsState(scale, spring(.8f, 300f), label = "scale")
    val w by animateFloatAsState(weight, spring(.8f, 300f), label = "weight")
    val fw = FontWeight(w.roundToInt().coerceIn(100, 900))
    Row(Modifier.glass(RoundedCornerShape(24.dp)).padding(horizontal = 22.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Aa", color = Color.White, fontSize = (44f * s).sp, fontWeight = fw,
            modifier = Modifier.graphicsLayer { val b = 1f + .06f * (.5f - .5f * cos(t.value * TAU)); scaleX = b; scaleY = b })
        Spacer(Modifier.width(16.dp))
        Box(Modifier.width(1.dp).height(56.dp).background(Color.White.copy(alpha = .3f)))
        Spacer(Modifier.width(16.dp))
        Column {
            Text("晴時多雲 26°", color = Color.White, fontSize = (18f * s).sp, fontWeight = fw)
            Text("午後有陣雨，記得帶傘", color = Color.White.copy(alpha = .78f), fontSize = (14f * s).sp, fontWeight = fw)
        }
    }
}

// ---------------------------------------------------------------- 聲音與觸覺

/** The volume pill fills and empties while a phone beside it buzzes with haptic pulses. */
@Composable private fun SoundScene(t: State<Float>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(34.dp)) {
        Box(Modifier.size(54.dp, 150.dp).glass(RoundedCornerShape(27.dp)), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxSize().drawBehind {
                val level = .25f + .65f * (.5f - .5f * cos(t.value * TAU * 2f))
                drawRect(Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = .86f))), Offset(0f, size.height * (1f - level)), Size(size.width, size.height * level))
            })
            Icon(Icons.Rounded.VolumeUp, null, tint = Color(0xFF6E6E73), modifier = Modifier.padding(bottom = 14.dp).size(24.dp))
        }
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(150.dp)) {
                for (k in 0..2) {
                    val p = ((t.value * 3f + k / 3f) % 1f)
                    drawCircle(Color.White.copy(alpha = .35f * (1f - p)), size.minDimension * (.22f + .28f * p), style = Stroke(1.5.dp.toPx()))
                }
            }
            PhoneFrame(Modifier.size(58.dp, 112.dp).graphicsLayer {
                val buzz = if ((t.value * 6f) % 1f < .35f) sin(t.value * TAU * 60f) else 0f
                translationX = buzz * 2.5.dp.toPx(); rotationZ = buzz * 1.4f
            }) {
                Icon(Icons.Rounded.Vibration, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(26.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- 震動回饋

/** Four clean beats: the phone kicks on each, a ring leaves it, and the beat stands as a bar that decays at once. */
@Composable private fun HapticsScene(t: State<Float>) {
    // Where in the loop each beat falls and how hard it is.
    val beats = remember { listOf(.08f to .6f, .2f to .75f, .32f to .9f, .5f to 1f, .62f to .55f, .7f to .8f, .84f to 1f) }
    fun hit(p: Float): Float = beats.maxOf { (at, power) -> val d = p - at; if (d < 0f || d > .1f) 0f else power * (1f - d / .1f).let { it * it } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val p = t.value; val mid = size.height * .5f
            val n = 41; val gap = size.width / (n + 1)
            for (i in 0 until n) {
                val x = gap * (i + 1); val far = kotlin.math.abs(i - n / 2) / (n / 2f)
                // The beat travels outwards from the phone.
                val h = hit(((p - far * .07f) + 1f) % 1f) * (1f - far * .55f)
                val len = (4f + 74f * h).dp.toPx()
                drawLine(Color.White.copy(alpha = .22f + .6f * h), Offset(x, mid - len / 2f), Offset(x, mid + len / 2f), 3.dp.toPx(), StrokeCap.Round)
            }
            beats.forEach { (at, power) ->
                val q = (p - at) / .22f
                if (q in 0f..1f) drawCircle(Color.White.copy(alpha = .5f * power * (1f - q)), (44f + 52f * q).dp.toPx(), style = Stroke((2.4f * (1f - q) + .4f).dp.toPx()))
            }
        }
        PhoneFrame(Modifier.size(64.dp, 122.dp).graphicsLayer {
            val h = hit(t.value); scaleX = 1f + .09f * h; scaleY = 1f + .09f * h; rotationZ = 4f * h * sin(t.value * TAU * 24f)
        }) { Icon(Icons.Rounded.Vibration, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(28.dp)) }
    }
}

// ---------------------------------------------------------------- 通知音效

/** A notification banner drops in while its bell rings, wrapped in soft sound rings. */
@Composable private fun TonesScene(t: State<Float>) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            for (k in 0..3) {
                val p = ((t.value * 2.5f + k / 4f) % 1f)
                drawCircle(Color.White.copy(alpha = .28f * (1f - p)), size.minDimension * (.18f + .6f * p), Offset(size.width * .2f, size.height * .52f), style = Stroke(1.5.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).graphicsLayer {
            val a = t.step(.05f, .22f); alpha = a; translationY = (1f - a) * -30.dp.toPx(); scaleX = .94f + .06f * a; scaleY = .94f + .06f * a
        }.glass(RoundedCornerShape(22.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.graphicsLayer { rotationZ = sin(t.value * TAU * 9f) * 18f * (1f - t.step(.2f, .6f)); transformOrigin = TransformOrigin(.5f, .1f) }) {
                AppIcon(Icons.Rounded.NotificationsActive, Color(0xFFFF6A88), Color(0xFFE0245E), 40.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    Text("thinn-khì", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("現在", color = Color.White.copy(alpha = .7f), fontSize = 14.sp)
                }
                Text("大雨特報：請留意午後豪雨", color = Color.White.copy(alpha = .9f), fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- 輔助使用

/** Two switches; the card beside them stops drifting and turns solid as they say. */
@Composable private fun AccessibilityScene(t: State<Float>, still: Boolean, solid: Boolean) {
    val s by animateFloatAsState(if (still) 1f else 0f, spring(.85f, 320f), label = "still")
    val o by animateFloatAsState(if (solid) 1f else 0f, spring(.85f, 320f), label = "solid")
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).glass(RoundedCornerShape(20.dp)).padding(vertical = 4.dp)) {
            listOf(Icons.Rounded.Animation to s, Icons.Rounded.Opacity to o).forEachIndexed { i, (icon, on) ->
                if (i > 0) Box(Modifier.padding(start = 50.dp).fillMaxWidth().height(.5.dp).background(Color.White.copy(alpha = .25f)))
                Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(icon, Color(0xFF5AC8FA), Color(0xFF007AFF), 28.dp)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.size(44.dp, 26.dp).clip(CircleShape).drawBehind { drawRect(lerp(Color.White.copy(alpha = .25f), Color(0xFF34C759), on)) }) {
                        Box(Modifier.padding(2.dp).size(22.dp).graphicsLayer { translationX = 18.dp.toPx() * on }.shadow(3.dp, CircleShape).clip(CircleShape).background(Color.White))
                    }
                }
            }
        }
        Box(Modifier.size(100.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(42.dp).offset(x = (-24).dp, y = (-20).dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFB33D)))))
            Box(Modifier.size(78.dp, 54.dp).graphicsLayer {
                translationY = (1f - s) * sin(t.value * TAU * 2f) * 10.dp.toPx()
            }.shadow(12.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).drawBehind {
                drawRect(lerp(Color.White.copy(alpha = .26f), Color(0xFF1C1C1E), o))
            }.border(1.dp, Color.White.copy(alpha = .7f * (1f - o) + .1f), RoundedCornerShape(16.dp)).padding(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth(.8f).height(6.dp).clip(CircleShape).background(Color.White))
                    Box(Modifier.fillMaxWidth(.5f).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = .7f)))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 平板 Dock

/** A tablet with a glass dock of app icons that glides in from the chosen side. */
@Composable private fun DockScene(t: State<Float>, side: String) {
    val icons = listOf(Triple(Icons.Rounded.WbSunny, Color(0xFF5AC8FA), Color(0xFF007AFF)), Triple(Icons.Rounded.Sensors, Color(0xFFFFB340), Color(0xFFFF6B00)),
        Triple(Icons.Rounded.Apps, Color(0xFF7DDC8F), Color(0xFF28A745)), Triple(Icons.Rounded.Settings, Color(0xFFB0B0B8), Color(0xFF6E6E73)))
    Box(Modifier.width(256.dp).height(170.dp).shadow(20.dp, RoundedCornerShape(20.dp), spotColor = Color.Black.copy(alpha = .6f))
        .clip(RoundedCornerShape(20.dp)).background(Color(0xFF0C0C0E))
        .border(1.5.dp, Brush.linearGradient(listOf(Color(0xFF8E8E93), Color(0xFF2C2C2E), Color(0xFF636366))), RoundedCornerShape(20.dp)).padding(4.dp)) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF3A5BD9), Color(0xFF8E5AE8), Color(0xFFF08A6C))))) {
            val vertical = side == "left" || side == "right"
            val dockModifier = Modifier.align(when (side) { "left" -> Alignment.CenterStart; "top" -> Alignment.TopCenter; "bottom" -> Alignment.BottomCenter; else -> Alignment.CenterEnd })
                .padding(8.dp).graphicsLayer {
                    val k = t.step(.05f, .35f)
                    val dist = 60.dp.toPx() * (1f - k)
                    when (side) { "left" -> translationX = -dist; "top" -> translationY = -dist; "bottom" -> translationY = dist; else -> translationX = dist }
                    alpha = k
                }.glass(RoundedCornerShape(16.dp), 10.dp).padding(6.dp)
            if (vertical) Column(dockModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) { icons.forEach { (i, a, b) -> AppIcon(i, a, b, 26.dp) } }
            else Row(dockModifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) { icons.forEach { (i, a, b) -> AppIcon(i, a, b, 26.dp) } }
        }
    }
}

// ---------------------------------------------------------------- 天氣提醒與通知

/** A lock screen: the time, then notifications that slide in at the top and push the earlier ones down. */
@Composable private fun BriefingsScene(t: State<Float>) {
    val items = listOf(Triple(Icons.Rounded.Umbrella, "午後雷陣雨", "16:00 起降雨機率 70%"), Triple(Icons.Rounded.Thermostat, "明早 16°", "出門加件外套"),
        Triple(Icons.Rounded.Warning, "大雨特報", "北部地區請留意"))
    val rowH = 44.dp; val gap = 6.dp
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("07:30", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(18.dp))) {
            items.forEachIndexed { i, (icon, title, body) ->
                Row(Modifier.fillMaxWidth().height(rowH).graphicsLayer {
                    val a = t.step(.1f + i * .16f, .26f + i * .16f)
                    // Every later notification arrives above this one and moves it down a row.
                    val later = (i + 1 until items.size).sumOf { j -> t.step(.1f + j * .16f, .26f + j * .16f).toDouble() }.toFloat()
                    alpha = a; translationY = (rowH + gap).toPx() * later - (1f - a) * 18.dp.toPx()
                    val sc = .94f + .06f * a; scaleX = sc; scaleY = sc
                }.glass(RoundedCornerShape(16.dp), 6.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(icon, Color(0xFF8ED0FF), Color(0xFF2F7BF5), 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    Text(body, color = Color.White.copy(alpha = .85f), fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 地震設定

/** Taiwan in black and white; P and S waves glow outward and stations light up as the S wave passes. */
@Composable private fun SeismicScene(t: State<Float>) {
    val atlas = io.atmos.weather.maps.rememberTaiwanVectorAtlas()
    val epi = 23.9 to 121.55
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val k = size.height / 4.0f
            val cx = size.width * .38f
            fun x(lon: Double) = cx + ((lon - 121.0) * k * .92f).toFloat()
            fun y(lat: Double) = size.height / 2f - ((lat - 23.65) * k).toFloat()
            atlas?.draw(this, dark = true, landArgb = 0xFF0B0C0E.toInt(), edgeArgb = 0xF2FFFFFF.toInt()) { lon, lat -> Offset(x(lon), y(lat)) }
            val c = Offset(x(epi.second), y(epi.first))
            val p = t.value
            val rp = (p * size.width * .9f).coerceAtLeast(1f); val rs = (p * size.width * .52f).coerceAtLeast(1f)
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0xFF3DC8FF).copy(alpha = .26f * (1f - p))), c, rp), rp, c)
            drawCircle(Color(0xFF6FE0FF).copy(alpha = .9f * (1f - p)), rp, c, style = Stroke(2.dp.toPx()))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8A3D).copy(alpha = .38f * (1f - p)), Color.Transparent), c, rs), rs, c)
            drawCircle(Color(0xFFFFB35B).copy(alpha = .95f * (1f - p)), rs, c, style = Stroke(2.5.dp.toPx()))
            listOf(25.05 to 121.55, 24.15 to 120.68, 23.0 to 120.2, 22.63 to 120.3, 24.0 to 121.6, 22.75 to 121.15, 24.8 to 121.0, 23.48 to 120.45).forEach { (la, lo) ->
                val s = Offset(x(lo), y(la))
                val hit = kotlin.math.hypot(s.x - c.x, s.y - c.y) < rs
                val col = if (hit) Color(0xFFFFB551) else Color(0xFF59E8AD)
                if (hit) drawCircle(col.copy(alpha = .35f), 8.dp.toPx(), s)
                drawCircle(col, 3.5.dp.toPx(), s)
            }
            val d = 7.dp.toPx()
            drawCircle(Color(0xFFFFAB62).copy(alpha = .3f), 12.dp.toPx(), c)
            drawLine(Color(0xFFFFAB62), Offset(c.x - d, c.y), Offset(c.x + d, c.y), 2.5.dp.toPx(), StrokeCap.Round)
            drawLine(Color(0xFFFFAB62), Offset(c.x, c.y - d), Offset(c.x, c.y + d), 2.5.dp.toPx(), StrokeCap.Round)
        }
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).graphicsLayer { val a = t.step(.15f, .3f); alpha = a; translationX = (1f - a) * 20.dp.toPx() }
            .glass(RoundedCornerShape(18.dp), 10.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFFE9A13B)), contentAlignment = Alignment.Center) {
                Text("4", color = Color(0xFF1C1C1E), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("預估震度", color = Color.White.copy(alpha = .85f), fontSize = 14.sp)
                Text("12 秒", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ---------------------------------------------------------------- 穿搭與生活偏好

/** Three glass cards deal out in a fan: what to wear, what to bring, what to put on. */
@Composable private fun LifestyleScene(t: State<Float>) {
    val cards = listOf(Triple(Icons.Rounded.Checkroom, "薄外套", Color(0xFF9EC9FF) to Color(0xFF3B82F6)),
        Triple(Icons.Rounded.Umbrella, "帶傘", Color(0xFF8FE8FF) to Color(0xFF06A3C4)), Triple(Icons.Rounded.WbSunny, "防曬", Color(0xFFFFE08A) to Color(0xFFFF9F0A)))
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        cards.forEachIndexed { i, (icon, label, colors) ->
            Column(Modifier.size(94.dp, 124.dp).graphicsLayer {
                val a = t.step(.08f + i * .12f, .3f + i * .12f)
                rotationZ = (i - 1) * 11f * a; translationX = (i - 1) * 74.dp.toPx() * a
                translationY = (1f - a) * 30.dp.toPx() + kotlin.math.abs(i - 1) * 8.dp.toPx() * a
                alpha = .3f + .7f * a
            }.glass(RoundedCornerShape(22.dp)).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                AppIcon(icon, colors.first, colors.second, 48.dp)
                Spacer(Modifier.height(10.dp))
                Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------------------------------------------------------------- 資料更新頻率

/** An activity ring fills once per update, glowing at its tip, with the interval beside it. */
@Composable private fun RefreshScene(t: State<Float>, minutes: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 16.dp.toPx(); val inset = w / 2
                val arc = Size(size.width - w, size.height - w)
                drawArc(Color.White.copy(alpha = .14f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                val sweep = 359.9f * ease(t.value)
                drawArc(Brush.sweepGradient(listOf(Color(0xFF6CF6FF), Color(0xFF2AD08F), Color(0xFF6CF6FF))), -90f, sweep, false, Offset(inset, inset), arc,
                    style = Stroke(w, cap = StrokeCap.Round))
                val ang = (-90f + sweep) * PI.toFloat() / 180f
                val tip = Offset(center.x + cos(ang) * (size.width - w) / 2, center.y + sin(ang) * (size.height - w) / 2)
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .8f), Color.Transparent), tip, w * 1.3f), w * 1.3f, tip)
            }
            Icon(Icons.Rounded.Sync, null, tint = Color.White, modifier = Modifier.size(34.dp).graphicsLayer { rotationZ = 360f * ease(t.value) })
        }
        Column {
            Text("每", color = Color.White.copy(alpha = .8f), fontSize = 15.sp)
            Text("$minutes 分鐘", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("自動更新", color = Color.White.copy(alpha = .8f), fontSize = 15.sp)
        }
    }
}

// ---------------------------------------------------------------- 權限與系統健康

/** A glass checklist whose rows turn green one after another. */
@Composable private fun HealthScene(t: State<Float>) {
    val rows = listOf(Triple(Icons.Rounded.Notifications, "通知", Color(0xFFFF6A6A) to Color(0xFFE0245E)), Triple(Icons.Rounded.LocationOn, "定位", Color(0xFF6AB8FF) to Color(0xFF0A6CFF)),
        Triple(Icons.Rounded.BatteryChargingFull, "背景執行", Color(0xFF7DDC8F) to Color(0xFF28A745)), Triple(Icons.Rounded.Sensors, "地震監測", Color(0xFFFFC06A) to Color(0xFFFF7A00)))
    Column(Modifier.width(264.dp).glass(RoundedCornerShape(20.dp)).padding(vertical = 4.dp)) {
        rows.forEachIndexed { i, (icon, label, colors) ->
            if (i > 0) Box(Modifier.padding(start = 52.dp).fillMaxWidth().height(.5.dp).background(Color.White.copy(alpha = .25f)))
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(icon, colors.first, colors.second, 28.dp)
                Spacer(Modifier.width(12.dp))
                Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Box(Modifier.size(24.dp).graphicsLayer {
                    val a = t.step(.1f + i * .13f, .22f + i * .13f)
                    alpha = a; val sc = .5f + .5f * a + .15f * sin(a * PI.toFloat()); scaleX = sc; scaleY = sc
                }.clip(CircleShape).background(Color(0xFF34C759)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}
