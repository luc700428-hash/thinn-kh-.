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
        // Every edge only ever travels towards the edge of the screen, and nothing jumps.
        var last = closed
        for (i in 1..200) {
            val now = pose(i / 200f)
            assertTrue(now.left <= last.left && now.top <= last.top && now.right >= last.right && now.bottom >= last.bottom)
            assertTrue(last.left - now.left < 12f && now.bottom - last.bottom < 12f && kotlin.math.abs(now.corner - last.corner) < 12f); last = now
        }
        // Without a recent tap it is a card in the middle; with reduced motion it only fades.
        assertEquals(500f, pose(.3f, box = null).let { (it.left + it.right) / 2 }, .01f)
        pose(.3f, reduce = true).let { assertEquals(0f, it.left, 0f); assertEquals(1000f, it.width, 0f); assertEquals(.3f, it.alpha, 0f) }
    }

    /** 2026-12-22: the back swipe used to push the whole page out to the right before it shrank. */
    @Test fun theBackSwipeHoldsThePageAndNeverPushesItAside() {
        for (x in listOf(-1000f, 0f, 1000f)) for (y in listOf(-900f, 0f, 900f)) for (i in 0..50) {
            val p = pose(1f, i / 50f, x, y)
            assertTrue("leaves the screen at $x $y ${i / 50f}", p.left >= 0f && p.top >= 0f && p.right <= 1000f && p.bottom <= 2000f)
            assertTrue("pushed aside", kotlin.math.abs((p.left + p.right) / 2 - 500f) <= 45f); assertTrue(p.width >= 1000f * (1f - FluidMotion.HELD) - .5f); assertEquals(1f, p.alpha, 0f)
        }
        // Let go, it carries on from exactly there into the row it came from.
        val held = pose(1f, 1f, 300f, 200f); val on = pose(.995f, 1f, 300f, 200f)
        assertTrue(kotlin.math.abs(held.left - on.left) < 2f && kotlin.math.abs(held.top - on.top) < 6f && kotlin.math.abs(held.corner - on.corner) < 6f)
        assertEquals(row.left, pose(0f, 1f, 300f, 200f).left, 0f); assertEquals(row.bottom, pose(0f, 1f, 300f, 200f).bottom, 0f)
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
