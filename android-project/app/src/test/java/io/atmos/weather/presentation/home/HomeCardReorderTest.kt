package io.atmos.weather.presentation.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** Dropping a dragged card really changes the order (it used to slide back to where it was). */
class HomeCardReorderTest {
    private fun state() = HomeCardEditorState(listOf("outing", "forecast", "daily", "radar", "details", "commute", "key"), setOf("key"))

    @Test fun dragDownTwoRowsMovesTheCardTwoPlaces() {
        val st = state()
        val rest = st.drop("forecast", 2 * 100f + 10f, 100)
        assertEquals(listOf("outing", "daily", "radar", "forecast", "details", "commute", "key"), st.order)
        assertEquals(10f, rest, .01f)
    }

    @Test fun dragUpToTheTopAndPastTheEnds() {
        val st = state()
        st.drop("details", -4 * 100f, 100)
        assertEquals("details", st.order.first())
        st.drop("outing", 50 * 100f, 100)
        assertEquals("outing", st.order.last())
    }

    @Test fun aSmallWiggleKeepsTheOrder() {
        val st = state(); val before = st.order
        st.drop("radar", 30f, 100)
        assertEquals(before, st.order)
    }
}
