package io.atmos.weather.widgets.game.three

import io.atmos.weather.widgets.game.Act
import io.atmos.weather.widgets.game.Sky
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** All shapes from the workshop, once they are read. */
class Models3(hero: () -> Map<String, Model>, folk: () -> Map<String, Model>, things: () -> Map<String, Model>, props: () -> Map<String, Model>) { constructor(hero: Map<String, Model>, folk: Map<String, Model>, things: Map<String, Model>, props: Map<String, Model>) : this({ hero }, { folk }, { things }, { props })
    /** Each is read when it is first asked for: a stage that needs none of them opens at once. */ val hero by lazy(hero); val folk by lazy(folk); val things by lazy(things); val props by lazy(props); fun all() { hero.size; folk.size; things.size; props.size } }

/** What a face shows; the app paints it beside the stage's thread. Names as in Feeling and BuddyFace. */
class FaceCue(val hero: Boolean) { @Volatile var look: Any? = null; @Volatile var feel: String? = null; @Volatile var moving: String? = null; @Volatile var lx = 0f; @Volatile var ly = 0f; @Volatile var detail = .4f; @Volatile var hair = 0; @Volatile var time = 0f; @Volatile var middle = .46f; /** Is saying something right now. */ @Volatile var talk = false }
interface Faces3 { fun live(size: Int, cue: FaceCue): Live; interface Live { val id: Int; fun next(dt: Float) } }

/** Something that lives on a stage. Everything here is called on the stage's own thread. */
interface World3 { val scene: Scene3; fun enter(m: Models3, faces: Faces3); fun step(dt: Float, w: Int, h: Int) }

/** How the traveller and the companion look right now: made from the save on the page's side, never changed afterwards. */
class Dress3(val body: Int, val colors: IntArray, val look: Any?, val worn: Map<String, String>, val wide: Float, val tall: Float, val hands: Float, val feet: Float, val hero: IntArray, val heroLook: Any?, val hair: Int, val hairInk: Int, val cape: Boolean, val plates: Boolean, val weapon: String?, val heroTall: Float = 1f, val form: Form3 = Form3.old(hair), /** What the traveller wears on the head and over the eyes, by the shop's names. */ val heroHat: String? = null, val heroGlasses: String? = null)

