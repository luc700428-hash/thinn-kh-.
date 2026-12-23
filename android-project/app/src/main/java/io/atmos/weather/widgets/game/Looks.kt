package io.atmos.weather.widgets.game

import io.atmos.weather.widgets.BuddyFace
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONObject

/** One thing about the face or body that can be set freely, on a slider without steps. */
enum class Trait(val label: String, val group: Group, val low: Float, val high: Float, val usual: Float) {
    EYE_SIZE("眼睛大小", Group.EYES, .62f, 1.5f, 1f), EYE_TALL("眼睛長度", Group.EYES, .65f, 1.4f, 1f), EYE_GAP("眼睛間距", Group.EYES, .68f, 1.32f, 1f), EYE_HIGH("眼睛高低", Group.EYES, -7f, 6f, 0f), EYE_TILT("眼角角度", Group.EYES, -22f, 22f, 0f),
    LID("眼皮", Group.EYES, 0f, .55f, 0f), LASHES("睫毛", Group.EYES, 0f, 1f, .35f),
    IRIS_HUE("瞳孔顏色", Group.IRIS, 0f, 360f, 205f), IRIS_RICH("瞳孔濃淡", Group.IRIS, 0f, 1f, .62f), IRIS_LIGHT("瞳孔亮度", Group.IRIS, .18f, .9f, .46f), IRIS_SIZE("瞳孔大小", Group.IRIS, .5f, 1f, .84f), PUPIL("瞳仁大小", Group.IRIS, .15f, .8f, .46f), SHINE("眼神光", Group.IRIS, 0f, 1f, .8f),
    BROW_THICK("眉毛粗細", Group.BROWS, 0f, 1f, .35f), BROW_LONG("眉毛長度", Group.BROWS, .5f, 1.5f, 1f), BROW_TILT("眉毛角度", Group.BROWS, -24f, 24f, 0f), BROW_HIGH("眉毛高低", Group.BROWS, -5f, 5f, 0f),
    MOUTH_WIDE("嘴巴寬度", Group.MOUTH, .5f, 1.8f, 1f), MOUTH_HIGH("嘴巴高低", Group.MOUTH, -5f, 6f, 0f), MOUTH_CURL("嘴角弧度", Group.MOUTH, -.6f, 1.4f, .8f),
    BLUSH("腮紅濃淡", Group.SKIN, 0f, 1f, .55f), BLUSH_SIZE("腮紅大小", Group.SKIN, .5f, 1.9f, 1f), BLUSH_HUE("腮紅顏色", Group.SKIN, -60f, 60f, 0f), MARKS("花紋濃淡", Group.SKIN, 0f, 1f, .8f),
    BODY_HUE("身體顏色", Group.BODY, 0f, 360f, 45f), BODY_RICH("身體濃淡", Group.BODY, 0f, 1f, .6f), BODY_LIGHT("身體亮度", Group.BODY, .35f, .95f, .72f), BODY_WIDE("身形胖瘦", Group.BODY, .86f, 1.16f, 1f), BODY_TALL("身形高矮", Group.BODY, .86f, 1.14f, 1f), HANDS("手掌大小", Group.BODY, .6f, 1.5f, 1f), FEET("腳掌大小", Group.BODY, .6f, 1.5f, 1f);
    enum class Group(val label: String) { EYES("眼睛"), IRIS("瞳孔"), BROWS("眉毛"), MOUTH("嘴巴"), SKIN("臉頰"), BODY("身體") }
}
/** Things chosen from a few shapes. */
enum class PupilShape(val label: String) { ROUND("圓形"), STAR("星星"), HEART("愛心"), CAT("貓眼"), DROP("水滴"), RING("光環") }
enum class MouthShape(val label: String) { SMILE("微笑"), CAT("貓嘴"), OPEN("張嘴"), SMALL("小嘴"), FANG("小虎牙"), SMIRK("壞笑") }
enum class Mark(val label: String) { NONE("無"), FRECKLES("雀斑"), STAR("星星"), HEART("愛心"), DROP("雨滴"), WHISKERS("鬍鬚"), PLASTER("繃帶"), STRIPES("條紋") }

