package io.atmos.weather.widgets.game

import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

/** The six abilities; three points a level to spend as one likes. */
enum class Ability(val label: String, val gives: String) { STR("力量", "攻擊力"), AGI("敏捷", "體力上限與出手速度"), VIT("體質", "生命與防禦"), INT("智慧", "技能威力"), PER("感知", "格檔與閃避的時機更寬"), LCK("幸運", "暴擊與掉寶") }
enum class GearSlot(val label: String) { WEAPON("武器"), ARMOR("護甲"), CHARM("護符") }
/** What the weather leaves behind; needed at the forge. */
enum class Stuff(val label: String, val color: Long) { FLUFF("雲絮", 0xFFBFD8EE), SPARK("雷晶", 0xFFFFE14A), RIME("霜華", 0xFF9BE8FF), SAND("沙金", 0xFFE8B45C), DUST("星塵", 0xFFC59BFF) }
class GearKind(val id: String, val name: String, val slot: GearSlot, val rarity: Rarity, val attack: Float = 0f, val magic: Float = 0f, val defence: Float = 0f, val hp: Float = 0f, val luck: Float = 0f)
/** One piece in the bag. [plus]: how often it was forged; [shape]: 100 new, 0 broken (then it helps half as much). */
class Gear(val id: Int, val kind: GearKind, var plus: Int = 0, var shape: Int = 100)

enum class Spot(val label: String) { START("起點"), FIGHT("戰鬥"), ELITE("強敵"), EVENT("奇遇"), CAMP("露營"), CHEST("寶箱"), BOSS("魔王") }
class Node(val col: Int, val row: Int, val spot: Spot, val next: List<Int>)
/** An encounter: two ways to deal with it, each a throw of the dice with one ability. */
class Encounter(val text: String, val first: Pair<Ability, String>, val second: Pair<Ability, String>, val good: String, val bad: String)
class Fortune(val label: String, val detail: String)
class Errand(val key: String, val label: String, val base: Int)

class JourneySave {
    val points = IntArray(Ability.entries.size); val gear = ArrayList<Gear>(); val worn = HashMap<GearSlot, Int>(); val stuff = IntArray(Stuff.entries.size); var ids = 1
    val skills = arrayListOf(Skill.RAIN); val story = StorySave()
    /** The way through the chapter under way: at which column and row, how much life is left (0…1), or no way at all. */
    var on = false; var col = 0; var row = 0; var life = 1f; var asked = false
    var fortuneDay = 0L; var fortune = -1; val errands = ArrayList<IntArray>(); var errandCount = 0
    fun json(): JSONObject = JSONObject().apply {
        put("points", JSONArray(points.toList())); put("stuff", JSONArray(stuff.toList())); put("ids", ids); put("skills", JSONArray(skills.map { it.name })); put("gear", JSONArray(gear.map { JSONArray(listOf(it.id, it.kind.id, it.plus, it.shape)) })); put("worn", JSONObject().also { o -> worn.forEach { (k, v) -> o.put(k.name, v) } })
        put("chapter", story.chapter); put("seed", story.seed); put("beliefs", JSONArray(story.beliefs.toList())); put("answers", JSONObject().also { o -> story.answers.forEach { (k, v) -> o.put(k, v) } })
        put("on", on); put("col", col); put("row", row); put("life", life.toDouble()); put("asked", asked); put("fortuneDay", fortuneDay); put("fortune", fortune); put("errands", JSONArray(errands.map { JSONArray(it.toList()) })); put("errandCount", errandCount) }
    companion object {
        fun from(o: JSONObject?): JourneySave = JourneySave().apply { if (o == null) return@apply
            fun ints(k: String, into: IntArray) { o.optJSONArray(k)?.let { a -> for (i in into.indices) into[i] = a.optInt(i) } }
            ints("points", points); for (i in points.indices) points[i] = points[i].coerceAtLeast(0); ints("stuff", stuff); for (i in stuff.indices) stuff[i] = stuff[i].coerceAtLeast(0)
            o.optJSONArray("skills")?.let { a -> val l = (0 until a.length()).mapNotNull { i -> Skill.entries.firstOrNull { it.name == a.optString(i) } }.distinct().take(3); if (l.isNotEmpty()) { skills.clear(); skills.addAll(l) } }
            o.optJSONArray("gear")?.let { a -> for (i in 0 until a.length()) { val g = a.optJSONArray(i) ?: continue; val kind = Journey.gears.firstOrNull { it.id == g.optString(1) } ?: continue; gear += Gear(g.optInt(0), kind, g.optInt(2).coerceIn(0, Journey.MOST_PLUS), g.optInt(3, 100).coerceIn(0, 100)) } }
            ids = maxOf(o.optInt("ids", 1), (gear.maxOfOrNull { it.id } ?: 0) + 1); o.optJSONObject("worn")?.let { w -> GearSlot.entries.forEach { s -> val id = w.optInt(s.name); if (gear.any { it.id == id && it.kind.slot == s }) worn[s] = id } }
            story.chapter = o.optInt("chapter").coerceAtLeast(0); story.seed = o.optLong("seed"); ints("beliefs", story.beliefs); o.optJSONObject("answers")?.let { m -> m.keys().forEach { k -> story.answers[k] = m.optInt(k).coerceIn(0, 2) } }
            on = o.optBoolean("on"); col = o.optInt("col").coerceIn(0, Journey.COLS - 1); row = o.optInt("row").coerceIn(0, 2); life = o.optDouble("life", 1.0).toFloat().coerceIn(0f, 1f); asked = o.optBoolean("asked"); fortuneDay = o.optLong("fortuneDay"); fortune = o.optInt("fortune", -1).coerceIn(-1, Journey.fortunes.size - 1)
            o.optJSONArray("errands")?.let { a -> for (i in 0 until a.length()) a.optJSONArray(i)?.takeIf { it.length() == 3 && it.optInt(0) in Journey.errands.indices }?.let { errands += intArrayOf(it.optInt(0), it.optInt(1), it.optInt(2)) } }; errandCount = o.optInt("errandCount") }
    }
}

