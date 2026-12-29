package io.atmos.weather.haptics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.HapticEngine.Event
import io.atmos.weather.haptics.HapticSignatures.Beat
import io.atmos.weather.ui.*
import io.atmos.weather.ui.AppText as Text
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.round

/**
 * 設定 → 震動回饋 → 自然觸感: the scenes side by side. The play button runs a whole score, picture
 * and motor from the same start; the objects also answer the finger itself: the knob turns, the
 * bubble pops where it is touched, the switch flips, water and drums ring from under the fingertip.
 */
@Composable
internal fun NaturalStage(engine: HapticEngine, modifier: Modifier = Modifier) {
    val pager = rememberPagerState { NaturalScene.entries.size }
    val scope = rememberCoroutineScope()
    val palette = MaterialTheme.colorScheme
    DisposableEffect(engine) { onDispose { engine.stop() } }
    FxSounds()
    LaunchedEffect(pager.currentPage) { engine.stop() }
    // One card on a phone; on wide screens it keeps its size and the neighbours show.
    val card = remember { object : PageSize { override fun Density.calculateMainAxisPageSize(availableSpace: Int, pageSpacing: Int) = minOf(availableSpace, 420.dp.roundToPx()) } }
    Column(modifier) {
        HorizontalPager(pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp), pageSpacing = 12.dp, pageSize = card, snapPosition = SnapPosition.Center,
            beyondViewportPageCount = 0) { i -> NaturalCard(NaturalScene.entries[i], engine, active = pager.settledPage == i, Modifier) }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp)) {
            NaturalScene.entries.forEachIndexed { i, s ->
                val on by animateFloatAsState(if (pager.currentPage == i) 1f else 0f, spring(.8f, 500f), label = "場景")
                Box(Modifier.size(width = (16f + 12f * on).dp, height = 28.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab, onClickLabel = trd(s.title)) { scope.launch { pager.animateScrollToPage(i) } },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size((7f + 13f * on).dp, 7.dp).clip(CircleShape).background(palette.onSurface.copy(alpha = .18f + .62f * on)))
                }
            }
        }
    }
}

