package io.atmos.weather.haptics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import io.atmos.weather.haptics.HapticSignatures.Cue
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

private const val CLICK = HapticSignatures.CLICK
private const val TICK = HapticSignatures.TICK
private const val LOW = HapticSignatures.LOW
private const val THUD = HapticSignatures.THUD

/**
 * 自然觸感 (26.1, asked for on 2026-12-22): one object at a time in a quiet, softly lit room, where
 * what is seen and what is felt are one thing. A scene is a formula of time: [score] gives the exact
 * milliseconds of its beats and the picture moves by the same numbers, so a detent, a drop or a
 * heartbeat lands in the hand at the moment it lands on the screen. The pictures are shaders in
 * assets/haptics/scenes, by day and by night.
 */
enum class NaturalScene(val title: String, val caption: String, val seconds: Float, internal val file: String) {
    DIAL("旋鈕", "每轉一格，都是清脆的噠噠聲", 4.6f, "dial"),
    BUBBLE("氣泡", "輕輕一碰，俐落彈開", 4.6f, "bubble"),
    LATCH("開關", "喀嚓一聲，乾脆到位", 3.6f, "latch"),
    DROP("水滴", "落下的瞬間，一圈圈盪開", 4.8f, "ripple"),
    HEART("心跳", "撲通、撲通，越跳越有力", 5.4f, "pulse"),
    BALL("彈跳", "每一次落地，都更輕更快", 4.6f, "ball"),
    RHYTHM("節奏", "鼓點落在哪裡，震動就到哪裡", 4.9f, "rhythm");

    val score: List<Cue> by lazy { NaturalScores.of(this) }
    /** What is heard at which moment (ms), on the same beats: the sound, how loud and how high. */
    val sounds: List<Heard> by lazy { NaturalScores.heard(this) }
    class Heard(val atMs: Int, val fx: Fx, val gain: Float, val pitch: Float)
}

/** The moments of every scene, worked out from the same motion the pictures use. */
internal object NaturalScores {
    fun of(s: NaturalScene): List<Cue> = when (s) {
        NaturalScene.DIAL -> dial()
        NaturalScene.BUBBLE -> POPS.flatMap { b -> val at = ms(b); listOf(Cue(at - 70, LOW, .35f), Cue(at, CLICK, 1f), Cue(at + 38, TICK, .45f), Cue(at + 430, LOW, .22f)) }
        NaturalScene.LATCH -> FLIPS.flatMap { b -> val at = ms(b) + KNOCK_MS; listOf(Cue(at, CLICK, 1f), Cue(at + 26, THUD, .55f)) }
        NaturalScene.DROP -> DROPS.flatMap { d -> val at = ms(d[2]); listOf(Cue(at, CLICK, d[3]), Cue(at + 90, TICK, .5f * d[3]), Cue(at + 190, LOW, .5f * d[3]), Cue(at + 310, LOW, .32f * d[3]), Cue(at + 450, LOW, .18f * d[3])) }
        NaturalScene.HEART -> BEATS.flatMapIndexed { i, b -> val p = beatPower(i); listOf(Cue(ms(b), THUD, p), Cue(ms(b) + LUB_DUB_MS, CLICK, p * .62f)) }
        NaturalScene.BALL -> BOUNCES.mapIndexed { i, b -> Cue(ms(b), if (i < 3) THUD else CLICK, .82f.pow(i).coerceAtLeast(.16f)) }
        NaturalScene.RHYTHM -> DRUMS.map { d -> Cue(ms(d[2]), if (d[3] > .9f) THUD else if (d[3] > .6f) CLICK else TICK, d[3]) }
    }.sortedBy { it.atMs }
    private fun ms(s: Float) = (s * 1000f + .5f).toInt()
    fun heard(s: NaturalScene): List<NaturalScene.Heard> = when (s) {
        NaturalScene.DIAL -> dial().filter { it.scale > .9f }.mapIndexed { i, c -> NaturalScene.Heard(c.atMs, Fx.GEAR, .8f, 1f + (i % 3) * .02f) }
        NaturalScene.BUBBLE -> POPS.mapIndexed { i, b -> NaturalScene.Heard(ms(b) - 14, Fx.BUBBLE, 1f, 1f + i * .08f) }
        NaturalScene.LATCH -> FLIPS.mapIndexed { i, b -> NaturalScene.Heard(ms(b) + KNOCK_MS, if (i % 2 == 0) Fx.TOGGLE_ON else Fx.TOGGLE_OFF, 1f, 1f) }
        NaturalScene.DROP -> DROPS.mapIndexed { i, d -> NaturalScene.Heard(ms(d[2]), Fx.RAIN, d[3], floatArrayOf(1f, 1.12f, .94f, 1.2f)[i % 4]) }
        NaturalScene.HEART -> BEATS.mapIndexed { i, b -> NaturalScene.Heard(ms(b), Fx.HEART, beatPower(i), 1f) }
        NaturalScene.BALL -> BOUNCES.mapIndexed { i, b -> NaturalScene.Heard(ms(b), Fx.DRUM, .82f.pow(i).coerceAtLeast(.16f), 1.25f + i * .05f) }
        NaturalScene.RHYTHM -> DRUMS.map { d -> NaturalScene.Heard(ms(d[2]), Fx.DRUM, d[3], if (d[3] > .9f) .85f else if (d[3] > .6f) 1.2f else 1.6f) }
    }.sortedBy { it.atMs }