/** The rules of the adventure outside the fights: abilities, gear and forge, the map of a chapter, encounters, errands, fortunes. */
object Journey {
    const val COLS = 8; const val MOST_PLUS = 15; const val BAG = 40
    val gears = listOf(
        GearKind("stick", "木頭棒", GearSlot.WEAPON, Rarity.R, attack = 6f), GearKind("umbrella", "雨傘劍", GearSlot.WEAPON, Rarity.R, attack = 8f, magic = 3f), GearKind("hammer", "星星錘", GearSlot.WEAPON, Rarity.SR, attack = 16f), GearKind("ice", "冰晶劍", GearSlot.WEAPON, Rarity.SR, attack = 11f, magic = 9f), GearKind("thunder", "雷鼓錘", GearSlot.WEAPON, Rarity.SSR, attack = 22f, magic = 12f), GearKind("rainbow", "彩虹刃", GearSlot.WEAPON, Rarity.SSR, attack = 18f, magic = 18f, luck = 6f), GearKind("blade", "星空之刃", GearSlot.WEAPON, Rarity.UR, attack = 32f, magic = 28f, luck = 10f),
        GearKind("cotton", "棉布衣", GearSlot.ARMOR, Rarity.R, defence = 4f, hp = 20f), GearKind("raincoat", "小雨衣", GearSlot.ARMOR, Rarity.R, defence = 5f, hp = 14f), GearKind("cloudmail", "雲朵甲", GearSlot.ARMOR, Rarity.SR, defence = 9f, hp = 45f), GearKind("frostmail", "霜鱗甲", GearSlot.ARMOR, Rarity.SR, defence = 13f, hp = 30f), GearKind("thundermail", "雷紋甲", GearSlot.ARMOR, Rarity.SSR, defence = 19f, hp = 70f), GearKind("starmail", "星辰甲", GearSlot.ARMOR, Rarity.UR, defence = 28f, hp = 130f),
        GearKind("bellcharm", "小鈴鐺", GearSlot.CHARM, Rarity.R, luck = 4f), GearKind("clover", "四葉草", GearSlot.CHARM, Rarity.R, luck = 7f), GearKind("dropcharm", "水滴墜", GearSlot.CHARM, Rarity.SR, magic = 8f, hp = 25f), GearKind("boltcharm", "閃電符", GearSlot.CHARM, Rarity.SR, attack = 6f, luck = 8f), GearKind("moonstone", "月光石", GearSlot.CHARM, Rarity.SSR, magic = 14f, defence = 8f, luck = 8f), GearKind("meteor", "流星墜", GearSlot.CHARM, Rarity.UR, attack = 14f, magic = 14f, luck = 16f))
    val fortunes = listOf(Fortune("晨星", "今天攻擊力多一成"), Fortune("滿月", "今天生命多一成"), Fortune("流星", "今天更容易打出暴擊"), Fortune("北斗", "今天格檔和閃避的時機更寬"), Fortune("銀河", "今天每場戰鬥從三成共鳴開始"), Fortune("彗星", "今天體力更多"), Fortune("雙子", "今天戰鬥的金幣多兩成"), Fortune("雲隱", "今天防禦多一成"))
    val errands = listOf(Errand("beast", "打敗 {n} 隻天氣怪獸", 6), Errand("parry", "完美格檔 {n} 次", 8), Errand("break", "讓敵人失衡 {n} 次", 5), Errand("dodge", "完美閃避 {n} 次", 6), Errand("event", "遇到 {n} 次奇遇", 3), Errand("boss", "打敗 {n} 個魔王", 1))
    val encounters = listOf(
        Encounter("路邊有一台壞掉的販賣機，裡面還亮著。", Ability.STR to "用力搖一搖", Ability.INT to "研究線路", "掉出一大把金幣。", "它咬了你一口，真的。"),
        Encounter("一隻雨靴在路中央跳舞，看起來需要舞伴。", Ability.AGI to "跟上它的腳步", Ability.PER to "聽它打的拍子", "雨靴滿意地鞠躬，留下禮物。", "你踩到它的鞋帶，它生氣地走了。"),
        Encounter("井底有人在唱歌，唱的是你昨天哼過的旋律。", Ability.PER to "仔細聽歌詞", Ability.LCK to "丟一枚硬幣", "井水送上來一個小盒子。", "歌停了，只剩你的回音。"),
        Encounter("樹上結的不是果子，是一顆一顆小小的閃電。", Ability.VIT to "忍住電，摘一顆", Ability.AGI to "趁它眨眼時摘", "閃電在手心變成了水晶。", "頭髮全部站起來了，夥伴笑了很久。"),
        Encounter("有人把影子忘在這裡，影子看起來很著急。", Ability.INT to "幫它寫一張尋人啟事", Ability.VIT to "背著它去追主人", "主人回來了，把便當分你一半。", "影子等不及，自己先走了。"),
        Encounter("地圖上有一塊是空白的，指南針指著那裡一直笑。", Ability.LCK to "走進空白", Ability.STR to "把空白撕下來", "空白的後面，藏著別人寄放的寶物。", "你走了出來，時間比進去時早了五分鐘。"))