/** How this buddy looks: every trait free, shapes by choice. [ownBody]: a colour of its own instead of the weather's. */
class Look {
    private val v = FloatArray(Trait.entries.size) { Trait.entries[it].usual }
    var pupil = PupilShape.ROUND; var mouth = MouthShape.SMILE; var mark = Mark.NONE; var ownBody = false
    /** The seventy moving faces from the widgets instead of a face of its own. */
    var classic = false
    operator fun get(t: Trait) = v[t.ordinal]
    operator fun set(t: Trait, x: Float) { v[t.ordinal] = if (x.isFinite()) x.coerceIn(t.low, t.high) else t.usual }
    fun copy(): Look = from(json())
    fun json(): JSONObject = JSONObject().apply { Trait.entries.forEach { put(it.name, get(it).toDouble()) }; put("pupil", pupil.name); put("mouth", mouth.name); put("mark", mark.name); put("ownBody", ownBody); put("classic", classic) }
    companion object {
        private inline fun <reified E : Enum<E>> pick(o: JSONObject, key: String, usual: E): E = enumValues<E>().firstOrNull { it.name == o.optString(key) } ?: usual
        fun from(o: JSONObject?): Look = Look().apply { if (o == null) return@apply; Trait.entries.forEach { t -> if (o.has(t.name)) set(t, o.optDouble(t.name, t.usual.toDouble()).toFloat()) }; pupil = pick(o, "pupil", pupil); mouth = pick(o, "mouth", mouth); mark = pick(o, "mark", mark); ownBody = o.optBoolean("ownBody"); classic = o.optBoolean("classic") }
        /** A new face at a throw: around the usual, now and then far from it. */
        fun random(r: kotlin.random.Random): Look = Look().apply { Trait.entries.forEach { t -> val wild = r.nextInt(5) == 0; val a = r.nextFloat(); val b = r.nextFloat(); val c = if (wild) a else (a + b) / 2f; set(t, if (t == Trait.IRIS_HUE || t == Trait.BODY_HUE) a * 360f else t.low + (t.high - t.low) * c) }
            if (get(Trait.LID) > .3f) set(Trait.LID, .1f); pupil = PupilShape.entries.random(r); mouth = MouthShape.entries.random(r); mark = Mark.entries.random(r); ownBody = r.nextBoolean() }
        /** Ready-made ones to start from. */
        val presets: List<Pair<String, Look>> by lazy { listOf("經典" to Look(),
            "甜甜" to Look().apply { set(Trait.EYE_SIZE, 1.28f); set(Trait.LASHES, .9f); set(Trait.IRIS_HUE, 335f); set(Trait.IRIS_LIGHT, .56f); set(Trait.BLUSH, .95f); set(Trait.BLUSH_SIZE, 1.35f); pupil = PupilShape.HEART; mouth = MouthShape.CAT; ownBody = true; set(Trait.BODY_HUE, 342f); set(Trait.BODY_LIGHT, .86f) },
            "酷酷" to Look().apply { set(Trait.EYE_TALL, .8f); set(Trait.EYE_TILT, 12f); set(Trait.LID, .26f); set(Trait.IRIS_HUE, 268f); set(Trait.BROW_THICK, .8f); set(Trait.BROW_TILT, 15f); mouth = MouthShape.SMIRK; set(Trait.BLUSH, .1f); ownBody = true; set(Trait.BODY_HUE, 228f); set(Trait.BODY_LIGHT, .55f) },
            "貓貓" to Look().apply { pupil = PupilShape.CAT; mouth = MouthShape.CAT; mark = Mark.WHISKERS; set(Trait.IRIS_HUE, 96f); set(Trait.IRIS_LIGHT, .58f); set(Trait.EYE_TILT, 9f); ownBody = true; set(Trait.BODY_HUE, 28f); set(Trait.BODY_LIGHT, .66f) },
            "星空" to Look().apply { pupil = PupilShape.STAR; mark = Mark.STAR; set(Trait.IRIS_HUE, 48f); set(Trait.IRIS_LIGHT, .6f); set(Trait.SHINE, 1f); ownBody = true; set(Trait.BODY_HUE, 252f); set(Trait.BODY_LIGHT, .6f); set(Trait.BODY_RICH, .7f) },
            "軟軟" to Look().apply { set(Trait.EYE_GAP, 1.22f); set(Trait.EYE_SIZE, .84f); set(Trait.LID, .22f); set(Trait.BODY_WIDE, 1.13f); set(Trait.BODY_TALL, .92f); mouth = MouthShape.SMALL; set(Trait.BLUSH_SIZE, 1.6f); ownBody = true; set(Trait.BODY_HUE, 158f); set(Trait.BODY_LIGHT, .86f); set(Trait.BODY_RICH, .45f) }) }
        fun hsl(h: Float, s: Float, l: Float, a: Int = 255): Int { val c = (1f - abs(2f * l - 1f)) * s; val hh = ((h % 360f) + 360f) % 360f / 60f; val x = c * (1f - abs(hh % 2f - 1f)); val m = l - c / 2f
            val (r, g, b) = when (hh.toInt()) { 0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x); 3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
            fun q(k: Float): Int { return ((k + m) * 255f + .5f).toInt().coerceIn(0, 255) }
            return (a shl 24) or (q(r) shl 16) or (q(g) shl 8) or q(b) }
    }
}

