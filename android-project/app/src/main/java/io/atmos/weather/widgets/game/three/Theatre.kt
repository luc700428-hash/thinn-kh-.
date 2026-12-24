package io.atmos.weather.widgets.game.three

import io.atmos.weather.widgets.game.Act
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Which hair, ears and tail somebody has, how head and body are formed, and the second colour of the hair. */
class Form3(val bang: Int, val side: Int, val rear: Int, val ears: Int = 0, val tail: Int = 0, val clay: FloatArray = Sculpt.usual(), val tip: Int = 0xFFFFFF, val tipMix: Float = 0f, val streak: Float = 0f, val shine: Float = 1f, /** Built and dressed as a boy. */ val boy: Boolean = false) {
    companion object { private val BANG = intArrayOf(0, 1, 1, 2, 1, 2, 3, 0); private val SIDE = intArrayOf(0, 3, 1, 2, 2, 1, 0, 2)
        /** The eight hairstyles there were before hair was put together from pieces. */
        fun old(n: Int) = Form3(BANG[n.coerceIn(0, 7)], SIDE[n.coerceIn(0, 7)], n.coerceIn(0, 7))
        /** Hair that is tied up leaves the neck free: the cap reaches down there. */
        internal val UP = setOf(3, 4, 7, 8, 13, 14, 15)
        /** Cut short: a cap with a clean edge that leaves the ears free, unless long hair falls beside the face. */
        internal fun short(f: Form3) = f.rear >= 16 } }

