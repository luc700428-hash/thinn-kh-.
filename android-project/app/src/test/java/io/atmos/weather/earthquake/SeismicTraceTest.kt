package io.atmos.weather.earthquake

import org.junit.Assert.*
import org.junit.Test

/** The line under 「141 個測站即時更新」: it ran in leaps, one for every report. Now it runs on between them. */
class SeismicTraceTest {
    private val s = 1_000_000_000L
    /** Reports come about once a second, some early and some late, as over a mobile network; the screen draws 120 times a second. */
    private fun run(gaps: List<Double>, seconds: Int): List<Double> {
        val t = SeismicTrace(); var next = 0.0; var k = 0; val out = ArrayList<Double>()
        for (f in 0 until seconds * 120) { val now = f / 120.0; if (k < gaps.size && now >= next) { t.push(.5 + k % 3, (now * s).toLong() + 1); next += gaps[k]; k++ }; if (t.total > 0) { val p = t.playhead((now * s).toLong() + 1); assertTrue("past the newest", p <= t.total - 1 + 1e-9); out += p } }
        return out }

    @Test fun itRunsEvenlyHoweverTheReportsCome() {
        val g = List(60) { 1.0 + listOf(.0, .22, -.18, .3, -.25, .05)[it % 6] }; val p = run(g, 50); val steps = p.zipWithNext { a, b -> b - a }.drop(120 * 12)
        assertTrue("it never goes back", steps.all { it >= 0 }); val mean = steps.average(); assertEquals(1 / 1.02 / 120, mean, .0012)
        assertTrue("no leap: ${steps.max() / mean}", steps.max() < mean * 1.9); assertTrue("no stop: ${steps.min() / mean}", steps.min() > mean * .25)
    }
    @Test fun itComesToRestWhenTheReportsStopAndGoesOnAfterwards() {
        val t = SeismicTrace(); var now = 0L; fun until(end: Long, report: Boolean) { while (now < end) { if (report && now % s < s / 120) t.push(1.0, now + 1); t.playhead(now + 1); now += s / 120 } }
        until(20 * s, true); until(40 * s, false); val still = t.playhead(now + 1); until(41 * s, false); assertEquals(still, t.playhead(now + 1), .01); assertEquals((t.total - 1).toDouble(), still, .1)
        until(60 * s, true); assertTrue(t.playhead(now + 1) > t.total - 4)
    }
    @Test fun oldSamplesLeaveAndNewOnesAreFound() { val t = SeismicTrace(4); assertEquals(-1.0, t.playhead(1), 0.0); for (i in 0 until 10) t.push(i.toDouble(), i * s); assertNull(t.sample(5)); assertEquals(6f, t.sample(6)!!, 0f); assertEquals(9f, t.sample(9)!!, 0f); assertNull(t.sample(10)); assertArrayEquals(floatArrayOf(6f, 7f, 8f, 9f), t.snapshot(), 0f) }
}