/** What the face is feeling; it changes the free face without changing whose face it is. */
internal enum class Feeling { CALM, HAPPY, LAUGH, FIERCE, HURT, SAD, SLEEPY, SHOCK, LOVE, PROUD, DIZZY, EAT, FOCUS;
    companion object { fun of(f: BuddyFace?): Feeling = when (f) { BuddyFace.LOVE, BuddyFace.HEART_POP, BuddyFace.KISS, BuddyFace.BLUSH, BuddyFace.DREAMY, BuddyFace.HUG, BuddyFace.NUZZLE -> LOVE; BuddyFace.HAPPY, BuddyFace.GRIN, BuddyFace.WINK, BuddyFace.CHEER, BuddyFace.EXCITED, BuddyFace.HYPER, BuddyFace.SPARKLE_EYES, BuddyFace.PLAY_BALL -> HAPPY; BuddyFace.GIGGLE, BuddyFace.TICKLE -> LAUGH
        BuddyFace.SLEEPY, BuddyFace.DOZE, BuddyFace.NOD, BuddyFace.BUBBLE, BuddyFace.RUB_EYES -> SLEEPY; BuddyFace.SAD, BuddyFace.LONELY, BuddyFace.TEARY, BuddyFace.SOB, BuddyFace.SIGH, BuddyFace.SNIFF, BuddyFace.GLOOMY, BuddyFace.HUNGRY -> SAD; BuddyFace.SCARED, BuddyFace.SHOCK, BuddyFace.WOW, BuddyFace.SURPRISED_HAPPY, BuddyFace.THUNDER_STARTLE -> SHOCK; BuddyFace.DIZZY, BuddyFace.DIZZY_HEAT -> DIZZY; BuddyFace.MUNCH, BuddyFace.DROOL -> EAT; else -> CALM } } }

/** The state of the skin in a close-up. All 0…1. */
internal class Skin(var sweat: Float = 0f, var rain: Float = 0f, var dust: Float = 0f, var frost: Float = 0f, var flush: Float = 0f, var scratches: Float = 0f, var rim: Int = 0xFFFFE0A8.toInt())

