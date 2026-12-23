package io.atmos.weather.widgets.game

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** What a blow is made of; some weathers favour some of them. */
enum class Element(val label: String, val color: Long) { PLAIN("普通", 0xFFFFE9B8), LIGHT("光", 0xFFFFD34D), RAIN("雨", 0xFF4FB4FF), BOLT("雷", 0xFFFFE14A), ICE("冰", 0xFF9BE8FF), WIND("風", 0xFF8CF0C4), STAR("星", 0xFFC59BFF), FIRE("火", 0xFFFF7A3C) }

/** The weather over the arena, taken from the real sky at the chosen place. Each changes how a fight goes. */
enum class Sky(val label: String, val rule: String, val helps: Element?, val hinders: Element?) {
    CLEAR("晴朗", "光系招式更強，體力恢復更快", Element.LIGHT, Element.ICE),
    RAIN("下雨", "雨系更強、火系變弱，敵人偶爾會滑倒", Element.RAIN, Element.FIRE),
    FOG("濃霧", "看不清楚：雙方偶爾落空，出手預告變短", Element.WIND, Element.LIGHT),
    STORM("雷雨", "會有落雷，看到標記就翻滾", Element.BOLT, Element.FIRE),
    SAND("風沙", "動作更耗體力，裝備磨損更快", Element.WIND, Element.STAR),
    NIGHT("星夜", "共鳴累積更快，治癒效果更好", Element.STAR, Element.LIGHT),
    SNOW("下雪", "冰系更強，體力恢復變慢，敵人動作也變慢", Element.ICE, Element.RAIN);
}

/** The buddy's moves with a name: when it learns them, what they cost, and what they do. */
enum class Skill(val label: String, val detail: String, val level: Int, val element: Element, val mp: Int, val wait: Float, val power: Float, val hits: Int, val poise: Float) {
    RAIN("雨滴連射", "射出五顆水珠，每顆都算一次命中", 1, Element.RAIN, 16, 6f, .52f, 5, 5f),
    HEAL("暖暖陽光", "恢復三成生命", 4, Element.LIGHT, 24, 14f, 0f, 0, 0f),
    GUST("旋風踢", "轉三圈的旋風，容易打出失衡", 8, Element.WIND, 18, 7f, .75f, 3, 14f),
    BOLT("落雷", "一道閃電劈下，會讓敵人麻痺", 12, Element.BOLT, 26, 10f, 2.9f, 1, 24f),
    SHIELD("雲朵護盾", "擋下一定量的傷害", 18, Element.PLAIN, 22, 16f, 0f, 0, 0f),
    FROST("暴風雪", "大範圍冰雪，會讓敵人結凍", 26, Element.ICE, 30, 13f, .62f, 6, 7f),
    FLAME("太陽火球", "聚集熱力丟出去，燃燒幾秒", 36, Element.FIRE, 34, 13f, 3.9f, 1, 28f),
    METEOR("流星雨", "七顆流星從天而降", 50, Element.STAR, 44, 18f, .85f, 7, 8f),
    RAINBOW("彩虹爆發", "把所有力量一次放出來", 70, Element.LIGHT, 60, 24f, 6.6f, 1, 60f);
}

/** How strong a fighter is, worked out before the fight starts. */
class Stats(val hp: Float, val attack: Float, val magic: Float, val defence: Float, val crit: Float, val stamina: Float, val quick: Float, val sense: Float, val luck: Float, val mp: Float = 100f)