    // ---- 旋鈕: turned hard, then slowing; it falls into a detent every tenth of a quarter turn.
    const val STEPS = 36
    fun dialTurn(t: Float): Float = 26f / STEPS * (1f - (1f - (t / 4.3f).coerceIn(0f, 1f)).pow(3.2f)) // in turns, ends in a detent
    /** The detent [turn] lies in, and where the knob really stands: held by the spring, then let go. */
    fun detent(turn: Float): Int = floor(turn * STEPS + .5f).toInt()
    fun held(turn: Float): Float { val n = detent(turn); val f = (turn * STEPS - n) * 2f; return (n + sign(f) * abs(f).pow(3f) * .5f) / STEPS }
    private fun dial(): List<Cue> {
        val out = ArrayList<Cue>(); var last = 0
        for (at in 0..4600) { val n = detent(dialTurn(at / 1000f)); if (n > last) { last = n; out += Cue(at, TICK, 1f); out += Cue(at + 14, LOW, .4f) } }
        return out
    }

    // ---- 氣泡
    val POPS = floatArrayOf(.55f, 1.95f, 3.35f)
    const val BUBBLE_R = .285f; const val TEAR = .15f
    /** Size of the bubble that comes after a pop [age] seconds ago. */
    fun grown(age: Float): Float { val u = age - .26f; return if (u <= 0f) 0f else BUBBLE_R * (1f - exp(-6.5f * u) * cos(9f * u)) }

    // ---- 開關
    val FLIPS = floatArrayOf(.40f, 1.05f, 1.70f, 2.10f, 2.35f, 2.60f)
    const val KNOCK_MS = 58
    /** Way of the thumb from one end (0) to the other (1): it flies, knocks and settles. */
    fun slid(age: Float): Float = if (age <= 0f) 0f else 1f - exp(-42f * age) * (cos(34f * age) + .5f * sin(34f * age))

    // ---- 水滴: x, y, second, strength
    val DROPS = arrayOf(floatArrayOf(0f, .02f, .35f, 1f), floatArrayOf(-.22f, .20f, 1.55f, .8f), floatArrayOf(.20f, -.16f, 2.25f, .9f), floatArrayOf(.02f, .06f, 3.30f, 1f))

