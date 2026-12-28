package io.atmos.weather.ui

import org.junit.Assert.*
import org.junit.Test

/** 26.1.016: where the points of light are too much for a phone they stand further apart; they never move less often. */
class FieldPaceTest {
    private val period = 1_000_000_000L / 120
    /** What a field of points costs when they stand [spread] times as far apart as drawn up. */
    private fun cost(ms: Double, spread: Float) = (ms * 1e6 / (spread * spread)).toLong()

    @Test fun aQuickPhoneKeepsEveryPoint() { val p = FieldPace(); p.open(); repeat(5000) { assertFalse(p.took(cost(1.0, p.spread), period)) }; assertEquals(1f, p.spread, 0f) }
    @Test fun aSlowOneSpacesThemOutOnlyAsFarAsItMust() {
        val p = FieldPace(); p.open(); repeat(5000) { p.took(cost(2.7, p.spread), period) }; assertEquals(FieldPace.STEP, p.spread, .001f)
        val q = FieldPace(); q.open(); repeat(5000) { q.took(cost(9.0, q.spread), period) }; assertEquals(FieldPace.MOST, q.spread, .001f)
    }
    @Test fun whatItFoundOutHoldsForTheNextField() { val p = FieldPace(); p.open(); repeat(5000) { p.took(cost(2.7, p.spread), period) }; p.open(); assertEquals(FieldPace.STEP, p.spread, .001f) }
    /** The first minutes after an update are slow on any phone. */
    @Test fun aPhoneThatTurnsOutQuickGetsItsPointsBackWithTheNextFieldAndNotBefore() {
        val p = FieldPace(); p.open(); repeat(200) { p.took(cost(9.0, p.spread), period) }; val wide = p.spread; assertTrue(wide > 1f)
        repeat(2000) { p.took(cost(.6, p.spread), period) }; assertEquals("not while one looks", wide, p.spread, 0f)
        repeat(3) { p.open(); repeat(400) { p.took(cost(.6, p.spread), period) } }; assertEquals(1f, p.spread, .001f)
    }
    @Test fun oneLongPictureIsNoReason() { val p = FieldPace(); p.open(); repeat(3000) { p.took(if (it % 200 == 0) 20_000_000L else 900_000L, period) }; assertEquals(1f, p.spread, 0f) }
}