/** The kinds of monsters the weather brings. [slow]: seconds between its attacks; [weak]: what hurts it most. */
enum class Beast(val label: String, val element: Element, val weak: Element, val hp: Float, val attack: Float, val poise: Float, val slow: Float) {
    PUFF("烏雲怪", Element.RAIN, Element.WIND, 1f, 1f, 60f, 2.1f), DROP("雨滴精", Element.RAIN, Element.BOLT, .8f, .85f, 45f, 1.6f), SPIKE("雷雷獸", Element.BOLT, Element.ICE, 1.1f, 1.2f, 80f, 2.0f),
    GHOST("迷霧靈", Element.WIND, Element.LIGHT, .9f, 1.05f, 55f, 1.9f), SNOWBALL("雪球怪", Element.ICE, Element.FIRE, 1.25f, .95f, 100f, 2.3f), HAIL("冰雹蟹", Element.ICE, Element.FIRE, 1.15f, 1.1f, 110f, 2.2f),
    FLAME("熱浪魔", Element.FIRE, Element.RAIN, 1f, 1.3f, 65f, 1.8f), TWISTER("沙塵捲", Element.WIND, Element.STAR, .95f, 1.15f, 70f, 1.6f), TYPHOON("颱風王", Element.RAIN, Element.STAR, 1.5f, 1.3f, 150f, 1.8f);
}
class Foe(val beast: Beast, val level: Int, val boss: Boolean = false, val elite: Boolean = false) {
    val hp = (380f + 62f * level + .68f * level * level) * beast.hp * (if (boss) 3.6f else if (elite) 2.2f else 1.3f)
    val attack = (10f + 3.2f * level) * beast.attack * (if (boss) 1.25f else if (elite) 1.12f else 1f)
    val defence = 3f + 1.1f * level
    val poise = beast.poise * (if (boss) 2f else if (elite) 1.4f else 1f)
}

/** What the enemy does: seconds of warning, when it lands (after the warning), how hard; [sly]: cannot be guarded, only rolled away from. */
enum class Blow(val warn: Float, val lands: List<Float>, val recover: Float, val power: Float, val sly: Boolean = false, val far: Boolean = false) {
    SWIPE(.62f, listOf(.10f), .55f, 1f), DOUBLE(.70f, listOf(.10f, .46f), .55f, .72f), SPIT(.75f, listOf(.34f), .50f, .85f, far = true), SLAM(1.05f, listOf(.14f), .85f, 1.7f, sly = true), VOLLEY(.90f, listOf(.28f, .56f, .84f), .60f, .5f, far = true), CHARGE(.95f, listOf(.20f), .80f, 1.35f, sly = true)
}
/** What the player asks for. */
enum class Press { LIGHT, HEAVY, HOLD, RELEASE, ROLL, GUARD, GUARD_UP, SKILL1, SKILL2, SKILL3, BURST }
/** What the buddy is doing. */
enum class Doing(val length: Float) { READY(0f), LIGHT1(.36f), LIGHT2(.36f), LIGHT3(.50f), HEAVY(.66f), CHARGING(0f), CHARGED(.74f), ROLL(.46f), GUARD(0f), PARRY(.42f), SKILL(1.0f), BURST(2.3f), HURT(.42f), DOWN(1.4f), WON(0f) }
/** Something that happened, for the pictures, the sounds and the motor. */
class Happening(val kind: Kind, val amount: Int = 0, val crit: Boolean = false, val element: Element = Element.PLAIN, val heavy: Boolean = false, val words: String = "") {
    enum class Kind { HIT, HURT, GUARDED, PARRIED, DODGED, MISS, BREAK, FINISH, HEAL, SHIELD, STRIKE_WARN, STRIKE, SLIP, FROZEN, FOE_WARN, SKILL, BURST, WIN, LOSE, BURN, WHIFF, CHARGE }
}

/**
 * One fight in real time: light blows that chain into a heavy one, a heavy that can be charged, rolling
 * through a blow, guarding (at the last moment it throws the enemy off balance), a balance bar that
 * opens the enemy up, skills, and the resonance that ends in one great move. Runs in fixed small steps
 * and knows nothing of screens, so whole fights are played by the tests.
 */
class Fight(val me: Stats, val foe: Foe, val sky: Sky, val skills: List<Skill>, private val random: Random = Random.Default, startHp: Float = me.hp, val easy: Float = 1f) {
    var hp = startHp.coerceIn(1f, me.hp); var stamina = me.stamina; var mp = me.mp * .6f; var resonance = 0f; var shield = 0f
    var foeHp = foe.hp; var balance = foe.poise
    var doing = Doing.READY; private set
    var time = 0f; private set
    var clock = 0f; private set
    /** The skill under way, and how long each of the three still needs. */
    var skill: Skill? = null; private set
    val waits = FloatArray(3)
    var charge = 0f; private set
    var chain = 0; private set
    // The enemy: what it is up to and for how long.
    enum class FoeState { REST, WARN, STRIKE, RECOVER, BROKEN, FROZEN, SLIPPED, DEAD }
    var foeState = FoeState.REST; private set
    var foeTime = 0f; private set
    var blow = Blow.SWIPE; private set
    private var rest = 1.4f; private var landed = 0; var burning = 0f; private set
    var angry = false; private set
    private var struck = 0; private var guardAt = -9f; private var guarding = false; private var held = false; private var next: Press? = null; private var nextAt = 0f
    private var counter = 0f; private var strike = 6f; var strikeIn = -1f; private set
    var over = false; private set
    var won = false; private set
    // For the marks at the end.
    /** Blows thrown back, stepped out of, skills used, how often the enemy lost its balance, and great moves. */ var parries = 0; var dodges = 0; var arts = 0; var breaks = 0; var bursts = 0; var taken = 0f; var best = 0
    val events = ArrayList<Happening>()
    private var left = 0f

