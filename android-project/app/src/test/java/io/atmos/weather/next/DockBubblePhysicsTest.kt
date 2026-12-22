package io.atmos.weather.next

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

/** r148: the search bubble is pulled on a rubber band and squashes like jelly. */
class DockBubblePhysicsTest {
    @Test fun rubberBandNeverPassesItsReach() {
        for (d in listOf(1f, 10f, 100f, 10_000f)) {
            val r = DockBubblePhysics.rubber(Offset(d, -d), 60f)
            assertTrue(r.getDistance() < 60f); assertTrue(r.x > 0f && r.y < 0f)
        }
        assertEquals(Offset.Zero, DockBubblePhysics.rubber(Offset.Zero, 60f))
    }

    @Test fun restingShapeIsRoundAndPressSquashes() {
        assertEquals(1f to 1f, DockBubblePhysics.shape(0f, 0f, 0f))
        val (w, h) = DockBubblePhysics.shape(1f, 0f, 0f); assertTrue(w > 1f && h < 1f)
        val (w2, h2) = DockBubblePhysics.shape(-.4f, 0f, 0f); assertTrue(w2 < 1f && h2 > 1f)
        val (w3, h3) = DockBubblePhysics.shape(0f, .3f, 0f); assertTrue(w3 > h3)
    }
}