    // ---- 心跳: from calm to quick.
    const val LUB_DUB_MS = 170
    val BEATS = floatArrayOf(.35f, 1.25f, 2.08f, 2.84f, 3.5f, 4.08f, 4.6f)
    fun beatPower(i: Int) = .6f + .4f * i / (BEATS.size - 1)
    fun pump(t: Float): Float {
        fun squeeze(d: Float) = if (d < 0f) 0f else min(1f, d / .035f) * exp(-7.5f * max(0f, d - .035f))
        var p = 0f; BEATS.forEachIndexed { i, b -> p = max(p, max(squeeze(t - b), .62f * squeeze(t - b - LUB_DUB_MS / 1000f)) * beatPower(i)) }
        return p
    }

    // ---- 彈跳: dropped from 1, each bounce keeps 74% of its speed; then lifted back.
    const val GRAVITY = 5.2f; const val KEEP = .74f; const val LIFT = 3.75f
    val BOUNCES: List<Float> = buildList {
        var t = sqrt(2f / GRAVITY); var v = GRAVITY * t; add(t)
        while (size < 12) { v *= KEEP; t += 2f * v / GRAVITY; if (t > 3.55f) break; add(t) }
    }
    /** Height (1 where it was dropped, 0 on the floor) and vertical speed at [t]. */
    fun ball(t: Float): Pair<Float, Float> {
        if (t <= 0f) return 1f to 0f
        if (t <= BOUNCES[0]) return 1f - .5f * GRAVITY * t * t to -GRAVITY * t
        if (t >= LIFT) { val u = ((t - LIFT) / .8f).coerceIn(0f, 1f); return u * u * u * (u * (u * 6f - 15f) + 10f) to 0f }
        var v = GRAVITY * BOUNCES[0]
        for (from in BOUNCES) {
            v *= KEEP; val end = from + 2f * v / GRAVITY
            if (t < end) { val d = t - from; return v * d - .5f * GRAVITY * d * d to v - GRAVITY * d }
        }
        return 0f to 0f
    }
    fun squash(t: Float): Float { var s = 0f; BOUNCES.forEachIndexed { i, b -> val d = (t - b) / .045f; s = max(s, .19f * .82f.pow(i) * exp(-d * d)) }; return s }

    // ---- 節奏: two bars; x, y, second, strength
    private const val BEAT = .54f
    val DRUMS: List<FloatArray> = buildList {
        for (i in 0 until 8) {
            val at = .25f + i * BEAT; val side = if (i % 4 == 1) -1f else 1f
            if (i % 2 == 0) add(floatArrayOf(0f, 0f, at, 1f)) else add(floatArrayOf(.24f * side, -.10f * side, at, .78f))
            add(floatArrayOf(.30f * cos(i * 2.4f), .30f * sin(i * 2.4f), at + BEAT / 2, .42f))
            if (i == 3 || i == 6) add(floatArrayOf(-.12f, .16f, at + BEAT * .75f, 1f))
        }
    }.sortedBy { it[2] }
}

/** What fingers have done to a scene, on its idle clock. */
internal class NaturalTouch {
    var turn = 0f                                   // the knob
    var popAt = -10f; var popX = -.3f; var popY = -.4f   // the bubble
    var on = false; var flipAt = -10f               // the switch
    var beatAt = -10f                               // the heart
    val marks = Array(6) { floatArrayOf(0f, 0f, -10f, 0f) }; private var next = 0   // water and drums
    fun mark(x: Float, y: Float, at: Float, power: Float) { val m = marks[next]; next = (next + 1) % marks.size; m[0] = x; m[1] = y; m[2] = at; m[3] = power }
}

/** Receives the numbers a scene's shader needs for one frame. */
internal interface NaturalSink { fun set(name: String, a: Float); fun set(name: String, a: Float, b: Float); fun set(name: String, a: Float, b: Float, c: Float); fun set(name: String, a: Float, b: Float, c: Float, d: Float) }

internal object NaturalMotion {
    /** Where a touch lies on the stage, as the shaders measure it. */
    fun stage(p: Offset, width: Float, height: Float): Offset { val m = min(width, height); return Offset((p.x - width * .5f) / m, (p.y - height * .42f) / m) }

