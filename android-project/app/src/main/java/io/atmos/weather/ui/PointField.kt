package io.atmos.weather.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 26.1 光點波場: the app's one way of drawing an idea. A quiet sheet of points, seen a little from
 * above, that waves run through: what moves is raised and takes a colour, everything else stays a
 * pale grey. The earthquake picture of the first run started it (2026-12-22); every picture and
 * decorative animation is now drawn with it.
 *
 * Made to run at the display's top rate: a picture is a handful of float arrays, worked out on the
 * CPU in a fraction of a millisecond and sent as one batch of small sprites. Nothing is allocated
 * per frame, no shader is compiled, and only the points themselves cost fill.
 */
internal class PointGrid(val width: Float, val height: Float, wanted: Float, val tilt: Float) {
    /** How much smaller the far edge is than the near one. */
    private val far = 1f - .6f * tilt
    private val depth = height / width * (1f - .11f * tilt)
    /** Spacing of the points; a very large or very fine field spaces them out, so it never holds more than a phone draws easily. */
    private val cellPx = maxOf(wanted, sqrt(width * width * depth / (far * far) / MOST))
    /** The same in ground units (the near edge is 1 wide). */
    val cell = cellPx / width
    val cols: Int = (ceil(width / cellPx / far).toInt() / 2) * 2 + 1
    val rows: Int = (ceil(depth / far / cell).toInt() + 1).coerceAtLeast(2)
    val size = cols * rows
    /** On the ground: x from the middle, y away from the near edge. */
    val x = FloatArray(size); val y = FloatArray(size)
    /** On the screen, as shares of the width and height, before anything is raised. */
    val u = FloatArray(size); val v = FloatArray(size)
    /** 1 at the near edge, smaller further away. */
    val near = FloatArray(size)
    /** Seen from straight above: an even board of points, where signs and numbers stand sharp. */
    val flat = tilt <= .05f
    /** Points thin out towards the horizon and the sides. */
    val shown = FloatArray(size)

    init {
        // Far rows first, so a raised near point lies over the ones behind it.
        for (r in 0 until rows) for (c in 0 until cols) {
            val i = r * cols + c
            x[i] = (c - cols / 2) * cell; y[i] = (rows - 1 - r) * cell
            v[i] = rowOnScreen(y[i]); near[i] = nearness(v[i]); u[i] = x[i] * near[i] + .5f
            val side = min(u[i], 1f - u[i])
            shown[i] = smooth(-.02f, .05f, side) * (if (tilt > .05f) smooth(.02f, .06f + .36f * tilt, v[i]) else smooth(-.02f, .08f, v[i])) * smooth(1.06f, .97f, v[i])
        }
    }
    private fun rowOnScreen(gy: Float) = (depth - gy * far) / (depth + gy * (1f - far))
    private fun nearness(sv: Float) = far + (1f - far) * sv
    /** The ground point seen at ([su], [sv]) of the screen. */
    fun groundX(su: Float, sv: Float) = (su - .5f) / nearness(sv)
    fun groundY(sv: Float) = (1f - sv) * depth / nearness(sv)

    companion object {
        private const val MOST = 6200f
        fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
        private val bell = FloatArray(385) { exp(-(it / 128f) * (it / 128f)) }
        /** e^(-x²), from a table. */
        fun bell(x: Float): Float { val a = abs(x) * 128f; val i = a.toInt(); return if (i >= 384) 0f else bell[i] + (bell[i + 1] - bell[i]) * (a - i) }
    }
}

/** One frame of a field: how lit, how raised and what colour every point is. Scenes write it with a few verbs. */
internal class PointFrame(val grid: PointGrid) {
    val lit = FloatArray(grid.size); val lift = FloatArray(grid.size)
    private val red = FloatArray(grid.size); private val green = FloatArray(grid.size); private val blue = FloatArray(grid.size)
    // Pools of light under the sheet: x, y, radius (shares of the width), strength; and their colours.
    private val pool = FloatArray(POOLS * 4); private val poolColor = IntArray(POOLS); private var pools = 0

