package io.atmos.weather.widgets.game

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The endless road: how many stories there are, that each hangs together, and that everybody on it has a face of their own. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [35]) @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class StoryPlotsTest {
    @Test fun farMoreStoriesThanPromisedAndNoneComesTwice() {
        assertTrue("${Story.plots}", Story.plots >= 15_000); assertTrue(Tales.guests.size >= 80)
        val seen = HashSet<List<Int>>(); for (i in 0 until Story.plots) { val p = Story.plot(5L, i); assertTrue(seen.add(listOf(p.guest, p.wish, p.trouble, p.truth))) }; assertEquals(Story.plots, seen.size)
        // The same person is not met again right away.
        for (i in 1 until 4000) assertNotEquals("$i", Story.plot(9L, i - 1).guest, Story.plot(9L, i).guest)
    }
    @Test fun aStoryIsOneFromBeginningToEnd() {
        val s = StorySave(); s.seed = 77L
        for (arc in 0 until 700) { val p = Story.plot(s.seed, arc); val g = Tales.guests[p.guest]; val w = Tales.wishes[p.wish]; val b = Tales.troubles[p.trouble]; val t = Tales.truths[p.truth]; val at = Story.written.size + arc * 3
            val parts = List(3) { k -> Story.chapter(at + k, s) }; for (k in parts) { assertEquals(p.guest, k.guest); assertTrue(k.lines.size >= 3); assertTrue(k.lines.all { it.text.isNotBlank() }) }
            val one = parts[0].lines.map { it.text }; val two = (parts[1].lines + parts[1].before).map { it.text }; val three = (parts[2].lines + parts[2].before + listOf(parts[2].closing)).map { it.text }
            assertTrue(g.met.text in one && w.told.text in one && b.cause.text in one); assertTrue(g.habit.text in two && w.clue.text in two && t.hint.text in two); assertTrue("$arc", w.found.text in three && t.told.text in three)
            assertEquals(parts[0].chapter.title, w.title); assertEquals(b.beast, parts[2].chapter.boss) } }
    @Test fun everybodyLooksDifferent() {
        assertEquals(Tales.guests.size, Folk.count); val looks = HashSet<String>()
        for (i in 0 until Folk.count) { val g = Folk.of(i)!!; assertTrue("$i", looks.add(Folk.style(i).json().toString() + g.hat + g.glasses + g.hold)); assertEquals(Folk.style(i).json().toString(), Folk.style(i).json().toString()) }
        val all = Tales.guests.flatMap { listOf(it.met, it.habit, it.farewell, it.card) }; assertEquals(Tales.guests.size * 4, all.map { it.text }.toSet().size)
        for (l in all) { assertTrue(l.mien ?: "", l.mien == null || Mien[l.mien!!] != null); assertTrue(l.who in "ngmhb") }
    }
    /** With THINN_FILM=1: every person's face and measures, for the renderer on the desk. */
    @Test fun film() { if (System.getenv("THINN_FILM") == null) return; io.atmos.weather.widgets.BuddyExpression.load(org.robolectric.RuntimeEnvironment.getApplication()); val dir = java.io.File("build/game-sheets/folk").apply { mkdirs() }; val b = android.graphics.Bitmap.createBitmap(1024, 1024, android.graphics.Bitmap.Config.ARGB_8888); val out = StringBuilder()
        for (i in 0 until Folk.count) { val g = Folk.of(i)!!; val d = g.dress; val f = d.form; b.eraseColor(0); io.atmos.weather.widgets.game.three.FaceArt.hero(b, d.heroLook as Look, Mien[Tales.guests[i].met.mien ?: "smile"] ?: Mien["smile"]!!, null, .5f, 0f, 0f, .6f, d.hairInk); val q = java.nio.ByteBuffer.allocate(1024 * 1024 * 4); b.copyPixelsToBuffer(q); java.io.File(dir, "$i.raw").writeBytes(q.array())
            out.append(listOf(g.hat ?: "-", g.glasses ?: "-", g.hold ?: "-", g.size, d.heroTall, d.hero.joinToString(","), listOf(f.bang, f.side, f.rear, f.ears, f.tail).joinToString(","), f.tip, f.tipMix, f.streak, f.shine, f.clay.joinToString(","), d.cape, d.plates).joinToString(" ")).append('\n') }
        java.io.File(dir, "folk.txt").writeText(out.toString())
        for ((n, boy) in listOf("boy" to true, "girl" to false)) { val h = HeroStyle.fresh(boy); b.eraseColor(0); io.atmos.weather.widgets.game.three.FaceArt.hero(b, h.look, Mien["smile"]!!, null, .5f, 0f, 0f, .6f, h.dress().hairInk); val q = java.nio.ByteBuffer.allocate(1024 * 1024 * 4); b.copyPixelsToBuffer(q); java.io.File(dir, "$n.raw").writeBytes(q.array()) } }
}