/** The two of them, dressed, with living faces. */
internal class Cast3(private val m: Models3, faces: Faces3, heroFine: Int = 768, mateFine: Int = 512) {
    val person = Person3(m, faces, heroFine); val hero get() = person.hero; val mate = Spirit3(m.folk, m.things); val heroCue get() = person.cue; val mateCue = FaceCue(false); private val mf = faces.live(mateFine, mateCue); private var now: Dress3? = null; private var clock = 0f; private val r = Random(11); private var aura: String? = null; private var auraIn = 0f; var armed = false
    fun dress(d: Dress3) { if (d === now) return; now = d; mate.body = Spirit3.Body.entries[d.body]; d.colors.forEachIndexed { i, c -> mate.figure.color(i + 1, c) }; mate.wide = d.wide; mate.tall = d.tall; mate.hands = d.hands; mate.feet = d.feet; mate.wear(d.worn["HAT"], d.worn["GLASSES"], d.worn["NECK"], d.worn["HAND"]); aura = d.worn["AURA"]; mateCue.look = d.look; mateCue.middle = if (d.body == 1) .50f else .46f
        person.dress(d, if (armed) d.weapon ?: "stick" else null); person.carry(d.heroHat, d.heroGlasses, null) }
    fun update(dt: Float, s: Scene3) { clock += dt; mateCue.time = clock; mf.next(dt); person.update(dt); mate.figure.face = mf.id; shine(dt, s) }
    fun put(list: MutableList<Figure>, withHero: Boolean = true, withMate: Boolean = true) { if (withHero) person.put(list); if (withMate) { list += mate.figure; list.addAll(mate.extras) } }
    /** The light round the companion: leaves, hearts, a small galaxy. */
    private fun shine(dt: Float, s: Scene3) { val a = aura ?: return; auraIn -= dt; if (auraIn > 0f) return; auraIn = when (a) { "galaxy" -> .035f; "fireworks" -> .55f; "snow", "petals", "leaves" -> .10f; else -> .16f }; val q = r.nextFloat() * 6.283f; val k = mate.size; val x = mate.x + cos(q) * .42f * k; val z = mate.z + sin(q) * .42f * k; val y = mate.y + mate.hover * k + (.1f + .8f * r.nextFloat()) * k; val p = s.sparks
        when (a) { "bubbles" -> p.add(Sparks3.BUBBLE, x, y, z, 0f, .16f, 0f, .05f * k * (.6f + r.nextFloat()), 2.2f, 0xEAF8FF, .9f); "leaves" -> p.add(Sparks3.PETAL, x, y + .4f * k, z, .1f, -.22f, 0f, .055f * k, 2.4f, if (r.nextBoolean()) 0xE8863A else 0xF0B440, 1f, 0f, 0f, 0f, 2.5f); "petals" -> p.add(Sparks3.PETAL, x, y + .4f * k, z, .12f, -.18f, 0f, .050f * k, 2.6f, 0xFFC2DA, 1f, 0f, 0f, 0f, 2f); "love" -> p.add(Sparks3.HEART, x, y, z, 0f, .28f, 0f, .06f * k, 1.6f, 0xFF6A92, 1f); "notes" -> p.add(Sparks3.GLINT, x, y, z, 0f, .3f, 0f, .12f * k, 1.4f, if (r.nextBoolean()) 0x8AB4FF else 0xFFD36A, 1f)
            "fireflies" -> p.add(Sparks3.GLOW, x, y, z, (r.nextFloat() - .5f) * .2f, .10f, (r.nextFloat() - .5f) * .2f, .055f * k, 2.4f, 0xE6FF7A, 1f); "snow" -> p.add(Sparks3.FLAKE, x, y + .5f * k, z, 0f, -.24f, 0f, .060f * k, 2.6f, 0xF4FBFF, 1f, 0f, 0f, 0f, 1f); "fireworks" -> { val c = intArrayOf(0xFFD34D, 0xFF6A8E, 0x7FD0FF, 0xB88AFF)[r.nextInt(4)]; p.burst(Sparks3.GLOW, mate.x + (r.nextFloat() - .5f) * 1.6f * k, y + 1.1f * k, mate.z - .5f, 22, 1.5f, .1f, .045f, .9f, c, 1f, .8f, 1.6f) }
            "galaxy" -> { val e = clock * 1.6f + r.nextInt(3) * 2.094f; val d = .30f + .32f * r.nextFloat(); p.add(if (r.nextInt(5) == 0) Sparks3.GLINT else Sparks3.GLOW, mate.x + cos(e + d * 5f) * d * 1.5f * k, mate.y + mate.hover * k + (.42f + .12f * sin(e)) * k, mate.z + sin(e + d * 5f) * d * 1.1f * k, -sin(e) * .3f, .03f, cos(e) * .3f, .045f * k, 1.3f, intArrayOf(0xC59BFF, 0x8FD8FF, 0xFFE7A8)[r.nextInt(3)], .95f) } } }
}

