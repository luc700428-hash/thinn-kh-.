package io.atmos.weather.isle

import org.junit.Assert.*
import org.junit.Test

class PaceTest {
    @Test fun aQuickPhoneKeepsEveryPoint() { val p = Pace(); repeat(2000) { assertFalse(p.took(.005f, 1 / 120f)) }; assertEquals(1f, p.scale, 0f) }
    @Test fun aSlowOnePaintsCoarserButNotTooCoarse() { val p = Pace(); var n = 0; repeat(3000) { if (p.took(.012f, 1 / 120f)) n++ }; assertTrue(n in 2..5); assertEquals(Pace.LEAST, p.scale, .001f) }
    @Test fun itStopsAsSoonAsItIsQuickEnough() { val p = Pace(); repeat(3000) { p.took(.0095f * p.scale * p.scale, 1 / 120f) }; assertTrue("${p.scale}", p.scale in .80f..<1f) }
    @Test fun oneLongPictureIsNoReason() { val p = Pace(); repeat(600) { assertFalse(p.took(if (it % 90 == 0) .4f else .006f, 1 / 120f)) } }
}