    /** [t]: seconds into the score, or below 0 at rest; [idle]: a clock that never stops. */
    fun frame(s: NaturalScene, t: Float, idle: Float, touch: NaturalTouch, out: NaturalSink) = when (s) {
        NaturalScene.DIAL -> {
            val turn = touch.turn + if (t >= 0f) NaturalScores.dialTurn(t) else 0f; val step = turn * NaturalScores.STEPS
            out.set("turn", NaturalScores.held(turn)); out.set("hit", exp(-(abs(step - floor(step + .5f))) * 5f) * if (t >= 0f && t < 4.3f) 1f else .35f)
        }
        NaturalScene.BUBBLE -> {
            val last = if (t >= 0f) NaturalScores.POPS.lastOrNull { it <= t } else null; val soon = if (t >= 0f) NaturalScores.POPS.firstOrNull { it > t } else null
            val mine = idle - touch.popAt; val age = if (last != null) min(t - last, mine) else mine
            val press = if (soon != null && soon - t < .16f) (1f - (soon - t) / .16f).let { it * it } else 0f
            val torn = age < NaturalScores.TEAR
            out.set("radius", if (torn) NaturalScores.BUBBLE_R * (1f + .05f * age / NaturalScores.TEAR) else NaturalScores.grown(age))
            out.set("press", press); out.set("hole", if (torn) age / NaturalScores.TEAR else -1f)
            if (last != null && t - last <= mine) out.set("touch", if (last < 1f) -.35f else if (last < 2.5f) .42f else 0f, if (last < 1f) -.40f else if (last < 2.5f) -.12f else .45f) else out.set("touch", touch.popX, touch.popY)
        }
        NaturalScene.LATCH -> {
            var on = touch.on; var age = idle - touch.flipAt
            if (t >= 0f) for (f in NaturalScores.FLIPS) if (t >= f) { on = !on; age = min(age, t - f) }
            val way = NaturalScores.slid(age); val speed = (NaturalScores.slid(age + .008f) - NaturalScores.slid(age - .008f)).coerceIn(-.3f, .3f)
            out.set("slide", if (on) way else 1f - way); out.set("stretch", abs(speed) * .9f)
        }
        NaturalScene.DROP -> {
            val ambient = idle % 5.2f; val lap = floor(idle / 5.2f)
            out.set("d3", .20f * sin(lap * 2.3f), .18f * cos(lap * 1.7f), if (t >= 0f || newest(touch, idle) < 3f) -1f else ambient)
            latest(3, NaturalScores.DROPS.asList(), t, idle, touch) { i, x, y, age, _ -> out.set("d$i", x, y, if (age < 4f) age else -1f) }
        }
        NaturalScene.HEART -> {
            val mine = idle - touch.beatAt; val rest = .10f * (.5f + .5f * sin(idle * 1.5f))
            out.set("pump", max(rest, max(if (t >= 0f) NaturalScores.pump(t) else 0f, if (mine < 2f) NaturalScores.pump(NaturalScores.BEATS.last() + mine) else 0f)))
            var i = 0; if (mine < 1.5f) out.set("r${i++}", mine)
            for (k in NaturalScores.BEATS.indices.reversed()) { val age = t - NaturalScores.BEATS[k]; if (i < 3 && t >= 0f && age >= 0f && age < 1.5f) out.set("r${i++}", age) }
            while (i < 3) out.set("r${i++}", -1f)
        }
        NaturalScene.BALL -> {
            val (h, v) = NaturalScores.ball(t); val float = if (t < 0f) .012f * sin(idle * 1.5f) else 0f
            out.set("height", h + float); out.set("squash", if (t >= 0f) NaturalScores.squash(t) else 0f); out.set("speed", min(.075f, abs(v) * .026f) * min(1f, h * 6f))
        }
        NaturalScene.RHYTHM -> latest(6, NaturalScores.DRUMS, t, idle, touch) { i, x, y, age, power -> out.set("b$i", x, y, if (age < 1.6f) age else -1f, power) }
    }
    private fun newest(touch: NaturalTouch, idle: Float) = touch.marks.minOf { idle - it[2] }
    private inline fun latest(n: Int, plan: List<FloatArray>, t: Float, idle: Float, touch: NaturalTouch, put: (Int, Float, Float, Float, Float) -> Unit) {
        var i = 0
        for (m in touch.marks) if (i < n && idle - m[2] < 3f) put(i++, m[0], m[1], idle - m[2], m[3])
        if (t >= 0f) for (k in plan.indices.reversed()) if (i < n && plan[k][2] <= t) put(i++, plan[k][0], plan[k][1], t - plan[k][2], plan[k][3])
        while (i < n) put(i++, 0f, 0f, -1f, 0f)
    }

