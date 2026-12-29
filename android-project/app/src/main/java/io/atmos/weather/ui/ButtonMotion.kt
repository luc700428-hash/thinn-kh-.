package io.atmos.weather.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How the app's buttons move. Worked out from the source of the projects the owner of the app chose, and
 * written anew for Compose, so everything runs on the frame clock of the display, at whatever rate it has.
 *
 *  - affectui (MIT): a label that changes makes the button glide to its new width while the new words rise out of a blur;
 *    a light band over the label while something loads; a chosen face grows from its middle; hold − or + to keep going
 *  - Remotion skills: content arrives without overshoot, on (.16, 1, .3, 1); only what the finger touches may bounce
 *  - Motion (MIT): a held press ends as soon as the finger leaves or a list takes over
 *  - Lottie: one icon turns into another and can turn back from wherever it is
 *  - Anime.js (MIT): springs in Apple's own two words, how long and how bouncy
 *  - Motion Canvas (MIT): the "strike" with which a button comes back up
 *  - Manim (MIT): a light that passes once along the edge
 *  - Two.js (MIT): a path that is drawn from its beginning to its end
 *  - Konva (MIT): what can be hit is larger than what is seen
 *  - TweenJS (MIT): the back-out of a counter that arrives
 *  - Lume (MIT): a thing pressed down lies lower, so its shadow draws in ([AppleFacePainter])
 *  - Shifty (MIT): in a text with numbers only the numbers move
 *  - Ola (MIT): a new target starts from the speed one already has
 */
internal object ButtonMotion {
    /** Apple's springs: how long it seems to take, and its bounce from −1 (never over) by 0 (just not) to 1 (for ever). */
    fun <T> apple(seconds: Float, bounce: Float = 0f): SpringSpec<T> { val w = 2f * PI.toFloat() / seconds; return androidx.compose.animation.core.spring(damping(bounce), w * w) }
    fun damping(bounce: Float) = if (bounce < 0f) 1f / (1f + bounce).coerceAtLeast(.05f) else (1f - bounce).coerceAtLeast(.05f)

    /** Mass .03, stiffness 20, damping .9, and it sets off with 4.8 times the way it has to go in a second. */
    const val STRIKE_SPEED = 4.8f
    fun <T> strike(): SpringSpec<T> = androidx.compose.animation.core.spring(.9f / (2f * sqrt(.03f * 20f)), 20f / .03f)

    /** A choice that moves on: .35 s with a little bounce. */
    fun <T> glide() = apple<T>(.35f, .2f)
    /** Content that comes in. */
    val enter = CubicBezierEasing(.16f, 1f, .3f, 1f)
    /** Words that change place with others. */
    val morph = CubicBezierEasing(.25f, 1f, .5f, 1f)
    const val MORPH_MS = 480

    /** Past its size and back, for something small that turns up. */
    fun backOut(t: Float, amount: Float = 1.7f): Float { val u = t - 1f; return u * u * ((amount + 1f) * u + amount) + 1f }
    /** Even at both ends in speed, push and jolt. */
    fun smootherer(t: Float): Float { val x = t.coerceIn(0f, 1f); return 35f * x.pow(4) - 84f * x.pow(5) + 70f * x.pow(6) - 20f * x.pow(7) }

    /** A held step repeats after a pause, then quicker and quicker. */
    const val HOLD_FIRST = 400L
    fun holdNext(last: Long): Long = if (last >= HOLD_FIRST) 120L else (last * .9f).toLong().coerceAtLeast(40L)

    /** Whether [b] says something else than [a], not only another number. */
    fun otherWords(a: String, b: String) = a.filterNot(Char::isDigit) != b.filterNot(Char::isDigit)
}

/** Inside a button: words that change come out of a blur. */
internal val LocalButtonWords = staticCompositionLocalOf { false }

