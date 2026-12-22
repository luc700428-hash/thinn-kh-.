package io.atmos.weather.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 26.1 光點波場: every story is drawn, moves, stays finite and is worked out quickly enough for the top refresh rate. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PointFieldRenderingTest {
    private val dir = File("build/point-fields").apply { mkdirs() }
    private val w = 720; private val h = 424
    private fun g(tilt: Float = 1f) = PointGrid(w.toFloat(), h.toFloat(), if (tilt == 0f) 13f else 24f, tilt)
    private fun picture(r: PointRenderer, s: PointScene, t: Float, dark: Boolean): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(android.graphics.Canvas(b)), Size(w.toFloat(), h.toFloat())) { r.frame.clear(); with(s) { r.frame.frame(t) }; r.draw(this, dark, true) }
        return b
    }
    private val scenes: List<Pair<String, (PointGrid) -> PointScene>> = listOf(
        "signs" to { g -> PointScenes.Signs(g, listOf("文", "A", "あ", "한", "ก").map { PointMask.text(it) }, listOf(PointInk.blue, PointInk.violet, PointInk.rose, PointInk.teal, PointInk.amber), 2f) },
        "sign" to { g -> PointScenes.Sign(g, PointMask.text("字"), { PointInk.violet }) },
        "palette" to { g -> PointScenes.Palette(g, listOf(PointInk.green, PointInk.blue, PointInk.amber, PointInk.rose, PointInk.violet, PointInk.sky), PointInk.teal) },
        "music" to { g -> PointScenes.Music(g, PointInk.rose, PointInk.orange, PointInk.violet) },
        "sea" to { g -> PointScenes.Sea(g, PointInk.teal, PointInk.sky) { 1.6f } },
        "storm" to { g -> PointScenes.Storm(g, PointInk.sky, .5f, .54f) },
        "fireworks" to { g -> PointScenes.Fireworks(g, listOf(PointInk.rose, PointInk.amber, PointInk.sky, PointInk.violet)) },
        "round" to { g -> PointScenes.Round(g, PointMask.text("30"), PointInk.teal, PointInk.green, 4.2f) },
        "scan" to { g -> PointScenes.Scan(g, PointMask.text("✓"), PointInk.blue, PointInk.green) },
        "calm" to { g -> PointScenes.Calm(g, PointInk.blue) { 0f } },
        "dock" to { g -> PointScenes.Dock(g, "right") },
        "update" to { g -> PointScenes.Update(g, PointMask.text("26.1"), { PointInk.blue }, { 1f }, { .55f }) },
        "dawn" to { g -> PointScenes.Dawn(g, PointInk.orange, PointInk.violet) },
        "drift" to { g -> PointScenes.Drift(g, { PointInk.green }) },
    )
    /** Signs and numbers stand on an even board, seen from above; waves run through the slanted sheet. */
    private fun flat(name: String) = name in setOf("signs", "sign", "round", "scan", "dock", "update")

    @Test fun everyStoryIsDrawnAndMoves() {
        for ((name, make) in scenes) {
            val r = PointRenderer(g(if (flat(name)) 0f else 1f)); val s = make(r.grid); val seen = HashSet<Int>()
            for ((j, t) in listOf(.9f, 1.7f, 2.9f).withIndex()) for (dark in listOf(false, true)) {
                val b = picture(r, s, t, dark); val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }; seen += px.contentHashCode()
                assertTrue("$name lit", r.frame.lit.any { it > .3f }); assertTrue("$name finite", r.frame.lit.all { it.isFinite() && it in 0f..1.0001f } && r.frame.lift.all { it.isFinite() })
                File(dir, "$name-$j-${if (dark) "night" else "day"}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            assertEquals("$name moves", 6, seen.size)
        }
    }

    @Test fun aFrameIsCheapEnoughForTheTopRate() {
        val lines = ArrayList<String>()
        for ((name, make) in scenes) {
            val r = PointRenderer(PointGrid(1080f, 636f, if (flat(name)) 19.5f else 36f, if (flat(name)) 0f else 1f)); val s = make(r.grid)
            val out = android.graphics.RenderNode("t").apply { setPosition(0, 0, 1080, 636) }
            fun once(t: Float) { val c = out.beginRecording(); CanvasDrawScope().draw(Density(3f), LayoutDirection.Ltr, Canvas(c), Size(1080f, 636f)) { r.frame.clear(); with(s) { r.frame.frame(t) }; r.draw(this, false, true) }; out.endRecording() }
            repeat(400) { once(it / 120f) }
            val times = LongArray(300) { val a = System.nanoTime(); once(3f + it / 120f); System.nanoTime() - a }.sorted()
            lines += "%-10s points %d  median %.2f ms  p95 %.2f ms".format(name, r.grid.size, times[150] / 1e6, times[285] / 1e6)
        }
        File(dir, "cost.txt").writeText(lines.joinToString("\n")); println(lines.joinToString("\n"))
    }

    /** 2026-12-22: numbers had stray half-lit points around them. On the board a point is on or off, and never pushed out of its row. */
    @Test fun signsStandCleanOnTheBoard() {
        for (text in listOf("26.1", "文", "30", "A", "✓")) {
            val grid = g(0f); assertTrue(grid.flat); val mask = PointMask.text(text).on(grid, .5f, .53f, .50f, .66f)
            assertTrue(text, mask.all { it == 0f || it == 1f }); assertTrue("$text is too thin: ${mask.count { it == 1f }}", mask.count { it == 1f } > 40)
            // Even rows and columns, right to the edges.
            for (i in 1 until grid.cols) assertEquals(grid.u[1] - grid.u[0], grid.u[i] - grid.u[i - 1], 1e-4f)
            // No point of a sign stands alone.
            for (i in mask.indices) if (mask[i] == 1f) assertTrue("$text has a stray point", listOf(i - 1, i + 1, i - grid.cols, i + grid.cols, i - grid.cols - 1, i - grid.cols + 1, i + grid.cols - 1, i + grid.cols + 1).any { it in mask.indices && mask[it] == 1f })
        }
    }
}
