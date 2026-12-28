package io.atmos.weather.widgets.game

import io.atmos.weather.widgets.game.three.StagePace
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.ceil

/** 26.1.016: the game's world stays at the display's own rate and is painted lighter where the chip needs it. */
class StagePaceTest {
    /** A chip that needs [fixed] ms for every picture and [fill] ms for all of its dots; shadows and the rest go with [StagePace.lean]. */
    private class Chip(val fixed: Double, val fill: Double) { fun ms(p: StagePace) = fixed * (if (p.lean >= 3) .7 else if (p.lean >= 2) .8 else 1.0) + fill * p.fine * p.fine * (if (p.lean >= 1) .9 else 1.0) }
    /** Runs for [seconds]; the pictures a second it ends with. */
    private fun run(p: StagePace, c: Chip, hz: Double, seconds: Int = 60): Double {
        p.display(hz.toFloat()); val beat = 1 / hz; var t = 0.0; val ends = ArrayList<Double>()
        while (t < seconds) { val whole = ceil(c.ms(p) / 1000 / beat - 1e-9).coerceAtLeast(1.0).let { if (p.half) maxOf(2.0, it) else it }; val dt = whole * beat; t += dt; ends += t; p.took(dt.toFloat()) }
        return ends.count { it > seconds - 5 } / 5.0
    }

    @Test fun aQuickChipPaintsEverythingAtTheFullRate() { for (hz in listOf(60.0, 120.0, 165.0)) { val p = StagePace(); assertEquals(hz, run(p, Chip(1.0, 4.0), hz), 1.0); assertEquals(0, p.step); assertFalse(p.half) } }
    @Test fun aSlowerOnePaintsLighterAndKeepsTheRate() {
        // Until 26.1.015 a chip like this ended with every second picture: at .62 of the size it still took 8.7 ms of the 8.3.
        val p = StagePace(); assertEquals(120.0, run(p, Chip(4.5, 11.0), 120.0), 1.0); assertFalse(p.half); assertTrue("${p.step}", p.step in 3..StagePace.LAST)
    }
    @Test fun onlyAfterEverythingElseItTakesEverySecondBeatEvenly() { val p = StagePace(); assertEquals(60.0, run(p, Chip(9.0, 12.0), 120.0), 1.0); assertTrue(p.half); assertEquals(StagePace.LAST, p.step) }
    @Test fun theFullRateIsTriedAgainAndKeptWhenThePhoneHasCooledDown() { val p = StagePace(); run(p, Chip(9.0, 12.0), 120.0, 20); assertTrue(p.half); val q = StagePace(); q.display(120f); q.recall(p.step, p.half); assertEquals(120.0, run(q, Chip(2.0, 6.0), 120.0, 60), 1.0); assertFalse(q.half) }
    /** In battery saver a phone gives 60 pictures a second: that is no reason to paint coarser. */
    @Test fun batterySaverIsNoSlowChip() { val p = StagePace(); assertEquals(60.0, run(p, Chip(3.0, 9.0), 60.0), 1.0); assertEquals(0, p.step) }
}