    private fun tell(k: Happening.Kind, amount: Float = 0f, crit: Boolean = false, element: Element = Element.PLAIN, heavy: Boolean = false, words: String = "") { when (k) { Happening.Kind.BREAK -> breaks++; Happening.Kind.BURST -> bursts++; Happening.Kind.SKILL -> arts++; else -> {} }; events += Happening(k, amount.toInt(), crit, element, heavy, words) }
    /** The time before a blow in which a raised guard throws it back. */
    val parryWindow: Float get() = (.17f + me.sense * .0012f).coerceAtMost(.27f) * easy
    private val cost: Float get() = (if (sky == Sky.SAND) 1.2f else 1f) / me.quick.coerceAtLeast(.5f).let { 1f + (it - 1f) * .5f }
    /** Seconds from now until the enemy's next blow lands, or -1. */
    val due: Float get() = when (foeState) { FoeState.WARN -> warn - foeTime + blow.lands[0]; FoeState.STRIKE -> blow.lands.getOrNull(landed)?.let { it - foeTime } ?: -1f; else -> -1f }
    val warn: Float get() = blow.warn * (if (sky == Sky.FOG) .82f else 1f) * (if (sky == Sky.SNOW) 1.12f else 1f) * (if (angry) .84f else 1f) * easy.coerceAtLeast(1f)

    fun press(p: Press) {
        if (over) return
        when (p) {
            Press.RELEASE -> { held = false; if (doing == Doing.CHARGING) { if (charge >= .5f) act(Doing.CHARGED, 20f) else act(Doing.HEAVY, 0f) } }
            Press.GUARD_UP -> { guarding = false; if (doing == Doing.GUARD) go(Doing.READY) }
            Press.HOLD -> { held = true; ask(p) }
            Press.GUARD -> { guarding = true; ask(p) }
            else -> ask(p)
        }
    }
    private fun ask(p: Press) { if (!take(p)) { next = p; nextAt = clock } }
    private fun free(p: Press): Boolean = when (doing) {
        Doing.READY, Doing.GUARD, Doing.CHARGING -> true
        Doing.LIGHT1, Doing.LIGHT2, Doing.LIGHT3 -> time > .17f || p == Press.ROLL && time > .13f
        Doing.HEAVY, Doing.CHARGED -> time > .44f || (p == Press.ROLL || p == Press.GUARD) && time > .32f
        Doing.PARRY -> time > .10f; Doing.ROLL -> time > .36f; Doing.SKILL -> time > .82f; Doing.HURT -> time > .26f; else -> false
    }
    private fun act(d: Doing, tired: Float): Boolean {
        if (stamina < tired * .5f) { return false }
        stamina = (stamina - tired * cost).coerceAtLeast(0f); go(d); return true
    }
    private fun go(d: Doing) { doing = d; time = 0f; struck = 0; if (d != Doing.CHARGING && d != Doing.CHARGED) charge = 0f }
    private fun take(p: Press): Boolean {
        if (!free(p)) return false
        when (p) {
            Press.LIGHT -> { val step = when (doing) { Doing.LIGHT1 -> Doing.LIGHT2; Doing.LIGHT2 -> Doing.LIGHT3; else -> Doing.LIGHT1 }; val was = doing; if (!act(step, 6f)) return true; chain = if (was == Doing.LIGHT1 || was == Doing.LIGHT2) chain + 1 else 1 }
            Press.HEAVY -> act(Doing.HEAVY, 16f)
            Press.HOLD -> { if (stamina >= 8f) { stamina = (stamina - 14f * cost).coerceAtLeast(0f); go(Doing.CHARGING); tell(Happening.Kind.CHARGE) } }
            Press.ROLL -> act(Doing.ROLL, 20f)
            Press.GUARD -> { if (guarding) { go(Doing.GUARD); guardAt = clock } }
            Press.SKILL1, Press.SKILL2, Press.SKILL3 -> { val i = p.ordinal - Press.SKILL1.ordinal; val s = skills.getOrNull(i) ?: return true; if (waits[i] > 0f || mp < s.mp) return true; mp -= s.mp; waits[i] = s.wait; skill = s; go(Doing.SKILL); tell(Happening.Kind.SKILL, element = s.element, words = s.label) }
            Press.BURST -> { if (resonance < 100f) return true; resonance = 0f; go(Doing.BURST); tell(Happening.Kind.BURST, element = Element.STAR) }
            else -> {}
        }
        return true
    }

