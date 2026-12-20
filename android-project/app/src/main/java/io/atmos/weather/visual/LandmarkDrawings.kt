package io.atmos.weather.visual

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import java.io.DataInputStream
import java.io.InputStream

/**
 * The detailed landmark drawings (r140), made in tools/landmark_art.py and shipped as the asset
 * landmarks/landmarks.bin. Each drawing stands in a frame 100 units tall on the ground, centred on
 * x = 0 with y growing upward, and is a list of runs painted in order. A run says which part of the
 * building it is (its role: the lit front, the shaded side, the top, glass, windows...) and the
 * colours come from the sky the landmark stands in, like the older flat silhouettes.
 */
object LandmarkDrawings {
    const val ASSET = "landmarks/landmarks.bin"
    val ROLES = listOf("front", "side", "top", "dark", "line", "glass", "window", "glow", "water")

    class Run(val role: Int, val stroke: Float, val path: Path)
    class Drawing(val id: String, val name: String, val width: Float, val runs: List<Run>) {
        /** How high the drawing really reaches (a low building leaves much of its 100-unit frame empty). */
        val top: Float by lazy { box.bottom }

        /** Everything the drawing covers, in drawing units (y up), strokes included. */
        val box: Rect by lazy {
            if (runs.isEmpty()) return@lazy Rect(-width / 2f, 0f, width / 2f, 100f)
            var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
            for (run in runs) {
                val k = run.path.getBounds(); val s = run.stroke
                l = minOf(l, k.left - s); t = minOf(t, k.top - s); r = maxOf(r, k.right + s); b = maxOf(b, k.bottom + s)
            }
            Rect(l, t, r, b)
        }
    }

    @Volatile private var byId: Map<String, Drawing>? = null
    @Volatile private var failed = false

    val loaded: Boolean get() = byId != null

    /** The drawing for a landmark id, loading the asset the first time it is asked for. */
    fun get(id: String): Drawing? {
        byId?.let { return it[id] }
        if (failed) return null
        synchronized(this) {
            byId?.let { return it[id] }
            if (failed) return null
            val ctx = runCatching { io.atmos.weather.core.AndroidApp.context }.getOrNull() ?: return null
            val map = runCatching { ctx.assets.open(ASSET).use { parse(it) } }.getOrNull()
            if (map == null) { failed = true; return null }
            byId = map
            return map[id]
        }
    }

    /** Reads the asset in the background so the first frame with a landmark never waits on it. */
    fun preload() { Thread({ get("") }, "landmark-drawings").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start() }

    fun all(): Collection<Drawing> = (byId ?: emptyMap()).values

    fun parse(input: InputStream): Map<String, Drawing> {
        val d = DataInputStream(input.buffered())
        val magic = ByteArray(4).also { d.readFully(it) }
        require(String(magic, Charsets.US_ASCII) == "BXL1") { "not a landmark drawing file" }
        val count = d.readUnsignedShort()
        val out = LinkedHashMap<String, Drawing>(count * 2)
        repeat(count) {
            val id = ByteArray(d.readUnsignedByte()).also { d.readFully(it) }.toString(Charsets.UTF_8)
            val name = ByteArray(d.readUnsignedShort()).also { d.readFully(it) }.toString(Charsets.UTF_8)
            val width = d.readFloat()
            val n = d.readInt()
            val runs = ArrayList<Run>(n)
            repeat(n) {
                val role = d.readUnsignedByte()
                val stroke = d.readFloat()
                val cmds = d.readInt()
                val p = Path()
                fun c() = d.readShort() / 100f
                repeat(cmds) {
                    when (d.readUnsignedByte()) {
                        0 -> p.moveTo(c(), c())
                        1 -> p.lineTo(c(), c())
                        2 -> { val a = c(); val b = c(); val x = c(); val y = c(); p.quadraticTo(a, b, x, y) }
                        3 -> { val a = c(); val b = c(); val e = c(); val f = c(); val x = c(); val y = c(); p.cubicTo(a, b, e, f, x, y) }
                        4 -> p.close()
                        5 -> { val cx = c(); val cy = c(); val rx = c(); val ry = c(); p.addOval(Rect(cx - rx, cy - ry, cx + rx, cy + ry)) }
                        else -> error("bad command")
                    }
                }
                runs += Run(role, stroke, p)
            }
            out[id] = Drawing(id, name, width, runs)
        }
        return out
    }

    /** The colour of each role, from the landmark's ink (all opaque: the whole drawing is faded as one). */
    fun palette(ink: LandmarkInk): Array<Color?> {
        val base = ink.body.copy(alpha = 1f)
        val detail = ink.detail.copy(alpha = 1f)
        val light = ink.light.copy(alpha = 1f)
        val glassTint = if (ink.night) Color(0xFF5C76A6) else Color(0xFFA8CBEA)
        return arrayOf(
            base,                                              // front
            lerp(base, Color.Black, .30f),                     // side
            lerp(base, Color.White, .17f),                     // top
            lerp(base, Color.Black, .46f),                     // dark
            lerp(base, detail, .50f),                          // line
            lerp(base, glassTint, if (ink.night) .20f else .30f), // glass
            if (ink.night) light else lerp(base, Color.White, .12f), // window
            if (ink.night) light else null,                    // glow: only at night
            lerp(base, detail, .18f),                          // water
        )
    }

    /** Paints a drawing with its foot at (cx, ground), [unit] pixels per drawing unit. */
    fun DrawScope.drawDetailed(drawing: Drawing, cx: Float, ground: Float, unit: Float, ink: LandmarkInk) {
        val colors = palette(ink)
        val alpha = ink.body.alpha
        val box = drawing.box
        val bounds = Rect(cx + box.left * unit - 2f, ground - box.bottom * unit - 2f, cx + box.right * unit + 2f, ground - box.top * unit + 2f)
        val canvas = drawContext.canvas
        // One layer for the whole landmark: parts overlap without darker seams, and it fades as one.
        canvas.saveLayer(bounds, Paint().apply { this.alpha = alpha })
        withTransform({ translate(cx, ground); scale(unit, -unit, pivot = Offset.Zero) }) {
            for (r in drawing.runs) {
                val c = colors.getOrNull(r.role) ?: continue
                if (r.stroke > 0f) drawPath(r.path, c, style = Stroke(r.stroke, cap = StrokeCap.Butt, join = StrokeJoin.Miter))
                else drawPath(r.path, c)
            }
        }
        canvas.restore()
    }
}
