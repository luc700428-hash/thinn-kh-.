package io.atmos.weather.satellite

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Paint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import io.atmos.weather.radar.RadarFlowGrid
import io.atmos.weather.radar.RadarMotionField
import io.atmos.weather.radar.RadarPlayback
import kotlin.math.roundToInt

/**
 * r132: the change between two satellite observations is computed, not faded.
 * Both observations are drawn once for the view on screen ([a], [b]), the cloud motion between
 * them is measured by the same dense optical flow as the radar (RadarMotionField: whole-picture
 * motion first, then coarse-to-fine block matching every 8 samples, smoothed), and every display
 * frame in between moves the earlier picture forward and the later one back along that motion.
 * The two are mixed only in the middle of the step, so most of the time one clean picture moves.
 * [lon], [lat] and [scale] are the view they were drawn for; a moved view places them again.
 */
internal class SatelliteFlow(val a: ImageBitmap, val b: ImageBitmap, val forward: RadarFlowGrid, val backward: RadarFlowGrid,
                             val lon: Double, val lat: Double, val scale: Double, val key: Any)

internal object SatelliteMotion {
    /** Samples across the view used to measure motion (about 6 screen pixels each). */
    const val SAMPLE_WIDTH = 192

    /** Brightness of a picture on a [w]×[h] grid (0 = dark, 1 = white): cold cloud tops are bright. */
    internal fun field(bitmap: Bitmap, w: Int, h: Int): RadarMotionField.Field {
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()
        return RadarMotionField.Field(w, h, FloatArray(w * h) { i -> luminance(px[i]) })
    }

    internal fun luminance(c: Int): Float =
        (.2126f * ((c ushr 16) and 255) + .7152f * ((c ushr 8) and 255) + .0722f * (c and 255)) / 255f

    /** Sample height for a picture [width]×[height]: a whole number of flow cells. */
    internal fun sampleHeight(width: Int, height: Int): Int {
        val step = RadarMotionField.STEP
        return ((SAMPLE_WIDTH.toDouble() * height / width.coerceAtLeast(1) / step).roundToInt().coerceAtLeast(2)) * step
    }

    /** Vectors (in sample units) every STEP samples turned into a mesh over a [width]×[height] picture. */
    internal fun grid(dx: FloatArray, dy: FloatArray, sw: Int, sh: Int, width: Int, height: Int): RadarFlowGrid {
        val step = RadarMotionField.STEP
        val columns = sw / step; val rows = sh / step
        val kx = width.toFloat() / sw; val ky = height.toFloat() / sh
        val vx = FloatArray((columns + 1) * (rows + 1)); val vy = FloatArray(vx.size)
        for (y in 0..rows) for (x in 0..columns) {
            val i = y * (columns + 1) + x
            vx[i] = dx[i] * kx; vy[i] = dy[i] * ky
        }
        return RadarFlowGrid(columns, rows, vx, vy)
    }

    /** Forward (a → b) and backward (b → a) motion of two pictures of the same view. */
    fun estimate(a: Bitmap, b: Bitmap, checkActive: () -> Unit = {}): Pair<RadarFlowGrid, RadarFlowGrid> {
        val sw = SAMPLE_WIDTH; val sh = sampleHeight(a.width, a.height)
        val fa = field(a, sw, sh); val fb = field(b, sw, sh)
        checkActive()
        val (fx, fy) = RadarMotionField.dense(fa, fb, checkActive)
        checkActive()
        // 26.1: one motion for both pictures (see RadarMotionField.inverse), so clouds never show twice.
        val step = RadarMotionField.STEP
        val (bx, by) = RadarMotionField.inverse(fx, fy, sw / step + 1, sh / step + 1, step)
        return grid(fx, fy, sw, sh, a.width, a.height) to grid(bx, by, sw, sh, b.width, b.height)
    }
}

/** Draws a [SatelliteFlow] at a fraction of the step; no allocation on the display frame. */
internal class SatelliteFlowPainter {
    private val layer = Paint()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var vertices = FloatArray(0)

    fun draw(scope: DrawScope, place: (Double, Double, Double) -> Triple<Float, Float, Float>, flow: SatelliteFlow, fraction: Float) {
        val canvas = scope.drawContext.canvas.nativeCanvas
        val f = fraction.coerceIn(0f, 1f)
        val (x, y, k) = place(flow.lon, flow.lat, flow.scale)
        val checkpoint = canvas.saveLayer(0f, 0f, scope.size.width, scope.size.height, layer)
        try {
            canvas.translate(x, y); canvas.scale(k, k)
            val blend = RadarPlayback.blend(f, true)
            paint(canvas, flow.a, flow.forward, f, 1f - blend, false)
            paint(canvas, flow.b, flow.backward, 1f - f, blend, true)
        } finally { canvas.restoreToCount(checkpoint) }
    }

    private fun paint(canvas: android.graphics.Canvas, image: ImageBitmap, grid: RadarFlowGrid, progress: Float, alpha: Float, add: Boolean) {
        if (alpha <= 0f) return
        ink.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        ink.blendMode = if (add) BlendMode.PLUS else BlendMode.SRC_OVER
        val bitmap = image.asAndroidBitmap()
        if (progress <= 0f) { canvas.drawBitmap(bitmap, 0f, 0f, ink); return }
        val need = (grid.columns + 1) * (grid.rows + 1) * 2
        if (vertices.size != need) vertices = FloatArray(need)
        val w = image.width.toFloat(); val h = image.height.toFloat()
        for (j in 0..grid.rows) for (i in 0..grid.columns) {
            val n = j * (grid.columns + 1) + i
            // The picture's edges slide along themselves only, so no gap opens at the screen edge.
            vertices[n * 2] = if (i == 0) 0f else if (i == grid.columns) w else (i * w / grid.columns + grid.dx[n] * progress).coerceIn(0f, w)
            vertices[n * 2 + 1] = if (j == 0) 0f else if (j == grid.rows) h else (j * h / grid.rows + grid.dy[n] * progress).coerceIn(0f, h)
        }
        canvas.drawBitmapMesh(bitmap, grid.columns, grid.rows, vertices, 0, null, 0, ink)
    }
}