internal fun Modifier.wordsChange(text: String): Modifier = composed {
    if (rememberAppleReduceMotion()) return@composed Modifier
    val before = remember { arrayOf(text) }
    val come = remember(text) { Animatable(if (ButtonMotion.otherWords(before[0], text)) 0f else 1f).also { before[0] = text } }
    LaunchedEffect(come) { if (come.value < 1f) come.animateTo(1f, tween(ButtonMotion.MORPH_MS, easing = ButtonMotion.morph)) }
    if (come.value >= 1f && !come.isRunning) Modifier else Modifier.graphicsLayer {
        val v = come.value; alpha = v; translationY = .25f * size.height * (1f - v)
        val b = 3f * density * (1f - v); renderEffect = if (b > .3f && !LiquidGlassKit.softwareRenderedDevice) BlurEffect(b, b, TileMode.Decal) else null
    }
}

/** An icon that turns into the next one: the old shrinks into a blur, the new grows out of it, and half-way it can turn round. */
@Composable internal fun MorphIcon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    val slots = remember { arrayOf<ImageVector?>(imageVector, null) }
    var side by remember { mutableStateOf(0) }
    val now = when (imageVector.name) { slots[side]?.name -> side; slots[1 - side]?.name -> 1 - side; else -> { slots[1 - side] = imageVector; 1 - side } }
    if (slots[now] !== imageVector) slots[now] = imageVector
    androidx.compose.runtime.SideEffect { side = now }
    val t by animateFloatAsState(now.toFloat(), if (rememberAppleReduceMotion()) snap() else ButtonMotion.apple(.32f, .12f), label = "icon")
    Box(modifier.then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier), Alignment.Center) {
        for (i in 0..1) { val icon = slots[i] ?: continue; val here = if (i == 1) t else 1f - t; if (i != now && here < .01f) continue
            Icon(icon, null, Modifier.matchIcon().graphicsLayer {
                val v = here.coerceIn(0f, 1f); alpha = v; val s = .6f + .4f * here; scaleX = s; scaleY = s; rotationZ = (if (i == 1) 1f else -1f) * 40f * (1f - v)
                val b = 2f * density * (1f - v); renderEffect = if (b > .3f && !LiquidGlassKit.softwareRenderedDevice) BlurEffect(b, b, TileMode.Decal) else null
            }, tint) }
    }
}
/** Takes the size it is given; without one, an icon's own. */
private fun Modifier.matchIcon() = layout { m, c -> val p = m.measure(if (c.hasBoundedWidth && c.hasBoundedHeight && c.maxWidth < 200 * density) c.copy(minWidth = 0, minHeight = 0) else c); layout(p.width, p.height) { p.place(0, 0) } }

/** The words on a choice turn with the face under them, so they stay readable while its colour grows or leaves. */
@Composable internal fun inkWithFace(ink: Color): Color {
    val still = rememberAppleReduceMotion()
    val c by androidx.compose.animation.animateColorAsState(ink, if (still) snap() else ButtonMotion.glide(), label = "ink")
    return c
}

