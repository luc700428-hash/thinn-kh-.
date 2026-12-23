package io.atmos.weather.ui

import io.atmos.weather.radar.RadarMotionField
import io.atmos.weather.update.PlayUpdates
import org.junit.Assert.*
import org.junit.Test

/** 26.1: the continuous page motion, the version names and the shared radar motion. */
class FluidMotionTest {
    private val row = androidx.compose.ui.geometry.Rect(40f, 600f, 960f, 760f)
    private fun pose(p: Float, held: Float = 0f, x: Float = 0f, y: Float = 0f, box: androidx.compose.ui.geometry.Rect? = row, reduce: Boolean = false) = FluidMotion.pose(p, box, 1000f, 2000f, 3f, held, x, y, reduce)

    @Test fun theTappedRowItselfBecomesThePage() {
        val closed = pose(0f)
        assertEquals(40f, closed.left, 0f); assertEquals(600f, closed.top, 0f); assertEquals(960f, closed.right, 0f); assertEquals(760f, closed.bottom, 0f)
        assertEquals(0f, closed.alpha, 0f); assertEquals(FluidMotion.BOX_CORNER_DP * 3f, closed.corner, .01f)
        val open = pose(1f)
        assertEquals(0f, open.left, 0f); assertEquals(0f, open.top, 0f); assertEquals(1000f, open.right, 0f); assertEquals(2000f, open.bottom, 0f)
        assertEquals(1f, open.alpha, 0f); assertEquals(0f, open.corner, 0f); assertTrue(open.still)
        // It moves on a curve and nothing jumps: lifted off the list it draws in, then opens past full size for a moment.
        var last = closed; var narrowest = 1000f
        for (i in 1..208) {
            val now = pose(i / 200f); narrowest = minOf(narrowest, now.width)
            assertTrue("jump at $i", kotlin.math.abs(last.left - now.left) < 14f && kotlin.math.abs(now.bottom - last.bottom) < 22f && kotlin.math.abs(now.corner - last.corner) < 14f); last = now
        }
        assertTrue("draws in: $narrowest", narrowest in 780f..900f); assertTrue("breathes: ${last.width}", last.width > 1010f && last.left < 0f && last.top < 0f && last.bottom > 2000f)
        // Without a recent tap it is a card in the middle; with reduced motion it only fades.
        assertEquals(500f, pose(.3f, box = null).let { (it.left + it.right) / 2 }, .01f)
        pose(.3f, reduce = true).let { assertEquals(0f, it.left, 0f); assertEquals(1000f, it.width, 0f); assertEquals(.3f, it.alpha, 0f) }
        assertEquals(1f, FluidMotion.morph(0f), 0f); assertEquals(0f, FluidMotion.morph(1f), 0f)
    }

    /** 2026-12-22: the back swipe used to push the whole page out to the right before it shrank. */
    @Test fun theBackSwipeHoldsThePageAndNeverPushesItAside() {
        for (x in listOf(-1000f, 0f, 1000f)) for (y in listOf(-900f, 0f, 900f)) for (i in 0..50) {
            val p = pose(1f, i / 50f, x, y)
            assertTrue("leaves the screen at $x $y ${i / 50f}", p.left >= -.01f && p.top >= -.01f && p.right <= 1000.01f && p.bottom <= 2000.01f)
            assertTrue("pushed aside", kotlin.math.abs((p.left + p.right) / 2 - 500f) <= 45f); assertTrue(p.width >= 1000f * (1f - FluidMotion.HELD) - .5f); assertEquals(1f, p.alpha, 0f)
        }
        // Let go, it carries on from exactly there into the row it came from.
        val held = pose(1f, 1f, 300f, 200f); val on = pose(.995f, 1f, 300f, 200f)
        assertTrue(kotlin.math.abs(held.left - on.left) < 4f && kotlin.math.abs(held.top - on.top) < 12f && kotlin.math.abs(held.corner - on.corner) < 6f)
        assertEquals(row.left, pose(0f, 1f, 300f, 200f).left, .01f); assertEquals(row.bottom, pose(0f, 1f, 300f, 200f).bottom, .01f)
    }

    /** Tablets and foldables held sideways: the page is pulled out of what was tapped, the near side first, and ends exactly there. */
    @Test fun theLiquidPageIsDrawnIntoWhatWasTapped() {
        val page = androidx.compose.ui.geometry.Rect(0f, 0f, 2400f, 1600f); val box = androidx.compose.ui.geometry.Rect(1000f, 1200f, 1300f, 1300f)
        assertEquals(FluidWarp.Way(false, false), FluidWarp.way(box, page)); assertEquals(FluidWarp.Way(true, true), FluidWarp.way(androidx.compose.ui.geometry.Rect(20f, 700f, 200f, 800f), page))
        assertEquals(FluidWarp.Way(false, true), FluidWarp.way(androidx.compose.ui.geometry.Rect(1100f, 20f, 1300f, 100f), page))
        for ((u, v) in listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f, .5f to .5f)) {
            val open = FluidWarp.point(u, v, 0f, page, box); assertEquals(2400f * u, open.x, .01f); assertEquals(1600f * v, open.y, .01f)
            val shut = FluidWarp.point(u, v, 1f, page, box); assertEquals(1000f + 300f * u, shut.x, .01f); assertEquals(1200f + 100f * v, shut.y, .01f)
        }
        // Half way it has a neck: narrow at the near end, still wide at the far one.
        fun wide(v: Float) = FluidWarp.point(1f, v, .5f, page, box).x - FluidWarp.point(0f, v, .5f, page, box).x
        assertTrue("${wide(.98f)} ${wide(.02f)}", wide(.98f) < 700f && wide(.02f) > 1500f)
        // Nothing jumps from one step to the next.
        for (v in listOf(0f, .3f, .7f, 1f)) for (i in 1..100) { val a = FluidWarp.point(0f, v, (i - 1) / 100f, page, box); val b = FluidWarp.point(0f, v, i / 100f, page, box); assertTrue((b - a).getDistance() < 90f) }
    }

    /** A frame that comes late (a page being built) must not make the motion skip the part nobody saw. */
    @Test fun theClockNeverLeaps() = kotlinx.coroutines.runBlocking {
        val times = ArrayDeque(listOf(0L, 8L, 16L, 216L, 224L).map { it * 1_000_000L })
        val clock = SteadyClock(object : androidx.compose.runtime.MonotonicFrameClock { override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = onFrame(times.removeFirst()) })
        assertEquals(listOf(0L, 8L, 16L, 40L, 48L), List(5) { clock.withFrameNanos { it / 1_000_000L } })
    }

    @Test fun versionNamesOfTheNewSeries() {
        assertEquals("26.0.410", PlayUpdates.versionName(26000410))
        assertEquals("26.1.000", PlayUpdates.versionName(26001000))
        assertEquals("26.1.012", PlayUpdates.versionName(26001012))
        assertTrue(26001000 > 26000999)
    }

    @Test fun motionBackIsTheInverseOfTheMotionForward() {
        val columns = 9; val rows = 9; val step = 8
        val dx = FloatArray(columns * rows) { 6f }; val dy = FloatArray(columns * rows) { -3f }
        val (bx, by) = RadarMotionField.inverse(dx, dy, columns, rows, step)
        for (i in bx.indices) { assertEquals(-6f, bx[i], 1e-3f); assertEquals(3f, by[i], 1e-3f) }
    }
}
