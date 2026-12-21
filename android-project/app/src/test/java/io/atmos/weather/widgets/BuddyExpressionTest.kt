package io.atmos.weather.widgets

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import io.atmos.weather.domain.model.WeatherCondition
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** r138/r139: the Q buddy's many moving faces loop without a seam, in the app and the widgets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BuddyExpressionTest {
    @Before fun load() { assertTrue("faces.bin loads", BuddyExpression.load(RuntimeEnvironment.getApplication())) }

    private fun render(kind: WeatherBuddyArt.Kind, face: BuddyFace, t: Float): IntArray {
        val b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.scale(4f, 4f)
        BuddyExpression.draw(c, kind, face, t)
        return IntArray(400 * 400).also { b.getPixels(it, 0, 400, 0, 0, 400, 400) }
    }
    private fun ink(px: IntArray) = px.count { (it ushr 24) > 40 }

    @Test fun thereAreManyFacesAndEveryOneDrawsAndMoves() {
        assertTrue(BuddyFace.entries.size >= 60)
        for (kind in listOf(WeatherBuddyArt.Kind.SUN, WeatherBuddyArt.Kind.MOON, WeatherBuddyArt.Kind.CLOUD))
            for (face in BuddyFace.entries) {
                // r144: nine moments, not eight. Giggling and chattering shake 4 and 8 times a loop, so at
                // every eighth of the loop they are exactly back at rest and looked still to the test,
                // though the widgets (24 frames) and the app (48 steps) show them moving.
                val frames = (0 until 9).map { render(kind, face, it / 9f) }
                assertTrue("$kind $face draws nothing", frames.all { ink(it) > 150 })
                assertTrue("$kind $face does not move", frames.drop(1).any { !it.contentEquals(frames[0]) })
            }
    }

    @Test fun theLoopHasNoSeam() {
        for (face in BuddyFace.entries) {
            val start = render(WeatherBuddyArt.Kind.CLOUD, face, 0f); val end = render(WeatherBuddyArt.Kind.CLOUD, face, 1f)
            assertArrayEquals("$face jumps at the loop", start, end)
            val almost = render(WeatherBuddyArt.Kind.CLOUD, face, .9999f)
            val far = start.indices.count { ((start[it] ushr 24) - (almost[it] ushr 24)).let { d -> d > 120 || d < -120 } }
            assertTrue("$face jumps just before the loop ($far pixels)", far < 60)
        }
    }

    @Test fun theFaceStaysInsideTheWidgetsFaceBox() {
        // The widget shows a face in a 68 x 40 box at (16, eye height - 20) of the 100-unit body.
        for ((kind, eye) in listOf(WeatherBuddyArt.Kind.SUN to 44, WeatherBuddyArt.Kind.MOON to 46, WeatherBuddyArt.Kind.CLOUD to 52))
            for (face in BuddyFace.entries)
                for (t in listOf(0f, .2f, .45f, .7f, .95f)) {
                    val px = render(kind, face, t)
                    for (i in px.indices) if ((px[i] ushr 24) > 40) {
                        val x = (i % 400) / 4f; val y = (i / 400) / 4f
                        assertTrue("$kind $face at $t draws outside ($x,$y)", x in 15f..85f && y in (eye - 21f)..(eye + 21f))
                    }
                }
    }

    @Test fun widgetsHaveTheSameFaces() {
        for (kind in listOf(WeatherBuddyArt.Kind.SUN, WeatherBuddyArt.Kind.MOON, WeatherBuddyArt.Kind.CLOUD, WeatherBuddyArt.Kind.RAIN))
            for (face in BuddyFace.entries) assertEquals(24, BuddyVectorResources.face(kind, face)!!.size)
        assertNull(BuddyVectorResources.face(WeatherBuddyArt.Kind.UNKNOWN, BuddyFace.HAPPY))
    }

    @Test fun everyFaceShowsUpSomewhere() {
        val seen = HashSet<BuddyFace>()
        for (mood in BuddyMood.Face.entries) for (c in WeatherCondition.entries + listOf(null)) for (hour in 0..23) for (day in listOf(true, false))
            BuddyExpression.pool(mood, BuddyMood.Weather(c, 22.0), hour, day).filterNotNullTo(seen)
        for (d in BuddyExpression.Doing.entries) seen += BuddyExpression.reactions(d, 20f) + BuddyExpression.reactions(d, 90f)
        assertEquals(BuddyFace.entries.toSet(), seen)
    }

    @Test fun warningsKeepOnlyFrightenedFaces() {
        val pool = BuddyExpression.pool(BuddyMood.Face.SCARED, BuddyMood.Weather(WeatherCondition.CLEAR, 22.0, quake = true), 12)
        assertEquals(setOf(BuddyFace.SCARED, BuddyFace.SHOCK, BuddyFace.PEEK, BuddyFace.TREMBLE_TEARS), pool.toSet())
    }

    @Test fun theWeatherAndTheHourShowInTheFaces() {
        assertTrue(BuddyFace.RAIN_LOOK in BuddyExpression.pool(BuddyMood.Face.CALM, BuddyMood.Weather(WeatherCondition.RAIN, 22.0), 15))
        assertTrue(BuddyFace.SNOW_CATCH in BuddyExpression.pool(BuddyMood.Face.HAPPY, BuddyMood.Weather(WeatherCondition.SNOW, -2.0), 15))
        assertTrue(BuddyFace.STARGAZE in BuddyExpression.pool(BuddyMood.Face.CALM, BuddyMood.Weather(WeatherCondition.CLEAR, 22.0), 22, day = false))
        assertTrue(BuddyFace.MORNING in BuddyExpression.pool(BuddyMood.Face.HAPPY, BuddyMood.Weather(null, 22.0), 7))
    }

    @Test fun pickChangesFaceWhenItCan() {
        val pool = listOf(BuddyFace.HAPPY, BuddyFace.GRIN)
        for (seed in 0L..40L) assertEquals(BuddyFace.GRIN, BuddyExpression.pick(pool, seed, BuddyFace.HAPPY))
        assertEquals(BuddyFace.HAPPY, BuddyExpression.pick(listOf(BuddyFace.HAPPY), 3L, BuddyFace.HAPPY))
    }
}