/** Draws the free face with (0, 0) between the eyes. [detail] 0: at play; 1: a close-up, with the light in the iris, single lashes and everything on the skin. */
internal object FreeFace {
    private val rad = PI.toFloat() / 180f
    private var irisKey = 0L; private var iris: android.graphics.Shader? = null
    fun draw(p: Pen, look: Look, feel: Feeling, t: Float, lx: Float, ly: Float, detail: Float = 0f, wide: Float = 1f, browInk: Int = 0) = with(p) {
        val size = 8.6f * look[Trait.EYE_SIZE]; val gap = 14.2f * look[Trait.EYE_GAP] * wide; val tall = look[Trait.EYE_TALL]; val high = look[Trait.EYE_HIGH]
        // Blinks now and then, twice in a row sometimes.
        val cycle = t % 4.3f; val blink = if (feel == Feeling.CALM || feel == Feeling.HAPPY || feel == Feeling.FOCUS || feel == Feeling.PROUD) maxOf(pulse(cycle, .16f), if ((t / 4.3f).toInt() % 3 == 1) pulse(cycle - .24f, .15f) else 0f) else 0f
        val open = (when (feel) { Feeling.LAUGH, Feeling.LOVE -> 0f; Feeling.SLEEPY -> .28f + .10f * wave(t, 3f); Feeling.HURT -> .0f; Feeling.SHOCK -> 1.18f; Feeling.FIERCE -> .82f; Feeling.FOCUS -> .88f; Feeling.SAD -> .84f; Feeling.EAT -> .0f; Feeling.HAPPY -> 1.04f; else -> 1f }) * (1f - blink) * (1f - look[Trait.LID])
        val ink = 0xFF2B2233.toInt()
        for (s in intArrayOf(-1, 1)) with(s * gap, high, -s * look[Trait.EYE_TILT]) {
            val rx = size * .86f; val ry = size * 1.10f * tall
            if (feel == Feeling.DIZZY) { val turn = t * 5f * s; stroke(ink, 1.7f) { for (i in 0..26) { val a = i * .48f + turn; val r = size * .92f * i / 26f; if (i == 0) moveTo(0f, 0f) else lineTo(cos(a) * r, sin(a) * r) } } }
            else if (open < .16f) {
                // Closed: arched up when glad, down when asleep, squeezed when it hurts.
                when (feel) { Feeling.HURT -> { stroke(ink, 2.2f) { moveTo(s * rx * .8f, -ry * .55f); lineTo(-s * rx * .55f, 0f); lineTo(s * rx * .8f, ry * .55f) } }
                    Feeling.LAUGH, Feeling.LOVE, Feeling.EAT -> stroke(ink, 2.3f) { moveTo(-rx, ry * .30f); quadTo(0f, -ry * .78f, rx, ry * .30f) }
                    else -> stroke(ink, 2.1f) { moveTo(-rx, -ry * .02f); quadTo(0f, ry * .46f, rx, -ry * .02f) } }
                if (look[Trait.LASHES] > .1f && feel != Feeling.HURT) lashes(p, s, rx, ry * .2f, look[Trait.LASHES], detail, true, ink)
            } else eye(p, look, s, rx, ry, open.coerceAtMost(1.2f), feel, t, lx, ly, detail, ink)
        }
        // Brows
        val thick = look[Trait.BROW_THICK]
        if (thick > .02f || feel == Feeling.FIERCE || feel == Feeling.SAD) for (s in intArrayOf(-1, 1)) { val mood = when (feel) { Feeling.FIERCE -> 20f; Feeling.FOCUS -> 11f; Feeling.SAD, Feeling.HURT -> -16f; Feeling.SHOCK -> -8f; Feeling.PROUD -> 6f; else -> 0f }; val up = when (feel) { Feeling.SHOCK -> -3.6f; Feeling.HAPPY, Feeling.LAUGH -> -1.4f; Feeling.FIERCE, Feeling.FOCUS -> 1.6f; else -> 0f }
            with(s * gap, high - size * 1.10f * tall - 4.4f + look[Trait.BROW_HIGH] + up, s * (look[Trait.BROW_TILT] + mood)) { val l = 6.6f * look[Trait.BROW_LONG]; val w = 1.1f + 2.3f * thick
                shape(if (browInk != 0) browInk else mixColor(ink, bodyInk, .35f)) { moveTo(-s * l, w * .5f); quadTo(-s * l * .1f, -w * 1.5f - 1f, s * l, w * .2f); quadTo(-s * l * .1f, w * .1f, -s * l, w * .5f); close() }
                if (detail > .4f) for (i in 0 until 16) { val u = i / 15f * 2f - 1f; line(u * l * .9f, .2f - (1f - u * u) * w * .7f, u * l * .9f + s * 1.4f, -.8f - (1f - u * u) * w * 1.1f, .22f, 0x8C2B2233.toInt()) } } }
        // Cheeks
        val b = look[Trait.BLUSH] * (if (feel == Feeling.LOVE) 1.6f else 1f); if (b > .02f) for (s in intArrayOf(-1, 1)) { val r = look[Trait.BLUSH_SIZE]; haze(s * (gap + 5.4f), high + 10.4f, 7.6f * r, 4.4f * r, Look.hsl(350f + look[Trait.BLUSH_HUE], .92f, .66f), (b * .95f).coerceAtMost(1f)); if (detail > .3f) for (i in -1..1) line(s * (gap + 5.4f) + i * 2.1f * r - .7f, high + 11.4f, s * (gap + 5.4f) + i * 2.1f * r + .7f, high + 9.4f, .45f, Look.hsl(346f + look[Trait.BLUSH_HUE], .8f, .55f, 120)) }
        marks(p, look, gap, high)
        mouth(p, look, feel, t, high + 11.6f + look[Trait.MOUTH_HIGH], detail, ink)
    }
    private const val bodyInk = 0xFF7A4B2A.toInt()
    private fun pulse(x: Float, w: Float) = if (x in 0f..w) sin(x / w * PI.toFloat()) else 0f

