package io.atmos.weather.earthquake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeismicCustomDrillTest {
    @Test fun customDrillIsStrongestNearItsEpicentreAndAlwaysATraining() {
        val e = SeismicSimulation.custom(0L, SeismicSimulation.Place.HUALIEN, 6.8)
        val top = e.localIntensityByCounty.maxByOrNull { CwaEarthquakeParser.intensityRank(it.value) }!!
        assertEquals("花蓮縣", top.key)
        assertTrue(top.value, CwaEarthquakeParser.intensityRank(top.value) >= 5)
        assertTrue(e.test); assertEquals("TRAINING_LOCAL_ONLY", e.id)
        val weak = SeismicSimulation.custom(0L, SeismicSimulation.Place.TAINAN, 4.5)
        assertTrue(weak.localIntensityByCounty.values.all { CwaEarthquakeParser.intensityRank(it) <= 4 })
    }
}
