package io.atmos.weather.festival

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A few moments of the New Year show, drawn straight from the scene (the overlay itself never animates in tests). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FireworksRenderingTest {
    @Test fun showFrames() {
        val w = 540; val h = 1170
        val scene = FestivalScene(2f, false)
        val shells = Fireworks.show(20270101L, FestivalCalendar.SHOW_SECONDS)
        val out = File("build/festival").apply { mkdirs() }
        for (s in listOf(6.4f, 40f, FestivalCalendar.SHOW_SECONDS - 12f)) {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp.asImageBitmap())
            CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
                drawRect(Color(0xFF0B1022))
                with(scene) { fireworks(shells, s) }
            }
            var lit = 0
            for (y in 0 until h step 6) for (x in 0 until w step 6) { val p = bmp.getPixel(x, y); if (((p shr 16) and 255) + ((p shr 8) and 255) + (p and 255) > 250) lit++ }
            assertTrue("second $s has fireworks", lit > 20)
            File(out, "fireworks-${s.toInt()}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
    }
}