    // ---------------------------------------------------------------- strength
    fun free(s: BuddySave): Int = (3 * (s.level - 1) + 3 - s.trip.points.sum()).coerceAtLeast(0)
    fun spend(s: BuddySave, a: Ability, n: Int = 1): Boolean { val k = n.coerceAtMost(free(s)); if (k <= 0) return false; s.trip.points[a.ordinal] += k; return true }
    /** Spreads what is free the way that suits most fights. */
    fun spread(s: BuddySave) { val order = listOf(Ability.STR, Ability.VIT, Ability.INT, Ability.AGI, Ability.VIT, Ability.PER, Ability.STR, Ability.LCK); while (free(s) > 0) spend(s, order[s.trip.points.sum() % order.size]) }
    fun takeBack(s: BuddySave): Boolean { if (s.coins < 200 || s.trip.points.sum() == 0) return false; s.coins -= 200; s.trip.points.fill(0); return true }
    fun ability(s: BuddySave, a: Ability): Int = 5 + s.trip.points[a.ordinal]
    fun worn(s: BuddySave, slot: GearSlot): Gear? = s.trip.worn[slot]?.let { id -> s.trip.gear.firstOrNull { it.id == id } }
    /** How much of its worth a piece gives: a tenth more for each forging, half when it is broken. */
    fun worth(g: Gear): Float = (1f + .12f * g.plus) * (if (g.shape <= 0) .5f else 1f)
    private inline fun sum(s: BuddySave, of: (GearKind) -> Float): Float = GearSlot.entries.sumOf { slot -> worn(s, slot)?.let { (of(it.kind) * worth(it)).toDouble() } ?: 0.0 }.toFloat()
    fun fortune(s: BuddySave): Int = if (s.trip.fortuneDay == s.today) s.trip.fortune else -1
    fun tell(s: BuddySave, r: Random): Int? { if (s.trip.fortuneDay == s.today && s.trip.fortune >= 0) return null; s.trip.fortuneDay = s.today; s.trip.fortune = r.nextInt(fortunes.size); return s.trip.fortune }
    /** [mood] 0…100 and [bond] 0…100: a happy buddy that trusts you fights a little better; one that is starving, a little worse. */
    fun stats(s: BuddySave, mood: Float = 70f, bond: Float = 30f): Stats {
        val l = s.level; val f = fortune(s); val a = { x: Ability -> ability(s, x).toFloat() }; val spirit = 1f + (mood - 50f) / 1000f + bond / 1000f - (if (s.full < 20f) .06f else 0f)
        val style = s.worn.values.sumOf { id -> when (BuddyItems[id]?.rarity) { Rarity.R -> .005; Rarity.SR -> .01; Rarity.SSR -> .02; Rarity.UR -> .035; else -> .0 } }.toFloat()
        // What it was taught while it grew up helps too.
        val g = { v: Virtue -> Growth.help(s, v) }
        return Stats(hp = (88f + 7f * l + 9f * a(Ability.VIT) + sum(s) { it.hp }) * spirit * (if (f == 1) 1.1f else 1f) * (1f + g(Virtue.GENTLE)), attack = (9f + 1.7f * l + 2.1f * a(Ability.STR) + sum(s) { it.attack }) * (spirit + style) * (if (f == 0) 1.1f else 1f) * (1f + g(Virtue.BRAVE)) * (if (Nurture.has(s, Talent.FIRST)) 1.05f else 1f), magic = (9f + 1.6f * l + 2.3f * a(Ability.INT) + sum(s) { it.magic }) * (spirit + style) * (1f + g(Virtue.CLEVER)) * (if (Nurture.has(s, Talent.SPARK)) 1.08f else 1f),
            defence = (4f + .9f * l + .9f * a(Ability.VIT) + sum(s) { it.defence }) * (if (f == 7) 1.1f else 1f) * (1f + g(Virtue.STEADY)) * (if (Nurture.has(s, Talent.CALM)) 1.08f else 1f), crit = (.05f + .0028f * (a(Ability.LCK) + sum(s) { it.luck }) + (if (f == 2) .08f else 0f)).coerceAtMost(.6f), stamina = 96f + .8f * a(Ability.AGI) + (if (f == 5) 25f else 0f) + 60f * g(Virtue.NIMBLE) + (if (Nurture.has(s, Talent.FEATHER)) 12f else 0f), quick = (.98f + .6f * g(Virtue.NIMBLE) + .004f * a(Ability.AGI)).coerceAtMost(1.6f), sense = a(Ability.PER) + (if (f == 3) 25f else 0f), luck = a(Ability.LCK) + sum(s) { it.luck })
    }
    fun power(s: BuddySave): Int = stats(s).let { (it.hp * .6f + it.attack * 7f + it.magic * 5f + it.defence * 6f + it.crit * 300f).toInt() }
    fun known(level: Int) = Skill.entries.filter { it.level <= level }

