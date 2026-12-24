package io.atmos.weather.widgets.game

import android.graphics.Path
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidPath
import io.atmos.weather.widgets.BuddyExpression
import io.atmos.weather.widgets.BuddyFace
import io.atmos.weather.widgets.WeatherBuddyArt.Kind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * The buddy as an actor: the body everyone knows from the widgets with two hands and two feet, a face
 * that keeps moving, and whatever it wears. One action flows into the next ([play]); hats, capes and
 * whatever hangs swing after the body on their own springs.
 */
internal class Puppet(var kind: Kind = Kind.SUN) {
    var act = Act.IDLE; private set
    var time = 0f; private set
    /** Counts what was started, for the world in the round. */
    var plays = 0; private set
    private var then = Act.IDLE
    private val rig = Rig(); private val from = Rig(); private val goal = Rig(); private var soft = 1f; private var softFor = .11f
    var face: BuddyFace? = BuddyFace.SMILE_BREATHE; private var faceWas: BuddyFace? = null; private var faceMix = 1f; private var faceTime = 0f
    var lookX = 0f; var lookY = 0f; private var lx = 0f; private var ly = 0f
    val worn = HashMap<Slot, String>()
    /** Its own face and body, when the person made one. */
    var look = Look()
    var feeling: Feeling? = null
    /** What it fights with, in the adventure. */
    var weapon: String? = null
    /** For a close-up: the state of the skin, and how near the camera is. */
    var skin: Skin? = null; var near = 0f
    /** How fast it is being carried along by the game, in body widths a second: hats and capes lean with it. */
    var speedX = 0f; var speedY = 0f
    private var sway = 0f; private var swaySpeed = 0f; private var clock = 0f
    /** 0…1: white with the force of a blow; frozen, wet and foamy are laid over the body. */
    var flash = 0f; var tintColor = 0; var tint = 0f; var dirt = 0f; var wet = 0f; var stars = 0f

    fun play(a: Act, next: Act = if (a.length > 0f) (if (act == Act.READY || then == Act.READY) Act.READY else Act.IDLE) else a, blend: Float = if (Acts.sharp(a)) .03f else .11f) {
        if (a == act && a.length == 0f) { then = next; return }
        plays++; from.set(rig); soft = 0f; softFor = blend; act = a; time = 0f; then = next
    }
    /** One of the expressions, over what it feels by itself. */
    var mien: Mien? = null; private val flow = MienFlow()
    private fun wanted(): Mien = mien ?: Mien.of(feeling ?: Feeling.of(face))
    fun wearFace(f: BuddyFace?) { if (f != face) { faceWas = face; face = f; faceMix = 0f } }
    fun update(dt: Float) {
        clock += dt; time += dt; faceTime += dt; flow.update(wanted(), dt); faceMix = (faceMix + dt / .16f).coerceAtMost(1f); soft = (soft + dt / softFor.coerceAtLeast(.001f)).coerceAtMost(1f)
        if (act.length > 0f && time >= act.length) { val over = time - act.length; if (act != Act.KO) { from.set(rig); soft = 0f; softFor = .13f; act = then; time = over } else time = act.length }
        Acts.pose(act, time, goal); if (soft < 1f) rig.blend(from, goal, ease(soft)) else rig.set(goal)
        lx += (lookX - lx) * (1f - exp(-dt * 11f)); ly += (lookY - ly) * (1f - exp(-dt * 11f)); flash = (flash - dt * 7f).coerceAtLeast(0f)
        val leaning = if (abs(rig.turn) > 40f) 0f else rig.turn; val pull = (-speedX * 9f - leaning * .45f + speedY * 3f).coerceIn(-34f, 34f); var left = dt
        while (left > 0f) { val h = minOf(left, .012f); swaySpeed += ((pull - sway) * 190f - swaySpeed * 11f) * h; sway += swaySpeed * h; left -= h }
    }
    fun copyRig(): Rig = Rig().set(rig)
    /** A flat shape of itself as it stood in [r]: what a fast move leaves in the air behind it. */
    fun silhouette(pen: Pen, r: Rig, x: Float, ground: Float, size: Float, facing: Float, color: Int, k: Float) { val form = Form.of(look.form.kind(kind), look); val u = size / 100f
        pen.faded(k) { with(x, ground, 0f, u * facing * look[Trait.BODY_WIDE], u * look[Trait.BODY_TALL]) { with(-50f, -88f) { oval(r.flx, r.fly, 7.6f, 4.6f, color); oval(r.frx, r.fry, 7.6f, 4.6f, color); dot(r.lx + r.bx, r.ly + r.by, 6.8f, color); dot(r.rx + r.bx, r.ry + r.by, 6.8f, color); with(50f + r.bx, 52f + r.by, r.turn, r.sx, r.sy) { with(-50f, -52f) { shape(form.path, color) } } } } } }
    /** The hand that holds things, in the units of the caller, for sparks and thrown objects. */
    fun hand(x: Float, ground: Float, size: Float, facing: Float): Pair<Float, Float> = (x + (rig.rx + rig.bx - 50f) * size / 100f * facing) to (ground + (rig.ry + rig.by - 88f) * size / 100f)
    val height: Float get() = -rig.by

