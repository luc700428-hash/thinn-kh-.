package io.atmos.weather.ui

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** 26.1.016 全局高刷: with 高更新率 on, what moves moves with every picture of the display, whatever display that is. */
class EveryFrameTest {
    /** A display of [hz] pictures a second that never misses one. */
    private class Panel(private val hz: Double) : MonotonicFrameClock {
        private val from = System.nanoTime(); var shown = 0
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { yield(); shown++; return onFrame(from + (shown * 1e9 / hz).toLong()) }
    }
    /** How many of the display's pictures in one second a loop draws. */
    private fun drawn(hz: Double, wait: suspend (Long) -> Long): Int { val panel = Panel(hz); var n = 0; runBlocking(panel) { var last = 0L; while (true) { last = wait(last); if (panel.shown > hz) break; n++ } }; return n }

    @After fun back() { DecorFrames.runs(60f); DecorFrames.preferTopRate(true) }

    @Test fun nothingThatMovesLeavesOutAPicture() {
        for (hz in listOf(90.0, 120.0, 144.0, 165.0, 240.0)) {
            DecorFrames.runs(hz.toFloat()); DecorFrames.preferTopRate(true)
            assertEquals("rain at $hz", hz.toInt(), drawn(hz) { awaitDecorFrame(it, DecorFrames.PARTICLES) })
            assertEquals("the sky at $hz", hz.toInt(), drawn(hz) { awaitDecorFrame(it, DecorFrames.AMBIENT) })
            assertEquals("points of light at $hz", hz.toInt(), drawn(hz) { awaitDecorFrame(it, DecorFrames.PICTURES) })
            assertEquals("a wave on its way at $hz", hz.toInt(), drawn(hz) { awaitClockFrame(it) })
        }
    }

    /** The display was thought to be a slower one than it is (another mode, a phone that lists fewer rates than it runs at). */
    @Test fun aWrongGuessOfTheDisplayCostsNoPicture() { DecorFrames.runs(90f); assertEquals(120, drawn(120.0) { awaitDecorFrame(it, DecorFrames.PARTICLES) }) }

    @Test fun anOrdinaryDisplayShowsThePicturesAtItsOwnRate() { DecorFrames.runs(60f); assertEquals(60, drawn(60.0) { awaitDecorFrame(it, DecorFrames.PICTURES) }); assertEquals(60, drawn(60.0) { awaitDecorFrame(it, DecorFrames.PARTICLES) }) }

    @Test fun switchedOffItGoesByThePersonsChoice() {
        DecorFrames.runs(120f); DecorFrames.preferTopRate(false)
        assertEquals(60.0, drawn(120.0) { awaitDecorFrame(it, DecorFrames.PARTICLES) }.toDouble(), 1.0)
        assertEquals(30.0, drawn(120.0) { awaitDecorFrame(it, DecorFrames.AMBIENT) }.toDouble(), 1.0)
        assertEquals(30.0, drawn(120.0) { awaitDecorFrame(it, DecorFrames.PICTURES) }.toDouble(), 1.0)
    }

    @Test fun aCountdownKeepsItsPaceWhileAPageTravels() { DecorFrames.runs(120f); DecorFrames.rest(true); try { assertEquals(120, drawn(120.0) { awaitClockFrame(it) }) } finally { DecorFrames.rest(false) } }
}
