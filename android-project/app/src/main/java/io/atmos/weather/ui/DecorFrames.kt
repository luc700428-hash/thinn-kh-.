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
 * Frame budget for decoration. Ambient motion (the sky's drift, glows, rain and snow, pulsing
 * rings) does not need the panel's 120–166 Hz: drawn at 30–45 frames a second it looks the same,
 * while every full-screen layer and glass card above it is redrawn a quarter as often. Touch,
 * scrolling and transitions are untouched and still run at the display's own rate.
 */
object DecorFrames {
    /**
     * Rain, snow and other moving particles: the panel's own rate (60, 90, 120, 144, 165 Hz…) so
     * water moves as smoothly as scrolling does; 60 on low-memory phones and 30 in battery saver.
     * Physics runs on real elapsed time, so the speed is the same at every rate.
     */
    @Volatile var PARTICLES = 60
        private set

    /** Reads the display's refresh rate and the power state; called when the app comes forward. */
    fun updateFor(activity: android.app.Activity) {
        val hz = runCatching { (if (android.os.Build.VERSION.SDK_INT >= 30) activity.display else @Suppress("DEPRECATION") activity.windowManager.defaultDisplay)?.refreshRate }
            .getOrNull()?.takeIf { it.isFinite() && it >= 30f } ?: 60f
        val power = activity.getSystemService(android.os.PowerManager::class.java)
        val low = activity.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true
        PARTICLES = when {
            power?.isPowerSaveMode == true -> 30
            low -> minOf(60, kotlin.math.round(hz).toInt())
            // Capped at 60: at 120 Hz the falling rain repainted the whole weather page (and the
            // glass Dock sampling it) twice as often for motion the eye cannot tell apart.
            else -> kotlin.math.round(hz).toInt().coerceIn(30, 60)
        }
    }
    /** Slow glows, breathing light, drifting sky. */
    const val AMBIENT = 30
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
