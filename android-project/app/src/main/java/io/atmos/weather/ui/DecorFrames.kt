package io.atmos.weather.ui

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.first
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Frame budget for decoration. r132: with 高更新率 on (the default now) every weather animation,
 * particles and slow ambient motion alike, runs at the display's highest rate (120/144/165 Hz…).
 * When it is switched off: weather motion (rain, snow, meteors, fireworks) runs at 60 frames a
 * second and slow ambient motion (the drifting sky, glows, breathing light) at 30; touch, scrolling
 * and transitions still run at the display's own rate. r106 drew it all at the panel's top rate
 * (120–166 Hz) and held the window there while the sky moved, which is always on the home page:
 * every full-screen layer and every glass card sampling it was redrawn two to four times as often
 * and the whole app lost frames. The top rate now runs only when 最高更新率 in 外觀 is on.
 * Physics runs on real elapsed time, so the speed is the same at every rate.
 */
object DecorFrames {
    @Volatile private var topHz = 60
    @Volatile private var saver = false
    /** 最高更新率 in 外觀: the person chose the top rate for everything. */
    @Volatile private var preferTop = true

    /** Rain, snow and other moving particles: the top rate (60, or 30 in battery saver, when 高更新率 is off). */
    val PARTICLES: Int get() = when {
        HIGH_RATE -> topHz.coerceIn(30, 240)
        saver -> minOf(30, topHz)
        else -> minOf(60, topHz)
    }

    /** Slow glows, breathing light, drifting sky: the top rate too (30 when 高更新率 is off). */
    val AMBIENT: Int get() = if (HIGH_RATE) topHz.coerceIn(30, 240) else minOf(30, topHz)

    /** True when animation asks the display for its top refresh rate (高更新率, on by default). */
    val HIGH_RATE: Boolean get() = preferTop && topHz > 60

    /** The highest refresh rate the display offers at its current resolution. */
    fun topRate(display: android.view.Display?): Float {
        val active = runCatching { display?.mode }.getOrNull()
        val top = runCatching { display?.supportedModes?.filter { active == null ||
            (it.physicalWidth == active.physicalWidth && it.physicalHeight == active.physicalHeight) }?.maxOfOrNull { it.refreshRate } }.getOrNull()
        return (top ?: display?.refreshRate)?.takeIf { it.isFinite() && it >= 30f } ?: 60f
    }

    /** Called when 最高更新率 is switched, so the change applies without leaving the app. */
    fun preferTopRate(on: Boolean) { preferTop = on }

    /** Reads the display's refresh rates and the power state; called when the app comes forward. */
    fun updateFor(activity: android.app.Activity) {
        val display = runCatching { if (android.os.Build.VERSION.SDK_INT >= 30) activity.display else @Suppress("DEPRECATION") activity.windowManager.defaultDisplay }.getOrNull()
        topHz = kotlin.math.round(topRate(display)).toInt()
        saver = activity.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true
        preferTop = HighRefreshWindow.highRefresh(activity)
    }
}

/**
 * While this is in the composition (and [active]) and 高更新率 is on, the window asks the display
 * for its top refresh rate for weather motion. [always] (the radar and satellite pages) asks for it
 * even when 高更新率 is off, so their computed in-between pictures play at the panel's top rate.
 */
@Composable
fun HighRateMotion(active: Boolean = true, always: Boolean = false) {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view, active, always) {
        if (!active || (!always && !DecorFrames.HIGH_RATE)) return@DisposableEffect onDispose { }
        HighRefreshWindow.motion(view, true)
        onDispose { HighRefreshWindow.motion(view, false) }
    }
}

/** 26.1: the pictures follow the phone's own 移除動畫 too, as Compose's animations do: they rest while the animation scale is 0. Weather and earthquake waves are information and go on. */
internal suspend fun systemStillsMotion(): Boolean = kotlinx.coroutines.currentCoroutineContext()[androidx.compose.ui.MotionDurationScale]?.scaleFactor == 0f
internal suspend fun awaitSystemMotion() {
    val scale = kotlinx.coroutines.currentCoroutineContext()[androidx.compose.ui.MotionDurationScale] ?: return
    if (scale.scaleFactor == 0f) androidx.compose.runtime.snapshotFlow { scale.scaleFactor }.first { it > 0f }
}

/** Waits for the next display frame that is at least 1/[fps] after [last] (frame time in ns). */
suspend fun awaitDecorFrame(last: Long, fps: Int = DecorFrames.AMBIENT): Long {
    while (true) {
        val now = withFrameNanos { it }
        // While a page travels, what moves behind it goes on at 60 at most: every frame of the display belongs to the page.
        val step = 1_000_000_000L / (if (FluidMotion.busy) minOf(fps, 60) else fps).coerceAtLeast(1) - 2_000_000L
        if (now - last >= step || now < last) return now
    }
}

/**
 * A looping 0…1 phase mapped to [from]…[to] (back and forth when [reverse]), stepped at [fps] and
 * only while the screen is started. Read its value while drawing so only the drawing repeats.
 */
@Composable
fun rememberDecorPhase(periodMs: Int, from: Float = 0f, to: Float = 1f, reverse: Boolean = false, easing: Easing = LinearEasing,
                       enabled: Boolean = true, fps: Int = DecorFrames.AMBIENT): State<Float> {
    val state = remember { mutableFloatStateOf(from) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var started by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, _ -> started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        lifecycle.addObserver(o); onDispose { lifecycle.removeObserver(o) }
    }
    // Decoration waits while the opening film plays, so the film and the first load get the phone.
    val film = AppIntro.playing.value
    LaunchedEffect(enabled, started, periodMs, from, to, reverse, film) {
        if (!enabled || !started || periodMs <= 0 || film) return@LaunchedEffect
        val start = withFrameNanos { it }
        var last = start
        while (true) {
            last = awaitDecorFrame(last, fps)
            val cycle = ((last - start) / 1_000_000.0 / periodMs).toFloat()
            val t = if (reverse) { val k = cycle % 2f; if (k <= 1f) k else 2f - k } else cycle % 1f
            state.floatValue = from + (to - from) * easing.transform(t.coerceIn(0f, 1f))
        }
    }
    return state
}
