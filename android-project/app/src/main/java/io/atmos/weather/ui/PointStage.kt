package io.atmos.weather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.ui.AppText as Text

/** The colours the fields speak in, one meaning each. */
internal object PointInk {
    val blue = Color(0xFF2F86FF); val teal = Color(0xFF18B3A6); val green = Color(0xFF27B864); val amber = Color(0xFFF0A020); val orange = Color(0xFFFF7A2F)
    val red = Color(0xFFE5404F); val rose = Color(0xFFFF4F7B); val violet = Color(0xFF7A62F6); val sky = Color(0xFF39A9F5)
}

/** An icon as a mask for a field. */
@Composable internal fun rememberPointMask(icon: ImageVector): PointMask {
    val painter = rememberVectorPainter(icon)
    return remember(icon) {
        val b = ImageBitmap(96, 96)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, ComposeCanvas(b), Size(96f, 96f)) { with(painter) { draw(size, 1f, ColorFilter.tint(Color.Black)) } }
        PointMask.of(b.asAndroidBitmap())
    }
}
@Composable internal fun rememberPointMask(text: String, weight: Int = 700): PointMask = remember(text, weight) { PointMask.text(text, weight) }

/**
 * A field in the page: draws [scene] while it can be seen, at the display's top rate, and rests
 * otherwise. Touching it sends a wave out from the finger. [make] builds the scene for a grid (its
 * masks laid out once); everything a scene reads while it draws stays out of composition.
 */
@Composable
internal fun PointField(modifier: Modifier, key: Any?, tilt: Float = 1f, cell: Dp = 12.dp, still: Float = 1.6f, touch: Color? = PointInk.blue, room: Boolean = true,
                        dark: Boolean = MaterialTheme.colorScheme.background.luminance() < .5f, light: Boolean = false, strength: Float = 1f, raise: Float = 1f, quiet: Float = 0f, running: Boolean = true,
                        clock: MutableFloatState = remember { mutableFloatStateOf(still) }, make: (PointGrid) -> PointScene) {
    val reduce = rememberAppleReduceMotion()
    val haptics = LocalHapticEngine.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var started by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, _ -> started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        lifecycle.addObserver(o); onDispose { lifecycle.removeObserver(o) }
    }
    var seen by remember { mutableStateOf(true) }
    val moving = running && started && seen && !reduce && !AppIntro.playing.value
    val taps = remember { FloatArray(TAPS * 3) { -100f } }
    val next = remember { intArrayOf(0) }
    val cost = remember { FieldCost() }
    val story = remember { arrayOf(key) }
    HighRateMotion(moving)
    LaunchedEffect(moving, key) {
        if (!moving) { if (reduce) clock.floatValue = still; return@LaunchedEffect }
        if (systemStillsMotion()) { clock.floatValue = still; awaitSystemMotion() }
        // Goes on from where it was, so scrolling a field away and back does not restart its story; a new story starts at its beginning.
        val from = clock.floatValue.let { if (story[0] != key || !cost.ran) 0f else it }; cost.ran = true; story[0] = key
        var start = withFrameNanos { it }; var last = start; clock.floatValue = from
        while (true) {
            val now = awaitDecorFrame(last, if (cost.heavy) minOf(60, DecorFrames.AMBIENT) else DecorFrames.AMBIENT)
            // Holds still while its page travels, and goes on from the same moment.
            if (FluidMotion.busy) start += now - last else clock.floatValue = from + (now - start) / 1e9f
            last = now
        }
    }
    val holder = remember(key, tilt, cell) { arrayOfNulls<Any>(2) }
    Canvas(modifier.onGloballyPositioned { val b = it.boundsInWindow(); seen = b.width > 1f && b.height > 1f }
        .then(if (touch == null) Modifier else Modifier.pointerInput(key, tilt) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false); val g = (holder[0] as? PointRenderer)?.grid ?: return@awaitEachGesture
                val at = g.ground(down.position); val o = next[0] * 3; next[0] = (next[0] + 1) % TAPS; taps[o] = at.x; taps[o + 1] = at.y; taps[o + 2] = clock.floatValue
                if (waitForUpOrCancellation() != null) haptics?.play(HapticEngine.Event.TAP)
            }
        })) {
        val t = clock.floatValue; val began = System.nanoTime()
        var renderer = holder[0] as? PointRenderer
        if (renderer == null || renderer.grid.width != size.width || renderer.grid.height != size.height) {
            renderer = PointRenderer(PointGrid(size.width, size.height, cell.toPx(), tilt)); holder[0] = renderer; holder[1] = make(renderer.grid)
        }
        val f = renderer.frame; f.clear(); with(holder[1] as PointScene) { f.frame(t) }
        if (touch != null) for (k in 0 until TAPS) { val age = t - taps[k * 3 + 2]; if (age in 0f..1.8f) f.wave(taps[k * 3], taps[k * 3 + 1], .02f + age * .62f, .085f, (1f - age / 1.8f).let { it * it }, touch, 30f) }
        renderer.draw(this, dark, room, strength, raise, light, quiet)
        cost.took(System.nanoTime() - began)
    }
}
/** Spacing of the points where a sign, an icon or a number is shown: fine enough for clean strokes. */
internal val PointSignCell = 6.5.dp
private const val TAPS = 4