    fun clear() { lit.fill(0f); lift.fill(0f); pools = 0 }

    /** Lights point [i] by [amount] (0..1) in a colour and raises it by [up]. */
    fun add(i: Int, amount: Float, up: Float, r: Float, g: Float, b: Float) {
        if (up > 0f) lift[i] += up
        if (amount <= .004f) return
        val before = lit[i]; val a = if (amount > 1f) 1f else amount; val now = before + a * (1f - before); val w = a / now
        red[i] += (r - red[i]) * w; green[i] += (g - green[i]) * w; blue[i] += (b - blue[i]) * w; lit[i] = now
    }
    fun add(i: Int, amount: Float, up: Float, c: Color) = add(i, amount, up, c.red, c.green, c.blue)

    /** A front travelling from ([cx], [cy]) on the ground, now [at] away: steep ahead, trailing behind. */
    fun wave(cx: Float, cy: Float, at: Float, width: Float, power: Float, color: Color, ripple: Float = 0f, up: Float = 1f) {
        if (at <= 0f || power <= .004f) return
        // On an even board a wave is only a breath: it must not light points beside the sign.
        @Suppress("NAME_SHADOWING") val power = if (grid.flat) power * .42f else power
        val r = color.red; val g = color.green; val b = color.blue; val gx = grid.x; val gy = grid.y; val reach = at + width * 1.4f; val back = max(0f, at - width * 3f)
        val far = reach * reach; val near = back * back; val cols = grid.cols; val mid = cols / 2; val cell = grid.cell
        // Row by row: a front is a ring, so most of a row lies outside it and is not even looked at.
        for (row in 0 until grid.rows) {
            val first = row * cols; val dy = gy[first] - cy; val yy = dy * dy; if (yy > far) continue
            val half = sqrt(far - yy); val a = (floor((cx - half) / cell).toInt() + mid - 1).coerceAtLeast(0); val z = (ceil((cx + half) / cell).toInt() + mid + 1).coerceAtMost(cols - 1)
            for (i in first + a..first + z) {
                val dx = gx[i] - cx; val dd = dx * dx + yy
                if (dd > far || dd < near) continue
                val d = sqrt(dd) - at; var h = PointGrid.bell(if (d > 0f) d / (width * .45f) else d / width)
                if (ripple > 0f) h *= .62f + .38f * cos(d * ripple)
                h *= power; add(i, h, h * up, r, g, b)
            }
        }
    }

    /** Light under the sheet at a place of the screen. */
    fun pool(u: Float, v: Float, radius: Float, strength: Float, color: Color) {
        if (pools >= POOLS || strength <= .004f) return
        val o = pools * 4; pool[o] = u; pool[o + 1] = v; pool[o + 2] = radius; pool[o + 3] = strength; poolColor[pools] = color.toArgb(); pools++
    }
    fun forPools(draw: (Float, Float, Float, Float, Int) -> Unit) { for (p in 0 until pools) draw(pool[p * 4], pool[p * 4 + 1], pool[p * 4 + 2], pool[p * 4 + 3], poolColor[p]) }

    internal fun ink(i: Int, dark: Boolean, rest: FloatArray, alpha: Float, glow: Float): Int {
        val t = PointGrid.smooth(.03f, .34f, lit[i]); val more = if (dark) .10f * lit[i] else 0f
        val r = rest[0] + (red[i] - rest[0]) * t + more; val g = rest[1] + (green[i] - rest[1]) * t + more; val b = rest[2] + (blue[i] - rest[2]) * t + more
        return pack(alpha * glow, r, g, b)
    }
    internal fun halo(i: Int, alpha: Float) = pack(alpha, red[i], green[i], blue[i])
    internal fun pack(a: Float, r: Float, g: Float, b: Float) = (to8(a) shl 24) or (to8(r) shl 16) or (to8(g) shl 8) or to8(b)
    private fun to8(x: Float) = (if (x <= 0f) 0f else if (x >= 1f) 255f else x * 255f + .5f).toInt()
    private companion object { const val POOLS = 6 }
}