/** Rain, snow, fog, blown sand, night's fireflies: falling through the world round what one looks at. */
internal class Weather3(private val s: Scene3) { var sky = Sky.CLEAR; private var owed = 0f; private val r = Random(5); private var flashIn = 4f; private var flash = 0f; var thunder: (() -> Unit)? = null; var on = true
    fun step(dt: Float) { if (!on) return; val p = s.sparks; val f = s.focus; fun x(w: Float): Float { return f[0] + (r.nextFloat() - .5f) * w }; fun z(): Float { return f[2] - 5f + 7.2f * r.nextFloat() }; val rate = when (sky) { Sky.RAIN -> 330f; Sky.STORM -> 430f; Sky.SNOW -> 52f; Sky.FOG -> 2.2f; Sky.SAND -> 44f; Sky.NIGHT -> 5f; Sky.CLEAR -> 3f }; owed += dt * rate; val wind = s.mood.wind[0]
        while (owed > 1f) { owed -= 1f; when (sky) {
            Sky.RAIN, Sky.STORM -> { val v = 9.5f + 2f * r.nextFloat(); val wx = wind * 7f; val zz = z(); p.add(Sparks3.STREAK, x(12f) - wx * .3f, 4.6f + 1.4f * r.nextFloat(), zz, wx, -v, 0f, .016f, .52f, 0xDDEEFC, .85f, 0f, 0f, 0f, 0f, .040f); if (r.nextInt(3) == 0) p.add(Sparks3.PUFF, x(9f), .03f, zz, 0f, .25f, 0f, .040f, .20f, 0xE4F2FF, .45f, 0f, 0f, 1.0f) }
            Sky.SNOW -> p.add(if (r.nextInt(4) == 0) Sparks3.FLAKE else Sparks3.GLOW, x(11f), 4.4f + r.nextFloat(), z(), wind * 1.2f + (r.nextFloat() - .5f) * .3f, -.85f - .4f * r.nextFloat(), 0f, .030f + .035f * r.nextFloat(), 5.0f, 0xFFFFFF, .95f, 0f, 0f, 0f, 1.2f, 0f, .03f)
            Sky.FOG -> p.add(Sparks3.PUFF, x(13f), .4f + 1.1f * r.nextFloat(), z() - 1.2f, .35f, 0f, 0f, 1.7f, 7f, 0xE4ECEA, .22f, 0f, 0f, .4f)
            Sky.SAND -> { p.add(Sparks3.STREAK, f[0] - 7f, .1f + 2.6f * r.nextFloat(), z(), 8f + 4f * r.nextFloat(), .1f, 0f, .012f, 1.2f, 0xF2D9A0, .5f, 0f, 0f, 0f, 0f, .05f); if (r.nextInt(9) == 0) p.add(Sparks3.PUFF, f[0] - 6f, .4f, z(), 5f, .2f, 0f, .7f, 1.8f, 0xEBCF9A, .25f, 0f, 0f, 1f) }
            Sky.NIGHT -> p.add(Sparks3.GLOW, x(9f), .2f + 1.5f * r.nextFloat(), z(), (r.nextFloat() - .5f) * .3f, .10f, 0f, .045f, 4f, 0xE8FF8A, .9f)
            Sky.CLEAR -> p.add(if (r.nextBoolean()) Sparks3.PETAL else Sparks3.GLOW, x(9f), 1.2f + 1.8f * r.nextFloat(), z(), .25f + wind, -.16f, 0f, .035f, 5f, if (r.nextBoolean()) 0xFFF6D8 else 0xFFE4EE, .9f, 0f, 0f, 0f, 1.6f) } }
        flash = (flash - dt * 3.4f).coerceAtLeast(0f); if (sky == Sky.STORM) { flashIn -= dt; if (flashIn <= 0f) { flashIn = 4f + 5f * r.nextFloat(); flash = 1f; thunder?.invoke() } }; if (flash > 0f) { s.flash[0] = .88f; s.flash[1] = .93f; s.flash[2] = 1f; s.flash[3] = max(s.flash[3], flash * flash * .55f) } }
    companion object { fun air(s: Sky): Air = when (s) { Sky.CLEAR -> Air.CLEAR; Sky.RAIN -> Air.RAIN; Sky.FOG -> Air.FOG; Sky.STORM -> Air.STORM; Sky.SAND -> Air.SAND; Sky.NIGHT -> Air.NIGHT; Sky.SNOW -> Air.SNOW }
        /** "weather": outside, as it is now. */ fun place(id: String, sky: Sky): String = if (id == "weather") (when (sky) { Sky.SNOW -> "frost"; Sky.FOG -> "mist"; Sky.SAND -> "desert"; else -> "meadow" }) else id }
}

