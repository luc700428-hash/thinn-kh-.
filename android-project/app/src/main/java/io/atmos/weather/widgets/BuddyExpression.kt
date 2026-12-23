package io.atmos.weather.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import io.atmos.weather.domain.model.WeatherCondition
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The Q buddy's moving faces. r138 gave each mood one face; r139 has dozens ([BuddyFace]): several
 * for every mood, faces for the weather outside (watching the rain, startled by thunder, catching
 * snowflakes, squinting in the sun, stargazing, lost in fog, blown by the wind, watching clouds),
 * for the time of day (a morning stretch, hungry at noon, relaxed in the evening) and for what you
 * do with it (blushing, a wink, giggles, a kiss, munching, playing ball, dizzy after many pats).
 *
 * The faces are drawn in tools/buddy_expressions.py. The app reads them from assets/buddy/faces.bin,
 * 48 samples per loop, and blends between samples at every display frame, so a face moves at the
 * screen's top refresh rate. The widgets show the same faces as 24 vector frames per loop.
 * While a mood lasts the buddy changes between its faces every few loops, with a short cross-fade.
 */
object BuddyExpression {
    const val LOOP_MS = 1920L
    /** How many loops one face stays before the buddy changes to another face of its mood. */
    const val HOLD_LOOPS = 3
    const val BLEND_MS = 220L

    // ------------------------------------------------------------------ which face, when

    /** What you just did with the buddy. */
    enum class Doing { PET, PET_A_LOT, FEED, PLAY, HUG, TICKLE, WAKE }

    private fun moodFaces(mood: BuddyMood.Face): List<BuddyFace?> = when (mood) {
        BuddyMood.Face.LOVE -> listOf(BuddyFace.LOVE, BuddyFace.BLUSH, BuddyFace.KISS, BuddyFace.DREAMY, BuddyFace.HEART_POP, BuddyFace.NUZZLE, BuddyFace.HUG)
        BuddyMood.Face.HAPPY -> listOf(BuddyFace.HAPPY, BuddyFace.GRIN, BuddyFace.WINK, BuddyFace.GIGGLE, BuddyFace.HUM, BuddyFace.SPARKLE_EYES, BuddyFace.TONGUE)
        BuddyMood.Face.EXCITED -> listOf(BuddyFace.EXCITED, BuddyFace.WOW, BuddyFace.CHEER, BuddyFace.DROOL, BuddyFace.HYPER, BuddyFace.SURPRISED_HAPPY)
        // null is the classic blinking, looking-around eyes, which stay the most common calm face.
        BuddyMood.Face.CALM -> listOf(null, null, null, BuddyFace.WHISTLE, BuddyFace.LOOK_AROUND, BuddyFace.SMILE_BREATHE, BuddyFace.DAYDREAM,
            BuddyFace.PUFF, BuddyFace.CURIOUS, BuddyFace.SLOW_BLINK, BuddyFace.SNEEZE)
        BuddyMood.Face.SLEEPY -> listOf(BuddyFace.SLEEPY, BuddyFace.DOZE, BuddyFace.NOD, BuddyFace.BUBBLE, BuddyFace.RUB_EYES)
        BuddyMood.Face.LONELY -> listOf(BuddyFace.LONELY, BuddyFace.SIGH, BuddyFace.SEARCH, BuddyFace.POUT, BuddyFace.TEARY)
        BuddyMood.Face.SAD -> listOf(BuddyFace.SAD, BuddyFace.SOB, BuddyFace.SNIFF, BuddyFace.GLOOMY, BuddyFace.TEARY)
        BuddyMood.Face.HOT -> listOf(BuddyFace.HOT, BuddyFace.MELT, BuddyFace.DIZZY_HEAT, BuddyFace.FAN)
        BuddyMood.Face.COLD -> listOf(BuddyFace.COLD, BuddyFace.FROZEN, BuddyFace.BREATH_FOG, BuddyFace.CHATTER)
        BuddyMood.Face.SCARED -> listOf(BuddyFace.SCARED, BuddyFace.SHOCK, BuddyFace.PEEK, BuddyFace.TREMBLE_TEARS)
    }

    private fun weatherFaces(condition: WeatherCondition?, day: Boolean): List<BuddyFace> = when (condition) {
        WeatherCondition.RAIN, WeatherCondition.FREEZING_RAIN, WeatherCondition.SLEET -> listOf(BuddyFace.RAIN_LOOK)
        WeatherCondition.THUNDERSTORM, WeatherCondition.HAIL -> listOf(BuddyFace.THUNDER_STARTLE)
        WeatherCondition.SNOW -> listOf(BuddyFace.SNOW_CATCH)
        WeatherCondition.CLEAR -> listOf(if (day) BuddyFace.SUNNY_SQUINT else BuddyFace.STARGAZE)
        WeatherCondition.PARTLY_CLOUDY -> listOf(if (day) BuddyFace.CLOUD_WATCH else BuddyFace.STARGAZE)
        WeatherCondition.CLOUDY -> listOf(BuddyFace.CLOUD_WATCH)
        WeatherCondition.FOG, WeatherCondition.HAZE -> listOf(BuddyFace.FOG_SQUINT)
        WeatherCondition.DUST, WeatherCondition.DUST_STORM -> listOf(BuddyFace.WINDY, BuddyFace.FOG_SQUINT)
        else -> emptyList()
    }