    /** How hard the scene is being struck now, 0..1: for phones whose pictures cannot run a shader. */
    fun hit(s: NaturalScene, t: Float): Float {
        var best = 0f
        if (t >= 0f) for (c in s.score) { val d = t - c.atMs / 1000f; if (d < 0f) break; if (d < .16f) best = max(best, c.scale * (1f - d / .16f).let { it * it }) }
        return best
    }
}

/** One picture of assets/haptics/scenes. Android 13 runs its shader; Android 12 shows the same picture held still, stirred by [hit]. */
internal class SceneArt(private val context: Context, private val file: String) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shader: Any? = if (Build.VERSION.SDK_INT >= 33) runCatching { compile() }.getOrNull() else null
    private var still: Bitmap? = null; private var stillDark = false

    private fun text(name: String) = context.assets.open("haptics/scenes/$name.agsl").bufferedReader().use { it.readText() }
    @RequiresApi(33) private fun compile() = RuntimeShader(text("common") + text(file))

    fun draw(scope: DrawScope, time: Float, dark: Float, hit: Float = 0f, numbers: (NaturalSink) -> Unit) = with(scope) {
        val canvas = drawContext.canvas.nativeCanvas
        if (Build.VERSION.SDK_INT >= 33 && shader is RuntimeShader && canvas.isHardwareAccelerated) {
            shader.setFloatUniform("size", size.width, size.height); shader.setFloatUniform("time", time); shader.setFloatUniform("dark", dark)
            numbers(ShaderSink(shader))
            paint.shader = shader; canvas.drawRect(0f, 0f, size.width, size.height, paint)
        } else {
            paint.shader = null; val night = dark > .5f
            if (still == null || stillDark != night) { stillDark = night; still = runCatching { context.assets.open("haptics/scenes/$file-${if (night) "night" else "day"}.webp").use(BitmapFactory::decodeStream) }.getOrNull() }
            still?.let { b -> val z = max(size.width / b.width, size.height / b.height) * (1.001f + .035f * hit); val w = b.width * z; val h = b.height * z
                val x = (size.width - w) * .5f; val y = (size.height - h) * .42f; canvas.drawBitmap(b, null, RectF(x, y, x + w, y + h), paint) }
            Unit
        }
    }
}

/** A scene of 自然觸感, ready to be drawn. */
internal class NaturalArt(context: Context, private val scene: NaturalScene) {
    private val art = SceneArt(context, scene.file)
    fun draw(scope: DrawScope, t: Float, idle: Float, dark: Float, touch: NaturalTouch) = art.draw(scope, idle, dark, NaturalMotion.hit(scene, t)) { NaturalMotion.frame(scene, t, idle, touch, it) }
}

@RequiresApi(33)
private class ShaderSink(private val s: RuntimeShader) : NaturalSink {
    override fun set(name: String, a: Float) = s.setFloatUniform(name, a)
    override fun set(name: String, a: Float, b: Float) = s.setFloatUniform(name, a, b)
    override fun set(name: String, a: Float, b: Float, c: Float) = s.setFloatUniform(name, a, b, c)
    override fun set(name: String, a: Float, b: Float, c: Float, d: Float) = s.setFloatUniform(name, a, b, c, d)
}