/** What can lie about loose, by number, and how large each was built (its radius). */
internal val LOOSE = arrayOf("coin", "ball", "rock", "star", "gift", "capsule", "shell"); internal val SIZE = floatArrayOf(.11f, .12f, .20f, .12f, .16f, .115f, .10f)
/** A world with a place, weather, the two of them and an eye that glides from one view to the next. */
internal abstract class Base3 : World3 { override val scene = Scene3(); protected lateinit var m: Models3; protected lateinit var cast: Cast3; protected lateinit var weather: Weather3; protected var clock = 0f
    @Volatile var dress: Dress3? = null; @Volatile var place = "meadow"; @Volatile var night = false; @Volatile var sky = Sky.CLEAR; @Volatile var lush = .75f; private var built: Any? = null; protected val v = FloatArray(4); open val fineHero get() = 768; open val fineMate get() = 512
    override fun enter(m: Models3, faces: Faces3) { this.m = m; cast = Cast3(m, faces, fineHero, fineMate); weather = Weather3(scene); built = null; scene.sparks.clear(); ready() }
    open fun ready() {}
    protected fun again() { built = null }
    protected fun world() { val id = Weather3.place(place, sky); val key = listOf(id, night, sky); if (key != built) { built = key; Places(m.props).build(scene, id, night || sky == Sky.NIGHT, Weather3.air(sky), lush) }; weather.sky = if (id == "ocean" || id == "space") Sky.NIGHT else sky; weather.on = id != "space"; dress?.let { cast.dress(it) } }
    protected fun sparks(dt: Float) { val s = scene.sparks; val e = scene.eye; for (i in 0..2) { s.right[i] = e.right[i]; s.up[i] = e.up[i] }; s.update(dt); scene.time += dt; scene.lights.update(dt, scene) }
    /** Weight and springs: everybody pushes grass and what lies about, loose things fly, roll and splash. Before [sparks], after the figures are on the list. */
    protected fun engines(dt: Float, hero: Boolean = true, mate: Boolean = true) { val s = scene; val p = s.physics; if (hero) p.movers[0].at(cast.hero.x, cast.hero.y, cast.hero.z, .17f * cast.hero.size, 1.4f * cast.hero.size) else p.movers[0].on = false; if (mate) p.movers[1].at(cast.mate.x, cast.mate.hover * cast.mate.size, cast.mate.z, .30f * cast.mate.size, .8f * cast.mate.size) else p.movers[1].on = false
        if (p.landed == null) { p.landed = { b, f -> if (f > 1.1f) { s.sparks.burst(Sparks3.PUFF, b.x, b.y - b.r * .8f, b.z, 3, .35f, .12f, b.r * .7f, .4f, 0xEDE0C4, .4f, 0f, 2f, 1.2f); knock?.invoke(b.kind, (f / 5f).coerceAtMost(1f)) } }; p.splashed = { b, f -> s.ripples.drop(b.x, b.z, s.time, (f * .35f).coerceIn(.2f, 1f)); s.sparks.burst(Sparks3.STREAK, b.x, p.water + .03f, b.z, 12, 1.2f, 1.9f, .02f, .55f, 0xE4F6FF, .9f, 7f, 0f, .02f, .05f); knock?.invoke(9, (f / 5f).coerceAtMost(1f)) } }
        p.update(dt); s.trodden.update(dt, p.movers, s.push); var n = 0; for (b in p.bodies) { val id = LOOSE[b.kind]; val model = m.props[id] ?: continue; val f = loose.getOrNull(n)?.takeIf { it.model === model } ?: Figure(model).also { if (n < loose.size) loose[n] = it else loose += it }; n++; Physics3.place(b, f.at, b.r / SIZE[b.kind]); f.outline = if (b.kind == 0) .5f else .8f; f.still(); s.figures += f }
        if (hero) feet()
        // Rain and flakes fall on the water too.
        if (s.water != null && (weather.sky == Sky.RAIN || weather.sky == Sky.STORM) && dice.nextFloat() < dt * 5f) s.ripples.drop(s.focus[0] + (dice.nextFloat() - .5f) * 7f, s.focus[2] - 3.5f * dice.nextFloat() - .5f, s.time, .45f) }
    /** Told when something knocks on the ground: which kind, and how hard (0…1). */ @Volatile var knock: ((Int, Float) -> Unit)? = null
    private val loose = ArrayList<Figure>(); private val dice = Random(31)
    /** Told at every footfall: is it in water, and how hard (0…1). */ @Volatile var stepped: ((Boolean, Float) -> Unit)? = null; private var footAt = 0
    private fun feet() { val h = cast.hero; val long = when (h.doing) { "walk", "run", "rush" -> Moves.clips[h.doing]!!.length; else -> 0f }; if (long == 0f || h.y > .02f) { footAt = -1; return }; val n = ((h.at / long) * 2f + .02f).toInt(); if (n != footAt) { if (footAt >= 0) stepped?.invoke(scene.physics.ground(h.x, h.z) < scene.physics.water, if (long > .6f) .45f else .8f); footAt = n } }
    /** A handful of coins (0), stars (3) or whatever else is loose, thrown up from (x, y, z). */
    protected fun spill(kind: Int, n: Int, x: Float, y: Float, z: Float, force: Float = 1f) = scene.physics.toss(kind, n, x, y, z, if (kind == 0) .062f else .075f, 1.5f * force, 3.3f * force, 5f, if (kind == 2) .25f else .5f, if (kind == 0) .55f else .8f)
    // The eye.
    private var ex = 0f; private var ey = 1f; private var ez = 5f; private var tx = 0f; private var ty = .8f; private var tz = 0f; private var fv = 38f; private var set = false
    /** The next picture starts where it is asked to: a cut instead of a glide. */ protected fun free() { set = false }
    protected fun eye(x: Float, y: Float, z: Float, lx: Float, ly: Float, lz: Float, fov: Float, dt: Float, k: Float = 5f) { val q = if (!set) 1f else 1f - kotlin.math.exp(-dt * k); set = true; ex += (x - ex) * q; ey += (y - ey) * q; ez += (z - ez) * q; tx += (lx - tx) * q; ty += (ly - ty) * q; tz += (lz - tz) * q; fv += (fov - fv) * q; scene.eye.let { it.x = ex; it.y = max(.12f, ey); it.z = ez; it.tx = tx; it.ty = ty; it.tz = tz; it.fov = fv } }
    protected fun hearts(x: Float, y: Float, z: Float, n: Int, size: Float = 1f) = scene.sparks.burst(Sparks3.HEART, x, y, z, n, .7f * size, .9f * size, .075f * size, 1.3f, 0xFF5C86, 1f, .5f, 1.6f)
}

