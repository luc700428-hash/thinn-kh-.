package io.atmos.weather.ui

import io.atmos.weather.earthquake.MotionTrace
import io.atmos.weather.life.LevelTrail
import org.junit.Assert.*
import org.junit.Test

/** 26.1.016: what follows the phone goes as fast at every refresh rate, in as many steps as the display shows. */
class SensorPaceTest {
    private fun after(seconds: Float, hz: Int, part: Float, per: Float): Float { var at = 0f; repeat((seconds * hz).toInt()) { at += (1f - at) * SensorPace.share(part, per, 1f / hz) }; return at }

    @Test fun itFollowsAsFastAsBeforeAtEveryRate() { val was = 1f - Math.pow(.78, 5.0).toFloat(); for (hz in listOf(60, 120, 144, 165)) assertEquals("$hz", was, after(.1f, hz, .22f, .02f), .03f) }
    @Test fun aPauseMakesNoLeap() { assertEquals(0f, SensorPace.share(.22f, .02f, 0f), 0f); assertTrue(SensorPace.share(.25f, .06f, 5f) < .5f) }
    @Test fun theTraceSlidesAndKeepsItsShape() {
        val t = MotionTrace(); val step = 60_000_000L; repeat(200) { t.add(it * step, .1f + it % 7 * .1f) }; assertEquals(MotionTrace.MOST, t.size); val now = 200 * step
        val shape = List(t.size) { t.swing(it) }; val a = t.place(10, now); val b = t.place(10, now + 8_333_333); assertEquals(-8_333_333 / MotionTrace.WINDOW, b - a, 1e-5f); assertEquals(shape, List(t.size) { t.swing(it) })
        // Older ones further left, the oldest past the edge, and up and down in turn.
        for (i in 1 until t.size) { assertTrue(t.place(i, now) > t.place(i - 1, now)); assertTrue(t.swing(i) * t.swing(i - 1) < 0f) }; assertTrue(t.place(0, now) < 0f); assertTrue(t.place(t.size - 1, now) in .95f..1.05f)
        t.clear(); assertEquals(0, t.size)
    }
    @Test fun theBarsOfARecordingSlideEvenlyHoweverLateTheyAreRead() {
        val t = LevelTrail(); var read = 0; var beats = 0.0; val late = java.util.Random(4)
        // Before the first word there is a row of silent bars, from edge to edge.
        assertEquals(0f, t.at(t.first(0.0)), 0f); assertTrue(t.place(t.first(0.0), 0.0) <= 0f); assertTrue(t.place(t.first(0.0) + LevelTrail.SHOWN + 1, 0.0) >= LevelTrail.SHOWN - 1f)
        repeat(4000) { val before = beats; beats += 1.0 / 6 /* 120 pictures a second */; if (late.nextInt(3) > 0) t.listen(beats) { ++read / 1000f }
            val i = t.first(before) + 40; assertEquals(-1f / 6, t.place(i, beats) - t.place(i, before), 1e-3f)
            // Whatever is inside the edges has been read, and stays what it was.
            val first = t.first(beats); assertTrue(t.place(first, beats) <= 0f); assertTrue(t.place(first + LevelTrail.SHOWN + 1, beats) >= LevelTrail.SHOWN - 1f)
            if (beats > 200) for (k in first + 1..first + LevelTrail.SHOWN) assertTrue("$beats $k", t.at(k) > 0f) }
        // The phone was busy for a moment: no bar is missing afterwards.
        beats += 5; t.listen(beats) { .9f }; assertEquals(.9f, t.at(beats.toLong()), 0f); assertEquals(.9f, t.at(beats.toLong() - 4), 0f); assertTrue(t.rest(beats) in 0.0..1.0)
        t.clear(); assertEquals(0f, t.at(5), 0f)
    }
}