    // ---------------------------------------------------------------- gear
    fun give(s: BuddySave, kind: GearKind): Gear? { if (s.trip.gear.size >= BAG) return null; val g = Gear(s.trip.ids++, kind); s.trip.gear += g; val now = worn(s, kind.slot); if (now == null) s.trip.worn[kind.slot] = g.id; return g }
    fun drop(s: BuddySave, r: Random, good: Boolean): Gear? { val roll = r.nextInt(1000) - (stats(s).luck * 1.2f).toInt() - (if (good) 160 else 0); val rarity = when { roll < 12 -> Rarity.UR; roll < 90 -> Rarity.SSR; roll < 380 -> Rarity.SR; else -> Rarity.R }; return give(s, gears.filter { it.rarity == rarity }.random(r)) }
    class Bill(val coins: Int, val stuff: Stuff, val count: Int, val chance: Int)
    fun bill(g: Gear): Bill = Bill(40 + 45 * g.plus * (1 + g.kind.rarity.ordinal), Stuff.entries[(g.kind.id.length + g.plus / 3) % Stuff.entries.size], 1 + g.plus / 2, when { g.plus < 5 -> 100; g.plus < 8 -> 85; g.plus < 11 -> 65; g.plus < 13 -> 45; else -> 30 })
    enum class Forged { DONE, FAILED, SHORT, FULL }
    /** What it costs this player. */
    fun bill(s: BuddySave, g: Gear): Bill = bill(g).let { if (Nurture.has(s, Talent.THRIFT)) Bill(it.coins * 8 / 10, it.stuff, it.count, it.chance) else it }
    /** Forging never breaks a piece: when it fails, only what was put in is gone. */
    fun forge(s: BuddySave, g: Gear, r: Random): Forged { if (g.plus >= MOST_PLUS) return Forged.FULL; val b = bill(s, g); if (s.coins < b.coins || s.trip.stuff[b.stuff.ordinal] < b.count) return Forged.SHORT; s.coins -= b.coins; s.trip.stuff[b.stuff.ordinal] -= b.count; BuddyGame.count(s, "forge"); return if (r.nextInt(100) < b.chance) { g.plus++; Forged.DONE } else Forged.FAILED }
    fun mendPrice(g: Gear): Int = ((100 - g.shape) * (1 + g.kind.rarity.ordinal) * .8f).toInt().coerceAtLeast(if (g.shape < 100) 1 else 0)
    fun mend(s: BuddySave, g: Gear): Boolean { val p = mendPrice(g); if (g.shape >= 100 || s.coins < p) return false; s.coins -= p; g.shape = 100; return true }
    /** Taking a piece apart gives stuff back; what is worn cannot be. */
    fun melt(s: BuddySave, g: Gear, r: Random): Int { if (s.trip.worn[g.kind.slot] == g.id) return 0; s.trip.gear.remove(g); val n = 2 + g.kind.rarity.ordinal * 2 + g.plus; repeat(n) { s.trip.stuff[r.nextInt(Stuff.entries.size)]++ }; return n }

