package io.atmos.weather.widgets.game

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import io.atmos.weather.widgets.BuddyExpression
import io.atmos.weather.widgets.BuddyFace
import io.atmos.weather.widgets.WeatherBuddyArt.Kind
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The game's drawings as contact sheets (build/game-sheets), and that every item and action really draws something. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BuddyArtSheetTest {
    private val dir = File("build/game-sheets").apply { mkdirs() }
    private fun sheet(name: String, cols: Int, rows: Int, cell: Int, ground: Int = 0xFF8FC6EE.toInt(), draw: (Pen, Int) -> Unit) {
        val b = Bitmap.createBitmap(cols * cell, rows * cell, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(ground); val pen = Pen().on(c)
        for (i in 0 until cols * rows) { c.save(); c.translate((i % cols) * cell.toFloat(), (i / cols) * cell.toFloat()); draw(pen, i); c.restore() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }; b.recycle()
    }
    private fun ink(draw: (Pen) -> Unit): Int { val b = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888); val c = Canvas(b); draw(Pen().on(c)); val px = IntArray(40000); b.getPixels(px, 0, 200, 0, 0, 200, 200); b.recycle(); return px.count { it ushr 24 > 20 } }

    @Test fun everyActionAndEveryItemDraws() {
        assertTrue(BuddyExpression.load(RuntimeEnvironment.getApplication()))
        for (slot in Slot.entries.filter { it != Slot.SCENE }) {
            val list = BuddyItems.all.filter { it.slot == slot }
            sheet("items_${slot.name.lowercase()}", 6, (list.size + 5) / 6, 190) { pen, i -> list.getOrNull(i)?.let { item ->
                val p = Puppet(if (i % 2 == 0) Kind.SUN else Kind.CLOUD); p.worn[slot] = item.id; p.wearFace(BuddyFace.HAPPY); repeat(60) { p.update(1 / 60f) }; p.draw(pen, 95f, 172f, 125f) } }
            for (item in list) assertTrue("${item.id} draws nothing", ink { pen -> pen.with(100f, 100f) { when (slot) { Slot.HAT -> Wardrobe.hat(this, item.id, 1f, 0f); Slot.GLASSES -> Wardrobe.glasses(this, item.id, 1f); Slot.NECK -> if (item.id == "cape") Wardrobe.cape(this, 1f, 0f, Form.of(Kind.SUN)) else pen.with(-50f, -60f) { Wardrobe.neck(this, item.id, Form.of(Kind.SUN), 0f) }; Slot.HAND -> Wardrobe.held(this, item.id, 1f, 0f); else -> { pen.with(-50f, -50f) { Wardrobe.aura(this, item.id, 1.3f, true); Wardrobe.aura(this, item.id, 1.3f, false) } } } } } > 60)
        }
        val acts = Act.entries
        sheet("acts", 8, acts.size, 150) { pen, i -> val a = acts[i / 8]; val len = if (a.length > 0f) a.length else 1.2f; val p = Puppet(if (i / 8 % 3 == 2) Kind.RAIN else if (i / 8 % 3 == 1) Kind.CLOUD else Kind.SUN); p.worn[Slot.HAT] = "beanie_red"; p.worn[Slot.NECK] = "cape"; p.wearFace(BuddyFace.GRIN); p.play(a); var t = 0f; val to = len * (i % 8) / 8f; while (t < to) { p.update(1 / 120f); t += 1 / 120f }; p.draw(pen, 75f, 132f, 88f) }
        sheet("kinds", 4, 2, 260) { pen, i -> val p = Puppet(Kind.entries[i % 7]); p.worn[Slot.HAT] = "crown"; p.worn[Slot.GLASSES] = "round"; p.worn[Slot.NECK] = "scarf_red"; p.worn[Slot.HAND] = "wand"; p.wearFace(BuddyFace.entries[i * 7]); repeat(30) { p.update(1 / 60f) }; p.draw(pen, 130f, 236f, 200f) }
    }
}
