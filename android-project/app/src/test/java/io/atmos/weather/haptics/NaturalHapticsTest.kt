package io.atmos.weather.haptics

import android.app.Application
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 26.1: the living scenes and the music alarm keep picture, sound and motor on the same milliseconds. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NaturalHapticsTest {
    private val dir = File("build/natural-haptics").apply { mkdirs() }
    private val arts = HashMap<NaturalScene, NaturalArt>()
    private fun picture(s: NaturalScene, t: Float, idle: Float, dark: Float, w: Int = 480, h: Int = 600): ImageBitmap {
        val out = ImageBitmap(w, h); val art = arts.getOrPut(s) { NaturalArt(RuntimeEnvironment.getApplication(), s) }
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(out), Size(w.toFloat(), h.toFloat())) { art.draw(this, t, idle, dark, NaturalTouch()) }
        return out
    }

    @Test fun everySceneHasACrispScoreInsideItsPicture() {
        for (s in NaturalScene.entries) {
            val score = s.score
            assertTrue("${s.name}: ${score.size}", score.size >= 6)
            for (c in score) assertTrue("${s.name} $c", c.atMs >= 0 && c.atMs < s.seconds * 1000 && c.scale in .05f..1f)
            assertEquals(score.sortedBy { it.atMs }, score)
        }
        // The ball: every landing sooner after the last one, and on the floor as it is felt.
        val b = NaturalScores.BOUNCES; val gaps = b.zipWithNext { x, y -> y - x }
        assertTrue(gaps.zipWithNext { x, y -> y < x }.all { it })
        for (t in b) assertEquals(0f, NaturalScores.ball(t + 1e-4f).first, .01f)
        // The knob: one cue pair for each detent it fell into, and it comes to rest in one.
        assertEquals(26, NaturalScene.DIAL.score.size / 2); assertEquals(26, NaturalScores.detent(NaturalScores.dialTurn(4.6f)))
        // The switch is against its stop as it is heard; the ball is back in the air when its scene ends.
        assertTrue(NaturalScores.slid(NaturalScores.KNOCK_MS / 1000f) >= .97f); assertEquals(1f, NaturalScores.ball(4.6f).first, 1e-3f)
    }

    @Test fun pausesLeaveRoomForThePrimitivesThemselves() {
        val cues = listOf(100, 500, 520, 1200).map { HapticSignatures.Cue(it, 1, 1f) }
        val beats = HapticSignatures.beats(cues) { 300L }
        // 100 → 400; 500 → 800; the one due at 520 follows at once (800 → 1100); then 1200 is on time again.
        assertEquals(listOf(100, 100, 0, 100), beats.map { it.delayMs })
    }

    @Test fun everyBundledAlarmHasItsBeatsAndTheVibrationFollowsThem() {
        val ctx = RuntimeEnvironment.getApplication()
        val tunes = io.atmos.weather.R.raw::class.java.fields.filter { it.name.startsWith("thinn_alarm_") || it.name.startsWith("thinn_ring_") }
        assertTrue(tunes.size >= 80)
        for (f in tunes) {
            val score = BeatScore.of(ctx, f.getInt(null)); assertNotNull(f.name, score); score!!
            assertTrue(f.name, score.at.size >= 8 && score.at.last() < score.lengthMs)
            for (from in listOf(0, score.lengthMs / 2, score.lengthMs - 1500)) {
                val (timings, amplitudes) = MusicHaptics.window(score, from, MusicHaptics.WINDOW_MS, strong = true)
                assertEquals(timings.size, amplitudes.size); assertTrue(timings.all { it >= 0 } && amplitudes.all { it in 0..255 })
                // Every beat of the tune starts a pulse to the millisecond, across the loop's seam too.
                var at = 0L; val starts = ArrayList<Long>(); timings.forEachIndexed { i, ms -> if (amplitudes[i] > 0) starts += at; at += ms }
                val beats = (0..2).flatMap { lap -> score.at.map { lap * score.lengthMs + it - from } }.filter { it in 0 until MusicHaptics.WINDOW_MS }
                assertTrue("${f.name}@$from", beats.all { b -> starts.any { kotlin.math.abs(it - b) <= 1 } })
                assertTrue("${f.name} never quiet for long", (listOf(0L) + starts + MusicHaptics.WINDOW_MS.toLong()).zipWithNext { x, y -> y - x }.max() <= 1000)
            }
        }
        assertNull(BeatScore.of(ctx, io.atmos.weather.R.raw.light_rain))
    }

    /** The scenes are real shaders: each must compile as the phone compiles it, not fall back quietly. */
    @Test fun everySceneCompiles() {
        val a = RuntimeEnvironment.getApplication().assets; fun text(n: String) = a.open("haptics/scenes/$n.agsl").bufferedReader().use { it.readText() }
        for (s in NaturalScene.entries) android.graphics.RuntimeShader(text("common") + text(s.file)).setFloatUniform("size", 10f, 10f)
    }

    /** Without a shader (Android 12) each scene still has its own picture by day and by night, and answers its beats. */
    @Test fun picturesAnswerTheirBeats() {
        fun print(s: NaturalScene, t: Float, dark: Float) = IntArray(480 * 600).also { picture(s, t, 9f, dark).asAndroidBitmap().getPixels(it, 0, 480, 0, 0, 480, 600) }
        for (s in NaturalScene.entries) {
            val strongest = s.score.maxBy { it.scale }.atMs / 1000f; val day = print(s, -1f, 0f)
            assertTrue("${s.name} draws something", day.distinct().size > 60)
            assertFalse("${s.name} by night", day.contentEquals(print(s, -1f, 1f))); assertFalse("${s.name} moves", day.contentEquals(print(s, strongest + .02f, 0f)))
        }
    }

    /** Every frame's numbers and the score, for the film of the design review (tools read these). */
    @Test fun numbersOfEveryFrame() {
        for (s in NaturalScene.entries) {
            val touch = NaturalTouch(); val out = StringBuilder()
            for (i in 0 until ((s.seconds + .8f) * 60).toInt()) {
                val t = i / 60f - .4f; val row = ArrayList<String>()
                val sink = object : NaturalSink {
                    private fun put(n: String, vararg v: Float) { assertTrue("${s.name} $n $t", v.all { it.isFinite() }); row += "$n=" + v.joinToString(",") }
                    override fun set(name: String, a: Float) = put(name, a)
                    override fun set(name: String, a: Float, b: Float) = put(name, a, b)
                    override fun set(name: String, a: Float, b: Float, c: Float) = put(name, a, b, c)
                    override fun set(name: String, a: Float, b: Float, c: Float, d: Float) = put(name, a, b, c, d)
                }
                NaturalMotion.frame(s, if (t < 0f || t >= s.seconds) -1f else t, 9f + t, touch.apply { if (t >= s.seconds && s == NaturalScene.DIAL) turn = NaturalScores.dialTurn(9f) }, sink)
                out.append(9f + t).append(';').append(row.joinToString(";")).append('\n')
            }
            File(dir, "${s.file}.frames").writeText(out.toString()); File(dir, "${s.file}.score").writeText(s.score.joinToString("\n") { "${it.atMs},${it.primitive},${it.scale}" })
        }
    }
}