    // ---------------------------------------------------------------- the map of a chapter
    /** Eight columns from the start to the boss, one to three places in each, the same every time for the same chapter of the same save. */
    fun map(s: StorySave, chapter: Int = s.chapter): List<List<Node>> {
        val r = Random(s.seed xor (chapter * 0x5DEECE66DL) xor 0x2545F491L); val sizes = IntArray(COLS) { if (it == 0 || it == COLS - 1) 1 else 2 + r.nextInt(2) }
        return List(COLS) { c -> List(sizes[c]) { i ->
            val spot = when { c == 0 -> Spot.START; c == COLS - 1 -> Spot.BOSS; c == COLS - 2 -> if (i == 0) Spot.CAMP else Spot.FIGHT; c == 1 -> Spot.FIGHT; else -> r.nextInt(100).let { if (it < 42) Spot.FIGHT else if (it < 58) Spot.ELITE else if (it < 78) Spot.EVENT else if (it < 90) Spot.CHEST else Spot.CAMP } }
            val next = if (c == COLS - 1) emptyList() else if (sizes[c + 1] == 1) listOf(0) else (0 until sizes[c + 1]).filter { j -> kotlin.math.abs(j / (sizes[c + 1] - 1f) - (if (sizes[c] == 1) .5f else i / (sizes[c] - 1f))) <= .5f }
            Node(c, i, spot, next) } }
    }
    fun begin(s: BuddySave) { val t = s.trip; if (t.story.seed == 0L) t.story.seed = (s.xp + 1) * 0x9E3779B97F4A7C15uL.toLong() xor s.updated or 1L; t.on = true; t.col = 0; t.row = 0; t.life = 1f; t.asked = false }
    fun open(s: BuddySave): List<Int> = map(s.trip.story).getOrNull(s.trip.col)?.getOrNull(s.trip.row)?.next ?: emptyList()
    fun step(s: BuddySave, row: Int): Node? { if (!s.trip.on || row !in open(s)) return null; s.trip.col++; s.trip.row = row; return map(s.trip.story)[s.trip.col][row] }
    /**
     * How strong what waits there is. It rises with the chapter, and it keeps up with the traveller too: whoever
     * has grown past a chapter meets beasts a fifth weaker than himself at the start, and his equals later on.
     */
    fun foeLevel(chapter: Int, col: Int, level: Int): Int = maxOf(1 + chapter * 1.75f, level * (.70f + .03f * chapter).coerceAtMost(1f) - 1f).plus(col * .28f).toInt().coerceAtLeast(1)
    /** How long a beast shows what it is about to do: they get quicker from chapter to chapter. */
    fun patience(chapter: Int): Float = (1.10f - .02f * chapter).coerceAtLeast(.84f)
    fun foe(s: BuddySave, told: Story.Told, node: Node): Foe { val n = s.trip.story.chapter; val level = foeLevel(n, node.col, s.level); val r = Random(s.trip.story.seed xor (n * 31L + node.col * 7L + node.row)); return when (node.spot) { Spot.BOSS -> Foe(told.chapter.boss, level, boss = true); Spot.ELITE -> Foe(told.chapter.beasts.random(r), level, elite = true); else -> Foe(told.chapter.beasts.random(r), level) } }

