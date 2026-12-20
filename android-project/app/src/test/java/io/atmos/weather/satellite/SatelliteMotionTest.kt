package io.atmos.weather.satellite

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** r132: satellite observations are moved by optical flow, not faded into each other. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SatelliteMotionTest {
    private val w = 384; private val h = 768
    /** A grey sea with a white cloud mass [shift] pixels to the right. */
    private fun picture(shift: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        val c = android.graphics.Canvas(this)
        c.drawColor(0xff303a44.toInt())
        c.drawCircle(120f + shift, 380f, 70f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xfff2f4f6.toInt() })
        c.drawCircle(160f + shift, 420f, 50f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xffd8dde2.toInt() })
    }

    @Test fun theCloudMotionBetweenTwoObservationsIsMeasured() {
        val (forward, backward) = SatelliteMotion.estimate(picture(0), picture(48))
        // Vectors at the cloud point right by about 48 pixels; backward ones point back.
        fun at(g: io.atmos.weather.radar.RadarFlowGrid, x: Float, y: Float): Pair<Float, Float> {
            val i = (y / h * g.rows).toInt(); val j = (x / w * g.columns).toInt(); val n = i * (g.columns + 1) + j
            return g.dx[n] to g.dy[n]
        }
        val (fx, fy) = at(forward, 120f, 380f)
        assertEquals(48f, fx, 14f); assertEquals(0f, fy, 8f)
        val (bx, _) = at(backward, 168f, 380f)
        assertEquals(-48f, bx, 14f)
    }

    @Test fun halfwayTheCloudIsOneSolidPictureHalfwayAcrossNotTwoFadedOnes() {
        val a = picture(0); val b = picture(48)
        val (forward, backward) = SatelliteMotion.estimate(a, b)
        val flow = SatelliteFlow(a.asImageBitmap(), b.asImageBitmap(), forward, backward, 121.0, 24.0, 1.0, Unit)
        val out = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(w.toFloat(), h.toFloat())) {
            SatelliteFlowPainter().draw(this, { _, _, _ -> Triple(0f, 0f, 1f) }, flow, .5f)
        }
        val bmp = out.asAndroidBitmap()
        fun bright(x: Int) = android.graphics.Color.red(bmp.getPixel(x, 380))
        // The left edge of the cloud has moved about 24 px: at x=60 (old edge area) it is sea now…
        assertTrue("old cloud edge left behind as a ghost: ${bright(56)}", bright(56) < 120)
        // …and inside the moved cloud it is solid white, not a half-transparent mix.
        assertTrue("cloud centre was dimmed: ${bright(144)}", bright(144) > 220)
    }

    @Test fun samplingKeepsWholeFlowCellsAndBrightCloudsWeighMost() {
        assertEquals(0, SatelliteMotion.sampleHeight(1080, 2400) % io.atmos.weather.radar.RadarMotionField.STEP)
        assertTrue(SatelliteMotion.luminance(0xfff2f4f6.toInt()) > SatelliteMotion.luminance(0xff303a44.toInt()))
    }
}