    fun update(dt: Float) { left += dt.coerceIn(0f, .1f); while (left >= STEP) { left -= STEP; step(STEP) } }
    private fun step(h: Float) {
        clock += h; time += h
        if (over) return
        val idle = doing == Doing.READY || doing == Doing.HURT; val sun = when (sky) { Sky.CLEAR -> 1.15f; Sky.SNOW -> .84f; else -> 1f }
        stamina = min(me.stamina, stamina + h * (if (idle) 34f else if (doing == Doing.GUARD) 11f else 5f) * sun); mp = min(me.mp, mp + h * 3.4f); counter = max(0f, counter - h)
        for (i in waits.indices) waits[i] = max(0f, waits[i] - h)
        if (next != null) { if (clock - nextAt > .34f) next = null else { val p = next!!; next = null; if (!take(p)) { if (next == null) next = p } } }
        // --- the buddy
        when (doing) {
            Doing.LIGHT1 -> hitAt(.10f, 1, .80f, 7f); Doing.LIGHT2 -> hitAt(.10f, 1, .88f, 7f); Doing.LIGHT3 -> hitAt(.14f, 1, 1.25f, 12f)
            Doing.HEAVY -> { val c = chain; hitAt(.20f, 1, 1.85f * (1f + .22f * c), 24f + 5f * c, heavy = true); if (struck > 0) chain = 0 }
            Doing.CHARGING -> { charge = min(1f, charge + h / 1.05f); if (!held) press(Press.RELEASE) }
            Doing.CHARGED -> hitAt(.17f, 1, 2.3f + 1.9f * charge, 40f + 34f * charge, heavy = true)
            Doing.SKILL -> skillStep()
            Doing.BURST -> { val n = 9; for (i in struck until n) if (time >= .95f + i * .09f) { struck++; damage((if (i == n - 1) 4.2f else .72f), true, Element.STAR, 12f, i == n - 1, sure = true) } }
            else -> {}
        }
        if (doing.length > 0f && time >= doing.length) { if (doing == Doing.LIGHT3 || doing == Doing.LIGHT1 || doing == Doing.LIGHT2) { if (next == null) chain = 0 }; if (doing == Doing.DOWN) { finish(false); return }; go(if (guarding && doing != Doing.HURT) Doing.GUARD.also { guardAt = -9f } else Doing.READY) }
        // --- the sky
        if (sky == Sky.STORM) { if (strikeIn >= 0f) { strikeIn -= h; if (strikeIn < 0f) { strikeIn = -1f; tell(Happening.Kind.STRIKE); hurt(foe.attack * .8f, sly = true, far = true) } } else { strike -= h; if (strike <= 0f) { strike = 9f + random.nextFloat() * 6f; strikeIn = 1.1f; tell(Happening.Kind.STRIKE_WARN) } } }
        if (burning > 0f) { val was = burning; burning = max(0f, burning - h); if ((was * 2f).toInt() != (burning * 2f).toInt()) { val d = me.magic * .16f; foeHp -= d; tell(Happening.Kind.BURN, d, element = Element.FIRE); checkFoe() } }
        // --- the enemy
        if (!over) foeStep(h)
    }
    private fun hitAt(at: Float, n: Int, power: Float, poise: Float, heavy: Boolean = false) { if (struck < n && time >= at) { struck++; damage(power, false, Element.PLAIN, poise, heavy) } }
    private fun skillStep() {
        val s = skill ?: return
        when (s) {
            Skill.HEAL -> if (struck == 0 && time >= .52f) { struck = 1; val heal = me.hp * .30f * (if (sky == Sky.NIGHT) 1.25f else 1f); hp = min(me.hp, hp + heal); tell(Happening.Kind.HEAL, heal) }
            Skill.SHIELD -> if (struck == 0 && time >= .50f) { struck = 1; shield = me.hp * .28f; tell(Happening.Kind.SHIELD, shield) }
            else -> while (struck < s.hits && time >= .52f + struck * (if (s.hits > 1) .40f / s.hits else 0f)) { struck++; damage(s.power, true, s.element, s.poise, s.hits == 1); if (over) return
                if (struck == s.hits) when (s) { Skill.BOLT -> freeze(1.3f); Skill.FROST -> freeze(2.1f); Skill.FLAME -> burning = 4f; else -> {} } }
        }
    }
    private fun freeze(t: Float) { if (foeState != FoeState.DEAD && foeState != FoeState.BROKEN) { foeState = FoeState.FROZEN; foeTime = -t * (if (foe.boss) .55f else 1f); tell(Happening.Kind.FROZEN) } }
    /** The buddy lands a blow. */
    private fun damage(power: Float, magic: Boolean, element: Element, poise: Float, heavy: Boolean, sure: Boolean = false) {
        if (foeState == FoeState.DEAD) return
        if (!sure && sky == Sky.FOG && random.nextFloat() < (.11f - me.sense * .001f).coerceAtLeast(.02f)) { tell(Happening.Kind.MISS); return }
        val open = foeState == FoeState.BROKEN; val crit = random.nextFloat() < me.crit + (if (counter > 0f) .6f else 0f) || open && heavy
        var d = (if (magic) me.magic else me.attack) * power * (100f / (100f + foe.defence * 2.2f)) * (.94f + random.nextFloat() * .12f)
        if (crit) d *= 1.65f; if (open) d *= 1.55f; if (element == sky.helps) d *= 1.25f; if (element == sky.hinders) d *= .78f; if (element == foe.beast.weak) d *= 1.35f; if (element != Element.PLAIN && element == foe.beast.element) d *= .72f
        val end = open && heavy; if (end) { d *= 1.7f; tell(Happening.Kind.FINISH, d, true, element, true) }
        foeHp -= d; best = max(best, d.toInt()); resonance = min(100f, resonance + (if (heavy) 7f else 3.4f) * (if (sky == Sky.NIGHT) 1.5f else 1f) * (if (doing == Doing.BURST) 0f else 1f)); mp = min(me.mp, mp + 1.6f)
        tell(Happening.Kind.HIT, d, crit, element, heavy)
        if (end) { foeState = FoeState.RECOVER; foeTime = 0f; balance = foe.poise }
        else if (foeState != FoeState.BROKEN) { balance -= poise * (if (counter > 0f) 1.4f else 1f); if (balance <= 0f) { balance = 0f; foeState = FoeState.BROKEN; foeTime = 0f; tell(Happening.Kind.BREAK) } }
        counter = 0f; checkFoe()
    }
    private fun checkFoe() { if (foeHp <= 0f && !over) { foeHp = 0f; foeState = FoeState.DEAD; foeTime = 0f; finish(true) } else if (!angry && foe.boss && foeHp < foe.hp * .42f) angry = true }
    private fun finish(w: Boolean) { over = true; won = w; tell(if (w) Happening.Kind.WIN else Happening.Kind.LOSE); if (w) { doing = Doing.WON; time = 0f } }

