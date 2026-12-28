package io.atmos.weather.ui

import org.junit.Assert.*
import org.junit.Test

/** 26.1.015: while a page travels, what moves around it rests, and afterwards goes on from the same moment. */
class DecorRestTest {
    private val s = 1_000_000_000L

    @Test fun decorationGoesOnFromWhereItRested() {
        val lag = DecorFrames.time(0L); val t = 100 * s
        assertFalse(DecorFrames.atRest); assertEquals(t + lag, DecorFrames.time(t))
        DecorFrames.rest(true, t); assertTrue(DecorFrames.atRest)
        // It stands still for as long as the page is on its way…
        assertEquals(t + lag, DecorFrames.time(t + s / 2))
        // …also while another one sets out before the first has landed.
        DecorFrames.rest(true, t + s / 4); DecorFrames.rest(false, t + s / 2); assertTrue(DecorFrames.atRest); assertEquals(t + lag, DecorFrames.time(t + s))
        DecorFrames.rest(false, t + s); assertFalse(DecorFrames.atRest)
        // No leap: the second it rested is not made up for.
        assertEquals(t + lag, DecorFrames.time(t + s)); assertEquals(t + lag + s / 100, DecorFrames.time(t + s + s / 100))
        // One landing too many changes nothing.
        DecorFrames.rest(false, t + 9 * s); assertEquals(t + lag + s, DecorFrames.time(t + 2 * s))
    }

    @Test fun aFrameTimedJustBeforeTheRestDoesNotRunAhead() {
        val lag = DecorFrames.time(0L); val t = 500 * s
        DecorFrames.rest(true, t); assertEquals(t - 5 + lag, DecorFrames.time(t - 5)); DecorFrames.rest(false, t)
        assertEquals(t + lag, DecorFrames.time(t))
    }
}