/** Somebody of the traveller's kind: a head of clay of their own, a living face, hat and something in the hand. */
internal class Person3(m: Models3, faces: Faces3, fine: Int) {
    private val clay = Sculpt(m.hero["hero"]!!); val hero = Hero3(mapOf("hero" to clay.model), m.things); val cue = FaceCue(true); private val live = faces.live(fine, cue); private val things = m.things; private val extras = ArrayList<Figure>(); private var hat: Figure? = null; private var held: Figure? = null; private var glasses: Figure? = null; private var gear = ""; private var fit = SITS; private var curls = false; private var clock = 0f; private val HEAD = clay.model.bone("head"); private val HAND = clay.model.bone("handL"); private var puff = 1f
    fun dress(d: Dress3, weapon: String?) { d.hero.forEachIndexed { i, c -> hero.figure.color(i + 1, c) }; val f = d.form; val on = HashSet<String>(); on += "body"; on += if (f.boy) "his" else "her"; on += if (Form3.short(f)) "capshort" else if (f.rear in Form3.UP) "capfull" else "cap"; on += "bang${f.bang}"; on += "side${f.side}"; on += "rear${f.rear}"; on += "ear${f.ears}"; if (f.tail > 0) on += "tail${f.tail}"; if (d.cape) on += "cape"; if (d.plates) on += "plates"; hero.figure.shown = on; clay.shape(f.clay, on)
        val c = f.clay; fun g(k: Clay): Float { return c[k.ordinal] }; hero.headSize = g(Clay.HEAD_SIZE); hero.neckLong = g(Clay.NECK_LONG); hero.shoulders = g(Clay.SHOULDERS); hero.chestDeep = g(Clay.CHEST); hero.waist = g(Clay.WAIST); hero.hips = g(Clay.HIPS); hero.armLong = g(Clay.ARM_LONG); hero.armThick = g(Clay.ARM_THICK); hero.legLong = g(Clay.LEG_LONG); hero.legThick = g(Clay.LEG_THICK); hero.hairLong = g(Clay.HAIR_LONG); hero.hairWide = g(Clay.HAIR_WIDE); puff = 1f + .05f * g(Clay.HAIR_PUFF)
        hero.tall = d.heroTall; hero.wide = .5f + .5f * d.heroTall; val t = hero.figure.tip; t[0] = ((f.tip shr 16) and 255) / 255f; t[1] = ((f.tip shr 8) and 255) / 255f; t[2] = (f.tip and 255) / 255f; t[3] = f.tipMix; hero.figure.sheen[0] = f.streak; hero.figure.sheen[1] = f.shine; cue.look = d.heroLook; cue.hair = d.hairInk; hero.hold(weapon); curls = f.rear == 12 || f.rear == 21 }
    private companion object { /** The hats were made for the round companion: how large each has to be for a head with hair, how much higher it sits, and how far back. */ val SITS = floatArrayOf(1.0f, 0f, 0f)
        val FITS = mapOf("antler" to floatArrayOf(.95f, -.010f, .010f), "beanie_blue" to floatArrayOf(1.02f, .006f, 0f), "beanie_red" to floatArrayOf(1.02f, .006f, 0f), "bunny" to floatArrayOf(1.10f, .004f, .006f), "cap" to floatArrayOf(.98f, .004f, .006f), "cat" to floatArrayOf(1.02f, .004f, .006f), "chef" to floatArrayOf(1.20f, .030f, .010f), "crown" to floatArrayOf(1.05f, .030f, 0f), "dragon" to floatArrayOf(.86f, 0f, 0f), "flower" to floatArrayOf(1.0f, .012f, 0f), "grad" to floatArrayOf(1.16f, .028f, 0f), "halo" to floatArrayOf(.95f, .010f, 0f), "helmet" to floatArrayOf(.72f, .070f, 0f), "jester" to floatArrayOf(.92f, .010f, 0f), "laurel" to floatArrayOf(1.06f, .006f, 0f), "party" to floatArrayOf(.72f, .040f, .010f), "pomelo" to floatArrayOf(1.02f, .012f, 0f), "pumpkin" to floatArrayOf(1.14f, .030f, 0f), "rainhat" to floatArrayOf(.86f, .012f, 0f), "santa" to floatArrayOf(1.04f, .008f, 0f), "sprout" to floatArrayOf(.80f, .014f, 0f), "starcrown" to floatArrayOf(1.05f, .030f, 0f), "straw" to floatArrayOf(1.14f, .018f, 0f), "wizard" to floatArrayOf(1.14f, .018f, 0f)) }
    /** Hat, glasses and what is carried, by the names the shop has for them. */
    fun carry(hatId: String?, glassesId: String?, holdId: String?) { val k = "$hatId|$glassesId|$holdId"; if (k == gear) return; gear = k; fit = FITS[hatId] ?: SITS; fun f(n: String?): Figure? { return n?.let { things[it] }?.let { q -> Figure(q).apply { outline = .8f } } }; hat = f(hatId?.let { "hat_$it" }); glasses = f(glassesId?.let { "glasses_$it" }); held = f(holdId?.let { "hold_$it" }); extras.clear(); listOfNotNull(hat, glasses, held).forEach { extras += it } }
    fun update(dt: Float) { clock += dt; cue.time = clock; hero.update(dt); live.next(dt); hero.figure.face = live.id; fun on(g: Figure?, bone: Int, x: Float, y: Float, z: Float, k: Float, tilt: Float = 0f) { g ?: return; val q = hero.figure.model.bones[bone]; M4.mul(g.at, hero.figure.at, hero.figure.bone(bone)); M4.move(g.at, x - q.x, y - q.y, z - q.z); if (tilt != 0f) M4.rotX(g.at, tilt); M4.scale(g.at, k); g.still(); g.visible = hero.figure.visible; g.fade = hero.figure.fade }
        on(hat, HEAD, 0f, 1.482f + fit[1] + (if (curls) .030f else 0f), -.024f + fit[2], fit[0] * puff * (if (curls) 1.17f else 1f), -.10f); on(glasses, HEAD, 0f, 1.272f, .142f, .47f); held?.let { h -> val a = hero.figure.bone(HAND); val f = hero.figure.at; h.at[0] = 1f; M4.one(h.at); val q = FloatArray(4); M4.point(a, 0f, -.045f, .01f, q); M4.point(f, q[0], q[1], q[2], q); M4.move(h.at, q[0], q[1], q[2]); M4.rotY(h.at, hero.yaw + .25f); M4.rotZ(h.at, -.06f + .03f * sin(clock * 1.6f)); M4.scale(h.at, .82f * hero.size); h.still(); h.visible = hero.figure.visible; h.fade = hero.figure.fade } }
    /** How high the eyes are, a little higher under a hat: where a picture of this person looks. */ val eyes: Float get() = (.62f + .66f * hero.tall) * hero.size + (if (hat != null) .05f else 0f)
    fun put(l: MutableList<Figure>) { l += hero.figure; hero.weapon?.let { l += it }; l.addAll(extras) }
    /** Where the face is in the world. */
    fun face(out: FloatArray) { val b = hero.figure.bone(HEAD); M4.point(b, 0f, .155f, .05f, out); M4.point(hero.figure.at, out[0], out[1], out[2], out) }
}