/** What a field shows. [frame] is called for every display frame; [t] is seconds since it began. */
internal fun interface PointScene { fun PointFrame.frame(t: Float) }

/** Turns frames into one call on the canvas. Its arrays are made once for a grid. */
internal class PointRenderer(val grid: PointGrid, /** How much further apart its points stand than drawn up ([FieldPace]). */ val spread: Float = 1f) {
    val frame = PointFrame(grid)
    private val quads = grid.size * 2
    private val corners = FloatArray(quads * 8); private val sprite = FloatArray(quads * 8); private val colors = IntArray(quads * 4)
    private val order = ShortArray(quads * 6) { val q = it / 6 * 4; (q + intArrayOf(0, 1, 2, 0, 2, 3)[it % 6]).toShort() }
    private val plain = FloatArray(3)
    /** Which of the two pictures a quad shows now (0: none yet), so its corners in the sheet are written only when that changes. */
    private val shows = ByteArray(quads)
    // What stays the same from frame to frame, worked out once: how strong every point is, and the colour it rests in.
    private val alpha = FloatArray(grid.size); private val calm = IntArray(grid.size)
    private var laidStrength = -1f; private var laidQuiet = -1f; private var laidLook = -1
    private fun lay(strength: Float, quiet: Float, look: Int, dark: Boolean, light: Boolean) {
        if (strength == laidStrength && quiet == laidQuiet && look == laidLook) return
        laidStrength = strength; laidQuiet = quiet; laidLook = look
        // On a coloured card the resting points are white; in the open they are a neutral grey.
        if (light) { plain[0] = 1f; plain[1] = 1f; plain[2] = 1f } else if (dark) { plain[0] = .36f; plain[1] = .375f; plain[2] = .425f } else { plain[0] = .70f; plain[1] = .725f; plain[2] = .765f }
        for (i in 0 until grid.size) {
            alpha[i] = grid.shown[i] * strength * (if (quiet > 0f) .10f + .90f * PointGrid.smooth(quiet * .35f, quiet, grid.u[i]) else 1f)
            calm[i] = frame.pack(alpha[i] * (if (light) .34f else 1f), plain[0], plain[1], plain[2])
        }
    }