    private fun timeFaces(hour: Int): List<BuddyFace> = when (hour) {
        in 6..9 -> listOf(BuddyFace.MORNING)
        in 11..13 -> listOf(BuddyFace.HUNGRY)
        in 17..19 -> listOf(BuddyFace.EVENING)
        else -> emptyList()
    }

    /**
     * The faces that fit this moment: the mood's own faces, the weather outside (twice, so it shows
     * often) and the time of day. A warning or an earthquake keeps only the frightened faces.
     * null stands for the classic blinking eyes.
     */
    fun pool(mood: BuddyMood.Face, weather: BuddyMood.Weather, hour: Int, day: Boolean = true): List<BuddyFace?> {
        val own = moodFaces(mood)
        if (weather.quake || weather.alarm || mood == BuddyMood.Face.SCARED) return own
        val outside = weatherFaces(weather.condition, day)
        val wet = mood == BuddyMood.Face.SAD && BuddyFace.RAIN_LOOK in outside
        val extra = if (mood == BuddyMood.Face.SLEEPY) emptyList() else timeFaces(hour)
        return own + outside + outside + extra + (if (wet) listOf(BuddyFace.GLOOMY) else emptyList())
    }

    /** The faces for what you just did. */
    fun reactions(doing: Doing, affection: Float): List<BuddyFace> = when (doing) {
        Doing.PET -> if (affection > 60) listOf(BuddyFace.LOVE, BuddyFace.BLUSH, BuddyFace.KISS, BuddyFace.HEART_POP, BuddyFace.NUZZLE)
            else listOf(BuddyFace.HAPPY, BuddyFace.GRIN, BuddyFace.WINK, BuddyFace.GIGGLE, BuddyFace.SURPRISED_HAPPY, BuddyFace.TONGUE, BuddyFace.BLUSH)
        Doing.PET_A_LOT -> listOf(BuddyFace.DIZZY, BuddyFace.TICKLE, BuddyFace.GIGGLE)
        Doing.FEED -> listOf(BuddyFace.MUNCH, BuddyFace.DROOL)
        Doing.PLAY -> listOf(BuddyFace.PLAY_BALL, BuddyFace.CHEER)
        Doing.HUG -> listOf(BuddyFace.HUG, BuddyFace.NUZZLE, BuddyFace.BLUSH)
        Doing.TICKLE -> listOf(BuddyFace.TICKLE, BuddyFace.GIGGLE, BuddyFace.DIZZY)
        Doing.WAKE -> listOf(BuddyFace.MORNING)
    }

    /** One entry of [pool] for [seed], other than [avoid] when the pool has another. */
    fun <T> pick(pool: List<T>, seed: Long, avoid: T? = null): T? {
        if (pool.isEmpty()) return null
        var h = seed * -0x61c8864680b583ebL; h = h xor (h ushr 31)
        val start = Math.floorMod(h, pool.size.toLong()).toInt()
        for (i in pool.indices) { val f = pool[(start + i) % pool.size]; if (f != avoid) return f }
        return pool[start]
    }

    // ------------------------------------------------------------------ drawing

    private class Shape(val kind: Int, val color: Int, val width: Float, val ops: ByteArray, val v: FloatArray)
    private class Key(val shapes: Array<Shape>) { var blendsWithNext = false }
    /** keys[face][layout: 0 wide, 1 moon][sample]. */
    private class Faces(val samples: Int, val keys: Array<Array<Array<Key>>>)

    @Volatile private var faces: Faces? = null

    /** Reads assets/buddy/faces.bin once. Returns false when it can't be read (the blinking eyes stay). */
    fun load(context: Context): Boolean {
        if (faces != null) return true
        synchronized(this) {
            if (faces == null) faces = runCatching { context.assets.open("buddy/faces.bin").use(::parse) }.getOrNull()
        }
        return faces != null
    }