/** Somebody met on the road: how they look and what they carry. */
class Guest3(val dress: Dress3, val hat: String? = null, val glasses: String? = null, val hold: String? = null, val size: Float = 1f)

/**
 * One line of a story as it is played. [who] speaks or is looked at – n the road, g the guest, m the
 * companion, h the traveller, b the beast – with the expression [mien] and the movement [act]. [place]: 0 the
 * first line of a scene, 1 in the middle, 2 the last. [beast]: 0 none about, 1 furious, 2 at peace.
 */
class Cue3(val who: Char, val mien: String?, val act: String?, val seq: Int, val place: Int = 1, val beast: Int = 0)

/**
 * The theatre: every line of a story is a picture of its own. Whoever speaks is seen from close by, the
 * others listen and show what they think of it; the road is seen from far; a beast from low down over the
 * shoulders of those who stand before it. The eye cuts from one picture to the next and never stands quite
 * still in between.
 */
internal class TaleWorld : Base3() {
    @Volatile var cue = Cue3('n', null, null, 0, 0); @Volatile var guest: Guest3? = null; @Volatile var beastId = "puff"; @Volatile var bottom = .34f; /** The words are still being said. */ @Volatile var saying = false; @Volatile var tired = false; @Volatile var camp = false
    /** Where the sign beside the head of whoever feels something goes: the middle of the face and half the size of the head, on the picture. */
    @Volatile var airX = -1f; @Volatile var airY = 0f; @Volatile var airU = 0f
    private var seen = -1; private var g: Person3? = null; private var gFrom: Guest3? = null; private var beast: Beast3? = null; private val r = Random(3); private var since = 0f; private var cut = Cut(); private var guestSeen = false; private var talkIn = 0f; private val a = FloatArray(4); private val b = FloatArray(4); private lateinit var maker: () -> Person3
    private class Cut { var x = 0f; var y = 1f; var z = 4f; var tx = 0f; var ty = .8f; var tz = 0f; var fov = 36f; /** Where it glides to while the line lasts. */ var dx = 0f; var dy = 0f; var dz = 0f; var turn = 0f; var near = 0f; var soft = .5f; var deep = 1f }
    override fun enter(m: Models3, faces: Faces3) { maker = { Person3(m, faces, 640) }; g = null; gFrom = null; seen = -1; super.enter(m, faces) }
    override fun ready() { beast = null }
    private fun clip(act: String?, mien: String?, again: Int): String = when (act) { "talk" -> when (mien) { "sad", "tired", "regret", "wistful", "lonely", "disappointed" -> "low"; "shy", "awkward", "nervous", "sorry", "whisper", "embarrassed" -> "shy"; "proud", "brave", "determined", "confident" -> "brave"; "think", "confused", "plan" -> "think"; "excited", "amazed", "beam", "laugh" -> "tell"; else -> if (again % 2 == 0) "talk" else "tell" }
        "look" -> when (mien) { "think", "plan", "suspicious", "observe", "curious", "confused", "calculating" -> "think"; "listen" -> "listen"; "sad", "worried", "tired", "regret", "wistful" -> "low"; "surprised", "startled", "shock", "scared" -> "startle"; "brave", "determined", "proud" -> "brave"; "shy", "awkward", "nervous" -> "shy"; "amazed", "starry" -> "point"; else -> "look" }
        "wave" -> if (mien == "serious" || mien == "determined" || mien == "calm") "bow" else "wave"; "cheer" -> if (mien == "laugh" || mien == "giggle") "laugh" else "cheer"; "spin" -> "cheer"; "jump" -> "startle"; "give", "hug", "pet", "sit", "stretch" -> act; "roar" -> "startle"; "cry" -> "cry"; "clap" -> "clap"; "nod" -> "nod"; else -> "idle" }
    private fun mateAct(act: String?, mien: String?): Act = when (act) { "talk" -> Act.TALK; "wave" -> Act.WAVE; "cheer" -> if (mien == "laugh" || mien == "giggle") Act.LAUGH else Act.CHEER; "spin" -> Act.SPIN; "hug" -> Act.HUG; "pet" -> Act.PET; "sit" -> Act.SIT; "jump", "roar" -> Act.STARTLE; "give" -> Act.POINT; "look" -> when (mien) { "surprised", "startled", "shock", "amazed" -> Act.STARTLE; "sad", "worried", "tired" -> Act.SHY; "nervous", "scared", "shiver" -> Act.SHIVER; "listen", "think", "curious", "suspicious", "observe" -> Act.THINK; "starry" -> Act.POINT; else -> Act.IDLE }; else -> Act.IDLE }
    /** What the others show while somebody has their say. */
    private fun answer(mien: String?): String = when (mien) { "sad", "regret", "tired", "lonely", "wistful", "teary" -> "worried"; "laugh", "beam", "giggle", "grin", "excited", "love" -> "smile"; "shock", "startled", "scared" -> "surprised"; "whisper", "listen" -> "listen"; "confused", "think", "suspicious" -> "curious"; "happytears", "touched" -> "gentle"; else -> "calm" }
    private fun face(from: FloatArray, to: FloatArray, yaw: Float, out: FloatArray) { val dx = to[0] - from[0]; val dz = to[2] - from[2]; var q = atan2(dx, dz) - yaw; while (q > 3.1416f) q -= 6.2832f; while (q < -3.1416f) q += 6.2832f; out[0] = q / RAD; out[1] = -atan2(to[1] - from[1], sqrt(dx * dx + dz * dz)) / RAD }
    private val look = FloatArray(2)

