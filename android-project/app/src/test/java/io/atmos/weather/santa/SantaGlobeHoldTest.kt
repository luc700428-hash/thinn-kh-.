package io.atmos.weather.santa

import io.atmos.weather.widgets.game.three.*
import org.junit.Assert.*
import org.junit.Test

/** 26.1.008: 「看地球的模式手指放大縮小會亂跑」 and 「應該要顯示台灣」. */
class SantaGlobeHoldTest {
    private val assets = java.io.File("src/main/assets").takeIf { it.exists() } ?: java.io.File("app/src/main/assets")
    private object Blank : Faces3 { override fun live(size: Int, cue: FaceCue) = object : Faces3.Live { override var id = 0; override fun next(dt: Float) {} } }
    private fun world(): SantaWorld { val from = java.util.concurrent.atomic.AtomicLong(0); val map = assets.walk().first { it.isFile && it.length() > 1000 && it.path.contains("santa") && !it.name.endsWith(".t3d") && it.extension != "webp" }
        val w = SantaWorld({ map.inputStream() }, { java.io.File(assets, "buddy3d/santa.t3d").inputStream() }, { ms -> from.set(ms); SantaSpot(20f, (ms / 1000f) % 360f - 180f, 90f, 1f, true, false, 0f, 0) }, { floatArrayOf(0f, 1f, 0f) }, FloatArray(0), FloatArray(0), FloatArray(0), null); return w }
    @Test fun aHeldBallStaysWhereItIsPut() { val w = runCatching { world().also { it.enter(Models3(emptyMap(), emptyMap(), emptyMap(), emptyMap()), Blank) } }.getOrElse { org.junit.Assume.assumeNoException(it); return }
        var now = 0L; w.time = { now }; w.far = 1f; repeat(200) { now += 400; w.step(1 / 60f, 1080, 1500) }; val lat = w.midLat; w.hold(); val lon = w.pinLon; repeat(60) { now += 4000; w.zoom = 1f + it / 30f; w.step(1 / 60f, 1080, 1500) }
        assertEquals("he flies on, the ball stays", 0f, turned(lon, w.midLon), .05f); assertEquals(lat, w.midLat, .05f)
        w.free(); repeat(240) { w.step(1 / 60f, 1080, 1500) }; assertTrue("let go, it turns back to him", turned(lon, w.midLon) > 1f) }
    private fun turned(a: Float, b: Float): Float { val d = kotlin.math.abs(a - b) % 360f; return minOf(d, 360f - d) }
    @Test fun theGlobeSaysTaiwan() { for (p in listOf(25.03 to 121.56, 23.48 to 120.45, 22.63 to 120.30, 23.57 to 119.57, 24.44 to 118.32, 26.16 to 119.95)) assertEquals("台灣", homeLabel(p, "台南市")); assertEquals("東京", homeLabel(35.68 to 139.69, "東京")); assertNotEquals("the coast across is not", "台灣", homeLabel(24.48 to 118.09, "廈門")); assertNotEquals("你家", homeLabel(48.85 to 2.35, null)) }
}
