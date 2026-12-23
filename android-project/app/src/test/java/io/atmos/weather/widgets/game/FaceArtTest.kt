package io.atmos.weather.widgets.game

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import io.atmos.weather.widgets.BuddyExpression
import io.atmos.weather.widgets.game.three.FaceArt
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/** The painted faces are where the heads expect them, and every expression can be told from every other. THINN_FILM=1 keeps them for the workshop. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FaceArtTest {
    private val film = System.getenv("THINN_FILM") != null; private val brown = 0xFF7A3A20.toInt()
    private fun raw(b: Bitmap, n: String) { if (!film) return; val d = java.nio.ByteBuffer.allocate(b.width * b.height * 4); b.copyPixelsToBuffer(d); File("build/game-sheets/faces").mkdirs(); File("build/game-sheets/faces/$n.raw").writeBytes(d.array()) }
    @Test fun facesAreInTheMiddle() { BuddyExpression.load(RuntimeEnvironment.getApplication()); val b = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888); val calm = Mien["calm"]!!
        for ((i, x) in Look.presets.withIndex()) { FaceArt.hero(b, x.second, calm, null, .5f, 0f, 0f, .5f, brown); raw(b, "hero$i"); assertTrue(b.getPixel(4, 4) == 0 && b.getPixel(1020, 1020) == 0); assertTrue(x.first, (300..500).any { b.getPixel(it, 600) ushr 24 == 255 }) }
        for (f in Feeling.entries) { FaceArt.hero(b, Look(), Mien.of(f), null, 1f, 0f, 0f, .3f, brown); raw(b, "feel_${f.name}"); FaceArt.spirit(b, Look(), Mien.of(f), null, null, 1f, 0f, 0f, .3f, .46f); raw(b, "spirit_${f.name}") }
        raw(FaceArt.leaves(), "leaf"); if (film) { val p = FaceArt.paper(); val a = ByteArray(p.remaining()); p.get(a); File("build/game-sheets/faces/paper.raw").writeBytes(a) } }

    private fun face(look: Look, m: Mien, hero: Boolean, size: Int = 320, t: Float = 1.03f): Bitmap { val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Pen().on(c); val k = size / 74f
        if (hero) p.oval(size / 2f, size * .52f, size * .43f, size * .50f, 0xFFFFE2CE.toInt()) else p.oval(size / 2f, size * .52f, size * .46f, size * .46f, 0xFFFFD35A.toInt()); c.save(); c.translate(size / 2f, size * (if (hero) .54f else .47f)); c.scale(k, k); FacePaint.draw(p, look, m, null, hero, t, 0f, 0f, .5f, if (hero) brown else 0xFF53363E.toInt()); c.restore()
        c.save(); c.translate(size / 2f, size * .10f); FacePaint.air(p, m.air, size * .92f, t, 9f); c.restore(); return b }
    private fun sheet(name: String, all: List<Pair<String, Bitmap>>, cols: Int) { if (!film) return; val s = all[0].second.width; val rows = (all.size + cols - 1) / cols; val out = Bitmap.createBitmap(cols * s, rows * (s + 34), Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF8FB4C8.toInt()) }; val c = Canvas(out); val w = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26f; textAlign = Paint.Align.CENTER; color = -1 }
        all.forEachIndexed { i, (n, b) -> val x = i % cols * s; val y = i / cols * (s + 34); c.drawBitmap(b, x.toFloat(), y.toFloat(), null); c.drawText(n, x + s / 2f, y + s + 24f, w) }; File("build/game-sheets/faces").mkdirs(); File("build/game-sheets/faces/$name.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) } }

    /** 2026-12-23: 「我要超過100種表情」 – more than a hundred, each to be told from every other on both faces. */
    @Test fun moreThanAHundredExpressionsAndNoTwoAlike() { val all = Mien.all; assertTrue("only ${all.size}", all.size >= 120); assertEquals(all.size, all.map { it.key }.toSet().size); assertEquals(all.size, all.map { it.label }.toSet().size)
        for (hero in listOf(true, false)) { val faces = all.map { it.label to face(Look(), it, hero) }; sheet(if (hero) "miens_hero" else "miens_mate", faces, 12)
            val n = 40; val small = faces.map { (_, b) -> val s = Bitmap.createScaledBitmap(b, n, n, true); IntArray(n * n).also { s.getPixels(it, 0, n, 0, 0, n, n) } }; var worst = 1e9; var who = ""
            for (i in all.indices) for (j in 0 until i) { var d = 0L; for (k in 0 until n * n) { val a = small[i][k]; val b = small[j][k]; d += abs((a shr 16 and 255) - (b shr 16 and 255)) + abs((a shr 8 and 255) - (b shr 8 and 255)) + abs((a and 255) - (b and 255)) + abs((a ushr 24) - (b ushr 24)) }; val q = d.toDouble() / (n * n); if (q < worst) { worst = q; who = all[i].key + "/" + all[j].key } }
            println("nearest expressions (${if (hero) "traveller" else "companion"}): $who %.2f".format(worst)); assertTrue("$who look alike: $worst", worst > 1.1) } }

    /** Every shape and every slider changes the picture, on both faces where it belongs to both; and a face survives being saved. */
    @Test fun everySettingOfTheFaceShows() { val calm = Mien["calm"]!!
        fun same(a: Bitmap, b: Bitmap) = a.sameAs(b)
        fun full(): Look = Look().apply { set(Trait.SHADOW, .5f); set(Trait.LASHES, .7f); set(Trait.LASH_LOW, .4f); set(Trait.LIP_RICH, .6f); set(Trait.LIP_FULL, .3f); set(Trait.LIP_GLOSS, .4f); set(Trait.FOLD, .8f); set(Trait.IRIS_TWO, 40f); set(Trait.BROW_THICK, .5f); set(Trait.BROW_HUE, 30f); mark = Mark.STAR; mark2 = Mark.MOON; nose = NoseShape.LINE }
        val flat = Trait.entries.filter { it.group != Trait.Group.HEAD && it.group != Trait.Group.HAIR && it.group != Trait.Group.BODY && it.who == 0 }; val base = face(full(), calm, true, 256)
        for (t in flat) { val now = full()[t]; val l = full().apply { set(t, if (now > (t.low + t.high) / 2f) t.low + (now - t.low) * .3f else t.low + (t.high - t.low) * .85f) }; assertFalse("${t.name} changes nothing", same(base, face(l, calm, true, 256))); assertEquals(l[t], Look.from(JSONObject(l.json().toString()))[t], .001f) }
        fun <T> shapes(name: String, all: List<T>, label: (T) -> String, set: Look.(T) -> Unit) { val out = all.map { x -> label(x) to face(full().apply { set(x) }, calm, true) }; for (i in out.indices) for (j in 0 until i) assertFalse("$name ${out[i].first} = ${out[j].first}", same(out[i].second, out[j].second)); sheet("shape_$name", out + all.map { x -> label(x) to face(full().apply { set(x) }, calm, false) }, all.size.coerceAtMost(12)) }
        shapes("eye", EyeShape.entries, { it.label }) { eye = it }; shapes("pupil", PupilShape.entries, { it.label }) { pupil = it; set(Trait.PUPIL, .6f) }; shapes("iris", IrisPattern.entries, { it.label }) { iris = it; set(Trait.PATTERN, 1f) }; shapes("shine", ShineShape.entries, { it.label }) { shine = it }; shapes("lash", LashShape.entries, { it.label }) { lash = it; set(Trait.LASHES, .9f) }; shapes("brow", BrowShape.entries, { it.label }) { brow = it }; shapes("nose", NoseShape.entries, { it.label }) { nose = it }; shapes("mouth", MouthShape.entries, { it.label }) { mouth = it }; shapes("blush", BlushShape.entries, { it.label }) { blush = it; set(Trait.BLUSH, .9f) }; shapes("mark", Mark.entries, { it.label }) { mark = it; mark2 = Mark.NONE; mirror = true }
        // One side by itself, and back again.
        val odd = Look().apply { left(Trait.EYE_SIZE, 1.3f); left(Trait.IRIS_HUE, 20f) }; assertTrue(odd.uneven); assertFalse(same(face(Look(), calm, true, 256), face(odd, calm, true, 256))); val back = odd.copy(); assertEquals(1.3f, back.at(Trait.EYE_SIZE, 1), .001f); assertEquals(1f, back.at(Trait.EYE_SIZE, -1), .001f)
        sheet("presets", Look.presets.map { it.first to face(it.second, calm, true) } + Look.presets.map { it.first to face(it.second, calm, false) }, Look.presets.size); val r = kotlin.random.Random(5); sheet("random", List(24) { "$it" to face(Look.random(r), Mien["smile"]!!, it % 2 == 0) }, 8) }

    /** From one expression to the next nothing jumps: numbers glide, and what cannot glide changes behind a blink. */
    @Test fun expressionsFlowIntoEachOther() { val f = MienFlow(); val from = Mien["calm"]!!; val to = Mien["laugh"]!!; f.set(from); var last = f.gape; var hidden = false; repeat(120) { val was = f.now; f.update(to, 1 / 60f); if (was !== f.now) { assertTrue("changed in the open: ${f.blink}", f.blink > .6f); hidden = true }; assertTrue("jump", abs(f.gape - last) < .25f); last = f.gape }; assertTrue(hidden && f.now === to && f.blink == 0f); assertEquals(to.gape, f.gape, .02f); assertEquals(to.tilt, f.tilt, .3f) }
}