/** If working out a field takes a phone too long, it runs at 60 a second instead of the top rate, so the page itself stays smooth. */
private class FieldCost { var heavy = false; var ran = false; private var mean = 0f; private var n = 0
    fun took(ns: Long) { mean += (ns / 1e6f - mean) * .06f; if (++n > 90) heavy = if (heavy) mean > 1.6f else mean > 2.6f } }

/** A field as a card: the usual picture at the top of a page. */
@Composable
internal fun PointCard(key: Any?, modifier: Modifier = Modifier, height: Dp = 212.dp, tilt: Float = 1f, cell: Dp = 12.dp, still: Float = 1.6f, touch: Color = PointInk.blue, make: (PointGrid) -> PointScene, overlay: @Composable BoxScope.(clock: State<Float>) -> Unit = {}) {
    val clock = remember { mutableFloatStateOf(still) }
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(30.dp))) {
        PointField(Modifier.matchParentSize(), key, tilt, cell, still, touch, clock = clock, make = make); overlay(clock)
    }
}

/** A small card floating over a field, like the alert in the earthquake picture. */
@Composable
internal fun PointPill(title: String, detail: String?, icon: ImageVector?, color: Color, modifier: Modifier = Modifier, solid: Float = 1f) {
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f; val shape = RoundedCornerShape(20.dp)
    Row(modifier.shadow(if (dark) 0.dp else 14.dp, shape, ambientColor = Color.Black.copy(alpha = .30f), spotColor = Color.Black.copy(alpha = .30f)).clip(shape)
        .background((if (dark) Color(0xFF2C2C2E) else Color.White).copy(alpha = .96f * solid)).padding(start = if (icon != null) 8.dp else 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(color), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = Color.White) }
            Spacer(Modifier.width(10.dp))
        }
        Column {
            Text(title, color = if (dark) Color.White else Color(0xFF1C1C1E), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (detail != null) Text(detail, color = if (dark) Color(0xFFAEAEB2) else Color(0xFF6E6E73), fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1)
        }
    }
}

/** An under-damped arrival written out, so it is the same every time it is asked: 0 before, 1 after. */
internal fun arrive(u: Float): Float = if (u <= 0f) 0f else 1f - kotlin.math.exp(-6f * u) * kotlin.math.cos(9f * u)

/** Lets a pill drop in at [from] and leave at [to] (seconds of [clock]). */
internal fun Modifier.dropIn(clock: () -> Float, from: Float, to: Float): Modifier = graphicsLayer {
    val t = clock(); val u = (t - from) / .5f; val out = ((t - to) / .3f).coerceIn(0f, 1f); val k = arrive(u) * (1f - out)
    alpha = (u * 3f).coerceIn(0f, 1f) * (1f - out); scaleX = .78f + .22f * k; scaleY = .78f + .22f * k; translationY = (1f - k) * -24.dp.toPx()
}
