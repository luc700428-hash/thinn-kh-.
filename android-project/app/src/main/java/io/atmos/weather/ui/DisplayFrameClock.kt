package io.atmos.weather.ui
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Display-synchronised wall clock. Read its value in drawing, never in the whole page composition. */
@Composable internal fun rememberDisplayWallClock(active:Boolean):State<Long> {
    val result=remember {mutableLongStateOf(io.atmos.weather.earthquake.SeismicClock.now())}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var started by remember {mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))}
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver {_,_->started=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)}
        lifecycle.addObserver(observer);onDispose {lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(active,started) {
        if(active && started) {
            var baseWall=io.atmos.weather.earthquake.SeismicClock.now();val baseFrame=withFrameNanos {it}
            var last=baseFrame
            // It tells the time (a countdown, a wave on its way), so it never rests.
            while(true){last=awaitClockFrame(last,DecorFrames.PICTURES);var told=baseWall+(last-baseFrame)/1_000_000
                // The right time may be learnt while the page is open.
                val right=io.atmos.weather.earthquake.SeismicClock.now();if(kotlin.math.abs(right-told)>60){baseWall+=right-told;told=right};result.longValue=told}
        }
    }
    return result
}