    private fun eye(p: Pen, look: Look, s: Int, rx: Float, ry: Float, open: Float, feel: Feeling, t: Float, lx: Float, ly: Float, detail: Float, ink: Int) = with(p) {
        val h = ry * open; val angry = if (feel == Feeling.FIERCE) .34f else if (feel == Feeling.FOCUS) .16f else if (feel == Feeling.SAD) -.26f else 0f
        val outline: android.graphics.Path.() -> Unit = { val inner = -s * rx; val outer = s * rx; moveTo(inner, h * .05f + h * angry); cubicTo(inner * .96f, -h * (1.22f - angry), outer * .70f, -h * (1.30f + angry), outer, -h * .10f); cubicTo(outer * .98f, h * .86f, outer * .42f, h * 1.04f, 0f, h * 1.02f); cubicTo(inner * .52f, h * 1.02f, inner * 1.02f, h * .72f, inner, h * .05f + h * angry); close() }
        shape(0xFFFDFDFF.toInt(), outline)
        val hue = look[Trait.IRIS_HUE]; val rich = look[Trait.IRIS_RICH]; val light = look[Trait.IRIS_LIGHT]; val ir = rx * .98f * look[Trait.IRIS_SIZE] * (if (feel == Feeling.SHOCK) .72f else if (feel == Feeling.HAPPY) 1.06f else 1f); val iy = ir * (ry / rx) * .92f
        val n = c.save(); path.rewind(); path.outline(); c.clipPath(path)
        // The ball of the eye is shaded under the lid.
        rect(-rx, -h * 1.3f, rx, -h * .35f, Pen.down(-h * 1.3f, -h * .35f, 0x667A86B8, 0x007A86B8))
        val x = lx * rx * .42f; val y = ly * h * .34f + h * .04f
        with(x, y, 0f, 1f, iy / ir) {
            val key = (hue.toInt().toLong() shl 40) or ((rich * 100).toLong() shl 24) or ((light * 100).toLong() shl 12) or (ir * 40).toLong()
            if (key != irisKey || iris == null) { irisKey = key; iris = Pen.down(-ir, ir, Look.hsl(hue, rich, light * .34f), Look.hsl(hue, rich, light * .82f), Look.hsl(hue + 14f, rich * .95f, (light * 1.45f).coerceAtMost(.90f))) }
            dot(0f, 0f, ir, iris!!)
            if (detail > .2f) { for (i in 0 until 40) { val a = i * 9f * rad + chance(i, 71) * .1f; val r0 = ir * (look[Trait.PUPIL] + .05f); val r1 = ir * (.80f + chance(i, 72) * .15f); line(cos(a) * r0, sin(a) * r0, cos(a) * r1, sin(a) * r1, ir * .022f, Look.hsl(hue + 22f * (chance(i, 73) - .3f), rich, (light * (1.15f + chance(i, 74) * .8f)).coerceAtMost(.95f), (110 * detail).toInt())) }
                ring(0f, 0f, ir * (look[Trait.PUPIL] + .10f), ir * .05f, Look.hsl(hue + 30f, rich, (light * 1.7f).coerceAtMost(.92f), (120 * detail).toInt())) }
            ring(0f, 0f, ir * .97f, ir * .09f, Look.hsl(hue, rich, light * .22f))
            val pr = ir * look[Trait.PUPIL]; val dark = Look.hsl(hue, rich * .6f, .06f)
            when (look.pupil) { PupilShape.ROUND -> dot(0f, 0f, pr, dark); PupilShape.STAR -> star(0f, 0f, pr * 1.35f, dark, turn = t * .3f); PupilShape.HEART -> heart(0f, 0f, pr * 1.15f, dark); PupilShape.CAT -> oval(0f, 0f, pr * .42f, pr * 1.65f, dark)
                PupilShape.DROP -> shape(dark) { moveTo(0f, -pr * 1.5f); cubicTo(pr * .4f, -pr * .7f, pr, -pr * .2f, pr, pr * .3f); cubicTo(pr, pr * 1.35f, -pr, pr * 1.35f, -pr, pr * .3f); cubicTo(-pr, -pr * .2f, -pr * .4f, -pr * .7f, 0f, -pr * 1.5f); close() }
                PupilShape.RING -> { ring(0f, 0f, pr, pr * .42f, dark); dot(0f, 0f, pr * .3f, dark) } }
        }
        val k = look[Trait.SHINE]; val tw = 1f + .06f * wave(t, 1.7f)
        if (k > .02f) { oval(x - ir * .34f, y - iy * .42f, ir * .32f * (.5f + .5f * k) * tw, iy * .30f * (.5f + .5f * k) * tw, 0xFFFFFFFF.toInt()); if (k > .3f) dot(x + ir * .36f, y + iy * .34f, ir * .15f * k, 0xE6FFFFFF.toInt()); if (k > .7f) dot(x + ir * .10f, y + iy * .58f, ir * .08f, 0xCCFFFFFF.toInt()); if (feel == Feeling.HAPPY || feel == Feeling.PROUD) star(x + ir * .30f, y - iy * .34f, ir * .22f * tw, 0xF2FFFFFF.toInt(), 4, .24f) }
        // Light through the lower half, and the wet line along the lid.
        oval(x, y + iy * .60f, ir * .66f, iy * .24f, Look.hsl(hue + 20f, rich, .86f, 70)); if (detail > .3f) oval(0f, h * .98f, rx * .8f, h * .07f, 0xB3FFFFFF.toInt())
        c.restoreToCount(n)
        // Upper lid: the heavy line, thicker outwards.
        val w = 1.5f + .5f * detail
        stroke(ink, w) { moveTo(-s * rx, h * .05f + h * angry); cubicTo(-s * rx * .96f, -h * (1.22f - angry), s * rx * .70f, -h * (1.30f + angry), s * rx, -h * .10f) }
        stroke(0x592B2233, .5f) { moveTo(s * rx * .96f, h * .2f); cubicTo(s * rx * .9f, h * .9f, s * rx * .4f, h * 1.05f, 0f, h * 1.03f) }
        if (detail > .3f) stroke(0x4D7A4B2A, .55f) { moveTo(-s * rx * .8f, -h * 1.02f); quadTo(s * rx * .2f, -h * 1.5f, s * rx * .98f, -h * .62f) }
        lashes(p, s, rx, h, look[Trait.LASHES], detail, false, ink)
        if (feel == Feeling.SAD) { val u = (t * .45f + (if (s > 0) .4f else 0f)) % 1f; dot(s * rx * .3f, h * 1.02f + u * 9f, 1.5f * (1f - u * .4f), 0xD98FD4FF.toInt()) }
    }
    private fun lashes(p: Pen, s: Int, rx: Float, h: Float, k: Float, detail: Float, shut: Boolean, ink: Int) { if (k < .06f) return; val n = 2 + (k * 3f + detail * 6f).toInt()
        for (i in 0 until n) { val u = i / n.toFloat(); val a = (if (shut) (18f + u * 44f) else (-6f - u * 74f)) * rad; val x = s * cos(a) * rx * 1.0f; val y = if (shut) sin(a) * h * 1.1f else sin(a) * h * 1.16f; val l = (1.6f + 3.6f * k) * (1f - u * .45f); val d = if (shut) (42f - u * 12f) * rad else (-28f - u * 38f) * rad
            p.stroke(ink, .95f - .35f * detail) { moveTo(x, y); quadTo(x + s * cos(d) * l * .7f, y + sin(d) * l * .4f, x + s * cos(d) * l, y + sin(d) * l) } } }
    fun mouth(p: Pen, look: Look, feel: Feeling, t: Float, y: Float, detail: Float, ink: Int) = with(p) {
        val w = 4.8f * look[Trait.MOUTH_WIDE]; val curl = look[Trait.MOUTH_CURL] * 2.6f
        when {
            feel == Feeling.HAPPY || feel == Feeling.LAUGH || feel == Feeling.PROUD && look.mouth == MouthShape.OPEN || feel == Feeling.SHOCK || feel == Feeling.EAT || look.mouth == MouthShape.OPEN && feel == Feeling.CALM -> { val o = when (feel) { Feeling.EAT -> .35f + .65f * abs(sin(t * 15f)); Feeling.SHOCK -> 1f; Feeling.LAUGH -> 1.05f + .15f * wave(t, .22f); Feeling.CALM -> .6f; else -> .95f }; val round = feel == Feeling.SHOCK; val ww = if (round) w * .52f else w * 1.12f; val hh = if (round) 5.2f else 6.4f * o
                val make: android.graphics.Path.() -> Unit = { if (round) addOval(-ww, y - hh * .5f, ww, y + hh, android.graphics.Path.Direction.CW) else { moveTo(-ww, y - 1f); quadTo(0f, y + .6f, ww, y - 1f); cubicTo(ww * .96f, y + hh * 1.05f, -ww * .96f, y + hh * 1.05f, -ww, y - 1f); close() } }
                shape(0xFF7A2036.toInt(), make); val n = c.save(); path.rewind(); path.make(); c.clipPath(path); oval(0f, y + hh * .86f, ww * .66f, hh * .42f, 0xFFFF7F96.toInt()); if (!round && o > .5f) rect(-ww * .6f, y - 2f, ww * .6f, y + .9f, -1, .8f); if (look.mouth == MouthShape.FANG) shape(-1) { moveTo(ww * .34f, y - .4f); lineTo(ww * .70f, y - .6f); lineTo(ww * .52f, y + 2.6f); close() }; c.restoreToCount(n); stroke(ink, 1.1f, make) }
            feel == Feeling.FIERCE -> { stroke(ink, 1.7f) { moveTo(-w * .8f, y + 1.6f); quadTo(0f, y - 1.2f, w * .8f, y + 1.2f) }; if (look.mouth == MouthShape.FANG) shape(-1) { moveTo(w * .1f, y + .2f); lineTo(w * .5f, y + .5f); lineTo(w * .3f, y + 2.6f); close() } }
            feel == Feeling.HURT || feel == Feeling.DIZZY -> stroke(ink, 1.6f) { moveTo(-w * .9f, y + 1f); quadTo(-w * .45f, y - 1.6f, 0f, y + 1f); quadTo(w * .45f, y + 3.4f, w * .9f, y + 1f) }
            feel == Feeling.SAD -> stroke(ink, 1.6f) { moveTo(-w * .7f, y + 2.2f); quadTo(0f, y - 1.4f, w * .7f, y + 2.2f) }
            feel == Feeling.SLEEPY -> oval(0f, y + 1f, 1.7f + .5f * wave(t, 3f), 1.4f + .8f * wave(t, 3f), 0xFF7A2036.toInt())
            look.mouth == MouthShape.CAT -> { stroke(ink, 1.6f) { moveTo(-w, y - .4f); quadTo(-w * .5f, y + curl + 1.2f, 0f, y - .3f); quadTo(w * .5f, y + curl + 1.2f, w, y - .4f) } }
            look.mouth == MouthShape.SMALL -> stroke(ink, 1.5f) { moveTo(-w * .36f, y); quadTo(0f, y + curl * .7f, w * .36f, y) }
            look.mouth == MouthShape.SMIRK -> stroke(ink, 1.6f) { moveTo(-w * .7f, y + .8f); quadTo(w * .2f, y + curl * .9f + .6f, w * .95f, y - 1.6f) }
            else -> { stroke(ink, 1.6f) { moveTo(-w * .85f, y); quadTo(0f, y + curl * 1.6f, w * .85f, y) }; if (look.mouth == MouthShape.FANG) shape(-1) { moveTo(w * .22f, y + curl * .62f); lineTo(w * .60f, y + curl * .40f); lineTo(w * .45f, y + curl * .5f + 2.6f); close() } }
        }
        if (detail > .5f) oval(0f, y + 5.6f, w * .5f, .9f, 0x337A2036)
    }
    fun marks(p: Pen, look: Look, gap: Float, high: Float) = with(p) { val k = look[Trait.MARKS]; if (k > .02f) faded(k) { when (look.mark) { Mark.NONE -> {}
        Mark.FRECKLES -> for (s in intArrayOf(-1, 1)) for (i in 0..4) dot(s * (gap * .72f + i * 1.9f), high + 9.4f + (if (i % 2 == 0) 0f else 1.8f), .62f, 0xB38A5230.toInt())
        Mark.STAR -> star(gap + 7f, high + 10f, 3.2f, 0xFFFFD34D.toInt(), turn = .2f); Mark.HEART -> heart(gap + 7f, high + 10f, 2.8f, 0xFFFF4F7E.toInt()); Mark.DROP -> { oval(gap + 6.6f, high + 11f, 1.9f, 2.6f, 0xFF4FB4FF.toInt()); dot(gap + 6f, high + 10.4f, .6f, -1) }
        Mark.WHISKERS -> for (s in intArrayOf(-1, 1)) for (i in -1..1) line(s * (gap + 6f), high + 9.6f + i * 2.4f, s * (gap + 15f), high + 8.8f + i * 3.9f, .85f, 0xCC5A4436.toInt())
        Mark.PLASTER -> with(gap + 5f, high + 9.6f, -24f) { rect(-5f, -1.9f, 5f, 1.9f, 0xFFF2C9A0.toInt(), 1.8f); rect(-1.8f, -1.9f, 1.8f, 1.9f, 0xFFFFE9D2.toInt()); for (i in 0..3) dot(-.8f + (i % 2) * 1.6f, -.8f + (i / 2) * 1.6f, .3f, 0xB3B07A4C.toInt()) }
        Mark.STRIPES -> for (s in intArrayOf(-1, 1)) for (i in 0..1) shape(0xB35A4AA0.toInt()) { val y = high + 7.6f + i * 3.6f; moveTo(s * (gap + 13f), y); quadTo(s * (gap + 7f), y + .4f, s * (gap + 3.6f), y + 1.6f); quadTo(s * (gap + 8f), y + 2f, s * (gap + 13f), y + 2f); close() } } } }