    /**
     * [room]: paint the quiet background too; [strength]: of the whole field over other content;
     * [quiet]: the share of the width, from the left, where words stand and the points hold back.
     */
    fun draw(scope: DrawScope, dark: Boolean, room: Boolean, strength: Float = 1f, raise: Float = 1f, light: Boolean = false, quiet: Float = 0f) = with(scope) {
        val canvas = drawContext.canvas.nativeCanvas; val w = size.width; val h = size.height
        if (room) { roomPaint.shader = if (dark) nightRoom else dayRoom; canvas.save(); canvas.scale(w, h); canvas.drawRect(0f, 0f, 1f, 1f, roomPaint); canvas.restore() }
        // Nothing of the field, its light included, reaches past its own edges.
        canvas.save(); canvas.clipRect(0f, 0f, w, h)
        frame.forPools { u, v, r, s, c ->
            val rad = r * w; poolPaint.color = c; poolPaint.alpha = (255f * s * strength * (if (dark) .42f else .30f) * (if (grid.flat) .55f else 1f)).toInt().coerceIn(0, 255)
            dst.set(u * w - rad, v * h - rad * .78f, u * w + rad, v * h + rad * .78f); canvas.drawBitmap(Sprites.pool, null, dst, poolPaint)
        }
        lay(strength, quiet, (if (dark) 1 else 0) + (if (light) 2 else 0), dark, light)
        val cell = grid.cell * w; val amp = h * .092f * grid.tilt * raise; var q = 0; val lit = frame.lit; val lift = frame.lift; val nears = grid.near; val us = grid.u; val vs = grid.v; val haloes = !grid.flat; val haze = if (dark) .34f else .26f
        for (i in 0 until grid.size) {
            val a = alpha[i]; if (a <= .01f) continue
            val near = nears[i]; val k = lit[i]; val x = us[i] * w; val y = vs[i] * h - lift[i] * amp * (.42f + .58f * near)
            if (x < -cell || x > w + cell || y < -cell || y > h + cell) continue
            if (k > .06f && haloes) q = quad(q, x, y, cell * near * .62f, 2, frame.halo(i, a * k * haze))
            q = quad(q, x, y, cell * near * (.098f + .215f * k) * 1.14f, 1, if (k == 0f) calm[i] else frame.ink(i, dark, plain, a, if (light) .34f + .66f * k else 1f))
        }
        if (q > 0) canvas.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, q * 8, corners, 0, sprite, 0, colors, 0, order, 0, q * 6, dots)
        canvas.restore()
    }
    /** [what]: 1 the point, 2 its halo. */
    private fun quad(q: Int, x: Float, y: Float, r: Float, what: Byte, color: Int): Int {
        val o = q * 8; val c = q * 4; val l = x - r; val t = y - r; val e = x + r; val b = y + r
        corners[o] = l; corners[o + 1] = t; corners[o + 2] = e; corners[o + 3] = t; corners[o + 4] = e; corners[o + 5] = b; corners[o + 6] = l; corners[o + 7] = b
        if (shows[q] != what) { shows[q] = what; val s = if (what.toInt() == 2) 32f else 0f
            sprite[o] = s + .5f; sprite[o + 1] = .5f; sprite[o + 2] = s + 31.5f; sprite[o + 3] = .5f; sprite[o + 4] = s + 31.5f; sprite[o + 5] = 31.5f; sprite[o + 6] = s + .5f; sprite[o + 7] = 31.5f }
        colors[c] = color; colors[c + 1] = color; colors[c + 2] = color; colors[c + 3] = color; return q + 1
    }

    private val dst = android.graphics.RectF()
    private val poolPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val roomPaint = Paint(Paint.DITHER_FLAG)
    private val dots = Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = BitmapShader(Sprites.dots, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }

    companion object {
        private val dayRoom = android.graphics.LinearGradient(0f, 0f, 0f, 1f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFF9FAFC.toInt(), 0xFFECEEF3.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        private val nightRoom = android.graphics.LinearGradient(0f, 0f, 0f, 1f, 0xFF121317.toInt(), 0xFF1C1D23.toInt(), Shader.TileMode.CLAMP)
    }

    /** A round point and its soft halo side by side, and a pool of light. Shared by every field. */
    private object Sprites {
        val dots: Bitmap = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).apply {
            val px = IntArray(64 * 32)
            for (y in 0 until 32) for (x in 0 until 32) {
                val d = sqrt((x - 15.5f) * (x - 15.5f) + (y - 15.5f) * (y - 15.5f))
                px[y * 64 + x] = (((14.6f - d).coerceIn(0f, 1.6f) / 1.6f * 255f).toInt() shl 24) or 0xFFFFFF
                val g = PointGrid.bell(d / 8.2f) - .03f; px[y * 64 + 32 + x] = ((g.coerceIn(0f, 1f) * 255f).toInt() shl 24) or 0xFFFFFF
            }
            setPixels(px, 0, 64, 0, 0, 64, 32); setHasMipMap(true)
        }
        val pool: Bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ALPHA_8).apply {
            val b = java.nio.ByteBuffer.allocate(rowBytes * 96)
            for (y in 0 until 96) for (x in 0 until 96) { val d = sqrt((x - 47.5f) * (x - 47.5f) + (y - 47.5f) * (y - 47.5f)) / 47.5f; val s = (1f - d).coerceIn(0f, 1f); b.put(y * rowBytes + x, (s * s * (3f - 2f * s) * 255f).toInt().toByte()) }
            copyPixelsFromBuffer(b)
        }
    }
}