    /** [goals]: which of the three stars were won, in the order of [GOALS]; null where no fight was fought. */
    class Spoils(val reward: Reward, val stuff: List<Pair<Stuff, Int>>, val gear: Gear?, val stars: Int, val goals: List<Boolean>? = null)
    /** What the stars stand for. Only this fight counts, never what was lost before it. */
    val GOALS = listOf("打倒敵人", "這一場受傷不到三成五", "用過一次好招：精準防禦、閃避、打出失衡、技能或大絕招")
    fun goals(f: Fight): List<Boolean> = listOf(f.won, f.taken < f.me.hp * .35f, f.parries + f.dodges + f.breaks + f.arts + f.bursts > 0)
    /** After a fight that was won. [life]: how much was left, 0…1. */
    fun won(s: BuddySave, fight: Fight, r: Random): Spoils { Growth.care(s, "won");
        val f = fight.foe; val k = if (f.boss) 4f else if (f.elite) 2f else 1f; val rich = if (fortune(s) == 6) 1.2f else 1f; s.trip.life = (fight.hp / fight.me.hp).coerceIn(.01f, 1f)
        val goals = goals(fight).let { listOf(true) + it.drop(1) }; val stars = goals.count { it }
        // The first dozen fights of a day pay in full; what a beast teaches never shrinks.
        val tired = BuddyGame.doneToday(s, "beast") >= 12; val much = if (f.boss && Nurture.has(s, Talent.BOSS)) 1.3f else 1f
        BuddyGame.count(s, "beast"); BuddyGame.count(s, "parry", fight.parries); BuddyGame.count(s, "dodge", fight.dodges); if (f.boss) BuddyGame.count(s, "boss")
        for (slot in GearSlot.entries) worn(s, slot)?.let { it.shape = (it.shape - (if (fight.sky == Sky.SAND) 3 else 2) - (if (f.boss) 2 else 0)).coerceAtLeast(0) }
        val stuff = HashMap<Stuff, Int>(); repeat((1 + k).toInt() + (if (stars == 3) 1 else 0)) { val x = when (f.beast.element) { Element.BOLT -> Stuff.SPARK; Element.ICE -> Stuff.RIME; Element.FIRE, Element.WIND -> Stuff.SAND; else -> Stuff.FLUFF }.let { if (r.nextInt(5) == 0) Stuff.DUST else it }; stuff[x] = (stuff[x] ?: 0) + 1; s.trip.stuff[x.ordinal]++ }
        val gear = if (f.boss || r.nextInt(100) < (if (f.elite) 55 else 20) + (if (Nurture.has(s, Talent.KEEN)) 10 else 0)) drop(s, r, f.boss) else null
        return Spoils(BuddyGame.gain(s, Reward(coins = ((9 + 1.5f * f.level) * k * rich * much * (if (tired) .4f else 1f)).toInt() + stars * 2, xp = ((14 + 4 * f.level) * k * much).toInt(), tickets = if (f.boss) 1 else 0)), stuff.toList(), gear, stars, goals)
    }
    /** Beaten: nothing is lost. It gets up again with six tenths of its life, at the place before. */
    fun lost(s: BuddySave) { s.trip.life = if (Nurture.has(s, Talent.AGAIN)) .85f else .6f }
    fun rest(s: BuddySave) { s.trip.life = (s.trip.life + (if (Nurture.has(s, Talent.WARM)) .6f else .4f)).coerceAtMost(1f); BuddyGame.count(s, "camp") }
    fun polish(s: BuddySave) { for (slot in GearSlot.entries) worn(s, slot)?.let { it.shape = (it.shape + 30).coerceAtMost(100) }; BuddyGame.count(s, "camp") }
    /** A throw of a twenty-sided die plus the ability against what the place asks. */
    class Throw(val die: Int, val plus: Int, val need: Int) { val good: Boolean get() = die == 20 || die != 1 && die + plus >= need }
    fun roll(s: BuddySave, a: Ability, r: Random): Throw = Throw(1 + r.nextInt(20), (ability(s, a) - 5) / 3, (11 + s.trip.story.chapter / 3).coerceAtMost(26))
    fun chest(s: BuddySave, r: Random): Spoils { val x = Stuff.entries.random(r); s.trip.stuff[x.ordinal] += 3; return Spoils(BuddyGame.gain(s, Reward(coins = 20 + 3 * s.trip.story.chapter.coerceAtMost(40) + r.nextInt(15))), listOf(x to 3), if (r.nextInt(100) < 45) drop(s, r, false) else null, 0) }
    /** What an encounter leaves: something good, or a scratch and a story to tell. */
    fun event(s: BuddySave, good: Boolean, r: Random): Spoils { BuddyGame.count(s, "event"); if (!good) { s.trip.life = (s.trip.life - .08f).coerceAtLeast(.1f); return Spoils(BuddyGame.gain(s, Reward(xp = 10 + 2 * s.level)), emptyList(), null, 0) }
        val x = Stuff.entries.random(r); s.trip.stuff[x.ordinal] += 3; return Spoils(BuddyGame.gain(s, Reward(coins = 20 + 3 * s.trip.story.chapter.coerceAtMost(40), xp = 20 + 4 * s.level)), listOf(x to 3), if (r.nextInt(100) < 35) drop(s, r, true) else null, 0) }
    /** The chapter is answered: the next one opens. */
    fun finish(s: BuddySave, told: Story.Told, answer: Int): Pair<Answer, Reward> { val a = Story.answer(s.trip.story, told, answer); s.trip.story.chapter++; s.trip.on = false; s.trip.asked = false; BuddyGame.count(s, "chapter"); return a to BuddyGame.gain(s, Reward(coins = 60 + 6 * s.trip.story.chapter.coerceAtMost(60), xp = 60 + 8 * s.trip.story.chapter.coerceAtMost(80), tickets = if (s.trip.story.chapter % 3 == 0) 2 else 1)) }

    // ---------------------------------------------------------------- errands: three at a time, a new one for each that is done
    fun refill(s: BuddySave) { val t = s.trip; while (t.errands.size < 3) { val free = errands.indices.filter { i -> t.errands.none { it[0] == i } }; val i = free[Random(t.errandCount * 7919L + 5).nextInt(free.size)]; val e = errands[i]; val goal = e.base * (1 + t.errandCount / 6).coerceAtMost(6); t.errands += intArrayOf(i, s.ever[e.key] ?: 0, goal); t.errandCount++ } }
    fun progress(s: BuddySave, e: IntArray): Int = ((s.ever[errands[e[0]].key] ?: 0) - e[1]).coerceIn(0, e[2])
    fun hand(s: BuddySave, e: IntArray, r: Random): Spoils? { if (e !in s.trip.errands || progress(s, e) < e[2]) return null; s.trip.errands.remove(e); refill(s); val x = Stuff.entries.random(r); s.trip.stuff[x.ordinal] += 2; return Spoils(BuddyGame.gain(s, Reward(coins = 40 + 4 * s.level.coerceAtMost(50), xp = 40 + 4 * s.level)), listOf(x to 2), null, 0) }
}