    private fun foeStep(h: Float) {
        foeTime += h * (if (sky == Sky.SNOW) .92f else 1f)
        when (foeState) {
            FoeState.REST -> if (foeTime >= rest) {
                blow = choose(); foeState = FoeState.WARN; foeTime = 0f; landed = 0; tell(Happening.Kind.FOE_WARN, heavy = blow.sly)
                if (sky == Sky.RAIN && random.nextFloat() < .10f) { foeState = FoeState.SLIPPED; foeTime = 0f; tell(Happening.Kind.SLIP) }
            }
            FoeState.WARN -> if (foeTime >= warn) { foeState = FoeState.STRIKE; foeTime = 0f }
            FoeState.STRIKE -> { while (landed < blow.lands.size && foeTime >= blow.lands[landed]) { landed++; if (sky == Sky.FOG && random.nextFloat() < .10f) tell(Happening.Kind.WHIFF) else hurt(foe.attack * blow.power, blow.sly, blow.far); if (over || foeState != FoeState.STRIKE) return }
                if (landed >= blow.lands.size && foeTime >= blow.lands.last() + .12f) { foeState = FoeState.RECOVER; foeTime = 0f } }
            FoeState.RECOVER -> if (foeTime >= blow.recover) calm()
            FoeState.BROKEN -> if (foeTime >= (if (foe.boss) 3.0f else 3.6f)) { balance = foe.poise; calm() }
            FoeState.FROZEN -> if (foeTime >= 0f) calm()
            FoeState.SLIPPED -> if (foeTime >= 1.5f) calm()
            FoeState.DEAD -> {}
        }
        if (foeState == FoeState.REST || foeState == FoeState.WARN) balance = min(foe.poise, balance + h * foe.poise * .035f)
    }
    private fun calm() { foeState = FoeState.REST; foeTime = 0f; rest = foe.beast.slow * (.7f + random.nextFloat() * .7f) * (if (angry) .62f else 1f) }
    private fun choose(): Blow { val all = when (foe.beast) { Beast.PUFF -> listOf(Blow.SWIPE, Blow.SPIT, Blow.SLAM); Beast.DROP -> listOf(Blow.SPIT, Blow.DOUBLE, Blow.VOLLEY); Beast.SPIKE -> listOf(Blow.CHARGE, Blow.SWIPE, Blow.DOUBLE); Beast.GHOST -> listOf(Blow.SWIPE, Blow.VOLLEY, Blow.SPIT); Beast.SNOWBALL -> listOf(Blow.CHARGE, Blow.SLAM, Blow.SPIT)
        Beast.HAIL -> listOf(Blow.DOUBLE, Blow.SLAM, Blow.VOLLEY); Beast.FLAME -> listOf(Blow.SPIT, Blow.VOLLEY, Blow.SWIPE); Beast.TWISTER -> listOf(Blow.CHARGE, Blow.DOUBLE, Blow.SPIT); Beast.TYPHOON -> Blow.entries }
        return if (foe.level < 3 && !foe.boss) all.filter { !it.sly }.ifEmpty { listOf(Blow.SWIPE) }.random(random) else all.random(random) }
    /** A blow comes at the buddy: rolled through, thrown back, guarded, or taken. */
    private fun hurt(raw: Float, sly: Boolean, far: Boolean) {
        if (doing == Doing.DOWN || doing == Doing.BURST || over) return
        if (doing == Doing.ROLL && time in .02f..(.35f + me.sense * .0008f)) { dodges++; counter = 1.5f; resonance = min(100f, resonance + 10f); tell(Happening.Kind.DODGED); return }
        val face = doing == Doing.GUARD || doing == Doing.PARRY
        if (face && !sly) {
            if (clock - guardAt <= parryWindow || doing == Doing.PARRY && time < .2f) { parries++; counter = 1.8f; resonance = min(100f, resonance + 13f); go(Doing.PARRY); tell(Happening.Kind.PARRIED)
                if (!far) { balance -= 34f; if (balance <= 0f) { balance = 0f; foeState = FoeState.BROKEN; foeTime = 0f; tell(Happening.Kind.BREAK) } }; return }
            val d = soften(raw) * .26f; stamina = max(0f, stamina - 15f * cost); lose(d); tell(Happening.Kind.GUARDED, d); if (stamina <= 0f && !over) { go(Doing.HURT) }; return
        }
        val d = soften(raw); lose(d); chain = 0; tell(Happening.Kind.HURT, d, heavy = raw > foe.attack * 1.2f)
        if (!over && doing != Doing.DOWN) { val steady = doing == Doing.CHARGED || doing == Doing.SKILL || doing == Doing.HEAVY && time > .12f; if (!steady) { skill = null; go(Doing.HURT) } }
    }
    private fun soften(raw: Float) = raw * (100f / (100f + me.defence * 2.4f)) * (.93f + random.nextFloat() * .14f) / easy
    private fun lose(d: Float) { val s = min(shield, d); shield -= s; hp -= d - s; taken += d - s; if (hp <= 0f) { hp = 0f; go(Doing.DOWN) } }
    companion object { const val STEP = 1f / 120f }
}
