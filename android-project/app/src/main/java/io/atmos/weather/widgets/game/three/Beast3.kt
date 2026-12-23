package io.atmos.weather.widgets.game.three

import io.atmos.weather.widgets.game.Blow
import io.atmos.weather.widgets.game.Fight
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/** A beast of the weather: breathes, winds up so that one can see what comes, strikes, reels, falls and comes apart. */
internal class Beast3(models: Map<String, Model>, val id: String, val boss: Boolean = false, val elite: Boolean = false) {
    val figure = Figure(models[id]!!).apply { outline = 1.15f; rim[3] = .5f }
    var x = 0f; var y = 0f; var z = 0f; var yaw = 0f; var size = (if (boss) (if (id == "typhoon") 1.05f else 1.42f) else if (elite) 1.16f else 1f) * (if (id == "typhoon" && !boss) .8f else 1f)
    var state = Fight.FoeState.REST; var stateTime = 0f; var warn = 1f; var blow = Blow.SWIPE; var angry = 0f; var burning = 0f
    private var clock = 0f; var flash = 0f; private var hurtTime = 9f; private var hurtBy = 0f; private var wind = 0f; private var hit = 0f; private var down = 0f; private var slip = 0f; private var ice = 0f; var gone = 0f; private set; private var turnFast = 0f
    /** How far it has thrown itself forward, 0…1. */
    val lunge: Float get() = hit
    private val m = figure.model; private fun b(n: String) = m.bone(n); private val BODY = b("body"); private val HEAD = b("head"); private val AL = b("armL"); private val AR = b("armR"); private val HL = b("handL"); private val HR = b("handR"); private val LL = b("legL"); private val LR = b("legR"); private val SPIN = b("spin"); private val TAIL = b("tail"); private val four = id == "spike" || id == "hail"; val high: Float = m.anchors["top"]?.y ?: 1.3f
    fun struck(force: Float) { hurtTime = 0f; hurtBy = force; flash = 1f }
    fun update(dt: Float) { val still = state == Fight.FoeState.FROZEN; clock += if (still) 0f else dt; hurtTime += dt; flash = (flash - dt * 9f).coerceAtLeast(0f); fun go(now: Float, to: Float, k: Float) = now + (to - now) * (1f - exp(-dt * k))
        val w = clamp(stateTime / warn); wind = go(wind, if (state == Fight.FoeState.WARN) smooth(w * 1.25f) else 0f, if (state == Fight.FoeState.STRIKE) 40f else 13f)
        val land = if (state == Fight.FoeState.STRIKE) blow.lands.maxOf { l -> val d = stateTime - l; if (d < 0f) { val q = clamp(1f + d / .13f); q * q * q } else 1f - smooth(d / .32f) } else if (state == Fight.FoeState.RECOVER) (1f - smooth(stateTime / .25f)) * .6f else 0f; hit = go(hit, land, 50f)
        down = go(down, if (state == Fight.FoeState.BROKEN) 1f else 0f, 9f); slip = go(slip, if (state == Fight.FoeState.SLIPPED) 1f else 0f, 10f); ice = go(ice, if (still) 1f else 0f, 14f); gone = if (state == Fight.FoeState.DEAD) (gone + dt / 1.5f).coerceAtMost(1f) else 0f; turnFast += dt * (if (still) 0f else 2.2f + wind * 7f + hit * 9f + angry * 2f); place() }
    private fun place() { val f = figure; val t = clock; val reel = if (hurtTime < .45f) hurtBy * (if (hurtTime < .04f) hurtTime / .04f else 1f - smooth((hurtTime - .04f) / .41f)) else 0f; val fall = smooth(gone * 2.2f); val slam = blow == Blow.SLAM; val charge = blow == Blow.CHARGE; val spit = blow == Blow.SPIT || blow == Blow.VOLLEY; val shake = if (wind > .7f && state == Fight.FoeState.WARN) sin(t * 70f) * .012f else 0f; val hop = if (slam) wind * wind * .34f * (if (state == Fight.FoeState.WARN) 1f else 0f) else 0f
        M4.one(f.at); M4.move(f.at, x + shake, y + hop * size, z); M4.rotY(f.at, yaw); M4.scale(f.at, size); val rt = f.hang(0); if (slip > .01f) { M4.rotZ(rt, slip * 1.35f); rt[13] += .22f * slip; rt[12] += .25f * slip }; if (fall > 0f) { M4.rotX(rt, -fall * 1.25f); rt[13] += .10f * fall }; f.put(0)
        val br = sin(t * 2.4f); val c = f.hang(BODY); c[13] += .018f * br - .10f * wind * (if (slam || charge) 1f else .5f) - .16f * down; c[14] += -.12f * wind + (if (charge) .22f else .14f) * hit - .16f * reel; M4.rotX(c, .05f * br * .4f - .16f * wind + .30f * hit - .26f * reel + .34f * down + .06f * angry); M4.rotY(c, (if (!spit && !slam) -.42f * wind + .50f * hit else 0f) + .05f * sin(t * 1.1f)); M4.rotZ(c, .06f * sin(t * 1.3f) * (1f + down) + .10f * sin(t * 5f) * down); val sw = 1f + .015f * br - .03f * wind + .06f * hit; M4.scale(c, 1f / sw.coerceAtLeast(.5f), sw, 1f / sw); if (id == "ghost" || id == "twister") c[13] += .06f * sin(t * 1.9f); f.put(BODY)
        val h = f.hang(HEAD); M4.euler(h, .16f * sin(t * .9f) * (1f - wind) + (if (!spit) .30f * wind - .40f * hit else 0f), (if (spit) -.42f * wind + .55f * hit else .12f * wind - .20f * hit) - .30f * reel + .40f * down, .05f * sin(t * 1.4f) + .22f * sin(t * 4f) * down); f.put(HEAD)
        if (four && id == "spike") { val gait = 0f; for ((i, a, k, o) in listOf(Q(AL, HL, LL, 0f), Q(AR, HR, LR, 1.6f))) { val q = f.hang(i); M4.rotX(q, .05f * sin(t * 2.4f + o) - .55f * wind * (if (o == 0f || charge) 1f else 0f) - .95f * hit * (if (o > 0f) 1f else .4f) + gait); f.put(i); val e = f.hang(a); M4.rotX(e, .35f * wind + .40f * hit); f.put(a); val l = f.hang(k); M4.rotX(l, .18f * wind + .35f * hit + .30f * down); f.put(k) }
            val tl = f.hang(TAIL); M4.euler(tl, .35f * sin(t * 2.6f), .20f * sin(t * 1.9f) - .5f * wind, 0f); f.put(TAIL) }
        else { val both = slam || blow == Blow.DOUBLE || spit; for (i in 0..1) { val s = if (i == 0) 1f else -1f; val A = if (i == 0) AL else AR; val H = if (i == 0) HL else HR; val on = both || i == 1; val up = if (on) wind else wind * .25f; val st = if (on) hit else hit * .2f; val q = f.hang(A); val sway = .07f * sin(t * 2.4f + i); if (id == "hail") { M4.euler(q, -s * (.10f * wind - .55f * st), -.50f * up + .45f * st + sway, -s * .25f * up) } else if (spit) M4.euler(q, 0f, -.7f * up - 1.1f * st + sway, s * (.9f * up - .2f * st)) else M4.euler(q, s * .2f * st, (if (slam) -2.7f else -2.1f) * up - .75f * st + sway + .35f * down, s * (.12f + .35f * up - .20f * st)); f.put(A); val e = f.hang(H); M4.rotX(e, -.45f * up - .15f * st + .12f * sin(t * 2f + i)); f.put(H)
                val l = f.hang(if (i == 0) LL else LR); M4.rotX(l, (if (i == 0) -.10f else .12f) * wind - (if (i == 1) .30f else -.22f) * hit + .5f * down * .3f); f.put(if (i == 0) LL else LR) }
            val sp = f.hang(SPIN); if (id == "twister") M4.rotY(sp, turnFast * 3f) else M4.rotZ(sp, -turnFast); if (id == "typhoon") M4.scale(sp, 1f + .12f * wind + .10f * hit); f.put(SPIN); val tl = f.hang(TAIL); M4.rotX(tl, .06f + .05f * sin(t * 1.7f) + .30f * hit - .1f * wind); f.put(TAIL) }
        // White when struck, blue when frozen, red when furious; gone in a drift of dots.
        val g = f.tint; if (flash > .02f) { g[0] = 1f; g[1] = .98f; g[2] = .92f; g[3] = flash * .5f } else if (ice > .02f) { g[0] = .66f; g[1] = .90f; g[2] = 1f; g[3] = ice * .58f } else if (burning > 0f) { g[0] = 1f; g[1] = .45f; g[2] = .15f; g[3] = burning * (.20f + .08f * sin(t * 17f)) } else { g[0] = 1f; g[1] = .22f; g[2] = .18f; g[3] = max(angry * (.10f + .06f * sin(t * 6f)), if (state == Fight.FoeState.WARN && blow.sly) wind * .16f else 0f) }; f.halo = .25f * angry + (if (boss) .10f else 0f); f.fade = 1f - smooth((gone - .30f) / .70f); if (PI < 3) return }
    private data class Q(val a: Int, val b: Int, val c: Int, val d: Float)
}