/** A shape (a sign, a number, an icon) as the points see it: how much of it lies on each of them. */
internal class PointMask(private val alpha: FloatArray, private val w: Int, private val h: Int) {
    /** Laid on [grid] with its middle at ([cu], [cv]) of the screen, [tall] of the height high. The shape stands upright whatever the slant of the sheet. */
    fun on(grid: PointGrid, cu: Float = .5f, cv: Float = .5f, tall: Float = .62f, wide: Float = .86f): FloatArray {
        var hh = tall * grid.height; var ww = hh * w / h; if (ww > wide * grid.width) { val s = wide * grid.width / ww; ww *= s; hh *= s }
        val x0 = cu * grid.width - ww / 2f; val y0 = cv * grid.height - hh / 2f
        if (!grid.flat) return covered(grid, x0, y0, ww, hh)
        // On an even board every point is either part of the sign or not. The sign is moved by a share
        // of a point to where its strokes fall cleanly on the rows and columns.
        val cell = grid.cell * grid.width; var best: FloatArray? = null; var score = -1f
        for (a in 0 until 4) for (b in 0 until 4) {
            val c = covered(grid, x0 + (a / 4f - .375f) * cell, y0 + (b / 4f - .375f) * cell, ww, hh); var sum = 0f; var n = 1f
            for (k in c) if (k > .02f) { sum += abs(k - .5f); n++ }
            if (sum / n > score) { score = sum / n; best = c }
        }
        return best!!.also { for (i in it.indices) it[i] = if (it[i] >= .46f) 1f else 0f }
    }
    private fun covered(grid: PointGrid, x0: Float, y0: Float, ww: Float, hh: Float): FloatArray {
        return FloatArray(grid.size) { i ->
            if (grid.u[i] * grid.width < x0 - grid.cell * grid.width || grid.u[i] * grid.width > x0 + ww + grid.cell * grid.width) return@FloatArray 0f
            // Averaged over the cell, so thin strokes and curves keep their weight.
            val r = grid.cell * grid.width * grid.near[i] * .34f; val x = grid.u[i] * grid.width; val y = grid.v[i] * grid.height; var s = 0f
            for (a in -1..1) for (b in -1..1) s += at((x + a * r - x0) / ww * w - .5f, (y + b * r - y0) / hh * h - .5f)
            PointGrid.smooth(.12f, .72f, s / 9f)
        }
    }
    private fun at(x: Float, y: Float): Float {
        if (x < -1f || y < -1f || x >= w || y >= h) return 0f
        val xi = kotlin.math.floor(x).toInt(); val yi = kotlin.math.floor(y).toInt(); val fx = x - xi; val fy = y - yi
        fun p(a: Int, b: Int) = if (a < 0 || b < 0 || a >= w || b >= h) 0f else alpha[b * w + a]
        return (p(xi, yi) * (1f - fx) + p(xi + 1, yi) * fx) * (1f - fy) + (p(xi, yi + 1) * (1f - fx) + p(xi + 1, yi + 1) * fx) * fy
    }

    companion object {
        /** From any bitmap, trimmed to what it shows. */
        fun of(b: Bitmap): PointMask {
            val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            var l = b.width; var t = b.height; var r = -1; var m = -1
            for (y in 0 until b.height) for (x in 0 until b.width) if ((px[y * b.width + x] ushr 24) > 16) { l = min(l, x); r = max(r, x); t = min(t, y); m = max(m, y) }
            if (r < 0) return PointMask(FloatArray(1), 1, 1)
            val w = r - l + 1; val h = m - t + 1
            return PointMask(FloatArray(w * h) { (px[(t + it / w) * b.width + l + it % w] ushr 24) / 255f }, w, h)
        }
        fun text(s: String, weight: Int = 700): PointMask {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 72f; typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, weight.coerceIn(100, 900), false); color = android.graphics.Color.BLACK }
            val b = Bitmap.createBitmap(ceil(p.measureText(s)).toInt() + 24, 128, Bitmap.Config.ARGB_8888); android.graphics.Canvas(b).drawText(s, 12f, 92f, p)
            return of(b).also { b.recycle() }
        }
    }
}

/** Where a touch lies on the ground of [grid]. */
internal fun PointGrid.ground(p: Offset): Offset { val v = (p.y / height).coerceIn(0f, 1f); return Offset(groundX(p.x / width, v), groundY(v)) }
