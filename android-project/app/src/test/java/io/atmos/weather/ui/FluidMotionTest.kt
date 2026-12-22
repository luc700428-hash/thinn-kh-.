package io.atmos.weather.ui

import androidx.compose.ui.geometry.Offset
import io.atmos.weather.radar.RadarMotionField
import io.atmos.weather.update.PlayUpdates
import org.junit.Assert.*
import org.junit.Test

/** 26.1: the continuous page motion, the version names and the shared radar motion. */
class FluidMotionTest {
    @Test fun pageGrowsOutOfTheTappedSpotAndEndsSquareAndWhole() {
        val closed = FluidMotion.pose(0f, Offset(300f, 900f), 1000f, 2000f, reduce = false)
        assertEquals(FluidMotion.START_SCALE, closed.scale, 1e-4f)
        assertEquals(.3f, closed.pivotX, 1e-4f); assertEquals(.45f, closed.pivotY, 1e-4f)
        assertEquals(0f, closed.alpha, 0f); assertEquals(1f, closed.round, 1e-4f)
        val open = FluidMotion.pose(1f, Offset(300f, 900f), 1000f, 2000f, reduce = false)
        assertEquals(1f, open.scale, 1e-4f); assertEquals(1f, open.alpha, 0f); assertEquals(0f, open.round, 0f)
        // Without a recent tap it grows from the middle; scale only ever grows with openness.
        assertEquals(.5f, FluidMotion.pose(.5f, null, 1000f, 2000f, false).pivotX, 0f)
        var last = 0f
        for (i in 0..100) { val s = FluidMotion.pose(i / 100f, null, 1f, 1f, false).scale; assertTrue(s >= last); last = s }
        assertEquals(1f, FluidMotion.pose(.3f, null, 1f, 1f, reduce = true).scale, 0f)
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
