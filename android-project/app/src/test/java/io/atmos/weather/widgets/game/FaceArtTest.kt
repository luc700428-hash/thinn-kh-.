package io.atmos.weather.widgets.game

import android.app.Application
import android.graphics.Bitmap
import io.atmos.weather.widgets.BuddyExpression
import io.atmos.weather.widgets.game.three.FaceArt
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The painted faces are where the heads expect them. THINN_FILM=1 keeps them for the workshop. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FaceArtTest {
    private fun raw(b: Bitmap, n: String) { if (System.getenv("THINN_FILM") == null) return; val d = java.nio.ByteBuffer.allocate(b.width * b.height * 4); b.copyPixelsToBuffer(d); File("build/game-sheets/faces").mkdirs(); File("build/game-sheets/faces/$n.raw").writeBytes(d.array()); File("build/game-sheets/faces/$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    @Test fun facesAreInTheMiddle() { BuddyExpression.load(RuntimeEnvironment.getApplication()); val b = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
        for ((i, x) in Look.presets.withIndex()) { FaceArt.hero(b, x.second, Feeling.CALM, .5f, 0f, 0f, .5f, 0xFF7A3A20.toInt()); raw(b, "hero$i"); assertTrue(b.getPixel(4, 4) == 0 && b.getPixel(1020, 1020) == 0); assertTrue((300..500).any { b.getPixel(it, 585) ushr 24 == 255 }) }
        for (f in Feeling.entries) { FaceArt.hero(b, Look(), f, 1f, 0f, 0f, .3f, 0xFF7A3A20.toInt()); raw(b, "feel_${f.name}"); FaceArt.spirit(b, Look(), f, null, 1f, 0f, 0f, .3f, .46f); raw(b, "spirit_${f.name}") }
        raw(FaceArt.leaves(), "leaf"); if (System.getenv("THINN_FILM") != null) { val p = FaceArt.paper(); val a = ByteArray(p.remaining()); p.get(a); File("build/game-sheets/faces/paper.raw").writeBytes(a) } }
}