/** Which view the page wants. */
enum class Shot3 { HOME, MATE, MATE_FACE, HERO, HERO_FACE, TALE, FOE, TIRED, MAP, CAMP }

/**
 * The stage of most pages: home, the wardrobe, the face studio, the story's scenes and the map. The page
 * says what is going on; here it becomes movement, glances and light.
 */
internal class Stage3World : Base3() {
    /** How much of the picture at the top is covered (0…1): at home the two stand under it. */ @Volatile var top = 0f; private var fitFor = 0; private var fitFar = 4f; private var fitUp = 0f
    /** Steps back and looks higher until the head is under what covers the top and the feet are still in the picture. */
    private fun fit(a: Float, far: Float, cx: Float, cy: Float, tall: Float) { val key = listOf(a, top, tall).hashCode(); if (key == fitFor) return; fitFor = key; fitFar = far; fitUp = 0f; val e = Eye(); val q = FloatArray(4); val head = 1.50f * tall + .13f
        repeat(24) { e.x = cx; e.y = 1.12f + fitUp; e.z = fitFar; e.tx = cx; e.ty = cy + fitUp; e.tz = 0f; e.fov = 38f; e.ready(a); if (!e.see(cast.hero.x, head, -.35f, q)) return; val h = q[1]; if (!e.see(.36f, -.02f, .30f, q)) return; val f = q[1]; val low = .925f; val t = maxOf(top + .025f, .04f); if (h >= t - .003f && f <= low + .003f) return; val span = f - h; if (span > low - t) fitFar = (fitFar * (1f + .7f * (span / (low - t) - 1f))).coerceAtMost(9f); val m = head / span.coerceAtLeast(.05f); fitUp += (if (h < t) t - h else 0f) * m * .8f - (if (f > low) f - low else 0f) * m * .8f } }
    @Volatile var shot = Shot3.HOME; @Volatile var orbit = 0f; @Volatile var orbitUp = 0f; @Volatile var bottom = 0f; @Volatile var side = 0f
    @Volatile var mateAct = Act.IDLE; @Volatile var mateSeq = 0; private var mateSeen = -1; @Volatile var heroClip = "idle"; @Volatile var heroSeq = 0; private var heroSeen = 0; @Volatile var mateFeel: String? = null; @Volatile var heroFeel: String? = null; @Volatile var moving: String? = null; @Volatile var lookX = 0f; @Volatile var lookY = 0f
    @Volatile var mateX = 0f; @Volatile var asleep = false; @Volatile var stroked = 0f; @Volatile var heartsSeq = 0; private var heartsSeen = 0; @Volatile var heartsN = 1; @Volatile var ball = -1f; @Volatile var kicks = 0; @Volatile var joke = -1; @Volatile var jokeAt = 0f; @Volatile var beastId = "puff"; @Volatile var bossy = true; @Volatile var foodAt = -1f; /** Coins that rain down when something was earned. */ @Volatile var coinsSeq = 0; private var coinsSeen = 0; @Volatile var coinsN = 0; private var ballWas = false; private var ballX = 0f; private var ballY = 0f
    private var beast: Beast3? = null; private var ballFig: Figure? = null; private var snore = 0f; private var heroIdle = 5f; private val r = Random(2); private var beastTime = 0f; private var fine = .5f
    /** Where the companion and the traveller are on the picture (0…1, and how large one metre is there), for fingers and for things drawn on top. */
    @Volatile var mateAtX = .5f; @Volatile var mateAtY = .6f; @Volatile var metre = .3f; @Volatile var heroAtX = .3f; @Volatile var heroAtY = .5f; @Volatile var mouthX = .5f; @Volatile var mouthY = .5f
    override val fineHero get() = if (shot == Shot3.HERO_FACE || shot == Shot3.HERO) 1024 else 640; override val fineMate get() = if (shot == Shot3.MATE_FACE) 1024 else 640
    override fun ready() { mateSeen = -1; ballFig = null; beast = null }
    override fun step(dt: Float, w: Int, h: Int) { world(); clock += dt; val s = scene; val aspect = w / h.toFloat(); val home = shot == Shot3.HOME; val face = shot == Shot3.MATE_FACE || shot == Shot3.HERO_FACE; val hero = cast.hero; val mate = cast.mate; val o = orbit; s.flash[3] = 0f
        if (mateSeen != mateSeq) { mateSeen = mateSeq; mate.play(mateAct, blend = .12f) } else if (mateAct.length == 0f && mate.act != mateAct && mate.act.length == 0f) mate.play(mateAct); if (heroSeen != heroSeq) { heroSeen = heroSeq; hero.play(heroClip, blend = .14f, again = true); heroIdle = 5f }
        // Who stands where.
        val lone = shot == Shot3.MATE || shot == Shot3.MATE_FACE; val soloHero = shot == Shot3.HERO || shot == Shot3.HERO_FACE; val wide = clamp((aspect - .75f) / .7f)
        mate.size = when (shot) { Shot3.HOME -> 1.02f; Shot3.MATE, Shot3.MATE_FACE -> 1.25f; Shot3.TALE, Shot3.CAMP -> .72f; Shot3.TIRED -> .8f; else -> .66f } * (if (joke == 2) 1f + 1.1f * smooth(jokeAt * 2f) * smooth((3.4f - jokeAt) * 3f) else 1f); val gx = when (shot) { Shot3.HOME -> .36f + (mateX - .5f) * lerp(.9f, 2.0f, wide); Shot3.MATE, Shot3.MATE_FACE -> 0f; Shot3.TALE -> .52f; Shot3.FOE -> -.92f; Shot3.MAP -> .66f; Shot3.CAMP -> 1.0f; else -> .5f }; val gz = when (shot) { Shot3.HOME -> .55f; Shot3.TALE -> .25f; Shot3.CAMP -> -.35f; Shot3.FOE -> .35f; else -> 0f }
        val run = gx - mate.x; mate.x += run * (1f - kotlin.math.exp(-dt * 7f)); mate.z += (gz - mate.z) * (1f - kotlin.math.exp(-dt * 7f)); val hop = if (joke == 1) smooth(jokeAt * 3f) * smooth((3.4f - jokeAt) * 3f) else 0f; mate.hover = if (shot == Shot3.MAP || shot == Shot3.FOE) .55f else hop * 1.1f; mate.yaw += ((if (mate.act == Act.WALK && home) (if (run > 0f) 1.0f else -1.0f) else if (shot == Shot3.FOE) 1.2f else if (shot == Shot3.TALE || shot == Shot3.CAMP) -.35f else if (home) -.08f else 0f) - mate.yaw) * (1f - kotlin.math.exp(-dt * 8f)); if (joke == 0) { val k = smooth(jokeAt * 2.4f) * smooth((3.4f - jokeAt) * 2.4f); mate.x = lerp(gx, -1.0f, k); mate.z = lerp(gz, -.75f, k) }
        hero.x = when (shot) { Shot3.HOME -> lerp(-.72f, -1.15f, wide); Shot3.TALE -> -.36f; Shot3.FOE -> -1.55f; Shot3.CAMP -> .15f; Shot3.TIRED -> -.35f; Shot3.MAP -> 0f; else -> 0f }; hero.z = when (shot) { Shot3.HOME -> -.35f; Shot3.CAMP -> -.55f; else -> 0f }; hero.yaw = when (shot) { Shot3.HOME -> .30f; Shot3.TALE -> .30f; Shot3.FOE -> 1.35f; Shot3.CAMP -> 1.0f; Shot3.MAP -> .35f; else -> 0f }; hero.windX = s.mood.wind[0]; hero.windZ = s.mood.wind[1]
        // The traveller has small habits of his own.
        if (shot == Shot3.CAMP && hero.doing != "sit") hero.play("sit", "sit") else if (shot == Shot3.TIRED && hero.doing != "down") hero.play("down", "down") else if (asleep && home) { if (hero.doing != "sit") hero.play("sit", "sit", .3f) } else if (home || shot == Shot3.HERO || shot == Shot3.TALE || shot == Shot3.MAP) { if (hero.doing == "sit" || hero.doing == "down") hero.play("idle", "idle", .3f); heroIdle -= dt; if (heroIdle <= 0f) { heroIdle = 6f + 5f * r.nextFloat(); hero.play(listOf("look", "stretch", "wave")[r.nextInt(3)], blend = .2f) } }
        // Eyes: at the one who speaks, at the finger, at each other.
        cast.mateCue.lx = if (home && !asleep) lookX else lookX * .8f; cast.mateCue.ly = lookY * .7f; cast.mateCue.feel = mateFeel; cast.mateCue.moving = moving; cast.mateCue.detail = if (shot == Shot3.MATE_FACE) .9f else .35f; cast.heroCue.detail = if (shot == Shot3.HERO_FACE) 1f else .5f; cast.heroCue.feel = if (shot == Shot3.TIRED) "HURT" else if (asleep && home) "SLEEPY" else heroFeel ?: (if (stroked > .2f) "HAPPY" else "CALM"); val at = if (home && stroked > .2f) 30f else if (shot == Shot3.TALE) 18f * sin(clock * .31f) else 6f * sin(clock * .4f); hero.lookYaw = if (soloHero) lookX * 24f else at; hero.lookPitch = if (soloHero) lookY * 12f else if (home) 5f + 5f * (if (stroked > .2f) 1f else 0f) else 0f; cast.heroCue.lx = if (soloHero) lookX * .8f else at / 50f; cast.heroCue.ly = if (soloHero) lookY * .6f else 0f
        mate.update(dt); hero.update(dt); cast.update(dt, s)
        if (heartsSeen != heartsSeq) { heartsSeen = heartsSeq; hearts(mate.x, (mate.hover + .55f) * mate.size, mate.z + .3f, heartsN) }; if (stroked > .3f && r.nextFloat() < dt * 5f) hearts(mate.x, .6f * mate.size, mate.z + .3f, 1)
        if (asleep && home) { snore -= dt; if (snore <= 0f) { snore = 1.4f; s.sparks.add(Sparks3.BUBBLE, mate.x + .16f, .52f, mate.z + .3f, .05f, .16f, 0f, .06f, 2.4f, 0xEAF6FF, .9f, 0f, 0f, .8f) } }; s.dark = if (asleep && home) .30f else if (shot == Shot3.MAP) .34f else 0f
        // On the list for the painter.
        val l = s.figures; l.clear(); cast.put(l, !lone, !soloHero && !(shot == Shot3.TIRED && false)); if (ball >= 0f) { val b = ballFig ?: Figure(m.props["ball"]!!).also { ballFig = it }; val u = ball.coerceAtMost(1f); val up = abs(sin(u * PI.toFloat() * 2f)) * (1f - u * .4f); val bx = lerp(mate.x + 2.4f, mate.x + .34f, u); M4.one(b.at); M4.move(b.at, bx, .12f + up * .75f, mate.z + .22f); M4.rotZ(b.at, u * 12f); b.still(); l += b; ballWas = true; ballX = bx; ballY = .12f + up * .75f } else if (ballWas) { ballWas = false; s.physics.add(Physics3.Body(1, .12f, .5f).also { o -> o.x = ballX; o.y = ballY; o.z = mate.z + .22f; o.vx = 1.9f + .5f * r.nextFloat(); o.vy = 2.6f; o.vz = -.5f + .7f * r.nextFloat(); o.wz = -14f; o.bounce = .72f; o.grip = 1.1f; o.life = 14f }) }
        if (coinsSeen != coinsSeq) { coinsSeen = coinsSeq; if (home) { spill(0, coinsN.coerceIn(4, 26), mate.x, .95f, mate.z + .25f); s.sparks.burst(Sparks3.STAR, mate.x, .9f, mate.z + .3f, 10, 1.6f, 1.6f, .05f, .8f, 0xFFE27A, 1f, 3f, 1f) } }
        if (shot == Shot3.FOE) { val b = beast?.takeIf { it.id == beastId } ?: Beast3(m.folk, beastId, bossy).also { beast = it; beastTime = 0f }; beastTime += dt; b.x = 1.15f; b.z = -.35f; b.yaw = -.75f; b.angry = .5f + .5f * sin(clock * .7f); b.update(dt); l += b.figure } else beast = null
        weather.step(dt); s.focus[0] = 0f; s.focus[1] = .6f; s.focus[2] = 0f; s.reach = 5.5f; view(dt, aspect, o, wide); depth(); engines(dt, !lone, !soloHero); sparks(dt)
        // Tells the page where they are.
        val e = s.eye; if (e.see(mate.x, (mate.hover + .42f) * mate.size, mate.z, v)) { mateAtX = v[0]; mateAtY = v[1] }; if (e.see(hero.x, 1.0f, hero.z, v)) { heroAtX = v[0]; heroAtY = v[1]; val y0 = v[1]; if (e.see(hero.x, 0f, hero.z, v)) metre = v[1] - y0 }; mate.figure.anchor("face", v); if (e.see(v[0], v[1], v[2], v)) { mouthX = v[0]; mouthY = v[1] } }
    /** What the eye is set on in each view, and how soft the rest is. */
    private fun depth() { val e = scene.eye; val face = shot == Shot3.MATE_FACE || shot == Shot3.HERO_FACE; val x = when (shot) { Shot3.HOME -> cast.mate.x * .7f; Shot3.FOE -> .3f; else -> e.tx }; val z = if (shot == Shot3.HOME) .3f else e.tz; scene.sharpAt = kotlin.math.sqrt((e.x - x) * (e.x - x) + (e.y - e.ty) * (e.y - e.ty) + (e.z - z) * (e.z - z)); scene.soft = if (face) .9f else if (shot == Shot3.MAP) .8f else .55f; scene.depthOf = if (face) .5f else if (shot == Shot3.HOME) 1.6f else 1.4f }
    private fun view(dt: Float, a: Float, o: Float, wide: Float) { val up = orbitUp; fun ring(cx: Float, cy: Float, cz: Float, far: Float, high: Float, turn: Float, f: Float, k: Float = 5f) { val q = turn + o; eye(cx + sin(q) * far, high + up * far, cz + cos(q) * far, cx, cy, cz, f, dt, if (o != 0f || up != 0f) 14f else k) }; val b = bottom; val tall = 1f - wide
        when (shot) { Shot3.HOME -> { fit(a, lerp(4.0f, 3.7f, wide), lerp(-.10f, -.28f, wide), .74f, cast.hero.tall); ring(lerp(-.10f, -.28f, wide), .74f - .34f * b + fitUp, 0f, fitFar + .35f * b, 1.12f + fitUp, .04f + .03f * sin(clock * .2f), 38f) }
            Shot3.MATE -> ring(0f, .56f, 0f, 3.0f + .5f * tall, .95f, .16f * sin(clock * .3f), 36f); Shot3.MATE_FACE -> ring(0f, .555f, .1f, 2.05f, .66f, .10f * sin(clock * .3f), 30f); Shot3.HERO -> ring(0f, .80f, 0f, 3.7f + .3f * tall, 1.12f, .20f * sin(clock * .25f), 32f); Shot3.HERO_FACE -> ring(0f, 1.24f, 0f, 1.75f, 1.30f, .12f * sin(clock * .3f), 26f)
            Shot3.TALE -> { val d = lerp(4.0f, 4.2f, wide); eye(-1.0f + .5f * sin(clock * .10f), .92f + .10f * sin(clock * .13f), d, .02f + side, .74f - .50f * tall, 0f, 40f, dt, 2f) }; Shot3.FOE -> eye(-.35f + .4f * sin(clock * .12f), .62f, 5.0f + 1.1f * tall, .10f, 1.0f - .45f * tall, 0f, 42f, dt, 2f); Shot3.TIRED -> eye(.9f, 1.8f, 3.2f, 0f, .10f - .35f * tall, 0f, 40f, dt, 2f); Shot3.MAP -> eye(1.9f * sin(clock * .06f), 2.1f, 6.2f, 0f, 1.0f, 0f, 42f, dt, 2f); Shot3.CAMP -> eye(.2f + .4f * sin(clock * .1f), 1.05f, 4.0f, .95f + side, .72f - .5f * tall, -.9f, 42f, dt, 2f) } }
}
