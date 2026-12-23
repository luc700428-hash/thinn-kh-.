package io.atmos.weather.widgets.game

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Drawing for the game: a few shapes on the platform canvas with paints and paths that are reused, so a frame allocates next to nothing. Colours are ARGB. */
internal class Pen {
    lateinit var c: Canvas
    /** Everything drawn is multiplied by this. */
    var alpha = 1f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val bmp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val box = RectF(); val path = Path(); private val star = Path()
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD) }

    fun on(canvas: Canvas): Pen { c = canvas; return this }
    fun a(color: Int, k: Float = 1f): Int = (((color ushr 24) * alpha * k).toInt().coerceIn(0, 255) shl 24) or (color and 0xFFFFFF)
    private fun fill(color: Int, shader: Shader? = null) = p.apply { style = Paint.Style.FILL; this.shader = shader; this.color = if (shader != null) a(0xFF000000.toInt()) else a(color) }
    private fun line(color: Int, w: Float) = s.apply { this.color = a(color); strokeWidth = w }
    fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Int) { box.set(x - rx, y - ry, x + rx, y + ry); c.drawOval(box, fill(color)) }
    fun oval(x: Float, y: Float, rx: Float, ry: Float, shader: Shader) { box.set(x - rx, y - ry, x + rx, y + ry); c.drawOval(box, fill(0, shader)) }
    fun dot(x: Float, y: Float, r: Float, color: Int) = c.drawCircle(x, y, r, fill(color))
    fun dot(x: Float, y: Float, r: Float, shader: Shader) = c.drawCircle(x, y, r, fill(0, shader))
    fun ring(x: Float, y: Float, r: Float, w: Float, color: Int) = c.drawCircle(x, y, r, line(color, w))
    fun ringOval(x: Float, y: Float, rx: Float, ry: Float, w: Float, color: Int) { box.set(x - rx, y - ry, x + rx, y + ry); c.drawOval(box, line(color, w)) }
    fun arc(x: Float, y: Float, rx: Float, ry: Float, from: Float, sweep: Float, w: Float, color: Int) { box.set(x - rx, y - ry, x + rx, y + ry); c.drawArc(box, from, sweep, false, line(color, w)) }
    fun rect(l: Float, t: Float, r: Float, b: Float, color: Int, round: Float = 0f) { box.set(l, t, r, b); c.drawRoundRect(box, round, round, fill(color)) }
    fun rect(l: Float, t: Float, r: Float, b: Float, shader: Shader, round: Float = 0f) { box.set(l, t, r, b); c.drawRoundRect(box, round, round, fill(0, shader)) }
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, color: Int) = c.drawLine(x0, y0, x1, y1, line(color, w))
    fun shape(color: Int, make: Path.() -> Unit) { path.rewind(); path.make(); c.drawPath(path, fill(color)) }
    fun shape(shader: Shader, make: Path.() -> Unit) { path.rewind(); path.make(); c.drawPath(path, fill(0, shader)) }
    fun stroke(color: Int, w: Float, make: Path.() -> Unit) { path.rewind(); path.make(); c.drawPath(path, line(color, w)) }
    fun shape(q: Path, color: Int) = c.drawPath(q, fill(color))
    fun shape(q: Path, shader: Shader) = c.drawPath(q, fill(0, shader))
    fun stroke(q: Path, color: Int, w: Float) = c.drawPath(q, line(color, w))
    fun star(x: Float, y: Float, r: Float, color: Int, points: Int = 5, inner: Float = .46f, turn: Float = 0f) {
        star.rewind()
        for (i in 0 until points * 2) { val k = if (i % 2 == 0) r else r * inner; val at = -PI / 2 + turn + i * PI / points; val px = x + (cos(at) * k).toFloat(); val py = y + (sin(at) * k).toFloat(); if (i == 0) star.moveTo(px, py) else star.lineTo(px, py) }
        star.close(); c.drawPath(star, fill(color))
    }
    fun heart(x: Float, y: Float, r: Float, color: Int) = shape(color) { moveTo(x, y + r * .9f); cubicTo(x - r * 1.35f, y + r * .05f, x - r * 1.05f, y - r * .95f, x, y - r * .32f); cubicTo(x + r * 1.05f, y - r * .95f, x + r * 1.35f, y + r * .05f, x, y + r * .9f); close() }
    /** Soft light added to what is below it. */
    fun glow(x: Float, y: Float, r: Float, color: Int, k: Float = 1f) = glow(x, y, r, r, color, k)
    fun glow(x: Float, y: Float, rx: Float, ry: Float, color: Int, k: Float = 1f) {
        if (k <= .004f || rx < .5f) return
        bmp.blendMode = BlendMode.PLUS; bmp.colorFilter = tint(color); bmp.alpha = (255 * (alpha * k).coerceIn(0f, 1f)).toInt(); box.set(x - rx, y - ry, x + rx, y + ry); c.drawBitmap(soft, null, box, bmp); bmp.blendMode = null; bmp.colorFilter = null
    }
    /** Soft shade or colour laid over what is below it. */
    fun haze(x: Float, y: Float, rx: Float, ry: Float, color: Int, k: Float = 1f) {
        if (k <= .004f) return
        bmp.colorFilter = tint(color); bmp.alpha = (255 * (alpha * k * (color ushr 24) / 255f).coerceIn(0f, 1f)).toInt(); box.set(x - rx, y - ry, x + rx, y + ry); c.drawBitmap(soft, null, box, bmp); bmp.colorFilter = null
    }
    fun picture(b: Bitmap, l: Float, t: Float, r: Float, bottom: Float, k: Float = 1f) { bmp.alpha = (255 * (alpha * k).coerceIn(0f, 1f)).toInt(); box.set(l, t, r, bottom); c.drawBitmap(b, null, box, bmp) }
    fun words(t: String, x: Float, y: Float, size: Float, color: Int, edge: Int = 0, edgeWidth: Float = size * .16f) {
        text.textSize = size
        if (edge != 0) { text.style = Paint.Style.STROKE; text.strokeWidth = edgeWidth; text.strokeJoin = Paint.Join.ROUND; text.color = a(edge); c.drawText(t, x, y, text) }
        text.style = Paint.Style.FILL; text.color = a(color); c.drawText(t, x, y, text)
    }
    inline fun with(dx: Float = 0f, dy: Float = 0f, turn: Float = 0f, sx: Float = 1f, sy: Float = 1f, draw: Pen.() -> Unit) { val n = c.save(); c.translate(dx, dy); if (turn != 0f) c.rotate(turn); if (sx != 1f || sy != 1f) c.scale(sx, sy); draw(); c.restoreToCount(n) }
    inline fun faded(k: Float, draw: Pen.() -> Unit) { val was = alpha; alpha = was * k.coerceIn(0f, 1f); draw(); alpha = was }

    companion object {
        private val tints = HashMap<Int, android.graphics.ColorFilter>()
        private fun tint(color: Int) = synchronized(tints) { if (tints.size > 200) tints.clear(); tints.getOrPut(color or (0xFF shl 24)) { android.graphics.BlendModeColorFilter(color or (0xFF shl 24), BlendMode.SRC_IN) } }
        private val soft: Bitmap by lazy {
            Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also { b -> val px = IntArray(128 * 128)
                for (y in 0 until 128) for (x in 0 until 128) { val d = kotlin.math.hypot(x - 63.5f, y - 63.5f) / 64f; val k = (1f - d).coerceIn(0f, 1f); px[y * 128 + x] = ((255 * k * k * (3 - 2 * k)).toInt() shl 24) or 0xFFFFFF }
                b.setPixels(px, 0, 128, 0, 0, 128, 128) }
        }
        fun down(y0: Float, y1: Float, vararg colors: Int): Shader = LinearGradient(0f, y0, 0f, y1, colors, null, Shader.TileMode.CLAMP)
        fun slant(x0: Float, y0: Float, x1: Float, y1: Float, vararg colors: Int): Shader = LinearGradient(x0, y0, x1, y1, colors, null, Shader.TileMode.CLAMP)
        fun round(x: Float, y: Float, r: Float, vararg colors: Int): Shader = RadialGradient(x, y, r, colors, null, Shader.TileMode.CLAMP)
    }
}
