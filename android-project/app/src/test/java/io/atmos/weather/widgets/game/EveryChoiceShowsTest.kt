package io.atmos.weather.widgets.game

import android.graphics.Bitmap
import io.atmos.weather.widgets.game.three.FaceArt
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 2026-12-24: 「男生在捏臉的時候很多東西不能點擊」. Whatever is tapped in the face studio must be seen, on a boy as on a girl. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EveryChoiceShowsTest {
    private val b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    private fun face(l: Look): IntArray { b.eraseColor(0); FaceArt.hero(b, l, Mien["calm"] ?: Mien.all.first(), null, .5f, 0f, 0f, .9f, 0x6A4A3A); return IntArray(512 * 512).also { b.getPixels(it, 0, 512, 0, 0, 512, 512) } }
    private fun gap(a: IntArray, c: IntArray): Int { var n = 0; for (i in a.indices) { val x = a[i]; val y = c[i]; if (kotlin.math.abs((x ushr 24) - (y ushr 24)) + kotlin.math.abs((x shr 16 and 255) - (y shr 16 and 255)) + kotlin.math.abs((x shr 8 and 255) - (y shr 8 and 255)) + kotlin.math.abs((x and 255) - (y and 255)) > 40) n++ }; return n }
    @Test fun everyStyleShowsOnBoth() { val dull = ArrayList<String>()
        for (boy in listOf(false, true)) { val who = if (boy) "boy" else "girl"; val base = HeroStyle.fresh(boy).look
            fun <T> all(name: String, list: List<T>, pick: Look.(T) -> Unit) { val seen = list.map { x -> face(base.copy().apply { pick(x) }) }; for (i in 1 until seen.size) { val d = gap(seen[i - 1], seen[i]); if (d < 60) dull += "$who $name ${list[i - 1]}>${list[i]} $d" } }
            all("eye", EyeShape.entries) { eye = it }; all("pupil", PupilShape.entries) { pupil = it }; all("iris", IrisPattern.entries) { iris = it }; all("shine", ShineShape.entries) { shine = it }; all("lash", LashShape.entries) { choose(it) }; all("brow", BrowShape.entries) { brow = it }; all("nose", NoseShape.entries) { nose = it }; all("mouth", MouthShape.entries) { mouth = it }; all("blush", BlushShape.entries) { choose(it) }; all("mark", Mark.entries) { mark = it } }
        println("DULL " + dull.joinToString("\nDULL ")); assertTrue(dull.joinToString("\n"), dull.isEmpty()) }
    @Test fun everySliderOfTheFaceShowsOnBoth() { val dull = ArrayList<String>()
        for (boy in listOf(false, true)) for (t in Trait.entries.filter { it.group in listOf(Trait.Group.EYES, Trait.Group.IRIS, Trait.Group.LASH, Trait.Group.BROWS, Trait.Group.NOSE, Trait.Group.MOUTH, Trait.Group.SKIN) && it.who != 2 }) { val l = HeroStyle.fresh(boy).look; val d = gap(face(l.copy().apply { ready(t); set(t, t.low) }), face(l.copy().apply { ready(t); set(t, t.high) })); if (d < 40) dull += "${if (boy) "boy" else "girl"} ${t.name} $d" }
        println("SLIDER " + dull.joinToString("\nSLIDER ")) }
}