    /** Everything on the skin of a close-up, over the body's own outline [form] in its 100-unit box. */
    fun skin(p: Pen, form: Form, k: Skin, t: Float) = with(p) {
        val n = c.save(); c.clipPath(form.path)
        // Fine grain, and light that goes a little way in and comes out warm along the edge.
        for (i in 0 until 150) { val x = 14f + chance(i, 31) * 74f; val y = 18f + chance(i, 32) * 54f; dot(x, y, .16f + chance(i, 33) * .16f, if (i % 2 == 0) 0x24FFFFFF else 0x1F6A3A1A) }
        haze(18f, 40f, 24f, 34f, k.rim, .55f); haze(86f, 60f, 22f, 30f, 0xFFFF6A4A.toInt(), .20f + .25f * k.flush)
        if (k.flush > 0f) haze(50f, 56f, 40f, 20f, 0xFFFF4A4A.toInt(), .30f * k.flush)
        if (k.dust > 0f) for (i in 0 until (46 * k.dust).toInt()) dot(18f + chance(i, 41) * 66f, 22f + chance(i, 42) * 46f, .3f + chance(i, 43) * .8f, 0x808A6A44.toInt())
        if (k.frost > 0f) for (i in 0 until (14 * k.frost).toInt()) { val x = 20f + chance(i, 51) * 62f; val y = 22f + chance(i, 52) * 44f; for (j in 0 until 3) { val a = j * 1.0472f + i; val r = 1f + chance(i, 53) * 1.6f; line(x - cos(a) * r, y - sin(a) * r, x + cos(a) * r, y + sin(a) * r, .25f, 0xD9FFFFFF.toInt()) } }
        if (k.scratches > 0f) for (i in 0 until (5 * k.scratches + .5f).toInt()) { val x = 26f + chance(i, 61) * 48f; val y = 28f + chance(i, 62) * 34f; for (j in 0..1) line(x + j * 1.5f, y, x + 4f + j * 1.5f, y + 2.6f, .45f, 0xB3D8434F.toInt()) }
        for (i in 0 until (9 * k.sweat).toInt()) { val slow = .05f + chance(i, 81) * .05f; val u = (t * slow + chance(i, 82)) % 1f; bead(p, 22f + chance(i, 83) * 58f, 24f + u * 34f, 1f + chance(i, 84) * .9f, ease(u * 5f) * ease((1f - u) * 5f)) }
        for (i in 0 until (16 * k.rain).toInt()) { val u = (t * (.16f + chance(i, 91) * .22f) + chance(i, 92)) % 1f; val x = 16f + chance(i, 93) * 70f + sin(u * 9f + i) * .8f; val y = 16f + u * 56f; line(x, y - 7f * (1f - u * .4f), x, y, .55f, 0x40FFFFFF); bead(p, x, y, .8f + chance(i, 94) * .8f, 1f) }
        c.restoreToCount(n)
        stroke(form.path, mixColor(k.rim, -1, .35f), .55f)
    }
    private fun bead(p: Pen, x: Float, y: Float, r: Float, k: Float) = p.faded(k) { oval(x, y + r * .15f, r * .86f, r * 1.12f, 0x40204060); oval(x, y, r * .78f, r * 1.02f, 0x73E6F6FF); oval(x, y + r * .5f, r * .46f, r * .28f, 0x99FFFFFF.toInt()); dot(x - r * .26f, y - r * .42f, r * .22f, -1) }
}