    private fun parse(stream: InputStream): Faces {
        val d = DataInputStream(BufferedInputStream(stream))
        require(d.readInt() == 0x42584631) { "not a faces file" } // "BXF1"
        val samples = d.readShort().toInt(); val count = d.readShort().toInt()
        require(count == BuddyFace.entries.size) { "faces.bin has $count faces, the app knows ${BuddyFace.entries.size}" }
        val all = Array(count) {
            d.readUTF()
            Array(2) {
                val keys = Array(samples) {
                    Key(Array(d.readUnsignedByte()) {
                        val kind = d.readUnsignedByte(); val color = d.readInt()
                        val width = if (kind == 1 || kind == 3) d.readShort() / 100f else 0f
                        if (kind < 2) Shape(kind, color, width, ByteArray(0), FloatArray(4) { d.readShort() / 100f })
                        else {
                            val n = d.readUnsignedByte(); val ops = ByteArray(n); val values = ArrayList<Float>()
                            for (i in 0 until n) {
                                val op = d.readUnsignedByte(); ops[i] = op.toByte()
                                repeat(when (op) { 0, 1 -> 2; 2 -> 4; 3 -> 6; else -> 0 }) { values += d.readShort() / 100f }
                            }
                            Shape(kind, color, width, ops, values.toFloatArray())
                        }
                    })
                }
                for (i in keys.indices) keys[i].blendsWithNext = sameShapes(keys[i], keys[(i + 1) % samples])
                keys
            }
        }
        return Faces(samples, all)
    }

    private fun sameShapes(a: Key, b: Key): Boolean {
        if (a.shapes.size != b.shapes.size) return false
        for (i in a.shapes.indices) {
            val x = a.shapes[i]; val y = b.shapes[i]
            if (x.kind != y.kind || !x.ops.contentEquals(y.ops) || x.v.size != y.v.size) return false
        }
        return true
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val box = RectF()
    private val scratch = FloatArray(96)

    private fun eyeY(kind: WeatherBuddyArt.Kind) = when (kind) { WeatherBuddyArt.Kind.SUN -> 44f; WeatherBuddyArt.Kind.MOON -> 46f; else -> 52f }

    private fun mix(a: Int, b: Int, u: Float, fade: Float): Int {
        fun ch(s: Int): Int { val x = (a ushr s) and 255; val y = (b ushr s) and 255; return (x + (y - x) * u).roundToInt().coerceIn(0, 255) }
        val alpha = (ch(24) * fade).roundToInt().coerceIn(0, 255)
        return (alpha shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /**
     * Draws [face] at loop position [t] (0 to 1) in the 100-unit body box of [kind], shifted by
     * [lookX]/[lookY] (the eyes follow your finger) and faded by [fade]. Draws nothing before [load].
     * One at a time: the widgets, a page and the game's face painter may all draw from their own threads.
     */
    @Synchronized
    fun draw(canvas: Canvas, kind: WeatherBuddyArt.Kind, face: BuddyFace, t: Float, lookX: Float = 0f, lookY: Float = 0f, fade: Float = 1f) {
        val all = faces ?: return
        if (kind == WeatherBuddyArt.Kind.UNKNOWN || fade <= 0f) return
        val moon = kind == WeatherBuddyArt.Kind.MOON
        val keys = all.keys[face.ordinal][if (moon) 1 else 0]
        val pos = (((t % 1f) + 1f) % 1f) * all.samples
        val i = floor(pos).toInt().coerceIn(0, all.samples - 1); val u = pos - i
        val a = keys[i]; val b = keys[(i + 1) % all.samples]
        val from: Key; val to: Key; val w: Float
        if (a.blendsWithNext) { from = a; to = b; w = u } else { from = if (u < .5f) a else b; to = from; w = 0f }
        canvas.save(); canvas.translate(lookX, lookY + if (moon) 0f else eyeY(kind) - 44f)
        for (s in from.shapes.indices) {
            val p = from.shapes[s]; val q = to.shapes[s]
            val n = p.v.size; val v = if (n <= scratch.size) scratch else FloatArray(n)
            for (k in 0 until n) v[k] = p.v[k] + (q.v[k] - p.v[k]) * w
            val color = mix(p.color, q.color, w, fade)
            if ((color ushr 24) == 0) continue
            when (p.kind) {
                0 -> { fill.color = color; box.set(v[0] - v[2], v[1] - v[3], v[0] + v[2], v[1] + v[3]); canvas.drawOval(box, fill) }
                1 -> {
                    line.color = color; line.strokeWidth = p.width + (q.width - p.width) * w
                    box.set(v[0] - v[2], v[1] - v[3], v[0] + v[2], v[1] + v[3]); canvas.drawOval(box, line)
                }
                else -> {
                    path.reset(); var k = 0
                    for (op in p.ops) when (op.toInt()) {
                        0 -> { path.moveTo(v[k], v[k + 1]); k += 2 }
                        1 -> { path.lineTo(v[k], v[k + 1]); k += 2 }
                        2 -> { path.quadTo(v[k], v[k + 1], v[k + 2], v[k + 3]); k += 4 }
                        3 -> { path.cubicTo(v[k], v[k + 1], v[k + 2], v[k + 3], v[k + 4], v[k + 5]); k += 6 }
                        else -> path.close()
                    }
                    if (p.kind == 2) { fill.color = color; canvas.drawPath(path, fill) }
                    else { line.color = color; line.strokeWidth = p.width + (q.width - p.width) * w; canvas.drawPath(path, line) }
                }
            }
        }
        canvas.restore()
    }
}
