package io.atmos.weather.earthquake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JapanStrongMotionTest {
    @Test fun stationsAndPrefecturesLoad() {
        val ctx = RuntimeEnvironment.getApplication()
        val pts = JapanStrongMotion.points(ctx)
        assertTrue(pts.size > 1400)
        assertEquals(47, JapanStrongMotion.prefectures(ctx).size)
        assertTrue(pts.all { it.lat in 24.0..46.0 && it.lon in 122.0..154.0 && it.x in 0..352 && it.y in 0..400 })
    }
    @Test fun prefectureAtlasLoads() {
        val a = kotlinx.coroutines.runBlocking { JapanPrefectureAtlas.load(RuntimeEnvironment.getApplication()) }
        assertEquals(47, a!!.prefectures.size)
    }
    @Test fun colourScaleTurnsIntoIntensity() {
        assertNull(JapanStrongMotion.position(0x00000000))
        // Deep blue (quiet) sits near the bottom of the scale, red near the top.
        val blue = JapanStrongMotion.intensity(JapanStrongMotion.position(0xFF0000CD.toInt())!!)
        val red = JapanStrongMotion.intensity(JapanStrongMotion.position(0xFFFF0000.toInt())!!)
        assertTrue("blue=$blue red=$red", blue < 0.0 && red > 4.0 && red <= 7.0)
    }
    @Test fun japanDrillCarriesItsOwnEstimate() {
        val d = JapanDrills.scenario(RuntimeEnvironment.getApplication(), 1_000_000L, nankai = true)
        assertEquals("TRAINING_JAPAN", d.id); assertTrue(d.test)
    }
}