    /** Standing at [x] on [ground], [size] high (its whole box), looking right ([facing] 1) or left (-1). */
    /** For a portrait: the body rests whatever the action, so the eyes stay where they are. */
    var held = false; private val calm = Rig()
    fun draw(pen: Pen, x: Float, ground: Float, size: Float, facing: Float = 1f, shadow: Boolean = true, lift: Float = 0f) {
        val rig = if (held) calm else this.rig; val form = Form.of(look.form.kind(kind), look); val u = size / 100f
        if (shadow) { val far = ((lift / size) + max(0f, -rig.by) / 100f).coerceIn(0f, 1.2f); pen.haze(x + rig.bx * u * facing, ground, 34f * u * (1f - far * .4f), 6.5f * u * (1f - far * .4f), 0xFF0B1B33.toInt(), .34f * (1f - far * .65f)) }
        pen.with(x, ground - lift, 0f, u * facing * look[Trait.BODY_WIDE], u * look[Trait.BODY_TALL]) { pen.with(-50f, -88f) {
            worn[Slot.AURA]?.let { Wardrobe.aura(pen, it, clock, true) }
            foot(pen, form, rig.flx + rig.bx * .3f, rig.fly, rig.flr); foot(pen, form, rig.frx + rig.bx * .3f, rig.fry, rig.frr)
            if (behind(rig.lx)) hand(pen, form, rig.lx + rig.bx, rig.ly + rig.by, rig.lr, -1f)
            // The body turns and squashes about the ground it stands on.
            pen.with(50f + rig.bx, 74f + rig.by, 0f) { pen.with(0f, -22f, rig.turn) { pen.with(0f, 22f, 0f, rig.sx, rig.sy) { pen.with(-50f, -74f) {
                if (worn[Slot.NECK] == "cape") Wardrobe.cape(pen, clock, sway, form)
                body(pen, form)
                worn[Slot.NECK]?.let { if (it != "cape") Wardrobe.neck(pen, it, form, sway) }
                val t = (faceTime * 1000f / BuddyExpression.LOOP_MS); val f = face
                if (look.classic) {
                    if (faceMix < 1f) faceWas?.let { BuddyExpression.draw(pen.c, kind, it, t, lx * 6f + 1.5f, ly * 5f, (1f - faceMix) * pen.alpha) }
                    if (f != null) BuddyExpression.draw(pen.c, kind, f, t, lx * 6f + 1.5f, ly * 5f, faceMix * pen.alpha)
                } else pen.with(form.eyeX + lx * 2.4f + 1.5f, form.eyeY + ly * 2f) { FacePaint.draw(pen, look, wanted(), flow, false, faceTime, lx, ly, near, 0xFF53363E.toInt(), form.wide / 48f * .12f + .88f) }
                skin?.let { FreeFace.skin(pen, form, it, clock) }
                worn[Slot.GLASSES]?.let { g -> pen.with(form.eyeX + lx * 4f + 1.5f, form.eyeY + ly * 3f) { Wardrobe.glasses(pen, g, clock) } }
                worn[Slot.HAT]?.let { h -> pen.with(form.headX, form.headY + 3f, (sway * .55f).coerceIn(-20f, 20f)) { Wardrobe.hat(pen, h, clock, sway) } }
                if (flash > 0f) pen.faded(flash) { pen.shape(form.path, 0xFFFFFFFF.toInt()) }
            } } } }
            if (!behind(rig.lx)) hand(pen, form, rig.lx + rig.bx, rig.ly + rig.by, rig.lr, -1f)
            val arm = weapon
            if (arm != null) pen.with(rig.rx + rig.bx, rig.ry + rig.by, 34f + rig.rr + (rig.rx - 83f) * 1.1f + (62f - rig.ry) * -.5f) { Arms.draw(pen, arm, clock) }
            else worn[Slot.HAND]?.let { h -> pen.with(rig.rx + rig.bx, rig.ry + rig.by, rig.rr * .5f + sway * .35f) { Wardrobe.held(pen, h, clock, sway) } }
            hand(pen, form, rig.rx + rig.bx, rig.ry + rig.by, rig.rr, 1f)
            worn[Slot.AURA]?.let { Wardrobe.aura(pen, it, clock, false) }
            if (stars > 0f) for (i in 0 until 4) { val a = clock * 4.4f + i * PI.toFloat() / 2f; pen.faded(stars) { pen.star(50f + rig.bx + cos(a) * 25f, form.headY - 7f + rig.by + sin(a) * 6f, 4.4f, 0xFFFFD94A.toInt(), turn = a) } }
        } }
    }
    private fun behind(x: Float) = x < 50f && x > 6f && rig.fist < .5f
    private fun body(pen: Pen, form: Form) {
        if (form.rays) { val spin = clock * 7f; for (i in 0 until 12) { val a = (i * 30f + spin) * PI.toFloat() / 180f; val k = 1f + .10f * wave(clock, 1.9f, i / 12f); pen.line(50f + cos(a) * 28.6f, 45f + sin(a) * 28.6f, 50f + cos(a) * 34.4f * k, 45f + sin(a) * 34.4f * k, 3.7f, form.ray) } }
        pen.shape(form.path, form.shader)
        pen.shape(form.path, form.shade); pen.shape(form.gloss, 0x4DFFFFFF); pen.stroke(form.path, form.rim, .7f)
        if (look.classic) for (cx in floatArrayOf(form.eyeX - 14.5f, form.eyeX + 16.5f)) pen.oval(cx + lx * 3f, form.eyeY + 8.5f + ly * 2f, 4.8f, 2.4f, 0x73F08FA5)
        if (dirt > 0f) for (i in 0 until 7) { val k = ((dirt * 7f) - i).coerceIn(0f, 1f); pen.oval(33f + chance(i, 3) * 36f, form.headY + 13f + chance(i, 5) * 34f, (2.2f + chance(i, 9) * 2f) * k, (1.5f + chance(i, 11) * 1.2f) * k, 0x8C7A5C3E.toInt()) }
        if (tint > 0f) pen.faded(tint) { pen.shape(form.path, tintColor) }
        if (wet > 0f) pen.faded(wet) { for (i in 0 until 5) { val y = (clock * .35f + chance(i, 21)) % 1f; pen.oval(32f + i * 9f, form.headY + 9f + y * 34f, 1.2f, 2.1f, 0xB3FFFFFF.toInt()) } }
    }
    private fun foot(pen: Pen, form: Form, x: Float, y: Float, turn: Float) = pen.with(x, y, turn, look[Trait.FEET], look[Trait.FEET]) { pen.oval(1.2f, 0f, 8f, 5f, form.footEdge); pen.oval(1f, -.7f, 7.2f, 4.1f, form.foot); pen.oval(-.6f, -2.2f, 3.4f, 1.2f, 0x59FFFFFF) }
    private fun hand(pen: Pen, form: Form, x: Float, y: Float, turn: Float, side: Float) = pen.with(x, y, turn, look[Trait.HANDS], look[Trait.HANDS]) {
        val k = rig.fist; pen.dot(0f, 0f, 7.1f, form.handEdge); pen.dot(-.3f, -.5f, 6.3f, form.hand); pen.oval(-1.6f, -3f, 2.7f, 1.5f, 0x80FFFFFF.toInt())
        if (k < .5f) { pen.oval(4.6f * side, -4.2f, 2.7f, 2.3f, form.hand) } else for (i in 0..2) pen.line(2.4f * side, -2.8f + i * 2.7f, 4.8f * side, -2.8f + i * 2.7f, .8f, form.handEdge)
    }
}

