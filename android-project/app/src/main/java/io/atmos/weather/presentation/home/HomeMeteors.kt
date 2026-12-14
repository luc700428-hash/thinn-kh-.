package io.atmos.weather.presentation.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.sky.MeteorShower
import io.atmos.weather.sky.MeteorShowers
import io.atmos.weather.ui.DecorFrames
import io.atmos.weather.ui.awaitDecorFrame
import io.atmos.weather.ui.rememberAppleReduceMotion
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.random.Random

/** Tonight's meteor shower for the home sky: the busiest one close enough to its peak to be worth looking up for. */
internal object HomeMeteors {
    class Tonight(val shower: MeteorShower, /** Meteors an hour at the peak, scaled by how far from it tonight is. */ val rate: Double)

    fun tonight(date: LocalDate): Tonight? = MeteorShowers.active(date).mapNotNull { s ->
        val days = MeteorShowers.daysFromPeak(s, date) ?: return@mapNotNull null
        Tonight(s, s.zhr * exp(-abs(days) / s.width))
    }.filter { it.rate >= 12 }.maxByOrNull { it.rate }

    /** Seconds between two meteors on the home screen: more often for busier nights, never busy enough to distract. */
    fun gapMs(rate: Double, r: Random): Long = ((9000 - rate.coerceAtMost(150.0) * 40) * (.6 + r.nextDouble() * .8)).toLong().coerceAtLeast(2500)
}

private class Streak(val bornMs: Long, val durationMs: Long, val x: Float, val y: Float, val dx: Float, val dy: Float, val length: Float)

/**
 * On a clear night with a meteor shower near its peak (雙子座、英仙座…), now and then a meteor
 * streaks across the home sky, flying out of the same corner as the shower's radiant. Between
 * meteors nothing is redrawn, so it costs nothing while you read.
 */
@Composable
internal fun HomeMeteorOverlay(condition: WeatherCondition?, night: Boolean, date: LocalDate = LocalDate.now()) {
    if (!night || condition !in setOf(WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY)) return
    if (rememberAppleReduceMotion()) return
    val tonight = remember(date) { HomeMeteors.tonight(date) } ?: return
    val streaks = remember(tonight.shower.id) { ArrayList<Streak>() }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(tonight.shower.id) {
        val r = Random(tonight.shower.id.hashCode() xor date.dayOfYear)
        // The radiant sits above one upper corner; every meteor flies away from it.
        val fromLeft = tonight.shower.raDeg < 180
        while (true) {
            delay(HomeMeteors.gapMs(tonight.rate, r))
            val sx = if (fromLeft) .05f + r.nextFloat() * .65f else .3f + r.nextFloat() * .65f
            val sy = .04f + r.nextFloat() * .38f
            val rx = if (fromLeft) -.1f else 1.1f
            val vx = sx - rx; val vy = sy + .15f
            val l = hypot(vx, vy).coerceAtLeast(.01f)
            val fast = tonight.shower.speedKmS > 55
            streaks.add(Streak(System.nanoTime() / 1_000_000, if (fast) 520L + r.nextLong(220) else 760L + r.nextLong(300),
                sx, sy, vx / l, vy / l, .14f + r.nextFloat() * .12f))
            var last = 0L
            while (streaks.isNotEmpty()) {
                last = awaitDecorFrame(last, DecorFrames.PARTICLES)
                val now = System.nanoTime() / 1_000_000
                streaks.removeAll { now - it.bornMs > it.durationMs }
                tick = now
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val now = tick
        if (streaks.isEmpty()) return@Canvas
        val w = size.width; val h = size.height
        streaks.forEach { m ->
            val p = ((now - m.bornMs).toFloat() / m.durationMs).coerceIn(0f, 1f)
            // Quick to brighten, slower to fade, like a real meteor burning up.
            val fade = if (p < .2f) p / .2f else (1f - p) / .8f
            val travel = m.length * w * (.25f + p)
            val head = Offset((m.x + m.dx * travel / w) * w, m.y * h + m.dy * travel)
            val tail = Offset(head.x - m.dx * m.length * w * (.4f + .6f * p), head.y - m.dy * m.length * w * (.4f + .6f * p))
            drawLine(Brush.linearGradient(listOf(Color.Transparent, Color(0xFFCFE4FF).copy(alpha = .55f * fade), Color.White.copy(alpha = .95f * fade)), tail, head),
                tail, head, strokeWidth = 2.2f * density, cap = StrokeCap.Round)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .8f * fade), Color.Transparent), head, 7f * density), 7f * density, head)
        }
    }
}
