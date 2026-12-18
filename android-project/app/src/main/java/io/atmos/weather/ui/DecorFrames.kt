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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Frame budget for decoration. Weather motion (rain, snow, lightning, meteors, fireworks and the
 * drifting sky) runs at the panel's own top rate — 90, 120, 144 or 165 Hz — so it moves as
 * smoothly as scrolling; while it plays the window asks the display for that rate
 * ([HighRateMotion]). Battery saver and low-memory phones fall back to 60.
 */
object DecorFrames {
    /**
     * Rain, snow and other moving particles: the panel's top rate. Physics runs on real elapsed
     * time, so the speed is the same at every rate.
     */
    @Volatile var PARTICLES = 60
        private set

    /** Slow glows, breathing light, drifting sky: 60 frames a second (30 in battery saver). */
    @Volatile var AMBIENT = 60
        private set

    /** True when weather motion may ask the display for its top refresh rate. */
    @Volatile var HIGH_RATE = true
        private set

    /** The highest refresh rate the display offers at its current resolution. */
    fun topRate(display: android.view.Display?): Float {
        val active = runCatching { display?.mode }.getOrNull()
        val top = runCatching { display?.supportedModes?.filter { active == null ||
            (it.physicalWidth == active.physicalWidth && it.physicalHeight == active.physicalHeight) }?.maxOfOrNull { it.refreshRate } }.getOrNull()
        return (top ?: display?.refreshRate)?.takeIf { it.isFinite() && it >= 30f } ?: 60f
    }

    /** Reads the display's refresh rates and the power state; called when the app comes forward. */
    fun updateFor(activity: android.app.Activity) {
        val display = runCatching { if (android.os.Build.VERSION.SDK_INT >= 30) activity.display else @Suppress("DEPRECATION") activity.windowManager.defaultDisplay }.getOrNull()
        val hz = kotlin.math.round(topRate(display)).toInt()
        val saver = activity.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true
        val low = activity.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true
        PARTICLES = if (saver || low) minOf(60, hz) else hz.coerceIn(30, 240)
        AMBIENT = if (saver) 30 else minOf(60, hz)
        HIGH_RATE = !saver && !low && hz > 60
    }
}

/**
 * While this is in the composition (and [active]), the window asks the display for its top refresh
 * rate, so weather motion is drawn at 120 Hz and above instead of the 60 Hz that adaptive refresh
 * drops to when nothing is touched. Removed again when the motion stops or the page closes.
 */
@Composable
fun HighRateMotion(active: Boolean = true) {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view, active) {
        if (!active || !DecorFrames.HIGH_RATE) return@DisposableEffect onDispose { }
        HighRefreshWindow.motion(view, true)
        onDispose { HighRefreshWindow.motion(view, false) }
    }
}

/** Waits for the next display frame that is at least 1/[fps] after [last] (frame time in ns). */
suspend fun awaitDecorFrame(last: Long, fps: Int = DecorFrames.AMBIENT): Long {
    val step = 1_000_000_000L / fps.coerceAtLeast(1) - 2_000_000L
    while (true) {
        val now = withFrameNanos { it }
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
