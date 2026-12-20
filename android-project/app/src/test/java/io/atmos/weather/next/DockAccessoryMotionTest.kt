package io.atmos.weather.next

import org.junit.Assert.*
import org.junit.Test

/** r134: the search bubble is squeezed, sinks and fades as the bar expands; springs back as it condenses. */
class DockAccessoryMotionTest {
    private val w = 1000f; private val cw = 150f; private val b = 150f; private val sp = 70f
    private fun expanding(c: Float) = DockAccessoryMotion.at(false, c, 1f, w, cw, b, sp)

    @Test fun atRestBesideTheCondensedBarItIsWhole() {
        val p = expanding(1f)
        assertEquals(1f, p.scaleX, .001f); assertEquals(1f, p.scaleY, .001f); assertEquals(0f, p.drop, .001f); assertEquals(1f, p.alpha, .001f)
    }

    @Test fun theBarFirstSqueezesItSidewaysThenItSinksAndFades() {
        // The capsule's right edge reaches 40 px short of the bubble.
        val near = expanding((w - (w - b - 40f)) / (w - cw))
        assertTrue(near.scaleX < 1f); assertTrue(near.scaleY > 1f); assertEquals(0f, near.drop, .001f); assertEquals(1f, near.alpha, .001f)
        val pushed = expanding((w - (w - b + 60f)) / (w - cw))
        assertTrue(pushed.drop > 0f); assertTrue(pushed.alpha < 1f); assertTrue(pushed.scaleY < 1f)
        val gone = expanding(.01f)
        assertEquals(0f, gone.alpha, .001f); assertEquals(.7f, gone.drop, .001f)
    }

    @Test fun comingBackItRisesFromBelowAndOvershootsSlightly() {
        val start = DockAccessoryMotion.at(true, .1f, 0f, w, cw, b, sp)
        assertEquals(.7f, start.drop, .001f); assertEquals(0f, start.alpha, .001f)
        val over = DockAccessoryMotion.at(true, 1f, 1.06f, w, cw, b, sp)
        assertTrue("goes a little past its place", over.drop < 0f && over.scaleX > 1f)
        val rest = DockAccessoryMotion.at(true, 1f, 1f, w, cw, b, sp)
        assertEquals(0f, rest.drop, .001f); assertEquals(1f, rest.scaleX, .001f); assertEquals(1f, rest.alpha, .001f)
    }
}