/** A check that is drawn in one stroke and makes its own room; taken back, the stroke runs backwards. */
@Composable internal fun DrawnCheck(on: Boolean, tint: Color, size: Dp = 16.dp, gap: Dp = 4.dp) {
    val t by animateFloatAsState(if (on) 1f else 0f, if (rememberAppleReduceMotion()) snap() else ButtonMotion.apple(.42f, .08f), label = "check")
    if (t < .004f && !on) return
    val whole = remember { Path() }; val part = remember { Path() }; val measure = remember { PathMeasure() }
    Canvas(Modifier.layout { m, c -> val s = size.roundToPx(); val p = m.measure(c.copy(minWidth = s, maxWidth = s, minHeight = s, maxHeight = s)); val w = ((s + gap.roundToPx()) * t.coerceIn(0f, 1f)).roundToInt(); layout(w, s) { p.place(0, 0) } }) { check(whole, part, measure, tint, t.coerceIn(0f, 1f)) }
}
private fun DrawScope.check(whole: Path, part: Path, measure: PathMeasure, tint: Color, t: Float) {
    val s = size.minDimension; whole.rewind(); whole.moveTo(s * .19f, s * .53f); whole.lineTo(s * .41f, s * .75f); whole.lineTo(s * .82f, s * .28f)
    measure.setPath(whole, false); part.rewind(); measure.getSegment(0f, measure.length * t, part, true)
    drawPath(part, tint, style = Stroke(s * .135f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A small arc turning on its faint ring, for something that works right now. */
@Composable internal fun BusyArc(tint: Color, size: Dp = 16.dp) {
    val turn by rememberInfiniteTransition(label = "busy").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "turn")
    Canvas(Modifier.size(size)) { val w = this.size.minDimension * .11f; val r = Rect(Offset(w, w), Size(this.size.width - 2 * w, this.size.height - 2 * w)); drawArc(tint.copy(alpha = .22f), 0f, 360f, false, r.topLeft, r.size, style = Stroke(w)); drawArc(tint, turn - 90f, 90f, false, r.topLeft, r.size, style = Stroke(w, cap = StrokeCap.Round)) }
}
/** A band of light that runs over what is drawn here, for as long as it takes. */
@Composable internal fun Modifier.busyLight(shine: Color): Modifier {
    val x by rememberInfiniteTransition(label = "busy-light").animateFloat(-.4f, 1.4f, infiniteRepeatable(tween(1040, easing = LinearEasing), RepeatMode.Restart), label = "band")
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); val w = size.width; drawRect(Brush.horizontalGradient(0f to shine.copy(alpha = 0f), .5f to shine, 1f to shine.copy(alpha = 0f), startX = w * (x - .3f), endX = w * (x + .3f)), blendMode = BlendMode.SrcAtop) }
}
/** What shows that something is being fetched: it turns, and comes to rest upright instead of stopping askew. */
@Composable internal fun Modifier.busyTurn(busy: Boolean): Modifier {
    val turn = remember { Animatable(0f) }; val still = rememberAppleReduceMotion()
    LaunchedEffect(busy) { if (still) return@LaunchedEffect; if (busy) while (true) { turn.animateTo(turn.value + 360f, tween(900, easing = LinearEasing)) } else if (turn.value % 360f != 0f) { turn.animateTo((turn.value / 360f).toInt() * 360f + 360f, tween(520, easing = ButtonMotion.morph)); turn.snapTo(0f) } }
    return graphicsLayer { rotationZ = turn.value % 360f }
}

/** Once along the edge, when the main button has been pressed. */
internal class PassingLight { val run: Animatable<Float, AnimationVector1D> = Animatable(1f); suspend fun go() { run.snapTo(0f); run.animateTo(1f, tween(640, easing = LinearEasing)) } }
internal fun DrawScope.passingLight(light: PassingLight, corner: Float) {
    val t = light.run.value; if (t >= 1f || t <= 0f) return
    val e = ButtonMotion.smootherer(t); val w = size.width; val band = maxOf(size.height * 1.1f, w * .28f); val x = -band + (w + 2 * band) * e; val a = 1f - (2f * t - 1f).pow(4)
    fun beam(k: Float) = Brush.linearGradient(0f to Color.White.copy(alpha = 0f), .5f to Color.White.copy(alpha = k * a), 1f to Color.White.copy(alpha = 0f), start = Offset(x - band / 2, 0f), end = Offset(x + band / 2, size.height * .6f))
    val c = androidx.compose.ui.geometry.CornerRadius(corner.coerceAtMost(size.minDimension / 2)); val line = 1.6f * density
    drawRoundRect(beam(.20f), cornerRadius = c); drawRoundRect(beam(.95f), Offset(line / 2, line / 2), Size(size.width - line, size.height - line), c, style = Stroke(line))
}