@Composable
private fun NaturalCard(scene: NaturalScene, engine: HapticEngine, active: Boolean, modifier: Modifier) {
    val reduce = rememberAppleReduceMotion()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val art = remember(scene) { NaturalArt(context, scene) }
    val touch = remember(scene) { NaturalTouch() }
    // Read only while drawing: the page is never recomposed by a running scene.
    val idle = remember { mutableFloatStateOf(0f) }
    val time = remember { mutableFloatStateOf(-1f) }
    val redraw = remember { mutableIntStateOf(0) }
    val turn = remember { Animatable(0f) }
    var fling by remember { mutableStateOf<Job?>(null) }
    var run by remember { mutableIntStateOf(0) }
    var wake by remember { mutableIntStateOf(0) }

    // What a played score leaves behind stays where it is.
    fun settle() {
        val t = time.floatValue; if (t < 0f) return
        if (scene == NaturalScene.DIAL) { val end = (turn.value + NaturalScores.dialTurn(t)).let { round(it * NaturalScores.STEPS) / NaturalScores.STEPS }; touch.turn = end; scope.launch { turn.snapTo(end) } }
        if (scene == NaturalScene.LATCH && NaturalScores.FLIPS.count { it <= t } % 2 == 1) { touch.on = !touch.on; touch.flipAt = idle.floatValue - (t - NaturalScores.FLIPS.last { it <= t }) }
        time.floatValue = -1f
    }
    fun halt() { if (time.floatValue >= 0f) { settle(); engine.stop() } }
    fun play() { settle(); fling?.cancel(); run++ }
    LaunchedEffect(active) { if (!active) settle() }
    var started by remember { mutableIntStateOf(0) }
    LaunchedEffect(active, run, reduce, wake) {
        if (!active) return@LaunchedEffect
        val from = withFrameNanos { it }; val began = idle.floatValue
        if (run > started) {
            started = run; time.floatValue = 0f; engine.playScore(scene.score) }
        var heard = 0
        while (true) {
            val s = withFrameNanos { (it - from) / 1e9f }
            idle.floatValue = began + s
            if (time.floatValue >= 0f) { if (s >= scene.seconds) settle() else time.floatValue = s
                while (heard < scene.sounds.size && scene.sounds[heard].atMs <= s * 1000f) { scene.sounds[heard].let { FxSound.play(it.fx, it.gain, it.pitch) }; heard++ } }
            // With motion reduced the room is still again once nothing is being played or touched.
            if (reduce && time.floatValue < 0f && s > 3f) return@LaunchedEffect
        }
    }
    val detent = remember { listOf(Beat(HapticSignatures.TICK, 1f), Beat(HapticSignatures.LOW, .4f, 6)) }
    fun turned(before: Float, after: Float) { touch.turn = after; if (NaturalScores.detent(before) != NaturalScores.detent(after)) { engine.playBeats(detent); FxSound.play(Fx.GEAR, .8f) } }
    /** The object itself, struck by a finger at [at] on the stage. */
    fun struck(at: Offset): Boolean {
        val now = idle.floatValue
        when (scene) {
            NaturalScene.BUBBLE -> {
                if (now - touch.popAt < 1.0f || at.getDistance() > NaturalScores.BUBBLE_R * 1.08f) return false
                val n = at / NaturalScores.BUBBLE_R; val far = n.getDistance(); val k = if (far > .9f) .9f / far else 1f
                halt(); touch.popAt = now; touch.popX = n.x * k; touch.popY = n.y * k; engine.playBeats(HapticSignatures.of(Event.BUBBLE)); FxSound.play(Fx.BUBBLE)
            }
            NaturalScene.LATCH -> { if (abs(at.x) > .32f || abs(at.y) > .21f) return false; halt(); touch.on = !touch.on; touch.flipAt = now; engine.playBeats(HapticSignatures.of(Event.SNAP)); FxSound.play(if (touch.on) Fx.TOGGLE_ON else Fx.TOGGLE_OFF) }
            NaturalScene.HEART -> { if (at.getDistance() > .26f) return false; halt(); touch.beatAt = now; FxSound.play(Fx.HEART); engine.playBeats(listOf(Beat(HapticSignatures.THUD, 1f), Beat(HapticSignatures.CLICK, .62f, 90))) }
            NaturalScene.DROP -> { if (at.y > .56f) return false; halt(); touch.mark(at.x, at.y, now, 1f); FxSound.play(Fx.RAIN); engine.playBeats(listOf(Beat(HapticSignatures.CLICK, 1f), Beat(HapticSignatures.TICK, .5f, 60), Beat(HapticSignatures.LOW, .5f, 80), Beat(HapticSignatures.LOW, .3f, 100))) }
            NaturalScene.RHYTHM -> { if (at.getDistance() > .48f) return false; halt(); touch.mark(at.x, at.y, now, .95f); FxSound.play(Fx.DRUM); engine.playBeats(listOf(Beat(HapticSignatures.THUD, 1f))) }
            else -> return false
        }
        // Wakes a still room, so what was touched can be seen to move.
        if (reduce) wake++
        return true
    }

    Box(modifier.fillMaxWidth().aspectRatio(.8f).clip(RoundedCornerShape(32.dp))
        .semantics { contentDescription = trd(scene.title) + ", " + trd(scene.caption); onClick(label = trd("播放")) { play(); true } }
        .pointerInput(scene) {
            awaitEachGesture {
                val down = awaitFirstDown(); val w = size.width.toFloat(); val h = size.height.toFloat()
                val middle = Offset(w * .5f, h * .42f); val at = NaturalMotion.stage(down.position, w, h)
                val onKnob = scene == NaturalScene.DIAL && at.getDistance() < .44f
                val tracker = VelocityTracker(); var moved = false; var last = down.position; var travel = Offset.Zero
                if (onKnob) { fling?.cancel(); halt() }
                while (true) {
                    val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if (!c.pressed) break
                    if (c.isConsumed) return@awaitEachGesture
                    travel += c.position - last
                    if (onKnob && (moved || travel.getDistance() > viewConfiguration.touchSlop * .6f)) {
                        moved = true; c.consume()
                        val a = last - middle; val b = c.position - middle
                        val swept = atan2(a.x * b.y - a.y * b.x, a.x * b.x + a.y * b.y) / (2f * Math.PI.toFloat())
                        val before = turn.value; val after = before + swept
                        tracker.addPosition(c.uptimeMillis, Offset(after * 1000f, 0f)); turned(before, after); redraw.intValue++; scope.launch { turn.snapTo(after) }
                    }
                    last = c.position
                }
                if (moved) {
                    val v = (tracker.calculateVelocity().x / 1000f).coerceIn(-3f, 3f)
                    fling = scope.launch {
                        var before = turn.value
                        turn.animateDecay(v, exponentialDecay(frictionMultiplier = .8f)) { turned(before, value); before = value; redraw.intValue++ }
                        // It never stops between two detents.
                        turn.animateTo(round(turn.value * NaturalScores.STEPS) / NaturalScores.STEPS, spring(1f, 900f)) { touch.turn = value; redraw.intValue++ }
                    }
                } else if (travel.getDistance() < viewConfiguration.touchSlop && !struck(at)) play()
            }
        }) {
        Canvas(Modifier.matchParentSize()) { redraw.intValue; art.draw(this, time.floatValue, idle.floatValue, if (dark) 1f else 0f, touch) }
        val ink = if (dark) Color.White else Color(0xFF1D1D1F)
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 20.dp, bottom = 22.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(scene.title, color = ink, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
                Text(scene.caption, color = ink.copy(alpha = .64f), fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Box(Modifier.size(48.dp).iosJellyPress().appleFace(if (dark) Color.White.copy(alpha = .16f) else Color.White, dark = dark).clickable(role = Role.Button, onClickLabel = trd("播放")) { play() }.drawBehind {
                // How far the score has come runs round the button.
                val t = time.floatValue; if (t >= 0f) { val w = 2.5.dp.toPx(); drawArc(ink.copy(alpha = .85f), -90f, 360f * (t / scene.seconds).coerceIn(0f, 1f), false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round)) }
            }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, trd("播放"), Modifier.size(26.dp), tint = ink) }
        }
    }
}