    /** Comes in at an even walk and slows down over the last steps. */
    private fun arrive(t: Float): Float { val u = clamp(t); val e = .72f; val v = 1f / (e + (1f - e) * .5f); return if (u < e) v * u else { val q = (u - e) / (1f - e); v * e + v * (1f - e) * (q - q * q * .5f) } }
    override fun step(dt: Float, w: Int, h: Int) { world(); clock += dt; since += dt; val s = scene; val aspect = w / h.toFloat(); val tall = clamp((1.05f - aspect) / .55f); val c = cue; val hero = cast.hero; val mate = cast.mate; val spec = guest; s.flash[3] = 0f
        if (spec !== gFrom) { gFrom = spec; if (spec != null) { val q = g ?: maker().also { g = it }; q.dress(spec.dress, null); q.carry(spec.hat, spec.glasses, spec.hold); q.hero.size = spec.size; q.hero.play("idle", "idle") }; guestSeen = false }; val p = if (spec != null) g else null
        if (c.seq != seen) { seen = c.seq; since = 0f; block(c, p, tall); hero.still(); p?.hero?.still() }
        // Whoever comes in walks in; whoever leaves turns round once more.
        val foe = c.beast > 0; val coming = c.place == 0 && c.who != 'b' && !tired && !camp; val k = if (coming) arrive(since / 2.7f) else 1f; val leaving = c.place == 2 && c.who == 'g' && since > 2.4f
        if (coming && since < 2.7f) { if (hero.doing != "walk") hero.play("walk", "walk", .05f); hero.x = lerp(-2.0f, spotH[0], k); hero.z = lerp(.35f, spotH[2], k); hero.yaw = lerp(atan2(spotH[0] + 2.0f, spotH[2] - .35f), yawH, smooth((since - 2.0f) / .7f)); mate.x = lerp(-1.25f, spotM[0], k); mate.z = lerp(.75f, spotM[2], k) } else { if (coming && hero.doing == "walk") { hero.play(if (c.who == 'h') clip(c.act, c.mien, c.seq) else "idle", "idle", .28f) }; hero.x = spotH[0]; hero.z = spotH[2]; hero.yaw = yawH; mate.x = spotM[0]; mate.z = spotM[2] }
        mate.hover = if (camp) 0f else .34f; mate.size = if (camp) .72f else .68f; mate.yaw = yawM; hero.windX = s.mood.wind[0]; hero.windZ = s.mood.wind[1]
        p?.hero?.let { q -> if (leaving) { val u = since - 2.4f; if (q.doing != "walk") q.play("walk", "walk", .35f); q.yaw += (1.9f - q.yaw) * (1f - exp(-dt * 4f)); q.x += dt * .85f * smooth(u / .8f); q.z -= dt * .30f * smooth(u / .8f); q.figure.fade = 1f - smooth((u - 3.2f) / 1.4f) } else { q.x = spotG[0]; q.z = spotG[2]; q.yaw = yawG; q.figure.fade = 1f }; q.windX = s.mood.wind[0]; q.windZ = s.mood.wind[1] }
        // Everybody looks at whoever is speaking; the speaker at those who listen.
        val at = if (foe && c.who != 'm') floatArrayOf(2.25f, 1.0f, -.75f) else when (c.who) { 'g' -> if (p != null) floatArrayOf(p.hero.x, 1.28f * p.hero.size, p.hero.z) else floatArrayOf(.7f, 1.2f, .4f); 'm' -> floatArrayOf(mate.x, .72f, mate.z); 'h' -> floatArrayOf(hero.x, 1.28f, hero.z); 'b' -> floatArrayOf(2.25f, 1.0f, -.75f); else -> floatArrayOf(1.8f + .5f * sin(clock * .5f), 1.35f, 1.9f) }
        val mood = if (tired) "tired" else c.mien ?: "calm"; val back = if (tired) "worried" else answer(c.mien); val all = c.who == 'n' || c.who == 'b'; val shared = if (c.who == 'b') (if (c.beast == 1) "startled" else "gentle") else mood
        fun turn(q: Hero3, cu: FaceCue, speaking: Boolean) { a[0] = q.x; a[1] = 1.28f * q.size; a[2] = q.z; if (speaking && !all) { val o = if (q === hero) (if (p != null) floatArrayOf(p.hero.x, 1.28f, p.hero.z) else floatArrayOf(mate.x, .75f, mate.z)) else floatArrayOf(hero.x * .7f + mate.x * .3f, 1.1f, hero.z); face(a, o, q.yaw, look) } else face(a, at, q.yaw, look); val still = q.doing == "think" || q.doing == "low" || q.doing == "cry" || q.doing == "shy"; /* Whoever is seen from close by keeps the face open to the audience; the eyes do the looking. */ val kk = if (speaking && !all) .30f else if (still) .35f else .8f; val sway = 3f * sin(clock * .7f + q.x * 3f); q.lookYaw = (look[0] * kk).coerceIn(-52f, 52f) + sway; q.lookPitch = (look[1] * kk).coerceIn(-22f, 20f); cu.lx = (look[0] / 60f).coerceIn(-1f, 1f); cu.ly = (look[1] / 40f).coerceIn(-1f, 1f); cu.detail = .8f }
        turn(hero, cast.heroCue, c.who == 'h'); cast.heroCue.feel = if (c.who == 'h' || all) (if (c.who == 'b' && c.beast == 1) "determined" else shared) else back; cast.heroCue.talk = c.who == 'h' && saying
        p?.let { q -> turn(q.hero, q.cue, c.who == 'g'); q.cue.feel = if (c.who == 'g') mood else if (all) (if (c.who == 'b') (if (c.beast == 1) "nervous" else "relieved") else shared) else back; q.cue.talk = c.who == 'g' && saying }
        cast.mateCue.feel = if (c.who == 'm' || all) shared else back; cast.mateCue.moving = null; cast.mateCue.talk = c.who == 'm' && saying; a[0] = mate.x; a[1] = .7f; a[2] = mate.z; face(a, if (c.who == 'm') floatArrayOf(s.eye.x, s.eye.y, s.eye.z) else at, mate.yaw, look); cast.mateCue.lx = (look[0] / 60f).coerceIn(-1f, 1f); cast.mateCue.ly = (look[1] / 40f).coerceIn(-1f, 1f); cast.mateCue.detail = .7f
        // Goes on talking with the hands for as long as the words last.
        if (saying && (c.act == "talk" || c.act == null) && since > 1.7f) { talkIn -= dt; if (talkIn <= 0f) { talkIn = 2.3f + r.nextFloat(); when (c.who) { 'g' -> p?.hero?.let { if (it.doing == "idle") it.play(if (r.nextBoolean()) "talk" else "tell", "idle", .2f) }; 'h' -> if (hero.doing == "idle") hero.play(if (r.nextBoolean()) "talk" else "nod", "idle", .2f); 'm' -> if (mate.act == Act.IDLE) mate.play(Act.TALK) } } }
        mate.update(dt); hero.update(dt); cast.update(dt, s); p?.update(dt)
        val l = s.figures; l.clear(); cast.put(l); p?.put(l)
        if (foe) { val q = beast?.takeIf { it.id == beastId } ?: Beast3(m.folk, beastId, true).also { beast = it }; q.x = 2.25f; q.z = -.75f; q.yaw = -1.25f; q.angry = if (c.beast == 1) .55f + .45f * sin(clock * .9f) else 0f; if (c.act == "roar" && since in .5f..1.6f) { q.angry = 1f; s.rush[0] = .5f; s.rush[1] = .45f; s.rush[2] = .10f * smooth((since - .5f) * 5f) * smooth((1.6f - since) * 3f) } else s.rush[2] = 0f; q.update(dt); l += q.figure; if (c.beast == 2 && r.nextFloat() < dt * 9f) s.sparks.add(Sparks3.GLOW, q.x + (r.nextFloat() - .5f) * 1.2f, .3f + 1.3f * r.nextFloat(), q.z + .5f, 0f, .35f, 0f, .05f, 2f, 0xFFF0B0, .9f) } else { beast = null; s.rush[2] = 0f }
        weather.step(dt); s.focus[0] = .3f; s.focus[1] = .6f; s.focus[2] = 0f; s.reach = 5.5f; s.dark = 0f; view(dt, c); engines(dt); p?.let { scene.physics.movers[2].at(it.hero.x, 0f, it.hero.z, .17f, 1.4f) } ?: run { scene.physics.movers[2].on = false }; sparks(dt); sign(c, p) }
    private val spotH = FloatArray(3); private val spotM = FloatArray(3); private val spotG = FloatArray(3); private var yawH = 0f; private var yawM = 0f; private var yawG = 0f
    private fun FloatArray.at(x: Float, z: Float) { this[0] = x; this[2] = z }
    /** Where everybody stands for this line, what they begin to do, and from where one sees it. */
    private fun block(c: Cue3, p: Person3?, tall: Float) { val hero = cast.hero; val mate = cast.mate; val foe = c.beast > 0
        if (foe) { spotH.at(-.62f, .05f); yawH = 1.25f; spotM.at(-.02f, .55f); yawM = 1.15f; spotG.at(-1.45f, -.30f); yawG = 1.30f }
        else if (camp) { spotH.at(-.55f, .05f); yawH = .95f; spotM.at(.55f, .30f); yawM = -.5f }
        else if (p != null) { spotH.at(-.62f, .02f); yawH = .62f; spotM.at(-.05f, .42f); yawM = if (c.who == 'g') .55f else .05f; spotG.at(.70f, -.02f); yawG = -.58f }
        else { spotH.at(-.44f, 0f); yawH = .42f; spotM.at(.42f, .22f); yawM = -.30f }
        val own = clip(c.act, c.mien, c.seq); val echo = when (c.mien) { "laugh", "giggle", "beam" -> "laugh"; "sad", "regret" -> "low"; else -> null }
        if (tired) hero.play("down", "down", .2f) else if (camp) hero.play("sit", "sit", .2f) else when (c.who) { 'h' -> hero.play(own, "idle", .16f, again = true); 'n' -> if (c.act == "look" || c.act == null) hero.play(if (c.act == null) "idle" else own, "idle", .16f) else hero.play(own, "idle", .16f, again = true); 'b' -> hero.play(if (c.beast == 1) "startle" else "idle", if (c.beast == 1) "brave" else "idle", .1f, again = true); else -> hero.play(if (echo != null && c.seq % 2 == 0) echo else if (c.seq % 3 == 1) "nod" else "idle", "idle", .2f) }
        mate.play(if (c.who == 'm') mateAct(c.act ?: "talk", c.mien) else if (c.who == 'n') mateAct(c.act, c.mien) else if (c.who == 'b') (if (c.beast == 1) Act.STARTLE else Act.CHEER) else if (c.mien == "laugh" || c.mien == "beam") Act.LAUGH else Act.IDLE, blend = .14f)
        p?.hero?.let { if (c.who == 'g') it.play(own, "idle", .16f, again = true) else if (c.who == 'b') it.play(if (c.beast == 1) "startle" else "clap", "idle", .1f, again = true) else if (c.who == 'n' && c.act != null && c.act != "look") it.play(own, "idle", .2f, again = true) else it.play(if (c.seq % 3 == 2) "nod" else "idle", "idle", .2f) }
        val odd = c.seq % 2 == 1; val q = Cut(); val away = 1f + .42f * tall
        /** A picture of what is at (x, y, z), [far] away, seen from [turn] and [high] above it. */
        fun of(x: Float, y: Float, z: Float, far: Float, turn: Float, high: Float, fov: Float, soft: Float, deep: Float, push: Float = -.05f, slide: Float = .05f, group: Boolean = true) { val d = far * (if (group) away else 1f + .12f * tall); q.x = x + sin(turn) * d; q.y = y + high; q.z = z + cos(turn) * d; q.tx = x; q.ty = y; q.tz = z; q.fov = fov; q.near = d; q.soft = soft; q.deep = deep; q.dx = sin(turn) * d * push + cos(turn) * slide; q.dz = cos(turn) * d * push - sin(turn) * slide; q.dy = 0f }
        when {
            tired -> { of(-.2f, .35f, .1f, 3.4f, .5f, 1.5f, 38f, .35f, 1.2f) }
            camp -> { of(.45f, .62f, -.35f, 4.1f, .03f, .42f, 40f, .40f, 1.6f, -.03f, .10f) }
            c.who == 'b' || foe && c.who == 'n' -> if (odd && c.beast == 1) of(2.05f, 1.05f, -.75f, 3.2f, -.62f, -.62f, 40f, .45f, 1.3f, -.07f, .10f) else { of(.92f, .80f, -.25f, 4.4f, -.60f, -.10f, 42f, .30f, 2.4f, -.06f, .12f) }
            c.who == 'g' && p != null -> if (c.place == 0) { of(.1f, .80f, .1f, 4.3f, -.28f, .25f, 38f, .40f, 1.4f, -.10f, .16f) } else if (odd) { of(p.hero.x, p.eyes - .12f, p.hero.z, 2.35f, -.42f, .10f, 31f, .85f, .55f, -.07f, .06f, false) } else { q.x = -.92f; q.y = 1.42f; q.z = 1.42f; q.tx = .52f; q.ty = p.eyes - .16f; q.tz = 0f; q.fov = 36f + 4f * tall; q.near = 2.1f; q.soft = .8f; q.deep = .7f; q.dx = .10f; q.dz = -.10f }
            c.who == 'm' -> of(spotM[0], .66f, spotM[2], if (odd) 1.95f else 2.25f, if (odd) .24f else -.20f, if (odd) .02f else .20f, 32f, .85f, .5f, -.06f, .06f, false)
            c.who == 'h' -> of(spotH[0], 1.14f, spotH[2], 2.25f, if (odd) .62f else .30f, if (odd) .12f else -.12f, 32f, .85f, .55f, -.06f, -.06f, false)
            c.place == 2 -> { of(.05f, .82f, 0f, 3.9f, .10f, .20f, 38f, .30f, 1.6f, .22f, 0f); q.dy = .75f }
            c.place == 0 -> { of(.0f, .74f, .1f, 5.0f, .46f, .85f, 40f, .30f, 1.8f, -.22f, -.55f); q.dy = -.45f }
            odd -> { of(.05f, .84f, .1f, 3.6f, -.42f, -.30f, 40f, .40f, 1.3f, -.04f, .16f) }
            else -> { of(.0f, .84f, .1f, 3.9f, .40f, .40f, 38f, .40f, 1.4f, -.07f, -.14f) } }
        // On a tall screen the words lie below: what matters moves up.
        cut = q; val low = q.near * (.06f + .13f * tall); q.ty -= low; q.y -= low * .30f; again3 = true }
    private var again3 = false
    private fun view(dt: Float, c: Cue3) { val q = cut; val long = if (c.place == 1) 9f else 5.5f; val u = (since / long).coerceAtMost(1f); val k = 1f - (1f - u) * (1f - u); val hand = .012f; val bx = hand * sin(clock * .9f) + hand * .5f * sin(clock * 2.3f); val by = hand * .8f * sin(clock * 1.1f + 1f); if (again3) { again3 = false; free() }
        eye(q.x + q.dx * k + bx, q.y + q.dy * k + by, q.z + q.dz * k, q.tx + bx * .4f, q.ty, q.tz, q.fov, dt, 9f); val e = scene.eye; scene.sharpAt = sqrt((e.x - q.tx) * (e.x - q.tx) + (e.y - q.ty) * (e.y - q.ty) + (e.z - q.tz) * (e.z - q.tz)); scene.soft = q.soft; scene.depthOf = q.deep }
    /** Tells the page where to draw what floats beside a head. */
    private fun sign(c: Cue3, p: Person3?) { val e = scene.eye; val who = if (c.who == 'g' && p != null) p else null; var up = .19f; if (who != null) who.face(a) else if (c.who == 'h' || c.who == 'n' && c.seq % 2 == 1) cast.person.face(a) else { cast.mate.figure.anchor("face", a); up = .30f * cast.mate.size }; if (since < .35f || !e.see(a[0], a[1], a[2], b)) { airX = -1f; return }; val x = b[0]; val y = b[1]; if (!e.see(a[0], a[1] + up, a[2], b)) { airX = -1f; return }; airX = x; airY = y; airU = abs(b[1] - y) }
}