/** A line in which only the digits move, each in its own column: up when the number grows, down when it falls. */
@Composable internal fun RollingText(text: String, order: Long, color: Color, fontSize: TextUnit, modifier: Modifier = Modifier, fontWeight: FontWeight = FontWeight.SemiBold) {
    val last = remember { longArrayOf(order, 1L) }; if (order != last[0]) { last[1] = if (order > last[0]) 1L else -1L; last[0] = order }
    val way = last[1].toInt(); val still = rememberAppleReduceMotion()
    Row(modifier.clipToBounds().clearAndSetSemantics { this.contentDescription = text }, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { i, ch -> androidx.compose.runtime.key(text.length - i) {
            if (still || !ch.isDigit()) AppText(ch.toString(), color = color, fontSize = fontSize, fontWeight = fontWeight, softWrap = false, maxLines = 1)
            else androidx.compose.animation.AnimatedContent(ch, transitionSpec = {
                androidx.compose.animation.ContentTransform(androidx.compose.animation.slideInVertically(ButtonMotion.apple(.4f, .15f)) { way * it } + androidx.compose.animation.fadeIn(tween(160)),
                    androidx.compose.animation.slideOutVertically(ButtonMotion.apple(.4f, 0f)) { -way * it } + androidx.compose.animation.fadeOut(tween(200)), sizeTransform = androidx.compose.animation.SizeTransform(clip = false))
            }, label = "digit") { d -> AppText(d.toString(), color = color, fontSize = fontSize, fontWeight = fontWeight, softWrap = false, maxLines = 1) }
        } }
    }
}

/** How many: a red counter on the shoulder of a button. It turns up past its size and settles; its number rolls. */
@Composable internal fun AppleBadge(count: Int, modifier: Modifier = Modifier) {
    val come = remember { Animatable(0f) }; val still = rememberAppleReduceMotion(); val shown = remember { intArrayOf(count) }; if (count > 0) shown[0] = count
    LaunchedEffect(count > 0) { val to = if (count > 0) 1f else 0f; if (still) come.snapTo(to) else come.animateTo(to, tween(if (to > 0f) 380 else 180, easing = LinearEasing)) }
    if (come.value <= 0f && count <= 0) return
    Box(modifier.graphicsLayer { val s = if (come.targetValue > .5f) ButtonMotion.backOut(come.value) else come.value; scaleX = s; scaleY = s }.defaultMinSize(20.dp, 20.dp).appleFace(Color(0xFFFF453A), true, shadow = false).padding(horizontal = 5.dp), Alignment.Center) {
        RollingText(if (shown[0] > 99) "99+" else shown[0].toString(), shown[0].toLong(), Color.White, 14.sp)
    }
}

/** What a button of words alone looks like: a small capsule. [danger]: it takes something away. [night]: on a picture or a dark page. */
@Composable internal fun WordButton(text: String, modifier: Modifier = Modifier, ink: Color? = null, danger: Boolean = false, night: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme; val dark = night || nightHere()
    val fill = when { danger -> AppleFace.dangerFace(if (night) Color(0xFF26262A) else plainFace()); night -> Color.White.copy(alpha = .15f); else -> plainFace() }
    val c = when { danger -> AppleFace.dangerInk(dark); ink != null -> ink; night -> Color.White; else -> LocalWeatherCardPalette.current?.ink ?: scheme.onSurface }
    val haptics = io.atmos.weather.haptics.LocalHapticEngine.current
    Box(modifier.heightIn(min = 40.dp).graphicsLayer { alpha = if (enabled) 1f else .45f }.iosJellyPress().appleFace(fill, dark = dark, shadow = enabled)
        .clickable(enabled = enabled, role = Role.Button) { haptics?.play(if (danger) io.atmos.weather.haptics.HapticEngine.Event.SNAP else io.atmos.weather.haptics.HapticEngine.Event.TAP); onClick() }.padding(horizontal = 14.dp, vertical = 9.dp), Alignment.Center) {
        androidx.compose.runtime.CompositionLocalProvider(LocalButtonWords provides true) { AppText(text, color = c, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}
