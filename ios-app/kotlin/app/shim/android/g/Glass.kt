package android.compat
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import org.jetbrains.skia.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader

/**
 * What lies behind glass, painted once a frame for every piece of glass over it. Android's own renderer keeps such a
 * layer as a picture; here each piece had the whole page drawn for it once more, only to blur it. The page is painted a
 * single time, at a third of its size: it is blurred next, and nobody can tell.
 */
class GlassScene(private val layer: GraphicsLayer) : Drawable() {
    private var made = 0L; private var shader: Shader? = null; private val scope = CanvasDrawScope(); private val paint = Paint()
    override fun onGetBounds() = layer.size.let { Rect.makeWH(it.width.toFloat(), it.height.toFloat()) }
    override fun onDraw(canvas: Canvas?) {
        val c = canvas ?: return; if (layer.isReleased) return; val w = layer.size.width; val h = layer.size.height; if (w < 1 || h < 1) return
        val now = java.lang.System.nanoTime(); if (shader == null || now - made > 4_000_000L) { made = now; paint(w, h) }
        c.drawRect(Rect.makeWH(w.toFloat(), h.toFloat()), paint)
    }
    private fun paint(w: Int, h: Int) {
        val tile = Rect.makeWH(kotlin.math.ceil(w * PART), kotlin.math.ceil(h * PART)); val r = PictureRecorder(); val c = r.beginRecording(tile); c.scale(PART, PART)
        scope.draw(Density(1f), LayoutDirection.Ltr, c.asComposeCanvas(), androidx.compose.ui.geometry.Size(w.toFloat(), h.toFloat())) { drawLayer(layer) }
        val p = r.finishRecordingAsPicture(); val s = p.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, FilterMode.LINEAR, null, null)
        val whole = smaller.makeShader(part, arrayOf(s), null); paint.shader = whole; shader?.close(); shader = whole; s.close(); p.close(); r.close()
    }
    companion object {
        private const val PART = 1f / 3
        private val smaller by lazy { RuntimeEffect.makeForShader("uniform shader page; uniform float part; half4 main(float2 p) { return page.eval(p * part); }") }
        private val part by lazy { val b = PART.toRawBits(); Data.makeFromBytes(byteArrayOf(b.toByte(), (b shr 8).toByte(), (b shr 16).toByte(), (b shr 24).toByte())) }
    }
}
object GlassScenes { fun DrawScope.draw(s: GlassScene) { androidx.compose.ui.graphics.nativeCanvasOf(drawContext.canvas).drawDrawable(s) } }

/**
 * A heavy picture, a map say, painted once and then only shown. While what it shows is on the move (a page opening, a
 * sheet pulled) the chip paints its lines as they are; when it has come to rest the picture is made.
 */
@Composable fun Modifier.rasterKept(live: Boolean, draw: DrawScope.() -> Unit): Modifier {
    val kept = remember { Kept() }; val scope = rememberCoroutineScope(); DisposableEffect(kept) { onDispose { kept.image = null } }
    return drawWithCache {
        kept.rest.intValue; val w = size.width.toInt(); val h = size.height.toInt(); val now = java.lang.System.nanoTime()
        if (live || w < 1 || h < 1) return@drawWithCache onDrawBehind { draw() }
        if (!kept.calm && now - kept.last < 250_000_000L) {
            kept.last = now; kept.job?.cancel(); kept.job = scope.launch { delay(170); kept.calm = true; kept.rest.intValue++ }
            return@drawWithCache onDrawBehind { draw() }
        }
        kept.calm = false; kept.last = now
        val s = Surface.makeRasterN32Premul(w, h); CanvasDrawScope().draw(this, layoutDirection, s.canvas.asComposeCanvas(), size) { draw() }
        val im = s.makeImageSnapshot(); s.close(); kept.image = im
        onDrawBehind { androidx.compose.ui.graphics.nativeCanvasOf(drawContext.canvas).drawImage(im, 0f, 0f) }
    }
}
private class Kept { var image: Image? = null; var last = 0L; var calm = false; var job: kotlinx.coroutines.Job? = null; val rest = mutableIntStateOf(0) }
object Keeping { @Composable fun Modifier.kept(live: Boolean, draw: DrawScope.() -> Unit) = rasterKept(live, draw); fun still(b: androidx.compose.ui.graphics.ImageBitmap) = b.still() }