/** One of the buddy's bodies: its outline and colours (the same as on the widgets), and where things are worn. */
internal class Form(val path: Path, val shader: Shader, val shade: Shader, val gloss: Path, val rim: Int, val hand: Int, val handEdge: Int, val foot: Int, val footEdge: Int,
                    val headX: Float, val headY: Float, val eyeX: Float, val eyeY: Float, val wide: Float, val neckY: Float, val rays: Boolean = false, val ray: Int = 0xFFFFD16A.toInt()) {
    companion object {
        private fun parsed(d: String): Path = androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toPath().asAndroidPath()
        private const val CLOUD = "M25.06,70.92C15.60,70.92 13.02,58.88 21.62,54.58C19.04,43.40 31.94,35.66 41.40,40.82C44.84,28.78 62.04,27.06 66.34,39.96C76.66,35.66 86.12,45.12 80.10,55.44C87.84,59.74 84.40,70.92 74.94,70.92Z"
        private const val MOON = "M58,16C26,13 19,66 52,73C67,77 78,67 82,57C49,68 39,34 58,16Z"
        private fun shade(l: Float, r: Float) = Pen.round((l + r) / 2f - 8f, 34f, 52f, 0x00000000, 0x00000000, 0x2E1B2C55)
        private val sun by lazy { Form(Path().apply { addCircle(50f, 45f, 25f, Path.Direction.CW) }, Pen.round(42f, 34f, 46f, 0xFFFFF9D6.toInt(), 0xFFFFCF66.toInt(), 0xFFF59A4E.toInt()), shade(25f, 75f), parsed("M33,34C36,24 47,21 55,24C48,26 40,30 37,38C35,39 32,37 33,34Z"),
            0x66FFFFFF, 0xFFFFE08A.toInt(), 0xFFEFA24E.toInt(), 0xFFFF9F5A.toInt(), 0xFFD9743A.toInt(), 50f, 21f, 50f, 44f, 48f, 62f, rays = true) }
        private val moon by lazy { Form(parsed(MOON), Pen.slant(30f, 18f, 70f, 74f, 0xFFFFF6C5.toInt(), 0xFFE3E6F0.toInt(), 0xFFB9D0FF.toInt()), shade(28f, 80f), parsed("M43,24C34,32 31,44 34,54C31,44 32,30 43,24Z"), 0x66FFFFFF, 0xFFFFF0BE.toInt(), 0xFFB9BEDF.toInt(), 0xFF9FB4EE.toInt(), 0xFF7488C8.toInt(), 50f, 17f, 43f, 46f, 40f, 67f) }
        private fun cloud(top: Int, mid: Int, low: Int, hand: Int, edge: Int, foot: Int, footEdge: Int) = Form(parsed(CLOUD), Pen.slant(28f, 18f, 78f, 80f, top, mid, low), shade(14f, 90f), parsed("M25,48C26,41 33,37 40,40.5C34,40 29,43.5 27.5,49.5C26.5,50.5 24.8,49.8 25,48Z"),
            0x80FFFFFF.toInt(), hand, edge, foot, footEdge, 54f, 32f, 50f, 54f, 66f, 69f)
        private val white by lazy { cloud(-1, 0xFFE4F4FF.toInt(), 0xFFA9D1EC.toInt(), 0xFFF6FBFF.toInt(), 0xFF9CC3E2.toInt(), 0xFF6DB3E8.toInt(), 0xFF3F86C4.toInt()) }
        private val dark by lazy { cloud(0xFFC4D2EA.toInt(), 0xFF7F98B8.toInt(), 0xFF415B83.toInt(), 0xFFC9D6EA.toInt(), 0xFF5D759A.toInt(), 0xFFF3C64B.toInt(), 0xFFC8902B.toInt()) }
        private val own = LinkedHashMap<Int, Form>()
        /** The weather's body, or the same shape in a colour of its own. */
        fun of(kind: Kind, look: Look): Form { val base = of(kind); if (!look.ownBody) return base
            val h = look[Trait.BODY_HUE]; val s = look[Trait.BODY_RICH]; val l = look[Trait.BODY_LIGHT]; val key = ((h / 2f).toInt() * 40 + (s * 39f).toInt()) * 40 * 4 + (l * 39f).toInt() * 4 + (if (base.rays) 1 else if (kind == Kind.MOON) 2 else 0)
            return own.getOrPut(key) { if (own.size > 40) own.clear()
                val top = Look.hsl(h + 8f, s * .75f, (l * 1.22f).coerceAtMost(.97f)); val mid = Look.hsl(h, s, l); val low = Look.hsl(h - 14f, (s * 1.08f).coerceAtMost(1f), l * .74f)
                Form(base.path, if (base.rays) Pen.round(42f, 34f, 46f, top, mid, low) else Pen.slant(28f, 18f, 78f, 80f, top, mid, low), base.shade, base.gloss, base.rim, Look.hsl(h + 6f, s * .8f, (l * 1.12f).coerceAtMost(.95f)), Look.hsl(h - 12f, s, l * .62f), Look.hsl(h + 28f, s, l * .82f), Look.hsl(h + 20f, s, l * .56f),
                    base.headX, base.headY, base.eyeX, base.eyeY, base.wide, base.neckY, base.rays, Look.hsl(h + 6f, s, (l * 1.08f).coerceAtMost(.92f))) } }
        fun of(kind: Kind): Form = when (kind) { Kind.SUN -> sun; Kind.MOON -> moon; Kind.RAIN, Kind.STORM -> dark; else -> white }
    }
}
